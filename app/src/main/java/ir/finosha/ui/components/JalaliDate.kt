package ir.finosha.ui.components

import android.icu.text.SimpleDateFormat
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.text.ParsePosition
import java.time.Instant
import java.time.ZoneId
import java.util.Date

/** For example ۱۴۰۵/۱۰/۰۲  ۱۲:۳۰ */
fun Instant.toJalali(zone: ZoneId = ZoneId.systemDefault()): String {
    val format = SimpleDateFormat("yyyy/MM/dd  HH:mm", ULocale("fa_IR@calendar=persian"))
    format.timeZone = TimeZone.getTimeZone(zone.id)
    return format.format(Date.from(this))
}

internal fun String.latin() = map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")

internal fun parseJalali(date: String, time: String, zone: ZoneId = ZoneId.systemDefault()): Instant? {
    val input = date.trim().latin() + "  " + time.trim().latin()
    if (!Regex("[0-9]{4}/[0-9]{2}/[0-9]{2}  [0-9]{2}:[0-9]{2}").matches(input)) return null
    val parser = SimpleDateFormat("yyyy/MM/dd  HH:mm", ULocale("fa_IR@calendar=persian"))
    parser.timeZone = TimeZone.getTimeZone(zone.id)
    parser.isLenient = false
    val pos = ParsePosition(0)
    val instant = parser.parse(input, pos)?.toInstant() ?: return null
    return instant.takeIf { pos.index == input.length && it.toJalali(zone).latin() == input }
}
