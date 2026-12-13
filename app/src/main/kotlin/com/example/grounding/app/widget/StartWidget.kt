package com.example.grounding.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.grounding.app.R

class StartWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetManager.updateAppWidget(appWidgetIds, startWidgetViews(context))
    }
}

internal fun startWidgetViews(context: Context): RemoteViews {
    // Share the private Quick Settings entry. Only the foreground app reads the current plan.
    val start =
        Intent()
            .setClassName(context, "com.example.grounding.app.TileStart")
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
    val action = PendingIntent.getActivity(context, R.layout.start_widget, start, PendingIntent.FLAG_IMMUTABLE)
    return RemoteViews(context.packageName, R.layout.start_widget).apply {
        setOnClickPendingIntent(android.R.id.background, action)
    }
}
