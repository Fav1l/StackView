package app.stackview.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.stackview.reader.ui.prototype.PrototypeApp
import app.stackview.reader.ui.theme.StackViewTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StackViewTheme { PrototypeApp() }
        }
    }
}
