package de.kloostech.deckboard.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.kloostech.deckboard.data.AndroidAppContext
import de.kloostech.deckboard.data.DeckSettingsStore
import de.kloostech.deckboard.data.WidgetContent
import de.kloostech.deckboard.data.WidgetRepository
import de.kloostech.deckboard.data.WidgetTarget
import de.kloostech.deckboard.data.userMessage
import de.kloostech.deckboard.i18n.tr
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/** Fetches fresh data for every placed widget and redraws it. Widgets showing the same target share one request. */
object WidgetRefresher {
    suspend fun refreshAll(context: Context) {
        AndroidAppContext.init(context)
        val connection = DeckSettingsStore().connection.value
        val manager = GlanceAppWidgetManager(context)
        val store = WidgetStore(context)
        val fetched = mutableMapOf<WidgetTarget, Result<WidgetContent>>()

        for (glanceId in manager.getGlanceIds(DeckWidget::class.java)) {
            val appWidgetId = manager.getAppWidgetId(glanceId)
            val target = store.target(appWidgetId) ?: continue
            if (!connection.isConfigured) {
                store.setError(appWidgetId, SIGNED_OUT)
            } else {
                val result = fetched.getOrPut(target) {
                    try {
                        Result.success(WidgetRepository(connection).load(target, System.currentTimeMillis()))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                result
                    .onSuccess { store.setContent(appWidgetId, it); store.setError(appWidgetId, null) }
                    .onFailure { store.setError(appWidgetId, it.userMessage(tr("Failed to load stacks"))) }
            }
            DeckWidget.redraw(context, glanceId)
        }
    }
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetRefresher.refreshAll(applicationContext)
        return Result.success()
    }
}

object WidgetScheduler {
    private const val PERIODIC = "deckboard-widget-refresh"
    private const val NOW = "deckboard-widget-refresh-now"
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun hasWidgets(context: Context): Boolean =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, DeckWidgetReceiver::class.java)).isNotEmpty()

    /** (Re)schedules the automatic refresh with the interval from settings; the new interval applies at once. */
    fun schedule(context: Context) {
        AndroidAppContext.init(context)
        val minutes = DeckSettingsStore().widgetRefreshMinutes.value.toLong()
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(minutes, TimeUnit.MINUTES).setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
    }

    fun refreshNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>().setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
    }
}
