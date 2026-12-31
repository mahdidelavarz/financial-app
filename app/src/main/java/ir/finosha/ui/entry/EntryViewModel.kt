package ir.finosha.ui.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.finosha.domain.*
import ir.finosha.ui.components.parseJalali
import ir.finosha.ui.components.toJalali
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class EditorMode { ADD, EDIT, OPENING, RESTORE }

data class EntryDraft(
    val account: Account,
    val mode: EditorMode,
    val id: String,
    val kind: EntryKind,
    val amount: String,
    val unit: CurrencyUnit,
    val date: String,
    val time: String,
    val title: String = "",
    val notes: String = "",
    val originalTime: Instant? = null,
) {
    fun switchUnit(): EntryDraft? {
        val next = if (unit == CurrencyUnit.RIAL) CurrencyUnit.TOMAN else CurrencyUnit.RIAL
        val converted = if (amount.isBlank()) "" else parseAmount(amount, unit)?.format(next) ?: return null
        return copy(unit = next, amount = converted)
    }

    companion object {
        fun start(account: Account, unit: CurrencyUnit, entry: Entry? = null, opening: Boolean = false): EntryDraft {
            val mode = when {
                opening -> EditorMode.OPENING
                entry == null -> EditorMode.ADD
                entry.isActive -> EditorMode.EDIT
                else -> EditorMode.RESTORE
            }
            val value = if (opening) account.opening.balance else entry?.change
            val kind = when {
                value == null -> EntryKind.EXPENSE
                !opening && entry?.type == EntryType.EXPENSE -> EntryKind.EXPENSE
                !opening && entry?.type == EntryType.INCOME -> EntryKind.INCOME
                value < Rial.ZERO -> EntryKind.ADJUSTMENT_DOWN
                else -> EntryKind.ADJUSTMENT_UP
            }
            val original = if (opening) account.opening.at else entry?.occurredAt
            val (date, time) = (original ?: Instant.now()).toJalali().split("  ")
            return EntryDraft(account, mode, entry?.id ?: UUID.randomUUID().toString(), kind,
                value?.format(unit)?.removePrefix("−").orEmpty(), unit, date, time,
                entry?.title.orEmpty(), entry?.description.orEmpty(), original)
        }
    }
}

data class Warning(val change: LedgerChange, val balance: Rial)
data class EditorState(
    val draft: EntryDraft,
    val deleting: Boolean = false,
    val warning: Warning? = null,
    val saving: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class EntryViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val mutable = MutableStateFlow<EditorState?>(null)
    val state = mutable.asStateFlow()

    fun open(draft: EntryDraft) {
        mutable.compareAndSet(null, EditorState(draft))
    }

    fun close() {
        if (mutable.value?.saving != true) mutable.value = null
    }

    fun edit(draft: EntryDraft?) {
        val current = mutable.value ?: return
        if (current.saving) return
        mutable.value = if (draft == null) current.copy(error = "ابتدا مبلغ را اصلاح کنید")
            else EditorState(draft)
    }

    fun requestDelete() {
        val current = mutable.value ?: return
        if (!current.saving && current.draft.mode == EditorMode.EDIT) {
            mutable.value = current.copy(deleting = true, error = null)
        }
    }

    fun submit() {
        val current = mutable.value ?: return
        if (current.deleting || current.warning != null) return
        persist(current)
    }

    /** Only a click on the currently displayed dialog can authorize this write. */
    fun confirm(displayed: EditorState) {
        if (displayed !== mutable.value || (!displayed.deleting && displayed.warning == null)) return
        persist(displayed)
    }

    private fun persist(current: EditorState) {
        if (current.saving) return
        val d = current.draft
        fun invalid(message: String) { mutable.value = current.copy(error = message) }
        val change = when {
            current.warning != null -> current.warning.change
            current.deleting -> LedgerChange.Delete(d.id, Instant.now())
            d.mode == EditorMode.RESTORE -> LedgerChange.Restore(d.id)
            else -> {
                val amount = parseAmount(d.amount, d.unit) ?: return invalid("مبلغ معتبر وارد کنید")
                val stamp = d.originalTime?.takeIf { it.toJalali() == d.date + "  " + d.time }
                    ?: parseJalali(d.date, d.time) ?: return invalid("تاریخ شمسی یا ساعت معتبر نیست")
                if (d.mode == EditorMode.OPENING) {
                    LedgerChange.CorrectOpening(Opening(if (d.kind.increases) amount else -amount, stamp))
                } else {
                    if (amount == Rial.ZERO) return invalid("مبلغ تراکنش باید بیشتر از صفر باشد")
                    val entry = Entry.of(d.id, d.kind, amount, stamp,
                        d.title.trim().ifEmpty { null }, d.notes.trim().ifEmpty { null })
                    if (d.mode == EditorMode.ADD) LedgerChange.Add(entry) else LedgerChange.Edit(entry)
                }
            }
        }
        val idle = EditorState(d)
        mutable.value = idle.copy(saving = true)
        viewModelScope.launch {
            try {
                mutable.value = when (val result = repository.commit(d.account.id, change, current.warning?.balance)) {
                    WriteResult.Saved -> null
                    is WriteResult.Confirm -> idle.copy(warning = Warning(change, result.balance))
                    is WriteResult.Rejected -> idle.copy(error = when (result.reason) {
                        Rejection.BEFORE_OPENING -> "زودترین زمان مجاز: " + d.account.opening.at.toJalali()
                        Rejection.OPENING_AFTER_ENTRY -> "شروع حساب نمی‌تواند بعد از اولین تراکنش فعال باشد"
                        Rejection.AMOUNT_TOO_LARGE -> "مانده یا مجموع تراکنش‌ها از محدوده مجاز خارج می‌شود"
                    })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutable.value = idle.copy(error = "تغییر ذخیره نشد. دوباره تلاش کنید")
            }
        }
    }
}
