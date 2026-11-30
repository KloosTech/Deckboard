package de.kloostech.deckboard.data

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test

/** Temporary: creates (SEED=create) or soft-deletes (SEED=delete) a demo board for store screenshots. Not committed. */
class TmpDemoSeeder {
    private val idFile = File("/private/tmp/claude-502/-Users-jack-Workspace-01-KloosTech-Youtube-Liftoff-NextcloudDeck/a6655376-33db-475f-b32b-870d80eac177/scratchpad/demo-board-id.txt")

    @Test
    fun seed() = runBlocking {
        val mode = System.getenv("SEED")
        assumeTrue(mode != null)
        val connection = DeckSettingsStore().connection.value
        assumeTrue(connection.isConfigured)
        val client = DeckApiClient(connection)
        try {
            if (mode == "delete") {
                client.deleteBoard(idFile.readText().trim().toInt())
                return@runBlocking
            }
            val board = client.createBoard("Product Launch", "0082C9")
            idFile.writeText(board.id.toString())
            val labels = listOf("Design" to "9C27B0", "Backend" to "0082C9", "Urgent" to "E53935")
                .map { (t, c) -> client.createLabel(board.id, t, c) }
            val plan = mapOf(
                "To do" to listOf("Write release notes", "Prepare store screenshots", "Set up support email", "Plan beta feedback round"),
                "In progress" to listOf("Polish onboarding flow", "Fix sync edge cases", "Translate app to German"),
                "Done" to listOf("Create app icon", "Choose app name", "Publish website"),
            )
            var stackOrder = 0
            plan.forEach { (stackTitle, cards) ->
                val stack = client.createStack(board.id, stackTitle, stackOrder++)
                cards.forEachIndexed { i, title ->
                    val card = client.createCard(board.id, stack.id, title)
                    if (i == 0 || title.startsWith("Fix") || title.startsWith("Polish")) {
                        client.assignLabel(board.id, stack.id, card.id, labels[(i + stackOrder) % 3].id!!)
                    }
                    if (title == "Fix sync edge cases") {
                        client.updateCard(board.id, stack.id, card.id, title, "Check **conflicts** when two people edit the same card.\n\n- Reproduce on slow network\n- Add a regression test", "plain", 0, "2026-11-05T12:00:00+00:00", false, null)
                        client.createComment(card.id, "Looks good, let's ship this week.")
                    }
                }
            }
        } finally { client.close() }
    }
}
