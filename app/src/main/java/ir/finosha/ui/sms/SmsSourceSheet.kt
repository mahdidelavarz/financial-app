package ir.finosha.ui.sms

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import ir.finosha.domain.sms.MehrBinding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ir.finosha.data.sms.SmsSources
import ir.finosha.data.sms.ScanReport
import ir.finosha.data.sms.MehrImporter
import ir.finosha.domain.AccountLedger
import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.format
import ir.finosha.domain.sms.Direction
import ir.finosha.domain.sms.SourceSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmsSourceSheet(snapshot: AccountLedger, importer: MehrImporter, close: () -> Unit) {
    val account = snapshot.account
    val context = LocalContext.current
    var reviewing by remember { mutableStateOf(false) }
    val store = remember { SmsSources(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf(false) }
    var binding by remember { mutableStateOf<MehrBinding?>(null) }
    val sender = binding?.sender
    var picking by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<SourceSample?>(null) }
    var confirmScan by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<ScanReport?>(null) }
    var busy by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun unavailable() {
        confirmScan = false
        reviewing = false
        denied = true
        picking = false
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
            } catch (_: ir.finosha.data.sms.SourceConflict) {
                error = "این فرستنده با همین ارقام یا بدون مشخصات کافی به حساب دیگری متصل است. اتصال قبلی را بررسی کنید."
            } catch (_: SecurityException) {
                unavailable()
            } catch (_: Exception) {
                error = "عملیات انجام نشد. دوباره تلاش کنید."
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(account.id) {
        runTask {
            binding = store.binding(account)
            live = store.window(account.id) != null
            denied = binding != null && !store.allowed()
        }
    }
    LifecycleResumeEffect(Unit) {
        if (store.allowed()) denied = false
        else if (binding != null || picking || selected != null || confirmScan) unavailable()
        onPauseOrDispose { }
    }
    var requestingScan by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) unavailable() else if (requestingScan) confirmScan = true else picking = true
        requestingScan = false
    }

    if (reviewing) binding?.let { source ->
        ReviewDialog(snapshot, source, store, { reviewing = false }, {
            reviewing = false
            confirmScan = true
        }, { unavailable() })
    }

    if (confirmScan) {
        AlertDialog(
            onDismissRequest = { confirmScan = false },
            title = { Text("ثبت تراکنش‌های قبلی؟") },
            text = { Text("از زمان موجودی اولیه، پیامک‌های فرستندهٔ انتخابی بررسی می‌شوند. واریز و برداشت‌های منطبق با مانده به حساب اضافه می‌شوند. موارد مبهم و مغایرت‌ها ثبت نمی‌شوند. تا پایان بررسی این صفحه را باز نگه دارید.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmScan = false
                    val address = binding ?: return@TextButton
                    runTask {
                        report = null
                        scanning = true
                        try {
                            report = store.scan(account, address, importer)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            if (!store.allowed()) unavailable()
                            error = "بررسی ناتمام ماند. موارد ثبت‌شده حفظ شدند. می‌توانید دوباره بررسی کنید."
                        } finally {
                            scanning = false
                        }
                    }
                }, modifier = Modifier.testTag("scan-confirm")) { Text("بررسی و ثبت") }
            },
            dismissButton = { TextButton({ confirmScan = false }) { Text("انصراف") } },
        )
    }

    ModalBottomSheet(onDismissRequest = { if (!scanning) close() }) {
        val sample = selected
        if (picking && selected == null) {
            InboxPicker(store, { picking = false }, { selected = it }, { unavailable() })
        }
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Text("پیامک بانکی • " + account.name, style = MaterialTheme.typography.titleLarge)
                Text("بانک حساب: " + account.bank + "  |  قالب پیامک: مهر ایران")
                sender?.let { Text("فرستندهٔ ذخیره‌شده: $it") }
                if (scanning) Text("در حال بررسی پیامک‌ها…")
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
                            Text("چهار رقم آخر حساب از همین پیامک خوانده شد. مطمئن شوید متعلق به این حساب است.")
                        }
                        Text("با تأیید، فرستنده و چهار رقم آخر حساب ذخیره می‌شوند. هیچ تراکنشی ثبت نمی‌شود.")
                        Button(onClick = {
                            runTask {
                                store.connect(account, sample)
                                live = false
                                report = null
                                binding = MehrBinding(sample.sender, sample.candidate.accountSuffix)
                                selected = null
                                picking = false
                            }
                        }, enabled = !busy, modifier = Modifier.testTag("sms-confirm")) {
                            Text("تأیید اتصال")
                        }
                    }
                    TextButton({ selected = null }, enabled = !busy) { Text("بازگشت به پیامک‌ها") }
                }
                else -> item {
                    report?.let { result ->
                        Card(Modifier.fillMaxWidth().testTag("scan-report")) {
                            Column(Modifier.padding(16.dp)) {
                                Text("نتیجهٔ بررسی • ${result.total} پیامک", style = MaterialTheme.typography.titleMedium)
                                if (result.linked > 0) Text("تطبیق با انتقال قبلی: ${result.linked}")
                                Text("ثبت‌شده: ${result.saved}   •   تکراری: ${result.duplicates}")
                                Text("مغایرت مانده: ${result.discrepancies}   •   نیازمند بررسی: ${result.review}")
                                Text("پیش از افتتاح: ${result.beforeOpening}   •   سایر پیامک‌ها: ${result.ignored}")
                                if (result.discrepancies > 0) Text("مبلغ و زمان موجودی اولیه و تراکنش‌های جاافتاده را بررسی کنید.")
                            }
                        }
                    }
                    if (sender != null) {
                        OutlinedButton(onClick = {
                            if (store.allowed()) reviewing = true else unavailable()
                        }, enabled = !busy, modifier = Modifier.testTag("sms-review")) {
                            Text("پیامک‌های ثبت‌نشده")
                        }
                        if (binding?.suffix == null && account.accountSuffix.orEmpty().length < 4) {
                            Text("برای تکمیل اتصال، یک پیامک تراکنش را دوباره انتخاب کنید.")
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text("ثبت خودکار پیامک‌های جدید", Modifier.weight(1f))
                                Switch(
                                    checked = live,
                                    enabled = !busy && (live || !denied),
                                    modifier = Modifier.testTag("sms-auto"),
                                    onCheckedChange = { enabled ->
                                        val source = binding ?: return@Switch
                                        runTask {
                                            store.setLive(account, source, enabled)
                                            live = enabled
                                        }
                                    },
                                )
                            }
                            Text(
                                if (denied && live) "ثبت خودکار تا بازگشت مجوز متوقف است."
                                else "از زمان فعال‌سازی، پیامک‌های همین فرستنده در پس‌زمینه بررسی می‌شوند. ثبت ممکن است با تأخیر انجام شود. تغییر فرستنده این گزینه را خاموش می‌کند.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Button(onClick = {
                                if (store.allowed()) confirmScan = true
                                else {
                                    requestingScan = true
                                    permission.launch(Manifest.permission.READ_SMS)
                                }
                            }, enabled = !busy, modifier = Modifier.testTag("scan-history")) {
                                Text("بررسی پیامک‌های قبلی")
                            }
                        }
                    }
                    Text("برای یافتن پیامک‌های مهر ایران، فینوشا به خواندن صندوق پیامک دسترسی می‌خواهد. بررسی فقط روی گوشی انجام می‌شود. متن پیام‌ها ذخیره یا ارسال نمی‌شود.")
                    if (denied) {
                        Text("مجوز خواندن پیامک در دسترس نیست. ثبت دستی همچنان فعال است.")
                        TextButton({
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + context.packageName)))
                        }) { Text("تنظیمات برنامه") }
                    }
                    Button(onClick = {
                        if (store.allowed()) picking = true else permission.launch(Manifest.permission.READ_SMS)
                    }, enabled = !busy, modifier = Modifier.testTag("sms-pick")) {
                        Text(if (sender == null) "انتخاب پیامک" else "تغییر فرستنده")
                    }
                    if (sender != null) {
                        TextButton({
                            runTask {
                                store.disconnect(account.id)
                                live = false
                                report = null
                                binding = null
                            }
                        }, enabled = !busy) { Text("قطع اتصال") }
                    }
                }
            }
            item { TextButton(close, enabled = !scanning) { Text("بستن") } }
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
