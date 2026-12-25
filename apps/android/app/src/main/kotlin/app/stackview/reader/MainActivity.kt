package app.stackview.reader

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.stackview.reader.core.bridge.CoreBridge
import app.stackview.reader.ui.prototype.PrototypeApp
import app.stackview.reader.ui.prototype.VolumeKeyGate
import app.stackview.reader.ui.theme.StackViewTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (VolumeKeyGate.handle(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // M2.0: warm up Rust core + SQLite off the main thread and verify both
        // 50/50 locator round-trips. Legacy prototype UI stays untouched until M2.1.
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val diag = CoreBridge.runDiagnostics(applicationContext)
                Log.i(
                    "StackViewCore",
                    "diagnostics ok textOffset=" + diag.textOffsetRoundTrip +
                        " comicPage=" + diag.comicPageRoundTrip +
                        " comicRatio=" + diag.comicRatioRoundTrip +
                        " shelfClean=" + diag.shelfCleanAfterCheck,
                )
            }.onFailure { e ->
                Log.e("StackViewCore", "core diagnostics failed: " + e.message, e)
            }
        }
        setContent {
            StackViewTheme { PrototypeApp() }
        }
    }
}
