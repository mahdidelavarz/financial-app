package ir.finosha.domain.sms

import ir.finosha.domain.Account

/** A transient preview. Do not keep the original body or use the contact display name. */
internal class SourceSample private constructor(val sender: String, val candidate: MehrCandidate) {
    enum class Match { MATCH, MISSING, MISMATCH }

    fun match(account: Account): Match {
        val digits = account.accountSuffix.orEmpty()
        if (digits.isEmpty()) return Match.MISSING
        if (!digits.all(Char::isDigit)) return Match.MISMATCH
        val suffix = normalizeSms(digits.takeLast(4))
        if (!candidate.accountSuffix.endsWith(suffix)) return Match.MISMATCH
        return if (digits.length < 4) Match.MISSING else Match.MATCH
    }

    companion object {
        fun from(sender: String?, body: String?): SourceSample? {
            if (sender.isNullOrBlank() || body == null) return null
            val candidate = parseMehrIran(body) ?: return null
            return SourceSample(sender, candidate)
        }
    }
}
