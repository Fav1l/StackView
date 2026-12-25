package app.stackview.reader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import app.stackview.reader.core.bridge.CoreBridge
import app.stackview.reader.core.model.ChapterContent
import app.stackview.reader.core.model.ChapterSummary
import app.stackview.reader.core.model.ProgressLocator
import app.stackview.reader.core.model.SavedProgress
import app.stackview.reader.core.model.ShelfBook
import app.stackview.reader.core.model.ShelfKind
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth for library / progress / import data on Android.
 * Persistence and parsing run in Rust SQLite; SAF streams are copied in 64KB
 * chunks on Dispatchers.IO (never loaded whole into memory).
 */
class LibraryRepository(context: Context) {
    private val appContext = context.applicationContext
    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val BUFFER_SIZE = 64 * 1024
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "bmp")
        private const val MAX_TREE_DEPTH = 4
        private const val MAX_TREE_FILES = 20000
    }

    /** M2.4：平台直连/历史等通用动词通道（IO 线程；先 ensureReady 消除启动竞态）。 */
    suspend fun platformVerb(verb: String, args: JSONObject = JSONObject()): JSONObject =
        withContext(Dispatchers.IO) {
            runCatching { CoreBridge.ensureReady(appContext) }
                .onFailure { android.util.Log.e("Discovery", "ensureReady failed: ${it.message}", it) }
            CoreBridge.call(verb, args)
        }

    private suspend fun bridge(verb: String, args: JSONObject = JSONObject()): JSONObject {
        CoreBridge.ensureReady(appContext)
        return CoreBridge.call(verb, args)
    }
    suspend fun listBooks(kind: ShelfKind? = null): List<ShelfBook> = withContext(Dispatchers.IO) {
        val args = JSONObject()
        if (kind != null) args.put("kind", kind.wire)
        val data = bridge("library.list", args)
        val progressMap = data.optJSONObject("progress")
        val arr = data.optJSONArray("books") ?: JSONArray()
        val out = ArrayList<ShelfBook>(arr.length())
        for (i in 0 until arr.length()) {
            out.add(ShelfBook.fromJson(arr.getJSONObject(i), progressMap))
        }
        out
    }

    suspend fun getBook(bookId: String): ShelfBook? = withContext(Dispatchers.IO) {
        val data = bridge("library.get", JSONObject().put("book_id", bookId))
        if (data.isNull("book")) null else ShelfBook.fromJson(data.getJSONObject("book"))
    }

    suspend fun listChapters(bookId: String): List<ChapterSummary> = withContext(Dispatchers.IO) {
        val arr = bridge("library.chapters", JSONObject().put("book_id", bookId)).optJSONArray("chapters") ?: JSONArray()
        val out = ArrayList<ChapterSummary>(arr.length())
        for (i in 0 until arr.length()) out.add(ChapterSummary.fromJson(arr.getJSONObject(i)))
        out
    }

    suspend fun getChapter(bookId: String, index: Int, includeText: Boolean = false): ChapterContent? = withContext(Dispatchers.IO) {
        val args = JSONObject().put("book_id", bookId).put("chapter_index", index).put("include_text", includeText)
        ChapterContent.fromJson(bridge("library.chapter", args).optJSONObject("chapter"))
    }

    suspend fun getProgress(bookId: String): SavedProgress? = withContext(Dispatchers.IO) {
        SavedProgress.fromJson(bridge("progress.get", JSONObject().put("book_id", bookId)).optJSONObject("progress"))
    }

    suspend fun saveTextProgress(bookId: String, chapterIndex: Int, charOffset: Int) = withContext(Dispatchers.IO) {
        val loc = ProgressLocator.CharOffset(charOffset.coerceAtLeast(0))
        bridge("progress.save", JSONObject()
            .put("book_id", bookId)
            .put("chapter_index", chapterIndex)
            .put("locator", loc.toJson()))
        Unit
    }

    suspend fun saveComicProgress(bookId: String, chapterIndex: Int, pageIndex: Int, ratio: Float) = withContext(Dispatchers.IO) {
        val loc = ProgressLocator.PageOffset(pageIndex.coerceAtLeast(0), ratio.coerceIn(0f, 1f))
        bridge("progress.save", JSONObject()
            .put("book_id", bookId)
            .put("chapter_index", chapterIndex)
            .put("locator", loc.toJson()))
        Unit
    }

    /** Non-blocking final progress flush on repository-owned IO scope (survives ViewModel clear). */
    fun flushComicProgress(bookId: String, chapterIndex: Int, pageIndex: Int, ratio: Float) {
        flushScope.launch {
            runCatching { saveComicProgress(bookId, chapterIndex, pageIndex, ratio) }
        }
    }

    fun flushTextProgress(bookId: String, chapterIndex: Int, charOffset: Int) {
        flushScope.launch {
            runCatching { saveTextProgress(bookId, chapterIndex, charOffset) }
        }
    }

    suspend fun removeBook(bookId: String): Boolean = withContext(Dispatchers.IO) {
        bridge("library.remove", JSONObject().put("book_id", bookId)).optBoolean("removed", false)
    }

    suspend fun getSettingString(key: String): String? = withContext(Dispatchers.IO) {
        val data = bridge("settings.get", JSONObject().put("key", key))
        val v = data.opt("value")
        if (v == null || v == JSONObject.NULL) null else v.toString()
    }

    suspend fun listBookmarks(bookId: String): List<BookmarkItem> = withContext(Dispatchers.IO) {
        val arr = bridge("bookmark.list", JSONObject().put("book_id", bookId)).optJSONArray("bookmarks") ?: JSONArray()
        val out = ArrayList<BookmarkItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(BookmarkItem(
                id = o.getString("id"),
                chapterIndex = o.getInt("chapter_index"),
                locator = ProgressLocator.fromJson(o.getJSONObject("locator")),
                label = o.optString("label", ""),
                createdAtMs = o.optLong("created_at_ms", 0L),
            ))
        }
        out
    }

    /** M2.3: comic page bookmark = kernel bookmark with a PageOffset locator. */
    suspend fun addComicBookmark(
        bookId: String,
        chapterIndex: Int,
        pageIndex: Int,
        ratio: Float,
        label: String,
    ): BookmarkItem = addBookmark(
        bookId,
        chapterIndex,
        ProgressLocator.PageOffset(pageIndex = pageIndex, ratio = ratio),
        label,
    )
    suspend fun addBookmark(bookId: String, chapterIndex: Int, locator: ProgressLocator, label: String): BookmarkItem = withContext(Dispatchers.IO) {
        val o = bridge("bookmark.save", JSONObject()
            .put("book_id", bookId)
            .put("chapter_index", chapterIndex)
            .put("locator", locator.toJson())
            .put("label", label)
        ).getJSONObject("bookmark")
        BookmarkItem(
            id = o.getString("id"),
            chapterIndex = o.getInt("chapter_index"),
            locator = ProgressLocator.fromJson(o.getJSONObject("locator")),
            label = o.optString("label", label),
            createdAtMs = o.optLong("created_at_ms", System.currentTimeMillis()),
        )
    }

    suspend fun deleteBookmark(id: String): Boolean = withContext(Dispatchers.IO) {
        bridge("bookmark.delete", JSONObject().put("id", id)).optBoolean("deleted", false)
    }

    fun flushSetting(key: String, value: String) {
        flushScope.launch { runCatching { setSettingString(key, value) } }
    }

    suspend fun setSettingString(key: String, value: String) = withContext(Dispatchers.IO) {
        bridge("settings.set", JSONObject().put("key", key).put("value", value))
        Unit
    }



    // ---------------- Shell P0 (M2.3): 我的页真实能力 ----------------

    /** Kernel health snapshot (schema version + per-kind book counts). */
    suspend fun coreHealth(): JSONObject? = withContext(Dispatchers.IO) {
        runCatching { bridge("core.health", JSONObject()) }.getOrNull()
    }

    /** Clear the可再生 cache region only; user library / progress / imported assets untouched. */
    suspend fun clearCacheOnly(): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        runCatching {
            val o = bridge("cache.clear", JSONObject())
            Pair(o.optInt("cleared_manifest_rows", 0), o.optInt("cleared_image_index_rows", 0))
        }.getOrNull()
    }
    // ---------------- Per-book style override (M2.3, kernel book_style verbs) ----------------

    /** Book-level style override; null when the book uses the global default. */
    suspend fun getBookStyleJson(bookId: String): String? = withContext(Dispatchers.IO) {
        val data = bridge("book_style.get", JSONObject().put("book_id", bookId))
        if (data.isNull("style") || data.optJSONObject("style") == null) null
        else data.getJSONObject("style").toString()
    }

    suspend fun saveBookStyleJson(bookId: String, styleJson: String) = withContext(Dispatchers.IO) {
        bridge(
            "book_style.set",
            JSONObject().put("book_id", bookId).put("style", JSONObject(styleJson)),
        )
        Unit
    }

    suspend fun clearBookStyle(bookId: String) = withContext(Dispatchers.IO) {
        bridge("book_style.clear", JSONObject().put("book_id", bookId))
        Unit
    }
    // ---------------- Local imports (streaming, user originals untouched) ----------------

    suspend fun importTxtUri(uri: Uri): ShelfBook = withContext(Dispatchers.IO) {
        val name = queryDisplayName(uri) ?: "导入小说.txt"
        val tempDir = File(appContext.cacheDir, "import-stream").apply { mkdirs() }
        val tmp = File(tempDir, "txt-" + System.nanoTime() + ".txt")
        try {
            val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("无法读取所选文件")
            input.use { ins -> tmp.outputStream().use { outs -> ins.copyTo(outs, BUFFER_SIZE) } }
            importTxtPath(tmp.absolutePath, name, uri.toString())
        } finally {
            if (tmp.exists()) tmp.delete()
            if (tempDir.listFiles()?.isEmpty() != false) tempDir.delete()
        }
    }

    suspend fun importTxtPath(path: String, displayName: String? = null, sourceKey: String? = null): ShelfBook = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.isFile) throw IOException("文件不存在：" + path)
        val fname = displayName ?: file.name
        val args = JSONObject()
            .put("path", file.absolutePath)
            .put("filename", fname)
            .put("source_key", sourceKey ?: file.canonicalPath)
        ShelfBook.fromJson(bridge("import.txt", args).getJSONObject("book"))
    }

    suspend fun importComicZipUri(uri: Uri): ShelfBook = withContext(Dispatchers.IO) {
        val name = queryDisplayName(uri) ?: "本地漫画.cbz"
        val stem = name.substringBeforeLast('.', name)
        val tempDir = File(appContext.cacheDir, "import-stream").apply { mkdirs() }
        val tmp = File(tempDir, "cbz-" + System.nanoTime() + ".cbz")
        try {
            val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("无法读取所选漫画包")
            input.use { ins -> tmp.outputStream().use { outs -> ins.copyTo(outs, BUFFER_SIZE) } }
            val args = JSONObject()
                .put("path", tmp.absolutePath)
                .put("title", stem)
                .put("source_key", uri.toString())
            ShelfBook.fromJson(bridge("import.comicZip", args).getJSONObject("book"))
        } finally {
            if (tmp.exists()) tmp.delete()
            if (tempDir.listFiles()?.isEmpty() != false) tempDir.delete()
        }
    }

    suspend fun importComicZipPath(path: String, sourceKey: String? = null, titleOverride: String? = null): ShelfBook = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.isFile) throw IOException("漫画包不存在：" + path)
        val stem = titleOverride ?: file.nameWithoutExtension
        val args = JSONObject()
            .put("path", file.absolutePath)
            .put("title", stem)
            .put("source_key", sourceKey ?: file.canonicalPath)
        ShelfBook.fromJson(bridge("import.comicZip", args).getJSONObject("book"))
    }

    /** SAF folder import via DocumentsContract (no extra AndroidX dependency). */
    suspend fun importComicTreeUri(treeUri: Uri): ShelfBook = withContext(Dispatchers.IO) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootName = queryTreeDocName(DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)) ?: "本地漫画"
        val found = ArrayList<Pair<String, String>>()
        collectTreeImages(treeUri, rootDocId, "", 0, found)
        if (found.isEmpty()) throw IOException("所选文件夹里没有可识别的漫画图片（支持 jpg/png/webp/bmp）")
        if (found.size > MAX_TREE_FILES) throw IOException("文件数量超过安全上限")

        val staging = File(appContext.cacheDir, "import-staging-" + System.nanoTime())
        staging.mkdirs()
        try {
            val entries = JSONArray()
            for ((idx, pair) in found.withIndex()) {
                val (relName, docId) = pair
                val ext = relName.substringAfterLast('.', "jpg").lowercase()
                val stagedName = "f" + idx + "." + ext
                val outFile = File(staging, stagedName)
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val input = appContext.contentResolver.openInputStream(docUri)
                    ?: throw IOException("无法读取图片：" + relName)
                input.use { ins -> outFile.outputStream().use { outs -> ins.copyTo(outs, BUFFER_SIZE) } }
                entries.put(JSONObject().put("name", relName).put("file", stagedName))
            }
            val args = JSONObject()
                .put("title", rootName)
                .put("source_key", treeUri.toString())
                .put("staging_dir", staging.absolutePath)
                .put("entries", entries)
            ShelfBook.fromJson(bridge("import.stagedFiles", args).getJSONObject("book"))
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    private fun collectTreeImages(
        treeUri: Uri,
        dirDocId: String,
        prefix: String,
        depth: Int,
        out: MutableList<Pair<String, String>>,
    ) {
        if (depth > MAX_TREE_DEPTH) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol)
                val name = cursor.getString(nameCol) ?: continue
                val mime = cursor.getString(mimeCol) ?: ""
                if (name.startsWith('.')) continue
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    collectTreeImages(treeUri, docId, prefix + name + "/", depth + 1, out)
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext in IMAGE_EXTS) {
                        out.add((prefix + name) to docId)
                    }
                }
                if (out.size > MAX_TREE_FILES) throw IOException("图片数量超过安全上限")
            }
        }
    }

    private fun queryTreeDocName(docUri: Uri): String? {
        return appContext.contentResolver.query(
            docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.path?.let { File(it).name }
        return appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    }
}

data class BookmarkItem(
    val id: String,
    val chapterIndex: Int,
    val locator: ProgressLocator,
    val label: String,
    val createdAtMs: Long,
)
