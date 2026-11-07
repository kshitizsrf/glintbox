package com.glintbox.app.util

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.glintbox.app.R
import java.util.concurrent.TimeUnit

/** Compact age for tiles and the viewer: "Just now", "12m", "5h", then a short date. */
@Composable
fun relativeTime(timestamp: Long): String {
    val context = LocalContext.current
    return remember(timestamp) { formatRelative(context, timestamp) }
}

private fun formatRelative(context: Context, timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val age = System.currentTimeMillis() - timestamp
    return when {
        age < DateUtils.MINUTE_IN_MILLIS -> context.getString(R.string.just_now)
        age < DateUtils.HOUR_IN_MILLIS -> context.getString(R.string.time_minutes, (age / DateUtils.MINUTE_IN_MILLIS).toInt())
        age < DateUtils.DAY_IN_MILLIS -> context.getString(R.string.time_hours, (age / DateUtils.HOUR_IN_MILLIS).toInt())
        else -> DateUtils.formatDateTime(context, timestamp, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    }
}

/** Statuses disappear 24 h after posting; the file time is a close approximation. Returns hours left or null. */
fun hoursUntilExpiry(modified: Long, now: Long = System.currentTimeMillis()): Long? {
    if (modified <= 0L) return null
    val left = modified + TimeUnit.HOURS.toMillis(24) - now
    return if (left <= 0) null else TimeUnit.MILLISECONDS.toHours(left).coerceAtLeast(1)
}
