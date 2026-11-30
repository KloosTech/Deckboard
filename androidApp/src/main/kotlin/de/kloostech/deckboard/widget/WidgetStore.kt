package de.kloostech.deckboard.widget

import android.content.Context
import androidx.core.content.edit
import de.kloostech.deckboard.data.WidgetContent
import de.kloostech.deckboard.data.WidgetTarget
import de.kloostech.deckboard.data.toJson
import de.kloostech.deckboard.data.widgetContentFromJson
import de.kloostech.deckboard.data.widgetTargetFromJson

/** What the widget error line says; [SIGNED_OUT] is a marker the UI turns into text, anything else is shown as is. */
internal const val SIGNED_OUT = "signed-out"

/** Per-widget settings and the last fetched data, so a widget draws instantly and keeps showing data while offline. */
class WidgetStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("deckboard_widgets", Context.MODE_PRIVATE)

    fun target(appWidgetId: Int): WidgetTarget? = prefs.getString("target_$appWidgetId", null)?.let(::widgetTargetFromJson)

    fun setTarget(appWidgetId: Int, target: WidgetTarget) {
        prefs.edit {
            putString("target_$appWidgetId", target.toJson())
            // A new target must not show the previous one's cards while loading.
            remove("content_$appWidgetId")
            remove("error_$appWidgetId")
        }
    }

    fun content(appWidgetId: Int): WidgetContent? = prefs.getString("content_$appWidgetId", null)?.let(::widgetContentFromJson)

    fun setContent(appWidgetId: Int, content: WidgetContent) {
        prefs.edit { putString("content_$appWidgetId", content.toJson()) }
    }

    fun error(appWidgetId: Int): String? = prefs.getString("error_$appWidgetId", null)

    fun setError(appWidgetId: Int, message: String?) {
        prefs.edit { if (message == null) remove("error_$appWidgetId") else putString("error_$appWidgetId", message) }
    }

    fun remove(appWidgetId: Int) {
        prefs.edit {
            remove("target_$appWidgetId")
            remove("content_$appWidgetId")
            remove("error_$appWidgetId")
        }
    }
}
