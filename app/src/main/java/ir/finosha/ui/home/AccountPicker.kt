package ir.finosha.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.Portfolio
import ir.finosha.ui.components.*

internal fun Portfolio.displayTotal(unit: CurrencyUnit, visible: Boolean): String = when {
    !visible -> "••••••"
    total == null -> "خارج از محدوده"
    else -> total.display(unit) + " " + unit.label
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountPicker(
    portfolio: Portfolio,
    selectedId: String,
    unit: CurrencyUnit,
    visible: Boolean,
    close: () -> Unit,
    select: (String) -> Unit,
    add: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text("جمع مانده‌های ثبت‌شده", style = MaterialTheme.typography.titleMedium)
            Text(portfolio.displayTotal(unit, visible), style = MaterialTheme.typography.headlineSmall)
            Text("زمان هر حساب مربوط به آخرین تراکنش فعال یا موجودی اولیه است.", style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(portfolio.accounts, key = { it.account.id }) { row ->
                    val account = row.account
                    ListItem(
                        headlineContent = { Text(account.name + " • " + account.bank) },
                        supportingContent = { Text(row.lastRecorded.toJalali()) },
                        trailingContent = {
                            Text(if (visible) row.balance.display(unit) + " " + unit.label else "••••••")
                        },
                        leadingContent = {
                            RadioButton(selected = account.id == selectedId, onClick = null)
                        },
                        modifier = Modifier.testTag("account-" + account.id).clickable { select(account.id) },
                    )
                }
            }
            Button(add, Modifier.fillMaxWidth().padding(vertical = 16.dp).testTag("add-account")) {
                Text("افزودن حساب")
            }
        }
    }
}
