package ir.finosha.domain

import java.time.Instant
import java.util.UUID

sealed interface TransferChange {
    data class Create(
        val from: String,
        val to: String,
        val amount: Rial,
        val fee: Rial,
        val at: Instant,
        val requestId: UUID = UUID.randomUUID(),
    ) : TransferChange {
        init {
            require(from != to && amount > Rial.ZERO && fee >= Rial.ZERO)
        }
        val key get() = "transfer:$requestId"
    }

    data class SetDeleted(val key: String, val deleted: Boolean) : TransferChange
}
