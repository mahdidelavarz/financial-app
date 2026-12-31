package ir.finosha.ui.components

import ir.finosha.time.latin as normalizedDigits
import ir.finosha.time.toJalali as formatJalali
import java.time.Instant
import java.time.ZoneId

fun Instant.toJalali(zone: ZoneId = ZoneId.systemDefault()) = formatJalali(zone)

internal fun String.latin() = normalizedDigits()

internal fun parseJalali(date: String, time: String, zone: ZoneId = ZoneId.systemDefault()) =
    ir.finosha.time.parseJalali(date, time, zone)
