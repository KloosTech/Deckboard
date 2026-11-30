package de.kloostech.deckboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.style.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.kloostech.deckboard.data.Board
import de.kloostech.deckboard.data.Stack
import de.kloostech.deckboard.data.WidgetTarget
import de.kloostech.deckboard.data.userMessage
import de.kloostech.deckboard.i18n.tr
import tech.kloos.kompound.buttons.KButton
import tech.kloos.kompound.buttons.KButtonVariant
import tech.kloos.kompound.dialog.KDialog
import tech.kloos.kompound.list.KListItem
import tech.kloos.kompound.progress.KCircularProgress
import tech.kloos.kompound.text.KText
import tech.kloos.kompound.theme.KompoundTheme

/**
 * Two-step chooser for what a home-screen widget shows: first a board, then the whole board or one of its columns.
 * Data comes in through [loadBoards] and [loadStacks] so the picker has no idea how the server is reached.
 */
@Composable
fun WidgetPicker(
    loadBoards: suspend () -> List<Board>,
    loadStacks: suspend (boardId: Int) -> List<Stack>,
    onPick: (WidgetTarget) -> Unit,
    onCancel: () -> Unit,
) {
    var boards by remember { mutableStateOf<List<Board>?>(null) }
    var board by remember { mutableStateOf<Board?>(null) }
    var stacks by remember { mutableStateOf<List<Stack>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { loadBoards() }
            .onSuccess { boards = it }
            .onFailure { error = it.userMessage(tr("Failed to load boards")) }
    }
    val chosen = board
    LaunchedEffect(chosen?.id) {
        if (chosen == null) return@LaunchedEffect
        stacks = null
        runCatching { loadStacks(chosen.id) }
            .onSuccess { stacks = it.sortedBy { s -> s.order ?: 0 } }
            .onFailure { error = it.userMessage(tr("Failed to load stacks")) }
    }

    DeckTheme {
        KDialog(
            onDismissRequest = onCancel,
            title = chosen?.title ?: tr("Choose a board"),
            actions = {
                if (chosen != null) {
                    KButton(onClick = { board = null; error = null }, variant = KButtonVariant.Text) { KText(tr("Back")) }
                }
                KButton(onClick = onCancel, variant = KButtonVariant.Text) { KText(KompoundTheme.strings.cancel) }
            },
        ) {
            val err = error
            when {
                err != null -> KText(err, style = Style { contentColor(DeckError) })
                chosen == null -> {
                    val list = boards
                    if (list == null) Loading()
                    else if (list.isEmpty()) KText(tr("No boards found"))
                    else Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        list.forEach { b -> KListItem(headline = b.title, onClick = { board = b }) }
                    }
                }
                else -> {
                    val list = stacks
                    if (list == null) Loading()
                    else Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        KListItem(
                            headline = tr("Whole board"),
                            supporting = tr("All columns, grouped by column"),
                            onClick = { onPick(WidgetTarget(chosen.id)) },
                        )
                        list.forEach { s ->
                            KListItem(
                                headline = s.title,
                                supporting = tr("Only this column"),
                                onClick = { onPick(WidgetTarget(chosen.id, s.id)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    KCircularProgress(progress = null, size = 24.dp, strokeWidth = 2.dp)
}
