package ir.finosha.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.finosha.domain.Account
import ir.finosha.domain.sms.SourceSample
import ir.finosha.domain.sms.MehrBinding
import ir.finosha.domain.sms.parseMehrIran

import java.io.IOException

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.sources by preferencesDataStore("sms_sources")

internal class SmsSources(private val context: Context) {
    private fun senderKey(id: String) = stringPreferencesKey("mehr_sender_$id")

    private fun suffixKey(id: String) = stringPreferencesKey("mehr_hint_$id")

    suspend fun binding(account: Account): MehrBinding? {
        val saved = context.sources.data.first()
        val address = saved[senderKey(account.id)] ?: return null
        return MehrBinding(address, saved[suffixKey(account.id)])
    }

    fun allowed() = context.checkSelfPermission(Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED


    suspend fun connect(account: Account, sample: SourceSample) {
        require(sample.match(account) != SourceSample.Match.MISMATCH)
        context.sources.edit {
            if (!allowed()) throw SecurityException()
            it[senderKey(account.id)] = sample.sender
            it[suffixKey(account.id)] = sample.candidate.accountSuffix
        }
    }

    suspend fun disconnect(id: String) {
        context.sources.edit {
            it.remove(senderKey(id))
            it.remove(suffixKey(id))
        }
    }

    // Only the confirmed address is queried. Drop unrelated bodies, including OTPs,
    // before ordering the bank candidates. Room rechecks the live opening for each write.
    suspend fun scan(
        account: Account,
        source: MehrBinding,
        importer: MehrImporter,
    ): ScanReport = withContext(Dispatchers.IO) {
        val address = source.sender
        require(address.isNotBlank())
        check(binding(account) == source)
        if (!allowed()) throw SecurityException()
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf("_id", "date", "address", "body"),
            "address = ? AND date >= ?", arrayOf(address, account.opening.at.toEpochMilli().toString()),
            "date ASC, _id ASC",
        ) ?: throw IOException()
        val candidates = mutableListOf<InboxSms>()
        var skipped = 0
        cursor.use {
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                if (!allowed()) throw SecurityException()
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
            mapOf(account.id to source)
        }
        results.fold(ScanReport(ignored = skipped)) { report, (_, result) -> report.record(result) }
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
