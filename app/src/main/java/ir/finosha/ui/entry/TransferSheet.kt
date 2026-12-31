package ir.finosha.ui.entry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ir.finosha.domain.Portfolio
import ir.finosha.ui.components.display
import ir.finosha.ui.components.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferSheet(d: TransferDraft, portfolio: Portfolio, model: TransferViewModel) {
    ModalBottomSheet(onDismissRequest = model::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("انتقال بین حساب‌ها", style = MaterialTheme.typography.titleLarge)
            val unit = d.unit.label
            val entry = d.original
            if (entry == null) {
                Text("از ${d.source.name} · ${d.source.bank}")
                Text("به حساب")
                portfolio.accounts.map { it.account }.filter { it.id != d.source.id }.forEach { target ->
                    FilterChip(d.target == target.id, { model.edit(d.copy(target = target.id)) },
                        label = { Text("${target.name} · ${target.bank}") },
                        modifier = Modifier.testTag("transfer-to-${target.id}"))
                }
                OutlinedTextField(d.amount, { model.edit(d.copy(amount = it)) },
                    Modifier.fillMaxWidth().testTag("transfer-amount"), label = { Text("مبلغ ($unit)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(d.fee, { model.edit(d.copy(fee = it)) },
                    Modifier.fillMaxWidth().testTag("transfer-fee"), label = { Text("کارمزد اختیاری از مبدأ ($unit)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(d.date, { model.edit(d.copy(date = it)) }, Modifier.weight(2f),
                        label = { Text("تاریخ شمسی") }, singleLine = true)
                    OutlinedTextField(d.time, { model.edit(d.copy(time = it)) }, Modifier.weight(1f),
                        label = { Text("ساعت") }, singleLine = true)
                }
            } else {
                Text("${d.date}   ${d.time}")
                portfolio.ledgers.forEach { ledger ->
                    ledger.entries.filter { it.transferKey == entry.transferKey }.forEach {
                        if (it.id == entry.transferKey) {
                            Text(if (it.id in ledger.transferSms) "پیامک تطبیق یافت" else "بدون پیامک تطبیق‌یافته",
                                style = MaterialTheme.typography.labelMedium)
                        }
                        Text("${ledger.account.name} · ${it.title}  ${it.change.display(d.unit, true)} $unit")
                    }
                }
                Text("حذف یا بازیابی هر دو طرف انتقال و کارمزد با هم انجام می‌شود.")
            }
            d.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            d.warning?.let {
                val side = if (entry?.isActive == true) "مقصد" else "مبدأ"
                Text("مانده حساب $side به ${it.display(d.unit)} $unit می‌رسد. ادامه می‌دهید؟",
                    color = MaterialTheme.colorScheme.error)
            }
            Button(model::submit, Modifier.fillMaxWidth().testTag("transfer-submit"), enabled = !d.saving) {
                Text(when {
                    d.warning != null -> "تأیید مانده منفی"
                    entry == null -> "ثبت انتقال"
                    entry.isActive -> "حذف کل انتقال"
                    else -> "بازیابی کل انتقال"
                })
            }
            TextButton(model::close, enabled = !d.saving) { Text("انصراف") }
        }
    }
}
