package de.kloostech.deckboard.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What a home-screen widget shows: a whole board ([stackId] null) or one column of it. */
@Serializable
data class WidgetTarget(val boardId: Int, val stackId: Int? = null)

/** A card as the widget needs it: plain values only, so it can be cached as JSON and rendered off the main app. */
@Serializable
data class WidgetCard(
    val id: Int,
    val title: String,
    /** Label colours as hex without `#`, in the order the board lists them. */
    val labelColors: List<String> = emptyList(),
    /** Due date as sent by the server (ISO 8601), null when none. */
    val due: String? = null,
    val overdue: Boolean = false,
    val done: Boolean = false,
)

@Serializable
data class WidgetColumn(val id: Int, val title: String, val cards: List<WidgetCard>)

@Serializable
data class WidgetContent(
    val boardId: Int,
    val boardTitle: String,
    val boardColor: String? = null,
    /** Set when the widget shows a single column. */
    val singleColumn: Boolean = false,
    val columns: List<WidgetColumn>,
    /** Epoch millis of the fetch. */
    val fetchedAt: Long,
)

private val widgetJson = Json { ignoreUnknownKeys = true }

fun WidgetContent.toJson(): String = widgetJson.encodeToString(WidgetContent.serializer(), this)
fun widgetContentFromJson(text: String): WidgetContent? =
    runCatching { widgetJson.decodeFromString(WidgetContent.serializer(), text) }.getOrNull()

fun WidgetTarget.toJson(): String = widgetJson.encodeToString(WidgetTarget.serializer(), this)
fun widgetTargetFromJson(text: String): WidgetTarget? =
    runCatching { widgetJson.decodeFromString(WidgetTarget.serializer(), text) }.getOrNull()

/** Turns the board's stacks into [WidgetContent]. Pure, so it is unit-tested without a server. */
fun buildWidgetContent(board: Board, stacks: List<Stack>, target: WidgetTarget, nowMillis: Long): WidgetContent {
    val chosen = stacks.sortedBy { it.order ?: 0 }.filter { target.stackId == null || it.id == target.stackId }
    val columns = chosen.map { stack ->
        WidgetColumn(
            id = stack.id,
            title = stack.title,
            cards = stack.cards.filterNot { it.archived }.sortedBy { it.order ?: 0 }.map { it.toWidgetCard(nowMillis) },
        )
    }
    return WidgetContent(
        boardId = board.id,
        boardTitle = board.title,
        boardColor = board.color,
        singleColumn = target.stackId != null,
        columns = columns,
        fetchedAt = nowMillis,
    )
}

private fun DeckCard.toWidgetCard(nowMillis: Long): WidgetCard {
    val isDone = !done.isNullOrBlank()
    val dueMillis = duedate?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
    return WidgetCard(
        id = id,
        title = title,
        labelColors = labels.mapNotNull { it.color?.trimStart('#')?.takeIf { c -> c.isNotBlank() } },
        due = duedate,
        overdue = !isDone && dueMillis != null && dueMillis < nowMillis,
        done = isDone,
    )
}

/** Fetches what a widget shows. */
class WidgetRepository(connection: DeckConnection) {
    private val client = DeckApiClient(connection)

    suspend fun load(target: WidgetTarget, nowMillis: Long): WidgetContent = try {
        buildWidgetContent(client.getBoard(target.boardId), client.getStacks(target.boardId), target, nowMillis)
    } finally {
        client.close()
    }

    /** Boards and, per board, columns the widget picker offers. */
    suspend fun boards(): List<Board> = try {
        client.getBoards().filterNot { it.archived }.filter { it.deletedAt == 0L }
    } finally {
        client.close()
    }
}

/** Platform hooks the shared UI calls into. Android sets these; other platforms leave them empty. */
object WidgetBridge {
    /** Called after the widget refresh interval changed in settings, so the platform can reschedule. */
    var onRefreshIntervalChanged: (() -> Unit)? = null
}

/** A request to open a board or card, e.g. from a widget tap. Consumed once by the UI. */
data class OpenRequest(val boardId: Int, val cardId: Int? = null)

object OpenRequests {
    private val _pending = MutableStateFlow<OpenRequest?>(null)
    val pending: StateFlow<OpenRequest?> = _pending.asStateFlow()

    fun open(request: OpenRequest) {
        _pending.value = request
    }

    fun consume(request: OpenRequest) {
        if (_pending.value == request) _pending.value = null
    }
}

/** Widget refresh interval bounds. Android's periodic work cannot run more often than every 15 minutes. */
const val MIN_WIDGET_REFRESH_MINUTES: Int = 15
const val MAX_WIDGET_REFRESH_MINUTES: Int = 1440
