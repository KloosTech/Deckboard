package de.kloostech.deckboard.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import de.kloostech.deckboard.MainActivity
import kotlinx.coroutines.launch
import de.kloostech.deckboard.data.AndroidAppContext
import de.kloostech.deckboard.data.DeckApiClient
import de.kloostech.deckboard.data.DeckSettingsStore
import de.kloostech.deckboard.data.WidgetRepository
import de.kloostech.deckboard.i18n.WidgetStrings
import de.kloostech.deckboard.ui.WidgetPicker

/** Shown when a widget is added (and, on Android 12+, when it is reconfigured): picks the board and column it shows. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Backing out must cancel adding the widget.
        setResult(Activity.RESULT_CANCELED)
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        AndroidAppContext.init(this)
        val connection = DeckSettingsStore().connection.value
        if (!connection.isConfigured) {
            Toast.makeText(this, WidgetStrings.signInFirst, Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        setContent {
            WidgetPicker(
                loadBoards = { WidgetRepository(connection).boards() },
                loadStacks = { boardId -> DeckApiClient(connection).let { c -> try { c.getStacks(boardId) } finally { c.close() } } },
                onPick = { target ->
                    WidgetStore(this).setTarget(appWidgetId, target)
                    WidgetScheduler.schedule(this)
                    WidgetScheduler.refreshNow(this)
                    // Show "Loading…" for the new target right away instead of the stale or empty widget.
                    lifecycleScope.launch {
                        val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)
                        DeckWidget.redraw(this@WidgetConfigActivity, glanceId)
                        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                        finish()
                    }
                },
                onCancel = { finish() },
            )
        }
    }
}
