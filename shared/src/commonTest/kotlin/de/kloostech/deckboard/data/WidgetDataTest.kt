package de.kloostech.deckboard.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WidgetDataTest {
    private val board = Board(id = 7, title = "Home", color = "0082c9")
    private val now = 1_800_000_000_000L // 2027-01-15

    private val stacks = listOf(
        Stack(
            id = 2, title = "Doing", order = 1,
            cards = listOf(DeckCard(id = 20, title = "Paint", order = 0, labels = listOf(Label(color = "ff0000"), Label(color = null)))),
        ),
        Stack(
            id = 1, title = "Todo", order = 0,
            cards = listOf(
                DeckCard(id = 11, title = "Second", order = 1),
                DeckCard(id = 10, title = "First", order = 0, duedate = "2020-01-01T10:00:00+00:00"),
                DeckCard(id = 12, title = "Gone", order = 2, archived = true),
                DeckCard(id = 13, title = "Late but done", order = 3, duedate = "2020-01-01T10:00:00+00:00", done = "2020-01-02T10:00:00+00:00"),
            ),
        ),
    )

    @Test
    fun wholeBoardKeepsColumnAndCardOrderAndDropsArchivedCards() {
        val content = buildWidgetContent(board, stacks, WidgetTarget(7), now)
        assertEquals(listOf("Todo", "Doing"), content.columns.map { it.title })
        assertEquals(listOf(10, 11, 13), content.columns[0].cards.map { it.id })
        assertFalse(content.singleColumn)
    }

    @Test
    fun singleColumnTargetShowsOnlyThatColumn() {
        val content = buildWidgetContent(board, stacks, WidgetTarget(7, stackId = 2), now)
        assertEquals(listOf("Doing"), content.columns.map { it.title })
        assertTrue(content.singleColumn)
    }

    @Test
    fun overdueIgnoresDoneCardsAndLabelsWithoutColourAreSkipped() {
        val content = buildWidgetContent(board, stacks, WidgetTarget(7), now)
        val todo = content.columns[0].cards
        assertTrue(todo.first { it.id == 10 }.overdue)
        assertFalse(todo.first { it.id == 13 }.overdue)
        assertTrue(todo.first { it.id == 13 }.done)
        assertEquals(listOf("ff0000"), content.columns[1].cards.single().labelColors)
    }

    @Test
    fun contentAndTargetSurviveJson() {
        val content = buildWidgetContent(board, stacks, WidgetTarget(7), now)
        assertEquals(content, widgetContentFromJson(content.toJson()))
        assertEquals(WidgetTarget(7, 2), widgetTargetFromJson(WidgetTarget(7, 2).toJson()))
        assertEquals(null, widgetContentFromJson("not json"))
        assertNotNull(widgetTargetFromJson("{\"boardId\":1}"))
    }

    @Test
    fun flippingDoneShowsAtOnceAndClearsOverdue() {
        val content = buildWidgetContent(board, stacks, WidgetTarget(7), now)
        val flipped = content.withCardDone(10, true)
        assertTrue(flipped.columns[0].cards.first { it.id == 10 }.done)
        assertFalse(flipped.columns[0].cards.first { it.id == 10 }.overdue)
        assertEquals(content.columns[1], flipped.columns[1])
        assertFalse(flipped.withCardDone(10, false).columns[0].cards.first { it.id == 10 }.done)
    }

    @Test
    fun quickAddGoesToFirstShownColumn() {
        assertEquals(1, buildWidgetContent(board, stacks, WidgetTarget(7), now).quickAddColumnId())
        assertEquals(2, buildWidgetContent(board, stacks, WidgetTarget(7, 2), now).quickAddColumnId())
    }
}
