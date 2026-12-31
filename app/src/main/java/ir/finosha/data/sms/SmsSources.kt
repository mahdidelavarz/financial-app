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
import ir.finosha.domain.sms.parseMehrIran
import ir.finosha.time.parseJalali
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.sources by preferencesDataStore("sms_sources")

internal class SmsSources(private val context: Context) {
    private fun senderKey(id: String) = stringPreferencesKey("mehr_sender_$id")

    fun allowed() = context.checkSelfPermission(Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED

    suspend fun sender(id: String): String? = context.sources.data.first()[senderKey(id)]

    suspend fun connect(account: Account, sample: SourceSample) {
        require(sample.match(account) != SourceSample.Match.MISMATCH)
        context.sources.edit {
            if (!allowed()) throw SecurityException()
            it[senderKey(account.id)] = sample.sender
        }
    }

    suspend fun disconnect(id: String) {
        context.sources.edit { it.remove(senderKey(id)) }
    }

    // Only the confirmed address is queried. Drop unrelated bodies, including OTPs,
    // before ordering the bank candidates. Room rechecks the live opening for each write.
    suspend fun scan(
        account: Account,
        address: String,
        importer: MehrImporter,
    ): ScanReport = withContext(Dispatchers.IO) {
        require(account.accountSuffix.orEmpty().length >= 4 && address.isNotBlank())
        check(sender(account.id) == address)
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
            check(sender(account.id) == address)
            mapOf(account.id to address)
        }
        results.fold(ScanReport(ignored = skipped)) { report, (_, result) -> report.record(result) }
    }

    class Page(val samples: List<SourceSample>, val next: Long?)

    suspend fun page(before: Long?): Page = withContext(Dispatchers.IO) {
        if (!allowed()) throw SecurityException()
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf("_id", "address", "body"),
            before?.let { "_id < ?" }, before?.let { arrayOf(it.toString()) }, "_id DESC",
        ) ?: throw IOException()
        val zone = ZoneId.of("Asia/Tehran")
        val samples = mutableListOf<SourceSample>()
        cursor.use {
            var last: Long? = null
            var count = 0
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                if (count++ == 250) return@withContext Page(samples, last)
                last = it.getLong(0)
                val sample = SourceSample.from(it.getString(1), it.getString(2)) ?: continue
                val c = sample.candidate
                if (parseJalali(c.jalaliDate, c.localTime, zone) != null) samples.add(sample)
            }
        }
        Page(samples, null)
    }
}
