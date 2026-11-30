package de.kloostech.deckboard

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import android.content.Intent
import de.kloostech.deckboard.data.AndroidAppContext
import de.kloostech.deckboard.data.OpenRequest
import de.kloostech.deckboard.data.OpenRequests
import de.kloostech.deckboard.data.WidgetBridge
import de.kloostech.deckboard.widget.WidgetScheduler

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is always dark-themed regardless of the system setting, so force light
        // (dark-scrim) system bar icons rather than letting enableEdgeToEdge() infer them
        // from the device's light/dark preference.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // The credential store needs the application context before the UI creates it.
        AndroidAppContext.init(this)
        openFromIntent(intent)
        // Changing the widget refresh interval in settings reschedules the background refresh straight away.
        val appContext = applicationContext
        WidgetBridge.onRefreshIntervalChanged = { if (WidgetScheduler.hasWidgets(appContext)) WidgetScheduler.schedule(appContext) }

        setContent {
            App()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFromIntent(intent)
    }

    /** Widget taps arrive as `deckboard://board/{id}` or `deckboard://board/{id}/card/{id}`. */
    private fun openFromIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "deckboard" || uri.host != "board") return
        val parts = uri.pathSegments
        val boardId = parts.getOrNull(0)?.toIntOrNull() ?: return
        val cardId = if (parts.getOrNull(1) == "card") parts.getOrNull(2)?.toIntOrNull() else null
        OpenRequests.open(OpenRequest(boardId, cardId))
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}