package ir.finosha.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.parseAmount
import ir.finosha.ui.components.*
import ir.finosha.ui.theme.AppTheme
import ir.finosha.ui.theme.Palettes

@Composable
fun AccountSetupScreen(
    state: SetupState,
    edit: (AccountDraft?) -> Unit,
    submit: () -> Unit,
    retry: () -> Unit,
    preview: () -> Unit,
    chooseTheme: () -> Unit,
) {
    val colors = AppTheme.colors
    Column(
        Modifier.fillMaxSize().background(colors.canvas).systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("فینوشا", Modifier.weight(1f), color = colors.text, style = MaterialTheme.typography.titleLarge)
            TextButton(chooseTheme) { Text("رنگ برنامه") }
        }
        when (state) {
            SetupState.Loading -> CircularProgressIndicator()
            SetupState.ReadError -> {
                Text("خواندن اطلاعات حساب ممکن نشد", color = colors.expense)
                Button(retry) { Text("تلاش دوباره") }
            }
            is SetupState.Form -> AccountForm(state, edit, submit)
            is SetupState.Ready -> {
                val account = state.account
                var unit by rememberSaveable { mutableStateOf(CurrencyUnit.TOMAN) }
                Surface(Modifier.fillMaxWidth().testTag("saved-account"), RoundedCornerShape(20.dp),
                    color = colors.card, contentColor = colors.onCard) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(account.name, style = MaterialTheme.typography.titleLarge)
                        Text(account.bank)
                        Text("موجودی اولیه")
                        Text(account.opening.balance.display(unit) + " " + unit.label,
                            style = MaterialTheme.typography.headlineLarge)
                        Text(account.opening.at.toJalali())
                    }
                }
                TextButton({
                    unit = if (unit == CurrencyUnit.TOMAN) CurrencyUnit.RIAL else CurrencyUnit.TOMAN
                }) { Text("تغییر واحد نمایش") }
                Text("حساب روی این دستگاه ذخیره شده است. ثبت تراکنش هنوز فعال نیست.", color = colors.textMuted)
            }
        }
        if (state is SetupState.Ready || state is SetupState.Form && !state.saving) {
            OutlinedButton(preview, Modifier.fillMaxWidth()) { Text("مشاهده داشبورد با داده‌های نمونه") }
        }
    }
}

@Composable
private fun AccountForm(form: SetupState.Form, edit: (AccountDraft?) -> Unit, submit: () -> Unit) {
    val d = form.draft
    val colors = AppTheme.colors
    var extra by rememberSaveable { mutableStateOf(false) }
    Text("اولین حساب بانکی", color = colors.text, style = MaterialTheme.typography.titleLarge)
    Text("موجودی حساب را در تاریخ و ساعت انتخابی وارد کنید. ثبت تراکنش از همان لحظه شروع می‌شود.",
        color = colors.textMuted, style = MaterialTheme.typography.bodyMedium)

    @Composable fun field(label: String, tag: String, value: String,
        keyboard: KeyboardType = KeyboardType.Text, change: (String) -> Unit) {
        OutlinedTextField(value, change, Modifier.fillMaxWidth().testTag(tag),
            enabled = !form.saving, label = { Text(label) }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                textDirection = if (tag in listOf("date", "time", "amount", "card", "suffix"))
                    TextDirection.Ltr else TextDirection.ContentOrRtl
            ),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            shape = RoundedCornerShape(14.dp))
    }
    field("نام حساب", "name", d.name) { edit(d.copy(name = it)) }
    field("نام بانک", "bank", d.bank) { edit(d.copy(bank = it)) }
    field("موجودی اولیه به " + d.unit.label, "amount", d.amount, KeyboardType.Decimal) {
        edit(d.copy(amount = it))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val value = parseAmount(d.amount, d.unit)
        Text(if (value == null) "" else (if (d.negative) -value else value).display(d.unit) + " " + d.unit.label,
            Modifier.weight(1f), color = colors.text)
        TextButton({ edit(d.switchUnit()) }, Modifier.testTag("unit"), enabled = !form.saving) {
            Text(if (d.unit == CurrencyUnit.TOMAN) "تبدیل به ریال" else "تبدیل به تومان")
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(d.negative, { edit(d.copy(negative = it)) }, enabled = !form.saving)
        Text("موجودی منفی است", color = colors.text)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1.4f)) { field("تاریخ شمسی", "date", d.date) { edit(d.copy(date = it)) } }
        Box(Modifier.weight(1f)) { field("ساعت", "time", d.time) { edit(d.copy(time = it)) } }
    }
    Text("مثال ۱۴۰۵/۱۰/۰۲  •  ۱۲:۳۰", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
    TextButton({ extra = !extra }) { Text(if (extra) "بستن جزئیات" else "جزئیات اختیاری") }
    if (extra) {
        field("چهار رقم آخر کارت", "card", d.card, KeyboardType.Number) {
            if (it.length <= 4) edit(d.copy(card = it))
        }
        field("ارقام پایانی حساب", "suffix", d.suffix, KeyboardType.Number) { edit(d.copy(suffix = it)) }
        field("توضیحات", "notes", d.notes) { edit(d.copy(notes = it)) }
        Text("رنگ حساب", color = colors.text)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Palettes.all.forEach { palette ->
                FilterChip(selected = d.color == palette.id,
                    onClick = { edit(d.copy(color = palette.id.takeUnless { it == d.color })) },
                    label = { Text(palette.name) })
            }
        }
    }
    form.error?.let { Text(it, color = colors.expense) }
    Button(submit, Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("save"),
        enabled = !form.saving, shape = RoundedCornerShape(16.dp)) {
        Text(if (form.saving) "در حال ذخیره…" else "ذخیره حساب")
    }
    form.confirm?.let { account ->
        AlertDialog(onDismissRequest = { edit(d) }, title = { Text("تأیید موجودی منفی") },
            text = { Text(account.opening.balance.display(d.unit) + " " + d.unit.label) },
            confirmButton = { TextButton(submit) { Text("تأیید و ذخیره") } },
            dismissButton = { TextButton({ edit(d) }) { Text("انصراف") } })
    }
}
