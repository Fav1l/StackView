package app.stackview.reader.feature

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.core.bridge.CoreBridge
import app.stackview.reader.feature.reader.comic.ComicMode
import app.stackview.reader.feature.reader.comic.ComicReaderScreen
import app.stackview.reader.feature.reader.text.TextReaderScreen
import app.stackview.reader.feature.reader.text.TextReaderViewModel
import app.stackview.reader.feature.reader.comic.ComicReaderViewModel
import app.stackview.reader.ui.theme.StackViewTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

/**
 * Non-exported harness Activity for driving target feature.* screens via ADB
 * during M2 milestone verification (main entry stays untouched until M2 gate).
 */
class FeatureHostActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = LibraryRepository(applicationContext)
        val target = intent.getStringExtra("target") ?: "comic"
        val seedZip = intent.getStringExtra("seed_comic_zip")
        val seedTxt = intent.getStringExtra("seed_txt_file")
        val bookExtra = intent.getStringExtra("book_id")
        val modeExtra = when (intent.getStringExtra("mode")) {
            "STRIP" -> ComicMode.STRIP
            "PAGED" -> ComicMode.PAGED
            else -> null
        }

        val bookIdState = mutableStateOf<String?>(bookExtra)
        val errorState = mutableStateOf<String?>(null)

        if (seedZip != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    // Debug harness only: a cold-started FeatureHostActivity has its own process,
                    // so the Rust core must be initialised here exactly as MainActivity does.
                    CoreBridge.ensureReady(applicationContext)
                    val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                    val ticks = java.util.concurrent.atomic.AtomicInteger(0)
                    val running = java.util.concurrent.atomic.AtomicBoolean(true)
                    val beat = object : Runnable {
                        override fun run() {
                            ticks.incrementAndGet()
                            if (running.get()) mainHandler.postDelayed(this, 16L)
                        }
                    }
                    mainHandler.post(beat)
                    val t0 = System.currentTimeMillis()
                    val canonical = File(seedZip).canonicalPath
                    val book = repo.importComicZipPath(
                        path = canonical,
                        sourceKey = "testfile:" + canonical,
                        titleOverride = File(canonical).nameWithoutExtension,
                    )
                    running.set(false)
                    mainHandler.removeCallbacks(beat)
                    android.util.Log.i(
                        "FeatureHost",
                        "seed import bookId=" + book.id + " ch=" + book.chapterCount +
                            " pages=" + book.pageCountTotal + " tookMs=" + (System.currentTimeMillis() - t0) +
                            " mainTicks16ms=" + ticks.get(),
                    )
                    book.id
                }.onSuccess { id ->
                    bookIdState.value = id
                }.onFailure { e ->
                    android.util.Log.e("FeatureHost", "seed import failed", e)
                    errorState.value = e.message ?: "导入失败"
                }
            }
        }

        if (seedTxt != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    CoreBridge.ensureReady(applicationContext)
                    val canonical = File(seedTxt).canonicalPath
                    val book = repo.importTxtPath(canonical, File(canonical).nameWithoutExtension)
                    android.util.Log.i("FeatureHost", "seed txt bookId=" + book.id)
                    book.id
                }.onSuccess { id ->
                    bookIdState.value = id
                }.onFailure { e ->
                    android.util.Log.e("FeatureHost", "seed txt failed", e)
                    errorState.value = e.message ?: "导入失败"
                }
            }
        }

        setContent {
            StackViewTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    val id = bookIdState.value
                    val err = errorState.value
                    when {
                        err != null -> Text("Error: " + err, modifier = Modifier.align(Alignment.Center))
                        id == null -> Unit
                        target == "text" -> {
                            android.util.Log.i("FeatureHost", "opening book=" + id + " target=text")
                            val vm: TextReaderViewModel = viewModel(
                                key = "text-" + id,
                                factory = TextReaderViewModel.Factory(repo, id),
                            )
                            TextReaderScreen(viewModel = vm, onBack = { finish() })
                        }
                        else -> {
                            android.util.Log.i("FeatureHost", "opening book=" + id + " target=" + target + " mode=" + modeExtra)
                            val vm: ComicReaderViewModel = viewModel(
                                key = "comic-" + id + "-" + modeExtra,
                                factory = ComicReaderViewModel.Factory(repo, id, modeExtra),
                            )
                            ComicReaderScreen(viewModel = vm, onBack = { finish() })
                        }
                    }
                }
            }
        }
    }
}
