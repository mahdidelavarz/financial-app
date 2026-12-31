package ir.finosha.data.sms

import ir.finosha.domain.WriteResult

internal data class ScanReport(
    val saved: Int = 0,
    val duplicates: Int = 0,
    val discrepancies: Int = 0,
    val review: Int = 0,
    val ignored: Int = 0,
    val beforeOpening: Int = 0,
    val linked: Int = 0,
) {
    val total get() = linked + saved + duplicates + discrepancies + review + ignored + beforeOpening

    fun record(result: ImportResult): ScanReport = when (result) {
        ImportResult.Linked -> copy(linked = linked + 1)
        ImportResult.Duplicate -> copy(duplicates = duplicates + 1)
        ImportResult.BeforeOpening -> copy(beforeOpening = beforeOpening + 1)
        ImportResult.Ignored -> copy(ignored = ignored + 1)
        is ImportResult.Discrepancy -> copy(discrepancies = discrepancies + 1)
        is ImportResult.Review -> copy(review = review + 1)
        is ImportResult.Write -> if (result.result == WriteResult.Saved) copy(saved = saved + 1)
            else copy(review = review + 1)
    }
}
