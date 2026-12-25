package com.eternal.studystreak

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Home screen widget: today's minutes against the goal, and the streak. */
class StudyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    companion object {
        fun refresh(c: Context) {
            try {
                val manager = AppWidgetManager.getInstance(c)
                val ids = manager.getAppWidgetIds(ComponentName(c, StudyWidget::class.java))
                if (ids.isEmpty()) return
                val s = computeStats(Store.db.allDaily(), Store.prefs.goalMin)
                val goal = Store.prefs.goalMin.coerceAtLeast(1)
                val v = RemoteViews(c.packageName, R.layout.widget)
                v.setTextViewText(R.id.widget_min, "${s.todayMin}")
                v.setTextViewText(R.id.widget_goal, "of $goal min today")
                v.setTextViewText(R.id.widget_streak, "${s.streak} day streak")
                v.setProgressBar(R.id.widget_bar, goal, s.todayMin.coerceAtMost(goal), false)
                v.setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(c, 5, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                )
                manager.updateAppWidget(ids, v)
            } catch (e: Exception) {
                // the launcher will ask again
            }
        }
    }
}
