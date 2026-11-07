package com.glintbox.app.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import com.glintbox.app.R
import com.glintbox.app.util.openTabIntent

/** Quick Settings tile: one tap from the notification shade opens the Statuses tab. */
class StatusesTileService : TileService() {

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = openTabIntent(this, tab = 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** Home-screen widget with two buttons: Statuses and Saved. Static, so it costs no battery. */
class ShortcutsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_shortcuts).apply {
            setOnClickPendingIntent(R.id.widget_statuses, pending(context, tab = 0))
            setOnClickPendingIntent(R.id.widget_saved, pending(context, tab = 1))
        }
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    private fun pending(context: Context, tab: Int): PendingIntent = PendingIntent.getActivity(
        context,
        100 + tab,
        openTabIntent(context, tab),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
