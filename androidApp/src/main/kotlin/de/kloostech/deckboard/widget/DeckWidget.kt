package de.kloostech.deckboard.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.currentState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.ColorFilter
import de.kloostech.deckboard.MainActivity
import de.kloostech.deckboard.R
import de.kloostech.deckboard.data.AndroidAppContext
import de.kloostech.deckboard.data.WidgetCard
import de.kloostech.deckboard.data.DeckSettingsStore
import de.kloostech.deckboard.data.WidgetContent
import de.kloostech.deckboard.data.WidgetRepository
import de.kloostech.deckboard.data.withCardDone
import kotlin.coroutines.cancellation.CancellationException
import de.kloostech.deckboard.i18n.WidgetStrings
import de.kloostech.deckboard.i18n.tr
import kotlin.time.Instant

/** Cards of a board, or of one column, on the home screen, grouped by column. */
class DeckWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AndroidAppContext.init(context)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val store = WidgetStore(context)
        provideContent {
            // Glance keeps a running session and only recomposes it when its state changes, so every redraw bumps
            // this counter (see [redraw]); reading it here makes the stored data below be read again.
            val version = currentState<Preferences>()[VERSION]
            val target = remember(version) { store.target(appWidgetId) }
            val content = remember(version) { store.content(appWidgetId) }
            val error = remember(version) { store.error(appWidgetId) }
            GlanceTheme { WidgetBody(context, target != null, content, error) }
        }
    }

    companion object {
        private val VERSION = longPreferencesKey("version")

        /** Redraws the widget from what [WidgetStore] holds now. */
        suspend fun redraw(context: Context, glanceId: GlanceId) {
            updateAppWidgetState(context, glanceId) { it[VERSION] = System.nanoTime() }
            DeckWidget().update(context, glanceId)
        }
    }
}

class DeckWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DeckWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetScheduler.cancel(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = WidgetStore(context)
        appWidgetIds.forEach(store::remove)
    }
}

private val BoardIdKey = ActionParameters.Key<Int>("boardId")
private val CardIdKey = ActionParameters.Key<Int>("cardId")
private val DoneKey = ActionParameters.Key<Boolean>("done")

/** Checkbox tap: shows the new state at once, tells the server, then refreshes so a failure puts the old state back. */
class ToggleDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val boardId = parameters[BoardIdKey] ?: return
        val cardId = parameters[CardIdKey] ?: return
        val done = parameters[DoneKey] ?: return
        AndroidAppContext.init(context)
        val store = WidgetStore(context)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        store.content(appWidgetId)?.let { store.setContent(appWidgetId, it.withCardDone(cardId, done)) }
        DeckWidget.redraw(context, glanceId)
        val connection = DeckSettingsStore().connection.value
        if (connection.isConfigured) {
            try {
                WidgetRepository(connection).setCardDone(boardId, cardId, done)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The refresh below shows what the server really has.
            }
        }
        WidgetScheduler.refreshNow(context)
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetScheduler.refreshNow(context)
    }
}

private fun openAction(context: Context, boardId: Int, cardId: Int? = null): Action {
    val uri = Uri.parse(if (cardId == null) "deckboard://board/$boardId" else "deckboard://board/$boardId/card/$cardId")
    return actionStartActivity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(uri))
}

@androidx.compose.runtime.Composable
private fun WidgetBody(context: Context, configured: Boolean, content: WidgetContent?, error: String?) {
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp),
    ) {
        Header(context, content)
        when {
            !configured -> Message(WidgetStrings.chooseBoard)
            content == null && error == SIGNED_OUT -> Message(WidgetStrings.signInToShow, launchApp(context))
            content == null && error != null -> Message(error)
            content == null -> Message(WidgetStrings.loading)
            else -> {
                if (error != null) {
                    Text(
                        if (error == SIGNED_OUT) WidgetStrings.signInToRefresh else WidgetStrings.staleData,
                        GlanceModifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                        style = TextStyle(color = GlanceTheme.colors.error, fontSize = 11.sp),
                    )
                }
                Cards(context, content)
            }
        }
    }
}

private fun launchApp(context: Context): Action = actionStartActivity(Intent(context, MainActivity::class.java))

@androidx.compose.runtime.Composable
private fun Header(context: Context, content: WidgetContent?) {
    val title = when {
        content == null -> "Deckboard"
        content.singleColumn -> "${content.boardTitle} · ${content.columns.firstOrNull()?.title.orEmpty()}"
        else -> content.boardTitle
    }
    Row(GlanceModifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val titleModifier = GlanceModifier.defaultWeight().let { if (content != null) it.clickable(openAction(context, content.boardId)) else it }
        Text(
            title,
            titleModifier,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
        )
        if (content != null) {
            val column = content.columns.firstOrNull()
            if (column != null) {
                val add = Intent(context, QuickAddActivity::class.java)
                    .setData(Uri.parse("deckboard://add/${content.boardId}/${column.id}"))
                    .putExtra(QuickAddActivity.EXTRA_BOARD_ID, content.boardId)
                    .putExtra(QuickAddActivity.EXTRA_STACK_ID, column.id)
                    .putExtra(QuickAddActivity.EXTRA_COLUMN_TITLE, column.title)
                Image(
                    ImageProvider(R.drawable.ic_widget_add),
                    contentDescription = tr("New Card"),
                    modifier = GlanceModifier.size(36.dp).padding(8.dp).clickable(actionStartActivity(add)),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                )
            }
        }
        Image(
            ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = WidgetStrings.refresh,
            modifier = GlanceModifier.size(36.dp).padding(8.dp).clickable(actionRunCallback<RefreshAction>()),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
        )
    }
}

@androidx.compose.runtime.Composable
private fun Message(text: String, action: Action? = null) {
    Box(GlanceModifier.fillMaxSize().padding(16.dp).let { if (action != null) it.clickable(action) else it }, contentAlignment = Alignment.Center) {
        Text(text, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp))
    }
}

@androidx.compose.runtime.Composable
private fun Cards(context: Context, content: WidgetContent) {
    if (content.columns.all { it.cards.isEmpty() } && content.singleColumn) {
        Message(WidgetStrings.noCards)
        return
    }
    LazyColumn(GlanceModifier.fillMaxSize().padding(horizontal = 6.dp)) {
        content.columns.forEach { column ->
            // Glance lists have no sticky headers, so a column title scrolls with its cards.
            if (!content.singleColumn) {
                item(itemId = -(column.id.toLong()) - 1) {
                    Text(
                        "${column.title} · ${column.cards.size}",
                        GlanceModifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
                        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }
            column.cards.forEach { card ->
                item(itemId = card.id.toLong()) { CardRow(context, content.boardId, card) }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun CardRow(context: Context, boardId: Int, card: WidgetCard) {
    Row(
        GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clickable(openAction(context, boardId, card.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            ImageProvider(if (card.done) R.drawable.ic_widget_check_on else R.drawable.ic_widget_check_off),
            contentDescription = null,
            modifier = GlanceModifier.size(28.dp).padding(5.dp).clickable(
                actionRunCallback<ToggleDoneAction>(
                    actionParametersOf(BoardIdKey to boardId, CardIdKey to card.id, DoneKey to !card.done),
                ),
            ),
            colorFilter = ColorFilter.tint(if (card.done) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant),
        )
        Spacer(GlanceModifier.width(6.dp))
        card.labelColors.take(3).forEach { hex ->
            val color = parseColor(hex)
            if (color != null) {
                Box(GlanceModifier.size(8.dp).background(ColorProvider(color)).cornerRadius(4.dp)) {}
                Spacer(GlanceModifier.width(4.dp))
            }
        }
        Text(
            card.title,
            GlanceModifier.defaultWeight(),
            maxLines = 2,
            style = TextStyle(
                color = if (card.done) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                fontSize = 14.sp,
                textDecoration = if (card.done) TextDecoration.LineThrough else TextDecoration.None,
            ),
        )
        dueText(context, card)?.let { due ->
            Spacer(GlanceModifier.width(8.dp))
            Text(
                due,
                style = TextStyle(color = if (card.overdue) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            )
        }
    }
}

private fun dueText(context: Context, card: WidgetCard): String? {
    val millis = card.due?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() } ?: return null
    return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
}

private fun parseColor(hex: String): Color? = runCatching { Color(android.graphics.Color.parseColor("#$hex")) }.getOrNull()
