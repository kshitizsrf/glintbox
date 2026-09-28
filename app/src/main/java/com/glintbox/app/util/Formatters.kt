package com.glintbox.app.util

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glintbox.app.R
import java.util.concurrent.TimeUnit

@Composable
fun relativeTime(timestamp: Long): String {
    val justNow = stringResource(R.string.just_now)
    return remember(timestamp, justNow) { formatRelative(timestamp, justNow) }
}

private fun formatRelative(timestamp: Long, justNow: String): String {
    if (timestamp <= 0L) return ""
    if (System.currentTimeMillis() - timestamp < DateUtils.MINUTE_IN_MILLIS) return justNow
    return DateUtils.getRelativeTimeSpanString(
        timestamp,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

@Composable
fun fileSize(bytes: Long): String {
    val context = LocalContext.current
    return remember(bytes) { Formatter.formatShortFileSize(context, bytes) }
}

/** Statuses disappear 24 h after posting; the file time is a close approximation. Returns hours left or null. */
fun hoursUntilExpiry(modified: Long, now: Long = System.currentTimeMillis()): Long? {
    if (modified <= 0L) return null
    val left = modified + TimeUnit.HOURS.toMillis(24) - now
    return if (left <= 0) null else TimeUnit.MILLISECONDS.toHours(left).coerceAtLeast(1)
}
