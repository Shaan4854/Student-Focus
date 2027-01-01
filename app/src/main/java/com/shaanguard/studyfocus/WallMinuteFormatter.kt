package com.shaanguard.studyfocus

import android.content.Context

/** Resolve the current Android clock format for one bound view. A recurring wall minute
 * is not a timestamp: use UTC only as a neutral coordinate, not as the schedule's zone. */
internal fun wallMinuteFormatter(context: Context): (Int) -> String {
    val format = android.text.format.DateFormat.getTimeFormat(context).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    return { minute -> format.format(java.util.Date(minute * 60_000L)) }
}
