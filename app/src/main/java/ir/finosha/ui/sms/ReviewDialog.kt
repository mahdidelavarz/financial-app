package ir.finosha.ui.sms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.finosha.data.sms.SmsSources
import ir.finosha.domain.*
import ir.finosha.domain.sms.*
import ir.finosha.time.toJalali
import kotlinx.coroutines.CancellationException

internal fun MehrProblem.explain() = when (this) {
    MehrProblem.LAYOUT -> "چیدمان پیامک شناخته نشد. یک پیامک کامل واریز یا برداشت انتخاب کنید."
    MehrProblem.ACCOUNT -> "شماره حساب در پیامک خوانده نشد."
    MehrProblem.AMOUNT -> "مبلغ یا علامت واریز و برداشت خوانده نشد."
    MehrProblem.BALANCE -> "ماندهٔ اعلام‌شده در پیامک خوانده نشد."
    MehrProblem.TIME -> "تاریخ یا ساعت پیامک خوانده نشد."
}

private fun MehrReview.Check.explain() = when (this) {
    MehrReview.Check.TRANSFER_CONFLICT -> "انتقال مشابهی وجود دارد. زمان، کارمزد و مانده را بررسی و دوباره اسکن کنید."
    MehrReview.Check.ACCOUNT_UNKNOWN -> "مشخصات حساب کافی نیست. پیامک نمونه را دوباره انتخاب کنید."
    MehrReview.Check.ACCOUNT_MISMATCH -> "ارقام حساب متفاوت است. اتصال فرستنده را بررسی کنید."
    MehrReview.Check.MULTIPLE_ACCOUNTS -> "چند حساب با این پیامک مطابقت دارند."
    MehrReview.Check.INVALID_DATE -> "تاریخ بانکی معتبر نیست. تاریخ را با صورتحساب تطبیق دهید."
    MehrReview.Check.OPENING_MINUTE -> "زمان پیامک با شروع حساب هم‌پوشانی دارد. ساعت موجودی اولیه را بررسی کنید."
    MehrReview.Check.SAME_MINUTE -> "تراکنش دیگری در همین دقیقه ثبت شده. پیش از ثبت دستی، تکراری بودن را بررسی کنید."
    MehrReview.Check.AMOUNT_OUT_OF_RANGE -> "مبلغ خارج از محدوده است. مبالغ قبلی را بررسی کنید."
}

@Composable
internal fun ReviewDialog(
    snapshot: AccountLedger,
    source: MehrBinding,
    store: SmsSources,
    close: () -> Unit,
    retry: () -> Unit,
    denied: () -> Unit,
) {
    var refresh by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<Unposted>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(snapshot, source, refresh) {
        rows = null
        failed = false
        try {
            rows = store.pending(snapshot, source)
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            denied()
        } catch (_: Exception) {
            failed = true
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().padding(16.dp)) {
                Text("پیامک‌های ثبت‌نشده", style = MaterialTheme.typography.titleLarge)
                Text(snapshot.account.name + " • " + source.sender)
                Row {
                    TextButton(close) { Text("بازگشت") }
                    TextButton({ refresh++ }) { Text("تازه‌سازی") }
                }
                val list = rows
                when {
                    failed -> Text("خواندن پیامک‌ها انجام نشد. دوباره تلاش کنید.")
                    list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    list.isEmpty() -> Text("از زمان شروع حساب، موردی برای بررسی پیدا نشد.")
                    else -> {
                        Text("از قدیمی‌ترین پیامک شروع کنید. نمایش این فهرست مانده را تغییر نمی‌دهد.")
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(list) { row -> ReviewCard(row) }
                        }
                        Button(retry, Modifier.fillMaxWidth()) { Text("بررسی دوبارهٔ همه برای ثبت") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(row: Unposted) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("دریافت  " + row.received.toJalali(), style = MaterialTheme.typography.labelMedium)
            row.problem?.let { Text(it.explain()) }
            row.sample?.let { sample ->
                val label = if (sample.movement.direction == Direction.CREDIT) "واریز" else "برداشت"
                Text(label + " " + sample.movement.amount.format(CurrencyUnit.RIAL) + " ریال",
                    style = MaterialTheme.typography.titleMedium)
                Text("حساب • " + sample.accountSuffix + "   " + sample.jalaliDate + "  " + sample.localTime)
                Text("ماندهٔ بانک  " + sample.reportedBalance.format(CurrencyUnit.RIAL) + " ریال")
                row.expected?.let { expected ->
                    Text("ماندهٔ محاسبه‌شده  " + expected.format(CurrencyUnit.RIAL) + " ریال")
                    if (expected != sample.reportedBalance) {
                        Text("مغایرت مانده • موجودی اولیه و تراکنش‌های جاافتاده را بررسی کنید.",
                            color = MaterialTheme.colorScheme.error)
                    } else {
                        Text("مانده مطابقت دارد. برای ثبت، بررسی دوباره را بزنید.")
                    }
                }
            }
            row.check?.let { Text(it.explain()) }
        }
    }
}
