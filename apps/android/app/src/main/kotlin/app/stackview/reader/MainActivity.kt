package app.stackview.reader

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.stackview.reader.ui.prototype.PrototypeApp
import app.stackview.reader.ui.prototype.VolumeKeyGate
import app.stackview.reader.ui.theme.StackViewTheme

class MainActivity : ComponentActivity() {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (VolumeKeyGate.handle(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StackViewTheme { PrototypeApp() }
        }
    }
}
