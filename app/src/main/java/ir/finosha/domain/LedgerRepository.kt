package ir.finosha.domain

import kotlinx.coroutines.flow.Flow

data class Account(
    val id: String,
    val name: String,
    val bank: String,
    val opening: Opening,
    val cardLastFour: String? = null,
    val accountSuffix: String? = null,
    val color: String? = null,
    val description: String? = null,
)

data class AccountLedger(
    val account: Account,
    val entries: List<Entry>,
    val transferSms: Map<String, String> = emptyMap(),
) {
    val ledger: Ledger get() = Ledger(account.opening, entries)
}

sealed interface WriteResult {
    data object Saved : WriteResult
    data class Rejected(val reason: Rejection) : WriteResult
    data class Confirm(val balance: Rial) : WriteResult
}

interface LedgerRepository {
    suspend fun transfer(change: TransferChange, confirmed: Rial? = null): WriteResult

    fun observePortfolio(): Flow<Portfolio>

    fun observeAccounts(): Flow<List<Account>>

    /** Null until the account exists. Includes deleted entries for restoration. */
    fun observeLedger(accountId: String): Flow<AccountLedger?>

    suspend fun createAccount(account: Account)

    /** Retry the same change with the exact projected balance after user approval. */
    suspend fun commit(
        accountId: String,
        change: LedgerChange,
        confirmedBalance: Rial? = null,
    ): WriteResult
}
