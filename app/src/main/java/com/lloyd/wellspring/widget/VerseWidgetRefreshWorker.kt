package com.lloyd.wellspring.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.Operation
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class VerseWidgetRefreshWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val appWidgetId = inputData.getInt(WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val updated = VerseWidgetProvider.updateAppWidget(
            applicationContext,
            AppWidgetManager.getInstance(applicationContext),
            appWidgetId,
            scheduled = true
        )
        if (updated) Result.success() else Result.retry()
    }

    companion object {
        private const val WIDGET_ID = AppWidgetManager.EXTRA_APPWIDGET_ID

        internal fun schedule(
            context: Context,
            appWidgetId: Int,
            policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP
        ): Operation {
            val prefs = context.getSharedPreferences(VerseWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
            val intervalMinutes = prefs.getLong(VerseWidgetProvider.PREF_INTERVAL_KEY + appWidgetId, -1)
            if (intervalMinutes <= 0) return cancel(context, appWidgetId)

            cancelLegacyAlarm(context, appWidgetId)
            val request = PeriodicWorkRequestBuilder<VerseWidgetRefreshWorker>(
                intervalMinutes, TimeUnit.MINUTES
            )
                .setInputData(workDataOf(WIDGET_ID to appWidgetId))
                .setInitialDelay(intervalMinutes, TimeUnit.MINUTES)
                .build()
            return WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                workName(appWidgetId), policy, request
            )
        }

        internal fun cancel(context: Context, appWidgetId: Int): Operation {
            cancelLegacyAlarm(context, appWidgetId)
            return WorkManager.getInstance(context).cancelUniqueWork(workName(appWidgetId))
        }

        private fun workName(appWidgetId: Int) = "verse-widget-refresh-$appWidgetId"

        private fun cancelLegacyAlarm(context: Context, appWidgetId: Int) {
            val intent = Intent(context, VerseWidgetProvider::class.java).apply {
                action = VerseWidgetProvider.ACTION_REFRESH
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return

            // Older versions used the refresh button's PendingIntent for alarms.
            context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent)
        }
    }
}
