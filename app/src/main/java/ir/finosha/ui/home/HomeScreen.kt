package ir.finosha.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ir.finosha.R
import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.Entry
import ir.finosha.domain.EntryType
import ir.finosha.domain.Portfolio
import ir.finosha.domain.Ledger
import ir.finosha.domain.Rial
import ir.finosha.ui.components.display
import ir.finosha.ui.components.label
import ir.finosha.ui.components.toJalali
import ir.finosha.ui.theme.AppTheme
import ir.finosha.ui.theme.Palettes
import ir.finosha.ui.theme.ThemeChoice
import ir.finosha.ui.theme.ThemeMode

@Composable
fun HomeScreen(
    accountName: String,
    bankName: String,
    ledger: Ledger,
    onOpenThemes: () -> Unit,
    onEntry: (Entry?, CurrencyUnit) -> Unit = { _, _ -> },
    onOpening: (CurrencyUnit) -> Unit = {},
    onSmsSource: () -> Unit = {},
    portfolio: Portfolio? = null,
    selectedId: String = "",
    selectAccount: (String) -> Unit = {},
    addAccount: () -> Unit = {},
    onTransfer: (CurrencyUnit) -> Unit = {},
) {
    var unit by rememberSaveable { mutableStateOf(CurrencyUnit.TOMAN) }
    var visible by rememberSaveable { mutableStateOf(true) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var deleted by rememberSaveable(selectedId) { mutableStateOf(false) }
    if (picking && portfolio != null) {
        AccountPicker(portfolio, selectedId, unit, visible, { picking = false },
            { picking = false; selectAccount(it) }, { picking = false; addAccount() })
    }
    val recent = remember(ledger.entries, deleted) {
        ledger.entries.filter { it.isActive != deleted }.sortedByDescending { it.occurredAt }
    }
    val colors = AppTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .systemBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(accountName, color = colors.text, style = MaterialTheme.typography.titleLarge)
                Text(bankName, color = colors.textMuted, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onSmsSource, Modifier.testTag("sms-source")) {
                Text("پیامک بانکی")
            }
            IconButton(onOpenThemes) {
                Icon(painterResource(R.drawable.ic_palette), "رنگ برنامه", tint = colors.text)
            }
        }
        LazyColumn(Modifier.weight(1f).testTag("account-ledger"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                BalanceCard(remember(ledger) { ledger.balance }, unit, visible,
                    portfolio?.takeIf { it.accounts.size > 1 }?.displayTotal(unit, visible)
                ) { visible = !visible }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "شروع حساب  " + ledger.opening.at.toJalali(),
                        Modifier.weight(1f),
                        color = colors.textMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(
                        onClick = { unit = if (unit == CurrencyUnit.TOMAN) CurrencyUnit.RIAL else CurrencyUnit.TOMAN },
                        modifier = Modifier.testTag("dashboard-unit"),
                    ) {
                        Text(if (unit == CurrencyUnit.TOMAN) "نمایش به ریال" else "نمایش به تومان")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ onOpening(unit) }, Modifier.testTag("opening-edit")) {
                        Text("اصلاح موجودی اولیه")
                    }
                    if (portfolio != null) {
                        TextButton({ picking = true }, Modifier.testTag("accounts")) { Text("همه حساب‌ها") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (deleted) "حذف‌شده‌ها" else "تراکنش‌ها", Modifier.weight(1f),
                        color = colors.text, style = MaterialTheme.typography.titleMedium)
                    TextButton({ deleted = !deleted }, Modifier.testTag("toggle-deleted")) {
                        Text(if (deleted) "بازگشت به تراکنش‌ها" else "حذف‌شده‌ها")
                    }
                }
            }
            if (recent.isEmpty()) {
                item {
                    Text(
                        if (deleted) "تراکنش حذف‌شده‌ای ندارید" else "هنوز تراکنشی ثبت نشده است",
                        Modifier.fillMaxWidth().testTag("empty-ledger")
                            .background(colors.surface, RoundedCornerShape(16.dp)).padding(24.dp),
                        textAlign = TextAlign.Center,
                        color = colors.textMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(recent, key = { it.id }) { entry ->
                TransactionRow(entry, unit) { onEntry(entry, unit) }
            }
        }
        if (!deleted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if ((portfolio?.accounts?.size ?: 0) > 1) {
                    TextButton({ onTransfer(unit) }, Modifier.testTag("add-transfer")) { Text("انتقال") }
                }
                Button({ onEntry(null, unit) },
                    Modifier.weight(1f).padding(vertical = 10.dp).heightIn(min = 52.dp).testTag("add-entry"),
                    shape = RoundedCornerShape(16.dp)) {
                    Icon(painterResource(R.drawable.ic_add), null)
                    Spacer(Modifier.width(8.dp))
                    Text("ثبت تراکنش")
                }
            }
        }
    }
}

@Composable
private fun BalanceCard(balance: Rial, unit: CurrencyUnit, visible: Boolean, combined: String?, toggle: () -> Unit) {
    val colors = AppTheme.colors

    Column(
        Modifier
            .fillMaxWidth()
            .testTag("balance-card")
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .drawBehind { drawCardLines(colors.cardLines) }
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = if (combined == null) 28.dp else 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "مانده حساب",
                Modifier.weight(1f),
                color = colors.onCard,
                style = MaterialTheme.typography.bodyLarge,
            )
            IconButton(toggle) {
                Icon(
                    painterResource(if (visible) R.drawable.ic_eye else R.drawable.ic_eye_off),
                    if (visible) "پنهان کردن مانده" else "نمایش مانده",
                    tint = colors.onCard,
                )
            }
        }
        Row(Modifier.semantics(mergeDescendants = true) {}) {
            Text(
                if (visible) balance.display(unit) else "••••••",
                Modifier.alignByBaseline().weight(1f, fill = false),
                color = colors.onCard,
                style = MaterialTheme.typography.headlineLarge,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                unit.label,
                Modifier.alignByBaseline(),
                color = colors.onCard,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (combined != null) {
            Text("جمع مانده‌ها   " + combined, Modifier.testTag("combined-balance"),
                color = colors.onCard, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Stays in two corners, clear of the balance and the visibility button. */
private fun DrawScope.drawCardLines(color: Color) {
    val w = size.width
    val h = size.height
    for (step in 0..1) {
        val gap = step * 6.dp.toPx()
        val top = Path().apply {
            moveTo(0f, h * .22f - gap)
            cubicTo(w * .08f, h * .20f - gap, w * .10f, h * .04f - gap, w * .32f - gap, 0f)
        }
        val bottom = Path().apply {
            moveTo(w * .62f + gap, h)
            cubicTo(w * .86f, h * .97f + gap, w * .90f, h * .84f + gap, w, h * .80f + gap)
        }
        drawPath(top, color, style = Stroke(1.dp.toPx()))
        drawPath(bottom, color, style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun TransactionRow(entry: Entry, unit: CurrencyUnit, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val typeLabel = when (entry.type) {
        EntryType.INCOME -> "درآمد"
        EntryType.EXPENSE -> "هزینه"
        EntryType.ADJUSTMENT -> "اصلاح موجودی"
        EntryType.TRANSFER -> "انتقال"
    }
    val icon = when (entry.type) {
        EntryType.INCOME -> R.drawable.ic_income
        EntryType.EXPENSE -> R.drawable.ic_expense
        EntryType.ADJUSTMENT -> R.drawable.ic_adjustment
        EntryType.TRANSFER -> R.drawable.ic_adjustment
    }
    val amountColor = when (entry.type) {
        EntryType.INCOME -> colors.income
        EntryType.EXPENSE -> colors.expense
        EntryType.ADJUSTMENT -> colors.text
        EntryType.TRANSFER -> colors.text
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(16.dp))
            .border(1.dp, colors.line, RoundedCornerShape(16.dp))
            .clickable(onClickLabel = if (entry.isActive) "ویرایش" else "بازیابی", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = colors.text)
        Column(Modifier.weight(1f)) {
            Text(
                entry.title ?: typeLabel,
                color = colors.text,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (entry.title == null) entry.occurredAt.toJalali() else "$typeLabel، ${entry.occurredAt.toJalali()}",
                color = colors.textMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            "${entry.change.display(unit, showPlus = true)} ${unit.label}",
            color = amountColor,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Preview
@Composable
private fun LightPreview() = PreviewHome(ThemeMode.LIGHT)

@Preview
@Composable
private fun DarkPreview() = PreviewHome(ThemeMode.DARK)

/** Change the palette here to compare colors in Android Studio without running the app. */
@Composable
private fun PreviewHome(mode: ThemeMode) = AppTheme(ThemeChoice(Palettes.Default, mode)) {
    HomeScreen("حساب حقوق", "بانک ملت", sampleLedger(), onOpenThemes = {})
}
