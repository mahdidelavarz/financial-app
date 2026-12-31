package ir.finosha.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.finosha.domain.*
import ir.finosha.ui.components.toJalali
import ir.finosha.ui.components.parseJalali
import ir.finosha.ui.components.latin
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val FIRST_ACCOUNT_ID = "primary"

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
        val stamp = parseJalali(date, time, zone) ?: return Validation.Error("تاریخ شمسی یا ساعت معتبر نیست")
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
            id = FIRST_ACCOUNT_ID, name = name.trim(), bank = bank.trim(),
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

sealed interface SetupState {
    sealed interface Pending : SetupState
    data object Loading : Pending
    data object ReadError : Pending
    data class Ready(val snapshot: AccountLedger, val portfolio: Portfolio) : SetupState
    data class Form(
        val draft: AccountDraft = AccountDraft.now(),
        val newId: String? = null,
        val error: String? = null,
        val saving: Boolean = false,
        val confirm: Account? = null,
    ) : Pending
}

@HiltViewModel
class AccountSetupViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val mutable = MutableStateFlow<SetupState>(SetupState.Loading)
    val state = mutable.asStateFlow()

    private var observation: Job? = null

    private var portfolio = Portfolio(emptyList())
    private var selectedId = FIRST_ACCOUNT_ID

    init { load() }

    private fun ready(): SetupState {
        val snapshot = portfolio.ledgers.find { it.account.id == selectedId }
            ?: portfolio.ledgers.firstOrNull() ?: return SetupState.Form()
        return SetupState.Ready(snapshot, portfolio)
    }

    fun select(id: String) {
        if (mutable.value !is SetupState.Ready || portfolio.accounts.none { it.account.id == id }) return
        selectedId = id
        mutable.value = ready()
    }

    fun addAccount() {
        if (mutable.value is SetupState.Ready) {
            mutable.value = SetupState.Form(newId = java.util.UUID.randomUUID().toString())
        }
    }

    fun cancelAdd() {
        val form = mutable.value as? SetupState.Form ?: return
        if (form.newId != null && !form.saving && form.confirm == null) mutable.value = ready()
    }

    fun load() {
        observation?.cancel()
        mutable.value = SetupState.Loading
        observation = viewModelScope.launch {
            try {
                repository.observePortfolio().collect { latest ->
                    portfolio = latest
                    val form = mutable.value as? SetupState.Form
                    if (form?.newId != null) {
                        if (latest.accounts.none { it.account.id == form.newId }) return@collect
                        selectedId = form.newId
                    } else if (form != null && latest.accounts.isEmpty()) return@collect
                    mutable.value = ready()
                }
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
        if (form.saving || form.confirm != null) return
        val result = form.draft.validate()
        if (result is Validation.Error) {
            mutable.value = form.copy(error = result.message)
            return
        }
        val account = (result as Validation.Valid).account.copy(id = form.newId ?: FIRST_ACCOUNT_ID)
        if (form.newId != null && portfolio.accounts.any {
                it.account.name.equals(account.name, ignoreCase = true) && it.account.bank == account.bank
            }) {
            mutable.value = form.copy(error = "برای تفکیک حساب‌های این بانک، نام دیگری انتخاب کنید")
            return
        }
        if (account.opening.balance < Rial.ZERO) {
            mutable.value = form.copy(confirm = account)
            return
        }
        save(form, account)
    }

    fun confirm(displayed: SetupState.Form) {
        if (displayed !== mutable.value || displayed.saving) return
        save(displayed, displayed.confirm ?: return)
    }

    private fun save(form: SetupState.Form, account: Account) {
        mutable.value = form.copy(saving = true, confirm = null, error = null)
        viewModelScope.launch {
            try {
                repository.createAccount(account)
                // Only the committed Room snapshot takes the user to the dashboard.
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutable.value = form.copy(confirm = null, error = "ذخیره انجام نشد. دوباره تلاش کنید")
            }
        }
    }
}
