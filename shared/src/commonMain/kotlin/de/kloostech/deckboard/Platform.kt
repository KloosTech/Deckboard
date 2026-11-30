package de.kloostech.deckboard

interface Platform {
    val name: String

    /** True where the app can offer home-screen widgets (Android). */
    val supportsWidgets: Boolean get() = false
}

expect fun getPlatform(): Platform