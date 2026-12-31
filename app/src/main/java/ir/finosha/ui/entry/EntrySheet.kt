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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import ir.finosha.domain.*
import ir.finosha.ui.components.display
import ir.finosha.ui.components.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(state: EditorState, edit: (EntryDraft?) -> Unit, submit: () -> Unit, confirm: (EditorState) -> Unit,
               delete: () -> Unit, close: () -> Unit) {
    val d = state.draft
    val opening = d.mode == EditorMode.OPENING
    val heading = when (d.mode) {
        EditorMode.ADD -> "ثبت تراکنش"
        EditorMode.EDIT -> "ویرایش تراکنش"
        EditorMode.OPENING -> "اصلاح موجودی اولیه"
        EditorMode.RESTORE -> "بازیابی تراکنش"
    }
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(heading, style = MaterialTheme.typography.titleLarge)
            Text(d.account.name + " • " + d.account.bank, style = MaterialTheme.typography.bodyMedium)
            if (d.mode == EditorMode.RESTORE) {
                Text(listOf(d.title, d.date, d.time, (if (d.kind.increases) "+" else "−") +
                    d.amount + " " + d.unit.label, d.notes).filter { it.isNotBlank() }.joinToString("  "))
            } else {
                if (!opening) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(EntryKind.EXPENSE to "هزینه", EntryKind.INCOME to "درآمد",
                            EntryKind.ADJUSTMENT_UP to "تعدیل").forEach { (kind, label) ->
                            FilterChip(d.kind.type == kind.type, { edit(d.copy(kind = kind)) }, { Text(label) })
                        }
                    }
                }
                if (d.kind.type == EntryType.ADJUSTMENT) {
                    Text(if (opening) "مبلغ اولیه را اصلاح کنید. مانده فعلی دوباره محاسبه می‌شود."
                        else "اختلاف موجودی را وارد کنید. این مبلغ جزو هزینه یا درآمد نیست.")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(d.kind.increases, { edit(d.copy(kind = EntryKind.ADJUSTMENT_UP)) },
                            { Text(if (opening) "مثبت" else "افزایش") })
                        FilterChip(!d.kind.increases, { edit(d.copy(kind = EntryKind.ADJUSTMENT_DOWN)) },
                            { Text(if (opening) "منفی" else "کاهش") })
                    }
                }
                @Composable fun field(tag: String, label: String, text: String, update: (String) -> Unit) {
                    OutlinedTextField(text, update, Modifier.fillMaxWidth().testTag("entry-" + tag),
                        enabled = !state.saving, label = { Text(label) }, singleLine = tag != "notes",
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection =
                            if (tag in listOf("amount", "date", "time")) TextDirection.Ltr else TextDirection.ContentOrRtl),
                        keyboardOptions = KeyboardOptions(keyboardType =
                            if (tag == "amount") KeyboardType.Decimal else KeyboardType.Text))
                }
                field("amount", "مبلغ به " + d.unit.label, d.amount) { edit(d.copy(amount = it)) }
                TextButton({ edit(d.switchUnit()) }) {
                    Text(if (d.unit == CurrencyUnit.TOMAN) "تبدیل به ریال" else "تبدیل به تومان")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1.4f)) { field("date", "تاریخ شمسی", d.date) { edit(d.copy(date = it)) } }
                    Box(Modifier.weight(1f)) { field("time", "ساعت", d.time) { edit(d.copy(time = it)) } }
                }
                if (!opening) {
                    field("title", "عنوان (اختیاری)", d.title) { edit(d.copy(title = it)) }
                    field("notes", "توضیحات (اختیاری)", d.notes) { edit(d.copy(notes = it)) }
                }
            }
            state.error?.let { Text(it, Modifier.testTag("entry-error"), color = MaterialTheme.colorScheme.error) }
            Button(submit, Modifier.fillMaxWidth().testTag("entry-save"), enabled = !state.saving) {
                Text(if (d.mode == EditorMode.RESTORE) "بازیابی" else "ذخیره")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(close, enabled = !state.saving) { Text("انصراف") }
                if (d.mode == EditorMode.EDIT) {
                    TextButton(delete, Modifier.testTag("entry-delete"), enabled = !state.saving) {
                        Text("حذف تراکنش", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (state.deleting || state.warning != null) {
            val cancel = { edit(d) }
            AlertDialog(onDismissRequest = cancel,
                title = { Text(if (state.deleting) "حذف تراکنش؟" else "تأیید مانده منفی") },
                text = {
                    Text(if (state.deleting) "مانده تغییر می‌کند. می‌توانید این تراکنش را از حذف‌شده‌ها بازیابی کنید."
                        else "مانده پس از تغییر: " + requireNotNull(state.warning).balance.display(d.unit) + " " + d.unit.label)
                },
                confirmButton = { TextButton({ confirm(state) }, Modifier.testTag("confirm-change")) {
                    Text(if (state.deleting) "حذف" else "تأیید تغییر")
                } },
                dismissButton = { TextButton(cancel, Modifier.testTag("cancel-change")) { Text("انصراف") } })
        }
    }
}
