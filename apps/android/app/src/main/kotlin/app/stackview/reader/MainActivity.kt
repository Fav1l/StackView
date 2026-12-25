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
    // Activity-level key hooks (not ComponentActivity.dispatchKeyEvent, which androidx restricts
    // to its own library group): reader pages turn on volume keys only when a handler is registered.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (VolumeKeyTurnGate.handleDown(keyCode, event.repeatCount)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (VolumeKeyTurnGate.handleUp(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Warm Rust core + SQLite WAL on IO thread (no blocking main thread).
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { CoreBridge.init(applicationContext) }
                .onFailure { android.util.Log.e("MainActivity", "core.init failed: undefined", it) }
                .onSuccess { android.util.Log.i("MainActivity", "core.init ok from MainActivity") }
        }
        setContent {
            StackViewTheme { StackViewApp() }
        }
    }
}
