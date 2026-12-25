package app.stackview.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.core.model.ShelfKind
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.feature.library.LibraryScreen
import app.stackview.reader.feature.library.LibraryViewModel
import app.stackview.reader.feature.reader.comic.ComicReaderScreen
import app.stackview.reader.feature.reader.comic.ComicReaderViewModel
import app.stackview.reader.feature.reader.text.TextReaderScreen
import app.stackview.reader.feature.reader.text.TextReaderViewModel
import androidx.compose.runtime.key

data class OpenReaderTarget(val bookId: String, val kind: ShelfKind)

class AppNavigationViewModel : ViewModel() {
    var openBook by mutableStateOf<OpenReaderTarget?>(null)
        private set

    fun open(target: OpenReaderTarget) { openBook = target }
    fun close() { openBook = null }
}

/**
 * Formal app shell (M2): shelf <-> novel reader / comic reader backed by Rust DB.
 * Does not reference ui.prototype.
 */
@Composable
fun StackViewApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember(context) { LibraryRepository(context.applicationContext) }
    val nav: AppNavigationViewModel = viewModel()
    val libraryVm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory(repo))

    val open = nav.openBook
    androidx.activity.compose.BackHandler(enabled = open != null) {
        libraryVm.refresh()
        nav.close()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (open == null) {
            LibraryScreen(
                viewModel = libraryVm,
                onOpenBook = { id, kind -> nav.open(OpenReaderTarget(id, kind)) },
            )
        } else {
            key(open.bookId, open.kind) {
                when (open.kind) {
                    ShelfKind.TEXT -> {
                        val vm: TextReaderViewModel = viewModel(
                            key = "text-vm-" + open.bookId,
                            factory = TextReaderViewModel.Factory(repo, open.bookId),
                        )
                        TextReaderScreen(
                            viewModel = vm,
                            onBack = {
                                vm.flushNow()
                                libraryVm.refresh()
                                nav.close()
                            },
                        )
                    }
                    ShelfKind.IMAGE -> {
                        val vm: ComicReaderViewModel = viewModel(
                            key = "comic-vm-" + open.bookId,
                            factory = ComicReaderViewModel.Factory(repo, open.bookId),
                        )
                        ComicReaderScreen(
                            viewModel = vm,
                            onBack = {
                                vm.flushNow()
                                libraryVm.refresh()
                                nav.close()
                            },
                        )
                    }
                }
            }
        }
    }
}
