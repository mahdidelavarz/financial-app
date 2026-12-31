package ir.finosha.ui.account

import android.icu.text.SimpleDateFormat
import android.icu.util.TimeZone
import android.icu.util.ULocale
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.finosha.domain.*
import ir.finosha.ui.components.toJalali
import java.text.ParsePosition
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AccountDraft(
    val name: String = "",
    val bank: String = "",
    val amount: String = "",
    val unit: CurrencyUnit = CurrencyUnit.TOMAN,
    val date: String,
    val time: String,
    val card: String = "",
    val suffix: String = "",
    val color: String? = null,
    val notes: String = "",
    val negative: Boolean = false,
) {
    companion object {
        fun now(): AccountDraft {
            val (date, time) = Instant.now().toJalali().split("  ")
            return AccountDraft(date = date, time = time)
        }
    }

    fun switchUnit(): AccountDraft? {
        val target = if (unit == CurrencyUnit.TOMAN) CurrencyUnit.RIAL else CurrencyUnit.TOMAN
        val converted = if (amount.isBlank()) "" else parseAmount(amount, unit)?.format(target) ?: return null
        return copy(amount = converted, unit = target)
    }

    fun validate(zone: ZoneId = ZoneId.systemDefault()): Validation {
        if (name.isBlank()) return Validation.Error("نام حساب را وارد کنید")
        if (bank.isBlank()) return Validation.Error("نام بانک را وارد کنید")
        val value = parseAmount(amount, unit) ?: return Validation.Error("مبلغ با واحد انتخابی سازگار نیست")
        val stamp = parseOpening(date, time, zone) ?: return Validation.Error("تاریخ شمسی یا ساعت معتبر نیست")
        val digits = card.trim().latin()
        if (digits.isNotEmpty() && !Regex("[0-9]{4}").matches(digits)) {
            return Validation.Error("فقط چهار رقم آخر کارت را وارد کنید")
        }
        val accountDigits = suffix.trim().latin()
        if (accountDigits.any { it !in '0'..'9' }) {
            return Validation.Error("ارقام پایانی حساب باید عدد باشند")
        }
        // A stable first-account key makes concurrent setups conflict instead of duplicating the account.
        return Validation.Valid(Account(
            id = "primary", name = name.trim(), bank = bank.trim(),
            opening = Opening(if (negative) -value else value, stamp),
            cardLastFour = digits.ifEmpty { null }, accountSuffix = accountDigits.ifEmpty { null },
            color = color, description = notes.trim().ifEmpty { null },
        ))
    }
}

sealed interface Validation {
    data class Error(val message: String) : Validation
    data class Valid(val account: Account) : Validation
}

private fun String.latin() = map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")

private fun parseOpening(date: String, time: String, zone: ZoneId): Instant? {
    val input = date.trim().latin() + "  " + time.trim().latin()
    if (!Regex("[0-9]{4}/[0-9]{2}/[0-9]{2}  [0-9]{2}:[0-9]{2}").matches(input)) return null
    val parser = SimpleDateFormat("yyyy/MM/dd  HH:mm", ULocale("fa_IR@calendar=persian"))
    parser.timeZone = TimeZone.getTimeZone(zone.id)
    parser.isLenient = false
    val pos = ParsePosition(0)
    val instant = parser.parse(input, pos)?.toInstant() ?: return null
    return instant.takeIf { pos.index == input.length && it.toJalali(zone).latin() == input }
}

sealed interface SetupState {
    data object Loading : SetupState
    data object ReadError : SetupState
    data class Ready(val account: Account) : SetupState
    data class Form(
        val draft: AccountDraft = AccountDraft.now(),
        val error: String? = null,
        val saving: Boolean = false,
        val confirm: Account? = null,
    ) : SetupState
}

@HiltViewModel
class AccountSetupViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val mutable = MutableStateFlow<SetupState>(SetupState.Loading)
    val state = mutable.asStateFlow()

    init { load() }

    fun load() {
        mutable.value = SetupState.Loading
        viewModelScope.launch {
            try {
                val account = repository.observeAccounts().first().firstOrNull()
                mutable.value = if (account == null) SetupState.Form() else SetupState.Ready(account)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutable.value = SetupState.ReadError
            }
        }
    }

    fun edit(draft: AccountDraft?) {
        val form = mutable.value as? SetupState.Form ?: return
        if (!form.saving) mutable.value = if (draft == null) {
            form.copy(error = "پیش از تغییر واحد، مبلغ را اصلاح کنید")
        } else form.copy(draft = draft, error = null, confirm = null)
    }

    fun submit() {
        val form = mutable.value as? SetupState.Form ?: return
        if (form.saving) return
        val result = form.draft.validate()
        if (result is Validation.Error) {
            mutable.value = form.copy(error = result.message)
            return
        }
        val account = (result as Validation.Valid).account
        if (account.opening.balance < Rial.ZERO && form.confirm != account) {
            mutable.value = form.copy(confirm = account)
            return
        }
        mutable.value = form.copy(saving = true, confirm = null, error = null)
        viewModelScope.launch {
            try {
                repository.createAccount(account)
                mutable.value = SetupState.Ready(account)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutable.value = form.copy(confirm = null, error = "ذخیره انجام نشد. دوباره تلاش کنید")
            }
        }
    }
}
