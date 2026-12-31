package ir.finosha.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.finosha.domain.Account
import ir.finosha.domain.sms.SourceSample
import ir.finosha.domain.sms.MehrBinding
import ir.finosha.domain.sms.parseMehrIran

import java.io.IOException
import ir.finosha.domain.AccountLedger
import ir.finosha.domain.sms.MehrSource
import ir.finosha.domain.sms.Unposted
import ir.finosha.domain.sms.unposted
import ir.finosha.time.parseJalali
import java.time.Instant
import java.time.ZoneId

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.sources by preferencesDataStore("sms_sources")

internal class SourceConflict : IllegalStateException()

internal class SmsSources(private val context: Context) {
    private fun senderKey(id: String) = stringPreferencesKey("mehr_sender_$id")

    private fun suffixKey(id: String) = stringPreferencesKey("mehr_hint_$id")

    suspend fun binding(account: Account): MehrBinding? {
        val saved = context.sources.data.first()
        val address = saved[senderKey(account.id)] ?: return null
        return MehrBinding(address, saved[suffixKey(account.id)])
    }

    private fun startKey(id: String) = longPreferencesKey("live_start_$id")
    private fun checkpointKey(id: String) = longPreferencesKey("live_check_$id")

    private fun Preferences.window(id: String): LiveWindow? {
        val start = this[startKey(id)] ?: return null
        return LiveWindow(start, this[checkpointKey(id)] ?: start)
    }

    suspend fun window(id: String) = context.sources.data.first().window(id)

    suspend fun liveIds(): List<String> = context.sources.data.first().asMap().keys
        .map { it.name }.filter { it.startsWith("live_start_") }.map { it.removePrefix("live_start_") }

    private suspend fun cancelIfIdle() {
        if (liveIds().isEmpty()) SmsJobs.cancel(context)
    }

    suspend fun setLive(account: Account, expected: MehrBinding, enabled: Boolean) {
        context.sources.edit {
            if (enabled) {
                if (!allowed()) throw SecurityException()
                check(it[senderKey(account.id)] == expected.sender && it[suffixKey(account.id)] == expected.suffix)
                check(expected.suffix != null || account.accountSuffix.orEmpty().length >= 4)
                it[startKey(account.id)] = System.currentTimeMillis()
            } else it.remove(startKey(account.id))
            it.remove(checkpointKey(account.id))
        }
        if (enabled) {
            if (!SmsJobs.enable(context)) {
                setLive(account, expected, false)
                throw IOException()
            }
        } else cancelIfIdle()
    }

    fun allowed() = context.checkSelfPermission(Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED


    suspend fun connect(account: Account, sample: SourceSample) {
        require(sample.match(account) != SourceSample.Match.MISMATCH)
        context.sources.edit {
            if (!allowed()) throw SecurityException()
            val conflict = it.asMap().any { (key, sender) ->
                val other = key.name.removePrefix("mehr_sender_")
                key.name.startsWith("mehr_sender_") && other != account.id && sender == sample.sender &&
                    (it[suffixKey(other)] == null || it[suffixKey(other)] == sample.candidate.accountSuffix)
            }
            if (conflict) throw SourceConflict()
            it.remove(startKey(account.id))
            it.remove(checkpointKey(account.id))
            it[senderKey(account.id)] = sample.sender
            it[suffixKey(account.id)] = sample.candidate.accountSuffix
        }
        cancelIfIdle()
    }

    suspend fun disconnect(id: String) {
        context.sources.edit {
            it.remove(startKey(id))
            it.remove(checkpointKey(id))
            it.remove(senderKey(id))
            it.remove(suffixKey(id))
        }
        cancelIfIdle()
    }

    // Only the confirmed address is queried. Drop unrelated bodies, including OTPs,
    // before ordering the bank candidates. Room rechecks the live opening for each write.
    suspend fun scan(
        account: Account,
        source: MehrBinding,
        importer: MehrImporter,
        live: LiveWindow? = null,
    ): ScanReport = withContext(Dispatchers.IO) {
        val address = source.sender
        require(address.isNotBlank())
        check(binding(account) == source)
        if (!allowed()) throw SecurityException()
        val opening = account.opening.at.toEpochMilli()
        val since = live?.from(opening) ?: opening
        val started = System.currentTimeMillis()
        if (live != null) check(window(account.id) == live)
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf("_id", "date", "address", "body"),
            "address = ? AND date >= ?", arrayOf(address, since.toString()),
            "date ASC, _id ASC",
        ) ?: throw IOException()
        val candidates = mutableListOf<InboxSms>()
        var skipped = 0
        cursor.use {
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                if (!allowed()) throw SecurityException()
                if (live != null && !live.accepts(it.getLong(1), opening)) continue
                val body = it.getString(3)
                if (it.getString(2) != address || body == null || parseMehrIran(body) == null ||
                    it.getLong(0) <= 0 || it.getLong(1) <= 0) {
                    skipped++
                    continue
                }
                candidates.add(InboxSms(it.getLong(0), it.getLong(1), address, body))
            }
        }
        val results = importer.importBatch(candidates) {
            if (!allowed()) throw SecurityException()
            check(binding(account) == source)
            if (live != null) check(window(account.id) == live)
            mapOf(account.id to source)
        }
        if (live != null) context.sources.edit {
            if (it.window(account.id) == live) it[checkpointKey(account.id)] = started
        }
        results.fold(ScanReport(ignored = skipped)) { report, (_, result) -> report.record(result) }
    }

    suspend fun pending(snapshot: AccountLedger, source: MehrBinding): List<Unposted> =
        withContext(Dispatchers.IO) {
            val account = snapshot.account
            if (!allowed()) throw SecurityException()
            check(binding(account) == source)
            val seen = snapshot.entries.mapTo(hashSetOf()) { it.id } // Includes soft deletes.
            seen.addAll(snapshot.transferSms.values)
            val link = MehrSource(source.sender, snapshot, source.suffix)
            val zone = ZoneId.of("Asia/Tehran")
            val rows = mutableListOf<Unposted>()
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI, arrayOf("_id", "date", "address", "body"),
                "address = ? AND date >= ?", arrayOf(source.sender, account.opening.at.toEpochMilli().toString()),
                "date ASC, _id ASC",
            ) ?: throw IOException()
            cursor.use {
                while (it.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    if (!allowed()) throw SecurityException()
                    val id = it.getLong(0)
                    val date = it.getLong(1)
                    if (id <= 0 || date <= 0 || it.getString(2) != source.sender) continue
                    val sms = InboxSms(id, date, source.sender, it.getString(3) ?: continue)
                    if (sms.sourceId in seen) continue
                    val row = unposted(link, Instant.ofEpochMilli(date), sms.body) { d, t ->
                        parseJalali(d, t, zone)
                    }
                    if (row != null) rows.add(row)
                }
            }
            rows
        }

    // List addresses without reading message bodies. Only fetch the chosen conversation.
    suspend fun conversations(): List<String> = withContext(Dispatchers.IO) {
        if (!allowed()) throw SecurityException()
        val senders = linkedSetOf<String>()
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf("address"), null, null, "date DESC",
        ) ?: throw IOException()
        cursor.use {
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val address = it.getString(0)
                if (!address.isNullOrBlank()) senders.add(address)
            }
        }
        senders.toList()
    }

    class Message(val id: Long, val date: Long, val body: String)
    class Page(val rows: List<Message>, val next: Long?)

    suspend fun messages(address: String, before: Long?): Page = withContext(Dispatchers.IO) {
        if (!allowed()) throw SecurityException()
        val rows = mutableListOf<Message>()
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf("_id", "date", "body"),
            if (before == null) "address = ?" else "address = ? AND _id < ?",
            if (before == null) arrayOf(address) else arrayOf(address, before.toString()), "_id DESC",
        ) ?: throw IOException()
        cursor.use {
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                if (rows.size == 50) return@withContext Page(rows, rows.last().id)
                rows.add(Message(it.getLong(0), it.getLong(1), it.getString(2).orEmpty()))
            }
        }
        Page(rows, null)
    }
}
