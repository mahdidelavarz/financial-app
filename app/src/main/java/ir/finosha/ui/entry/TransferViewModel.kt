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

data class TransferDraft(
    val source: Account,
    val unit: CurrencyUnit,
    val original: Entry?,
    val timestamp: Instant,
    val date: String,
    val time: String,
    val target: String? = null,
    val amount: String = "",
    val fee: String = "",
    val requestId: UUID = UUID.randomUUID(),
    val saving: Boolean = false,
    val warning: Rial? = null,
    val error: String? = null,
)

@HiltViewModel
class TransferViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val draft = MutableStateFlow<TransferDraft?>(null)
    val state = draft.asStateFlow()

    fun open(account: Account, unit: CurrencyUnit, entry: Entry? = null) {
        val now = entry?.occurredAt ?: Instant.now()
        val (date, time) = now.toJalali().split("  ")
        draft.value = TransferDraft(account, unit, entry, now, date, time)
    }

    fun close() {
        if (draft.value?.saving != true) draft.value = null
    }

    fun edit(value: TransferDraft) {
        if (draft.value?.saving == false) draft.value = value.copy(warning = null, error = null)
    }

    fun submit() {
        val d = draft.value ?: return
        if (d.saving) return
        fun reject(message: String) { draft.value = d.copy(error = message, warning = null) }
        val change = if (d.original != null) {
            TransferChange.SetDeleted(requireNotNull(d.original.transferKey), d.original.isActive)
        } else {
            val to = d.target ?: return reject("حساب مقصد را انتخاب کنید.")
            val amount = parseAmount(d.amount, d.unit)?.takeIf { it > Rial.ZERO }
                ?: return reject("مبلغ انتقال باید مثبت باشد.")
            val fee = if (d.fee.isBlank()) Rial.ZERO else parseAmount(d.fee, d.unit)
                ?: return reject("کارمزد معتبر نیست.")
            val at = d.timestamp.takeIf { it.toJalali() == d.date + "  " + d.time }
                ?: parseJalali(d.date, d.time) ?: return reject("تاریخ یا ساعت معتبر نیست.")
            TransferChange.Create(d.source.id, to, amount, fee, at, d.requestId)
        }
        draft.value = d.copy(saving = true)
        viewModelScope.launch {
            try {
                when (val result = repository.transfer(change, d.warning)) {
                    WriteResult.Saved -> draft.value = null
                    is WriteResult.Confirm -> draft.value = d.copy(warning = result.balance, error = null)
                    is WriteResult.Rejected -> reject(if (result.reason == Rejection.AMOUNT_TOO_LARGE)
                        "مبلغ یا مانده بیش از حد مجاز است." else "زمان انتقال باید از زمان افتتاح هر دو حساب به بعد باشد.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                reject("انتقال ذخیره نشد. دوباره تلاش کنید.")
            }
        }
    }
}
