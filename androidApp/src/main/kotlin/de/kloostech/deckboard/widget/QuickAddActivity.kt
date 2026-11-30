package de.kloostech.deckboard.widget

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import de.kloostech.deckboard.data.AndroidAppContext
import de.kloostech.deckboard.data.DeckSettingsStore
import de.kloostech.deckboard.data.WidgetRepository
import de.kloostech.deckboard.data.userMessage
import de.kloostech.deckboard.i18n.WidgetStrings
import de.kloostech.deckboard.i18n.tr
import de.kloostech.deckboard.ui.DeckTheme
import de.kloostech.deckboard.ui.TextInputDialog
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** The widget's "+" button: asks for a title and adds the card to the widget's column. */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val boardId = intent.getIntExtra(EXTRA_BOARD_ID, -1)
        val stackId = intent.getIntExtra(EXTRA_STACK_ID, -1)
        if (boardId < 0 || stackId < 0) {
            finish()
            return
        }
        AndroidAppContext.init(this)
        val connection = DeckSettingsStore().connection.value
        if (!connection.isConfigured) {
            Toast.makeText(this, WidgetStrings.signInFirst, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val columnTitle = intent.getStringExtra(EXTRA_COLUMN_TITLE).orEmpty()

        setContent {
            DeckTheme {
                var submitting by remember { mutableStateOf(false) }
                var error by remember { mutableStateOf<String?>(null) }
                TextInputDialog(
                    title = if (columnTitle.isEmpty()) tr("New Card") else "${tr("New Card")} · $columnTitle",
                    label = tr("Card title"),
                    submitting = submitting,
                    error = error,
                    onDismiss = { finish() },
                    onConfirm = { title ->
                        submitting = true
                        lifecycleScope.launch {
                            try {
                                WidgetRepository(connection).addCard(boardId, stackId, title)
                                WidgetScheduler.refreshNow(this@QuickAddActivity)
                                finish()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                submitting = false
                                error = e.userMessage(tr("Failed to create card"))
                            }
                        }
                    },
                )
            }
        }
    }

    companion object {
        const val EXTRA_BOARD_ID = "boardId"
        const val EXTRA_STACK_ID = "stackId"
        const val EXTRA_COLUMN_TITLE = "columnTitle"
    }
}
