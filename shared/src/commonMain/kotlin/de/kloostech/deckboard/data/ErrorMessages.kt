package de.kloostech.deckboard.data

import de.kloostech.deckboard.i18n.tr

/**
 * Text to show for a failed request. Our own exceptions already carry translated text; anything else
 * (DNS, timeout, TLS, ...) is classified like the connection test so the user never sees a raw
 * platform exception message such as "Unable to resolve host ...".
 */
fun Throwable.userMessage(fallback: String): String {
    if (this is DeckApiException || this is LoginFlowException) return message ?: fallback
    val failure = describeNetworkError(this as? Exception ?: Exception(this), server = "")
    return "${failure.message}. ${tr("Check your internet connection and try again.")}"
}
