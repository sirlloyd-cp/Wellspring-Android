package com.lloyd.wellspring.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.await
import com.lloyd.wellspring.MainActivity
import com.lloyd.wellspring.R
import com.lloyd.wellspring.data.AppTheme
import com.lloyd.wellspring.data.BibleRepository
import com.lloyd.wellspring.data.BookmarkSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class VerseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val schedules = appWidgetIds.map { VerseWidgetRefreshWorker.schedule(context, it) }
        runAsync {
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId, forceNewVerse = false)
            }
            schedules.forEach { it.await() }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        for (appWidgetId in appWidgetIds) {
            prefs.remove(PREF_TYPE_KEY + appWidgetId)
            prefs.remove(PREF_TOPIC_KEY + appWidgetId)
            prefs.remove(PREF_INTERVAL_KEY + appWidgetId)
            prefs.remove(PREF_CUSTOM_INTERVAL_UNIT_KEY + appWidgetId)
            prefs.remove(PREF_LAST_VERSE_ID_KEY + appWidgetId)
        }
        prefs.apply()

        val cancellations = appWidgetIds.map { VerseWidgetRefreshWorker.cancel(context, it) }
        runAsync { cancellations.forEach { it.await() } }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val schedules = appWidgetIds(context, appWidgetManager).map {
                    VerseWidgetRefreshWorker.schedule(context, it)
                }
                runAsync { schedules.forEach { it.await() } }
            }
            ACTION_CONFIGURED -> {
                if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
                val schedule = VerseWidgetRefreshWorker.schedule(
                    context, appWidgetId, ExistingPeriodicWorkPolicy.UPDATE
                )
                runAsync {
                    updateAppWidget(context, appWidgetManager, appWidgetId)
                    schedule.await()
                }
            }
            ACTION_REFRESH -> {
                val themeOnly = intent.getBooleanExtra("themeOnly", false)
                val bookmarksOnly = intent.getBooleanExtra("bookmarksOnly", false)
                runAsync {
                    if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        updateAppWidget(context, appWidgetManager, appWidgetId, !themeOnly)
                    } else {
                        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        for (id in appWidgetIds(context, appWidgetManager)) {
                            if (!bookmarksOnly || prefs.getString(PREF_TYPE_KEY + id, null) == TYPE_BOOKMARKS) {
                                updateAppWidget(context, appWidgetManager, id, !themeOnly)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun appWidgetIds(context: Context, appWidgetManager: AppWidgetManager): IntArray =
        appWidgetManager.getAppWidgetIds(ComponentName(context, VerseWidgetProvider::class.java))

    private fun runAsync(block: suspend () -> Unit) {
        val pendingResult = goAsync()
        widgetScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("VerseWidgetProvider", "Widget operation failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.lloyd.wellspring.widget.ACTION_REFRESH"
        internal const val ACTION_CONFIGURED = "com.lloyd.wellspring.widget.ACTION_CONFIGURED"
        const val PREFS_NAME = "com.lloyd.wellspring.widget.VerseWidgetProvider"
        const val PREF_TYPE_KEY = "type_"
        const val PREF_TOPIC_KEY = "topic_"
        const val PREF_INTERVAL_KEY = "interval_"
        internal const val PREF_CUSTOM_INTERVAL_UNIT_KEY = "custom_interval_unit_"
        const val PREF_LAST_VERSE_ID_KEY = "last_verse_id_"
        const val TYPE_RANDOM = "random"
        const val TYPE_TOPIC = "topic"
        const val TYPE_BOOKMARKS = "bookmarks"

        private val widgetScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        private val renderMutex = Mutex()

        private fun refreshPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
            val intent = Intent(context, VerseWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                appWidgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal suspend fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            forceNewVerse: Boolean = true,
            scheduled: Boolean = false
        ): Boolean = renderMutex.withLock {
            if (appWidgetManager.getAppWidgetInfo(appWidgetId)?.provider?.className !=
                VerseWidgetProvider::class.java.name
            ) {
                return@withLock true
            }
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (scheduled && prefs.getLong(PREF_INTERVAL_KEY + appWidgetId, -1) <= 0) {
                return@withLock true
            }

            // Get app theme preference
            val appPrefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
            val appThemeStr = appPrefs.getString("app_theme", AppTheme.SYSTEM.name) ?: AppTheme.SYSTEM.name
            val appTheme = try { AppTheme.valueOf(appThemeStr) } catch (e: Exception) { AppTheme.SYSTEM }

            val layoutId = when (appTheme) {
                AppTheme.LIGHT -> R.layout.verse_widget_light
                AppTheme.DARK -> R.layout.verse_widget_dark
                AppTheme.SYSTEM -> R.layout.verse_widget_system
            }

            try {
                val repository = BibleRepository(context)
                val type = prefs.getString(PREF_TYPE_KEY + appWidgetId, TYPE_RANDOM)
                val topic = prefs.getString(PREF_TOPIC_KEY + appWidgetId, "")

                Log.d("VerseWidgetProvider", "Type: $type, Topic: $topic, Theme: $appTheme")

                val bookmarks = if (type == TYPE_BOOKMARKS) BookmarkSync.bookmarkIdsForWidget(context) else emptyList()
                val verse = if (!forceNewVerse) {
                    val lastId = prefs.getInt(PREF_LAST_VERSE_ID_KEY + appWidgetId, -1)
                    if (lastId != -1 && (type != TYPE_BOOKMARKS || lastId in bookmarks)) {
                        repository.getVersesByIds(listOf(lastId)).firstOrNull()
                    } else {
                        null
                    }
                } else {
                    null
                } ?: when (type) {
                    TYPE_TOPIC -> repository.getRandomVerseByTopic(topic ?: "")
                    TYPE_BOOKMARKS -> {
                        if (bookmarks.isNotEmpty()) {
                            val randomId = bookmarks.random()
                            repository.getVersesByIds(listOf(randomId)).firstOrNull()
                        } else {
                            null
                        }
                    }
                    else -> repository.getRandomVerse()
                }

                val views = RemoteViews(context.packageName, layoutId)

                if (verse != null) {
                    val title = if (!verse.topic.isNullOrEmpty()) {
                        verse.topic.uppercase()
                    } else {
                        when (type) {
                            TYPE_RANDOM -> context.getString(R.string.widget_title_random).uppercase()
                            TYPE_BOOKMARKS -> context.getString(R.string.widget_title_bookmarks).uppercase()
                            else -> "BIBLE VERSE"
                        }
                    }
                    views.setTextViewText(R.id.widget_topic, title)
                    views.setTextViewText(R.id.widget_verse_text, verse.verseText)
                    views.setTextViewText(R.id.widget_reference, verse.reference)

                    // Body click intent (opens app to specific verse)
                    val appIntent = Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        putExtra("verseId", verse.id)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val appPendingIntent = PendingIntent.getActivity(
                        context,
                        appWidgetId,
                        appIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_container, appPendingIntent)
                } else {
                    val errorMsg = when (type) {
                        TYPE_BOOKMARKS -> context.getString(R.string.widget_error_no_bookmarks)
                        TYPE_TOPIC -> "No verses found for topic: $topic"
                        else -> context.getString(R.string.widget_error_refresh)
                    }
                    views.setTextViewText(R.id.widget_topic, "WELLSPRING")
                    views.setTextViewText(R.id.widget_verse_text, errorMsg)
                    views.setTextViewText(R.id.widget_reference, "")

                    // Error click intent (opens app normally)
                    val appIntent = Intent(context, MainActivity::class.java)
                    val appPendingIntent = PendingIntent.getActivity(
                        context,
                        appWidgetId,
                        appIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_container, appPendingIntent)
                }

                views.setOnClickPendingIntent(R.id.widget_refresh, refreshPendingIntent(context, appWidgetId))

                currentCoroutineContext().ensureActive()
                appWidgetManager.updateAppWidget(appWidgetId, views)
                if (verse != null) {
                    prefs.edit().putInt(PREF_LAST_VERSE_ID_KEY + appWidgetId, verse.id ?: -1).apply()
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("VerseWidgetProvider", "Error updating widget $appWidgetId", e)
                if (!scheduled) {
                    val errorViews = RemoteViews(context.packageName, layoutId)
                    errorViews.setTextViewText(R.id.widget_topic, "ERROR")
                    errorViews.setTextViewText(R.id.widget_verse_text, "Failed to load verse.")
                    errorViews.setTextViewText(R.id.widget_reference, "")
                    errorViews.setOnClickPendingIntent(R.id.widget_refresh, refreshPendingIntent(context, appWidgetId))
                    appWidgetManager.updateAppWidget(appWidgetId, errorViews)
                }
                false
            }
        }
    }
}
