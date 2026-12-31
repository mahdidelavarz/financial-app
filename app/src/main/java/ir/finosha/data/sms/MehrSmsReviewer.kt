package ir.finosha.data.sms

import ir.finosha.domain.sms.MehrSource
import ir.finosha.domain.sms.reviewMehr
import ir.finosha.time.parseJalali
import java.time.ZoneId

internal fun reviewMehrSms(sender: String, body: String, sources: List<MehrSource>) =
    reviewMehr(sender, body, sources) { date, time ->
        parseJalali(date, time, ZoneId.of("Asia/Tehran"))
    }
