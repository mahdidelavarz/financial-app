package ir.finosha.ui.sms

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ir.finosha.data.sms.SmsSources
import ir.finosha.domain.Account
import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.format
import ir.finosha.domain.sms.Direction
import ir.finosha.domain.sms.SourceSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmsSourceSheet(account: Account, close: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SmsSources(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var sender by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf<SmsSources.Page?>(null) }
    var selected by remember { mutableStateOf<SourceSample?>(null) }
    var busy by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun unavailable() {
        denied = true
        page = null
        selected = null
    }

    fun runTask(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                unavailable()
            } catch (_: Exception) {
                error = "عملیات انجام نشد. دوباره تلاش کنید."
            } finally {
                busy = false
            }
        }
    }

    fun load(before: Long? = null) = runTask {
        val result = store.page(before)
        if (store.allowed()) {
            denied = false
            page = result
        } else unavailable()
    }

    LaunchedEffect(account.id) { runTask { sender = store.sender(account.id) } }
    LifecycleResumeEffect(Unit) {
        if (store.allowed()) denied = false
        else if (page != null || selected != null) unavailable()
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) load() else unavailable()
    }

    ModalBottomSheet(onDismissRequest = close) {
        val sample = selected
        val current = page
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Text("پیامک بانکی • " + account.name, style = MaterialTheme.typography.titleLarge)
                Text("بانک حساب: " + account.bank + "  |  قالب پیامک: مهر ایران")
                sender?.let { Text("فرستندهٔ ذخیره‌شده: $it") }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            when {
                sample != null -> item {
                    Text("اتصال این فرستنده به حساب؟")
                    SampleSummary(sample)
                    val match = sample.match(account)
                    if (match == SourceSample.Match.MISMATCH) {
                        Text("ارقام حساب با پیامک هم‌خوانی ندارد.", color = MaterialTheme.colorScheme.error)
                    } else {
                        if (match == SourceSample.Match.MISSING) {
                            Text("ارقام حساب برای تطبیق کافی نیست. اتصال فقط فرستنده را ذخیره می‌کند و ثبت خودکار ممکن نیست.")
                        }
                        Text("با تأیید، فقط فرستنده ذخیره می‌شود. هیچ تراکنشی ثبت نمی‌شود.")
                        Button(onClick = {
                            runTask {
                                store.connect(account, sample)
                                sender = sample.sender
                                selected = null
                                page = null
                            }
                        }, enabled = !busy, modifier = Modifier.testTag("sms-confirm")) {
                            Text("تأیید اتصال")
                        }
                    }
                    TextButton({ selected = null }, enabled = !busy) { Text("بازگشت به پیامک‌ها") }
                }
                current != null -> {
                    item {
                        Text(if (current.samples.isEmpty()) "در این بخش پیامک سازگار پیدا نشد."
                            else "یک پیامک تراکنش مهر ایران را انتخاب کنید.")
                    }
                    current.samples.groupBy { it.sender }.forEach { (address, samples) ->
                        item { Text(address, style = MaterialTheme.typography.titleMedium) }
                        items(samples) { row ->
                            OutlinedButton({ selected = row }, Modifier.fillMaxWidth(), enabled = !busy) {
                                SampleSummary(row)
                            }
                        }
                    }
                    current.next?.let { next ->
                        item { TextButton({ load(next) }, enabled = !busy) { Text("پیامک‌های قدیمی‌تر") } }
                    }
                    item { TextButton({ page = null }, enabled = !busy) { Text("انصراف از انتخاب") } }
                }
                else -> item {
                    Text("برای یافتن پیامک‌های مهر ایران، فینوشا به خواندن صندوق پیامک دسترسی می‌خواهد. بررسی فقط روی گوشی انجام می‌شود. متن پیام‌ها ذخیره یا ارسال نمی‌شود.")
                    if (denied) {
                        Text("مجوز خواندن پیامک در دسترس نیست. ثبت دستی همچنان فعال است.")
                        TextButton({
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + context.packageName)))
                        }) { Text("تنظیمات برنامه") }
                    }
                    Button(onClick = {
                        if (store.allowed()) load() else permission.launch(Manifest.permission.READ_SMS)
                    }, enabled = !busy, modifier = Modifier.testTag("sms-pick")) {
                        Text(if (sender == null) "انتخاب پیامک" else "تغییر فرستنده")
                    }
                    if (sender != null) {
                        TextButton({
                            runTask {
                                store.disconnect(account.id)
                                sender = null
                            }
                        }, enabled = !busy) { Text("قطع اتصال") }
                    }
                }
            }
            item { TextButton(close) { Text("بستن") } }
        }
    }
}

@Composable
private fun SampleSummary(sample: SourceSample) {
    val sms = sample.candidate
    Column {
        Text(sample.sender + " • حساب منتهی به " + sms.accountSuffix)
        val label = if (sms.movement.direction == Direction.CREDIT) "واریز" else "برداشت"
        Text(label + " " + sms.movement.amount.format(CurrencyUnit.RIAL) + " ریال")
        Text(sms.jalaliDate + "  " + sms.localTime)
    }
}
