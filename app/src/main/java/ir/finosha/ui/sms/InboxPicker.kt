package ir.finosha.ui.sms

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.finosha.data.sms.SmsSources
import ir.finosha.domain.sms.SourceSample
import ir.finosha.domain.sms.parseMehrIran
import ir.finosha.time.parseJalali
import ir.finosha.time.toJalali
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException

@Composable
internal fun InboxPicker(
    store: SmsSources,
    close: () -> Unit,
    select: (SourceSample) -> Unit,
    denied: () -> Unit,
) {
    var senders by remember { mutableStateOf(emptyList<String>()) }
    var query by remember { mutableStateOf("") }
    var address by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableStateOf<Long?>(null) }
    var page by remember { mutableStateOf<SmsSources.Page?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val current = address
    val currentPage = page
    LaunchedEffect(current, before) {
        loading = true
        error = null
        try {
            if (current == null) senders = store.conversations()
            else page = store.messages(current, before)
            if (!store.allowed()) denied()
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            denied()
        } catch (_: Exception) {
            error = "خواندن پیامک‌ها ممکن نشد. دوباره تلاش کنید."
        } finally {
            loading = false
        }
    }

    fun back() {
        if (current == null) close() else {
            address = null
            page = null
            before = null
        }
    }

    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { back() }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding().padding(16.dp)) {
                Row {
                    Text(current ?: "انتخاب فرستنده", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton({ back() }) { Text("بازگشت") }
                }
                if (current == null) {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("sms-search"),
                        label = { Text("نام یا شمارهٔ فرستنده") }, singleLine = true)
                } else {
                    Text("یک واریز یا برداشت مهر ایران را انتخاب کنید.")
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (current == null) {
                    val filtered = senders.filter { it.contains(query.trim(), ignoreCase = true) }
                    if (!loading && filtered.isEmpty()) Text("فرستنده‌ای پیدا نشد.")
                    LazyColumn(Modifier.weight(1f)) {
                        items(filtered, key = { it }) { sender ->
                            TextButton({ address = sender }, Modifier.fillMaxWidth()) { Text(sender) }
                            HorizontalDivider()
                        }
                    }
                } else if (!loading && currentPage != null) {
                    if (currentPage.rows.isEmpty()) Text("پیامکی در این گفت‌وگو پیدا نشد.")
                    key(before) {
                        LazyColumn(Modifier.weight(1f)) {
                            items(currentPage.rows, key = { it.id }) { row ->
                                val sensitive = row.body.contains("رمز") || row.body.contains("OTP", true)
                                OutlinedButton(onClick = {
                                    if (!store.allowed()) {
                                        denied()
                                    } else {
                                        val sample = SourceSample.from(current, row.body)
                                        val sms = sample?.candidate
                                        if (sample == null || sms == null) {
                                            parseMehrIran(row.body) { error = it.explain() }
                                        } else if (parseJalali(sms.jalaliDate, sms.localTime, ZoneId.of("Asia/Tehran")) == null) {
                                            error = "تاریخ پیامک معتبر نیست."
                                        } else select(sample)
                                    }
                                }, modifier = Modifier.fillMaxWidth(), enabled = !sensitive,
                                    shape = MaterialTheme.shapes.medium) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(Instant.ofEpochMilli(row.date).toJalali(), style = MaterialTheme.typography.labelSmall)
                                        Text(if (sensitive) "پیام رمز • غیرقابل انتخاب" else row.body.take(300))
                                    }
                                }
                            }
                            currentPage.next?.let { next ->
                                item { TextButton({ page = null; before = next }) { Text("پیامک‌های قدیمی‌تر") } }
                            }
                            if (before != null) {
                                item { TextButton({ page = null; before = null }) { Text("جدیدترین پیامک‌ها") } }
                            }
                        }
                    }
                }
            }
        }
    }
}
