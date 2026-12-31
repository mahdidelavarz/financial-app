package ir.finosha.data.sms

/** Receipt time controls consent. Bank time is checked separately against the ledger. */
internal data class LiveWindow(val enabledAt: Long, val checkpoint: Long) {
    fun from(opening: Long) = maxOf(opening, enabledAt, checkpoint - 120_000L)
    fun accepts(received: Long, opening: Long) = received >= from(opening)
}
