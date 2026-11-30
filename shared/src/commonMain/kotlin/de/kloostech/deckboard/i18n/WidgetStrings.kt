package de.kloostech.deckboard.i18n

/** Texts of the Android home-screen widget. They live here, next to the other translations, so the coverage test sees them. */
object WidgetStrings {
    val chooseBoard get() = tr("Tap to choose a board.")
    val signInToShow get() = tr("Sign in to Deckboard to show cards.")
    val signInToRefresh get() = tr("Sign in to Deckboard to refresh.")
    val signInFirst get() = tr("Sign in to Deckboard first.")
    val staleData get() = tr("Couldn't refresh. Showing the last data.")
    val loading get() = tr("Loading…")
    val noCards get() = tr("No cards")
    val refresh get() = tr("Refresh")
}
