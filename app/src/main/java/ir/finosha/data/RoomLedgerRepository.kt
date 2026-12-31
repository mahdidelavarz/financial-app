package ir.finosha.data

import androidx.room.withTransaction
import ir.finosha.data.local.AccountRow
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.domain.Account
import ir.finosha.domain.TransferChange
import ir.finosha.domain.Portfolio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import ir.finosha.domain.AccountLedger
import ir.finosha.domain.LedgerChange
import ir.finosha.domain.LedgerRepository
import ir.finosha.domain.Rial
import ir.finosha.domain.WriteResult
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomLedgerRepository @Inject constructor(
    private val database: FinanceDatabase,
) : LedgerRepository {
    private val dao = database.ledgerDao()

    override fun observePortfolio(): Flow<Portfolio> =
        database.invalidationTracker.createFlow("accounts", "entries", "transfer_sms").map {
            database.withTransaction {
                Triple(dao.accountRows(), dao.allEntries(), dao.transferLinks())
            }
        }.map { (accounts, entries, links) ->
            val byAccount = links.groupBy { it.accountId }
            val grouped = entries.groupBy({ it.accountId }, { it.toEntry() })
            accounts.map { AccountLedger(it.toDomain(), grouped[it.id].orEmpty(),
                byAccount[it.id].orEmpty().associate { link -> link.entryId to link.sourceId }) }
        }.distinctUntilChanged().map(::Portfolio).flowOn(Dispatchers.Default)

    override fun observeAccounts(): Flow<List<Account>> =
        dao.accounts().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeLedger(accountId: String): Flow<AccountLedger?> =
        database.invalidationTracker.createFlow("accounts", "entries", "transfer_sms").map {
            // Read the opening and entries together so a correction cannot produce a mixed snapshot.
            database.withTransaction {
                val account = dao.account(accountId) ?: return@withTransaction null
                AccountLedger(account.toDomain(), dao.entries(accountId).map { it.toEntry() },
                    dao.transferLinks().filter { it.accountId == accountId }.associate { it.entryId to it.sourceId })
            }
        }.distinctUntilChanged()

    override suspend fun createAccount(account: Account) = dao.create(account.toRow())

    override suspend fun transfer(change: TransferChange, confirmed: Rial?) =
        dao.transfer(change, confirmed?.value)

    override suspend fun commit(
        accountId: String,
        change: LedgerChange,
        confirmedBalance: Rial?,
    ): WriteResult = dao.commit(accountId, change, confirmedBalance?.value)
}

internal fun AccountRow.toDomain() = Account(
    id, name, bank, opening(), cardLastFour, accountSuffix, color, description,
)

private fun Account.toRow() = AccountRow(
    id, name, bank, opening.balance.value, opening.at, cardLastFour, accountSuffix, color, description,
)
