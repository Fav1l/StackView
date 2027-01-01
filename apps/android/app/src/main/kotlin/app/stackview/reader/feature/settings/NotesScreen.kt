package app.stackview.reader.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.kit.SvHairline
import app.stackview.reader.ui.kit.SvStatePane
import app.stackview.reader.ui.kit.SvSubpageHeader
import app.stackview.reader.ui.theme.SvTokens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class NoteBook(val key: String, val title: String, val count: Int)

data class NoteItem(
    val id: String,
    val kind: String,
    val chapterIndex: Int,
    val quote: String,
    val thought: String,
)

data class NotesUiState(
    val loading: Boolean = true,
    val books: List<NoteBook> = emptyList(),
    val selectedKey: String? = null,
    val selectedTitle: String = "",
    val items: List<NoteItem> = emptyList(),
    val itemsLoading: Boolean = false,
)

class NotesViewModel(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(NotesUiState())
    val state: StateFlow<NotesUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val o = runCatching { repo.platformVerb("highlight.books") }.getOrNull()
            val arr = o?.optJSONArray("books")
            val books = buildList {
                for (i in 0 until (arr?.length() ?: 0)) {
                    val b = arr!!.optJSONObject(i) ?: continue
                    val key = b.optString("book_key")
                    val title = b.optString("title").ifBlank { "未命名书籍" }
                    if (key.isNotBlank()) add(NoteBook(key, title, b.optInt("count")))
                }
            }
            _state.update { it.copy(loading = false, books = books) }
        }
    }

    fun open(book: NoteBook) {
        _state.update { it.copy(selectedKey = book.key, selectedTitle = book.title, itemsLoading = true, items = emptyList()) }
        viewModelScope.launch {
            val o = runCatching {
                repo.platformVerb("highlight.list", JSONObject().put("book_key", book.key))
            }.getOrNull()
            val arr = o?.optJSONArray("items")
            val list = buildList {
                for (i in 0 until (arr?.length() ?: 0)) {
                    val h = arr!!.optJSONObject(i) ?: continue
                    add(
                        NoteItem(
                            id = h.optString("id"),
                            kind = h.optString("kind"),
                            chapterIndex = h.optInt("chapter_index"),
                            quote = h.optString("quote"),
                            thought = h.optString("thought"),
                        ),
                    )
                }
            }
            if (_state.value.selectedKey == book.key) {
                _state.update { it.copy(itemsLoading = false, items = list) }
            }
        }
    }

    /**
     * 删除一条划线 / 想法。
     *
     * Rust 侧 `highlight.delete` 早就存在，但此前整个 UI 没有任何调用点——
     * 「笔记」只能越积越多，用户在阅读器里划错一笔也无法撤销。这里补上唯一的删除入口。
     */
    fun delete(item: NoteItem) {
        val id = item.id
        if (id.isBlank()) return
        // 先本地摘除，失败再回滚，避免点完没反应的观感。
        val before = _state.value.items
        _state.update { it.copy(items = it.items.filterNot { x -> x.id == id }) }
        viewModelScope.launch {
            val ok = runCatching {
                repo.platformVerb("highlight.delete", JSONObject().put("id", id))
            }.getOrNull()?.optBoolean("deleted") == true
            if (!ok) {
                _state.update { it.copy(items = before) }
                return@launch
            }
            // 本书条数变了，顺手刷一次书列表的计数。
            val o = runCatching { repo.platformVerb("highlight.books") }.getOrNull()
            val arr = o?.optJSONArray("books")
            val books = buildList {
                for (i in 0 until (arr?.length() ?: 0)) {
                    val b = arr!!.optJSONObject(i) ?: continue
                    val key = b.optString("book_key")
                    if (key.isNotBlank()) {
                        add(NoteBook(key, b.optString("title").ifBlank { "未命名书籍" }, b.optInt("count")))
                    }
                }
            }
            _state.update { it.copy(books = books) }
        }
    }

    fun close() {
        _state.update { it.copy(selectedKey = null, selectedTitle = "", items = emptyList(), itemsLoading = false) }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = NotesViewModel(repo) as T
    }
}

@Composable
fun NotesScreen(repo: LibraryRepository, onBack: () -> Unit) {
    val vm: NotesViewModel = viewModel(factory = NotesViewModel.Factory(repo))
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load() }

    Column(
        Modifier
            .fillMaxSize()
            .background(SvTokens.Colors.Canvas)
            .statusBarsPadding(),
    ) {
        SvSubpageHeader(
            title = state.selectedKey?.let { state.selectedTitle } ?: "笔记",
            onBack = { if (state.selectedKey != null) vm.close() else onBack() },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            if (state.selectedKey == null) {
                if (state.loading) {
                    item(key = "loading", contentType = "state") {
                        SvStatePane(title = "正在翻笔记", message = "划线与想法马上就好。", mark = false, busy = true)
                    }
                } else if (state.books.isEmpty()) {
                    item(key = "empty", contentType = "state") {
                        SvStatePane(
                            title = "还没有划线和想法",
                            message = "阅读时长按正文选中句子，就可以划线或写下想法。这里会按书收好。",
                        )
                    }
                } else {
                    item(key = "section", contentType = "header") {
                        Text(
                            "按书聚合 · ${state.books.size} 本",
                            color = SvTokens.Colors.Muted,
                            fontSize = SvTokens.Type.MetaSize,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = SvTokens.Size.Gutter, vertical = 8.dp),
                        )
                    }
                    items(state.books, key = { it.key }, contentType = { "note-book" }) { book ->
                        NoteBookRow(book, onClick = { vm.open(book) })
                    }
                }
            } else {
                if (state.itemsLoading) {
                    item(key = "items-loading", contentType = "state") {
                        SvStatePane(title = "正在整理这本书的划线", message = "", mark = false, busy = true)
                    }
                } else if (state.items.isEmpty()) {
                    item(key = "items-empty", contentType = "state") {
                        SvStatePane(
                            title = "这本书还没有笔记",
                            message = "回到阅读页，长按正文即可添加第一处划线或想法。",
                            secondaryLabel = "返回笔记列表",
                            onSecondary = { vm.close() },
                        )
                    }
                } else {
                    items(state.items, key = { it.id }, contentType = { "note-item" }) { item ->
                        NoteCard(item, onDelete = { vm.delete(item) })
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteBookRow(book: NoteBook, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = SvTokens.Size.Gutter)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SvTokens.Radius.Sm))
                .accessibleClick(label = "打开《${book.title}》的笔记，共 ${book.count} 条", onClick = onClick)
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    book.title,
                    color = SvTokens.Colors.Ink,
                    fontSize = SvTokens.Type.ItemTitleSize,
                    lineHeight = SvTokens.Type.ItemTitleLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "划线 / 想法 ${book.count} 条",
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                )
            }
            Text(
                book.count.toString().padStart(2, '0'),
                color = SvTokens.Colors.AccentText,
                fontSize = SvTokens.Type.SectionTitleSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            Text("›", color = SvTokens.Colors.Muted, fontSize = 20.sp)
        }
        SvHairline()
    }
}

@Composable
private fun NoteCard(item: NoteItem, onDelete: () -> Unit) {
    val isThought = item.kind == "thought"
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SvTokens.Size.Gutter, vertical = 6.dp)
            .clip(RoundedCornerShape(SvTokens.Radius.Md))
            .background(SvTokens.Colors.Surface)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (isThought) "想法" else "划线") + " · 第 ${item.chapterIndex + 1} 章",
                color = SvTokens.Colors.AccentText,
                fontSize = SvTokens.Type.LabelSize,
                lineHeight = SvTokens.Type.LabelLine,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                "删除",
                color = SvTokens.Colors.Muted,
                fontSize = SvTokens.Type.MetaSize,
                modifier = Modifier
                    .clip(RoundedCornerShape(SvTokens.Radius.Sm))
                    .accessibleClick(label = "删除这条${
                        if (isThought) "想法" else "划线"
                    }", onClick = onDelete)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            item.quote.ifBlank { "（无摘录）" },
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.BodyStrongSize,
            lineHeight = SvTokens.Type.BodyStrongLine,
        )
        if (isThought && item.thought.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            SvHairline()
            Spacer(Modifier.height(8.dp))
            Text(
                item.thought,
                color = SvTokens.Colors.Muted,
                fontSize = SvTokens.Type.BodySize,
                lineHeight = SvTokens.Type.BodyLine,
            )
        }
    }
}
