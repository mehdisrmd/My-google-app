package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.ShieldPreferences

/**
 * #92 (batch 7): home-screen widget for Smart Focus. Shows whether
 * Smart Focus is on, the toggle button flips it without opening the
 * app, and tapping the widget body opens usafe.
 */
class SmartFocusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val prefs = ShieldPreferences(context)
        val enabled = prefs.getIsSmartFocusEnabled()
        val persian = prefs.getIsPersianLanguage()

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_smart_focus)
            views.setTextViewText(
                R.id.widget_focus_status,
                if (enabled) {
                    if (persian) "تمرکز هوشمند روشن است" else "Smart Focus is ON"
                } else {
                    if (persian) "تمرکز هوشمند خاموش است" else "Smart Focus is OFF"
                }
            )
            views.setTextViewText(
                R.id.widget_focus_toggle,
                if (enabled) {
                    if (persian) "خاموش کن" else "Turn OFF"
                } else {
                    if (persian) "روشن کن" else "Turn ON"
                }
            )

            val mainIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_focus_container,
                PendingIntent.getActivity(
                    context, 10, mainIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            val toggleIntent = Intent(context, SmartFocusWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_FOCUS
            }
            views.setOnClickPendingIntent(
                R.id.widget_focus_toggle,
                PendingIntent.getBroadcast(
                    context, 11, toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_FOCUS) {
            val prefs = ShieldPreferences(context)
            prefs.setSmartFocusEnabled(!prefs.getIsSmartFocusEnabled())
            updateAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_FOCUS = "com.example.widget.action.TOGGLE_SMART_FOCUS"

        fun updateAllWidgets(context: Context) {
            val intent = Intent(context, SmartFocusWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            }
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(
                ComponentName(context, SmartFocusWidgetProvider::class.java)
            )
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            context.sendBroadcast(intent)
        }
    }
}
