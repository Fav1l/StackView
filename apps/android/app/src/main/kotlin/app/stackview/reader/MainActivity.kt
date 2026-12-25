package app.stackview.reader

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.stackview.reader.core.bridge.CoreBridge
import app.stackview.reader.core.input.VolumeKeyTurnGate
import app.stackview.reader.ui.theme.StackViewTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (VolumeKeyTurnGate.handle(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Warm Rust core + SQLite WAL on IO thread (no blocking main thread).
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { CoreBridge.init(applicationContext) }
        }
        setContent {
            StackViewTheme { StackViewApp() }
        }
    }
}
