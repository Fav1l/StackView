package app.stackview.reader.feature.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.core.model.ShelfBook
import app.stackview.reader.core.model.ShelfKind
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ShelfFilter(val label: String, val kind: ShelfKind?) {
    ALL("全部", null),
    NOVEL("小说", ShelfKind.TEXT),
    COMIC("漫画", ShelfKind.IMAGE),
}

data class LibraryUiState(
    val loading: Boolean = true,
    val books: List<ShelfBook> = emptyList(),
    val filter: ShelfFilter = ShelfFilter.ALL,
    val importingLabel: String? = null,
    val notice: String? = null,
    val noticeIsError: Boolean = false,
    val pendingRemoval: ShelfBook? = null,
)

class LibraryViewModel(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    private var undoJob: Job? = null

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            runCatching { repo.listBooks() }
                .onSuccess { list -> _state.update { it.copy(loading = false, books = list) } }
                .onFailure { e -> _state.update { it.copy(loading = false, notice = "读取书架失败：" + (e.message ?: "未知错误"), noticeIsError = true) } }
        }
    }

    fun setFilter(filter: ShelfFilter) {
        _state.update { it.copy(filter = filter) }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null, noticeIsError = false) }
    }

    fun importTxt(uri: Uri) = runImport("正在导入小说 TXT…") { repo.importTxtUri(uri) }
    fun importComicZip(uri: Uri) = runImport("正在导入漫画压缩包…") { repo.importComicZipUri(uri) }
    fun importComicTree(uri: Uri) = runImport("正在导入漫画文件夹…") { repo.importComicTreeUri(uri) }

    private fun runImport(label: String, action: suspend () -> ShelfBook) {
        if (_state.value.importingLabel != null) {
            _state.update { it.copy(notice = "已有一个导入正在进行，请稍候", noticeIsError = false) }
            return
        }
        _state.update { it.copy(importingLabel = label, notice = null, noticeIsError = false) }
        viewModelScope.launch {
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
            runCatching { action() }
                .also {
                    running.set(false)
                    mainHandler.removeCallbacks(beat)
                    android.util.Log.i(
                        "LibraryImport",
                        "import finished label=" + label + " ok=" + it.isSuccess +
                            " tookMs=" + (System.currentTimeMillis() - t0) + " mainTicks16ms=" + ticks.get(),
                    )
                }
                .onSuccess { book ->
                    val desc = if (book.kind == ShelfKind.TEXT) ("共 " + book.chapterCount + " 章") else ("共 " + (book.pageCountTotal ?: 0L) + " 页")
                    val refreshed = runCatching { repo.listBooks() }.getOrDefault(_state.value.books)
                    _state.update {
                        it.copy(
                            books = refreshed,
                            notice = "已导入《" + book.title + "》· " + desc,
                            noticeIsError = false,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(notice = "导入失败：" + (e.message ?: "无法解析所选文件"), noticeIsError = true) }
                }
            _state.update { it.copy(importingLabel = null) }
        }
    }

    /** Zero-confirm removal with 5s undo (irreversible only after window closes). */
    fun requestRemove(book: ShelfBook) {
        viewModelScope.launch {
            commitPendingRemoval()
            undoJob?.cancel()
            _state.update { it.copy(pendingRemoval = book) }
            undoJob = viewModelScope.launch {
                delay(5000)
                commitPendingRemoval()
            }
        }
    }

    fun undoRemove() {
        undoJob?.cancel()
        _state.update { it.copy(pendingRemoval = null) }
    }

    private suspend fun commitPendingRemoval() {
        val pending = _state.value.pendingRemoval ?: return
        _state.update { it.copy(pendingRemoval = null, books = _state.value.books.filterNot { it.id == pending.id }) }
        runCatching { repo.removeBook(pending.id) }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LibraryViewModel(repo) as T
    }
}
