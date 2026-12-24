package app.mangastack.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.mangastack.reader.ui.prototype.PrototypeApp
import app.mangastack.reader.ui.theme.MangaStackTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MangaStackTheme { PrototypeApp() }
        }
    }
}
