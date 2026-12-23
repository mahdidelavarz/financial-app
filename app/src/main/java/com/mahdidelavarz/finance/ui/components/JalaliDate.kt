package com.mahdidelavarz.finance.ui.components

import android.icu.text.SimpleDateFormat
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.time.Instant
import java.time.ZoneId
import java.util.Date

/** For example ۱۴۰۵/۱۰/۰۲  ۱۲:۳۰ */
fun Instant.toJalali(zone: ZoneId = ZoneId.systemDefault()): String {
    val format = SimpleDateFormat("yyyy/MM/dd  HH:mm", ULocale("fa_IR@calendar=persian"))
    format.timeZone = TimeZone.getTimeZone(zone.id)
    return format.format(Date.from(this))
}
