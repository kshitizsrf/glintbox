package com.glintbox.app.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.glintbox.app.MainActivity
import com.glintbox.app.R

/** Intent extra telling [MainActivity] which home tab to open (0 statuses, 1 saved). */
const val EXTRA_TAB = "com.glintbox.app.extra.TAB"

fun openTabIntent(context: Context, tab: Int): Intent =
    Intent(context, MainActivity::class.java)
        .putExtra(EXTRA_TAB, tab)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

object Notifications {
    private const val CHANNEL_AUTO_SAVE = "auto_save"
    private const val ID_AUTO_SAVE = 1

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** "5 statuses auto-saved" — tapping it opens the Saved tab. */
    fun autoSaved(context: Context, count: Int) {
        if (!canPost(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_AUTO_SAVE, context.getString(R.string.notif_channel_auto_save), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = PendingIntent.getActivity(
            context,
            ID_AUTO_SAVE,
            openTabIntent(context, tab = 1),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_AUTO_SAVE)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.resources.getQuantityString(R.plurals.notif_auto_saved, count, count))
            .setContentText(context.getString(R.string.notif_auto_saved_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(ID_AUTO_SAVE, notification) }
    }
}
