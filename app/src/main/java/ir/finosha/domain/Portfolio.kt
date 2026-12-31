package ir.finosha.domain

import java.math.BigInteger
import java.time.Instant

data class AccountSummary(val account: Account, val balance: Rial, val lastRecorded: Instant)

/** All ledgers come from one Room read transaction. Null total means out of range. */
class Portfolio(val ledgers: List<AccountLedger>) {
    val accounts = ledgers.map { snapshot ->
        val last = snapshot.entries.asSequence().filter { it.isActive }.maxOfOrNull { it.occurredAt }
        AccountSummary(snapshot.account, snapshot.ledger.balance, last ?: snapshot.account.opening.at)
    }
    val total: Rial? = try {
        Rial(accounts.fold(BigInteger.ZERO) { sum, row ->
            sum + BigInteger.valueOf(row.balance.value)
        }.longValueExact())
    } catch (_: ArithmeticException) {
        null
    }
}
