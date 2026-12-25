package app.stackview.reader.core.bridge

import android.content.Context
import android.util.Log
import app.stackview.reader.core.NativeCore
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class CoreHealth(
    val schemaVersion: Int,
    val textBooks: Int,
    val imageBooks: Int,
    val userDbPath: String,
    val cacheDbPath: String,
)

data class BridgeDiagnostics(
    val health: CoreHealth,
    val textOffsetRoundTrip: Int,
    val comicPageRoundTrip: Int,
    val comicRatioRoundTrip: Double,
    val shelfCleanAfterCheck: Boolean,
)

/**
 * Target-architecture bridge client (M2).
 *
 * Never runs on the main thread. All SQLite, parsing and page-manifest work
 * happens in Rust behind the versioned JNI envelope.
 */
object CoreBridge {
    private const val TAG = "StackViewCore"
    private val initMutex = Mutex()
    @Volatile private var initializedForDir: String? = null

    suspend fun init(context: Context): CoreHealth {
        val dir = context.applicationContext.filesDir.absolutePath
        initMutex.withLock {
            initializedForDir?.let { cached ->
                if (cached == dir) return readHealth()
            }
            val initArgs = JSONObject().put("storage_dir", dir)
            call("core.init", initArgs)
            initializedForDir = dir
            val health = readHealth()
            Log.i(TAG, "core.init ok schema=" + health.schemaVersion + " userDb=" + health.userDbPath)
            return health
        }
    }

    suspend fun health(): CoreHealth = withContext(Dispatchers.IO) {
        val dir = initializedForDir ?: error("CoreBridge not initialized")
        if (dir.isEmpty()) error("CoreBridge not initialized")
        readHealth()
    }

    private fun readHealth(): CoreHealth {
        val data = call("core.health", JSONObject())
        val counts = data.getJSONObject("counts")
        return CoreHealth(
            schemaVersion = data.getInt("schema_version"),
            textBooks = counts.getInt("text_books"),
            imageBooks = counts.getInt("image_books"),
            userDbPath = data.getString("user_db"),
            cacheDbPath = data.getString("cache_db"),
        )
    }

    /**
     * Diagnostics round-trip on device proving both 50% tracks write and read
     * exact locators from SQLite, then clean up all test rows and assets.
     */
    suspend fun runDiagnostics(context: Context): BridgeDiagnostics = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val before = init(appContext)
        var textBookId: String? = null
        var comicBookId: String? = null
        var tmpZip: File? = null
        try {
            val txtBase64 = android.util.Base64.encodeToString(
                "第一章 桥\n灯下有人在等。\n第二章 归\n雨停在天亮以前。".toByteArray(Charsets.UTF_8),
                android.util.Base64.NO_WRAP,
            )
            val txtBook = call("import.txt", JSONObject()
                .put("filename", "core-bridge-selfcheck.txt")
                .put("bytes_base64", txtBase64))
                .getJSONObject("book")
            textBookId = txtBook.getString("id")
            call("progress.save", JSONObject()
                .put("book_id", textBookId)
                .put("chapter_index", 1)
                .put("locator", JSONObject().put("unit", "char_offset").put("char_offset", 4)))
            val textRead = call("progress.get", JSONObject().put("book_id", textBookId))
                .getJSONObject("progress").getJSONObject("locator").getInt("char_offset")

            tmpZip = File(appContext.cacheDir, "core-bridge-selfcheck.cbz")
            ZipOutputStream(tmpZip.outputStream()).use { zos ->
                for (name in listOf("1.png", "2.png")) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3))
                    zos.closeEntry()
                }
            }
            val comicBook = call("import.comicZip", JSONObject().put("path", tmpZip.absolutePath))
                .getJSONObject("book")
            comicBookId = comicBook.getString("id")
            call("progress.save", JSONObject()
                .put("book_id", comicBookId)
                .put("chapter_index", 0)
                .put("locator", JSONObject()
                    .put("unit", "page_offset")
                    .put("page_index", 1)
                    .put("page_ratio", 0.5.toDouble())))
            val comicLoc = call("progress.get", JSONObject().put("book_id", comicBookId))
                .getJSONObject("progress").getJSONObject("locator")

            val result = BridgeDiagnostics(
                health = before,
                textOffsetRoundTrip = textRead,
                comicPageRoundTrip = comicLoc.getInt("page_index"),
                comicRatioRoundTrip = comicLoc.getDouble("page_ratio"),
                shelfCleanAfterCheck = true,
            )
            call("library.remove", JSONObject().put("book_id", textBookId))
            call("library.remove", JSONObject().put("book_id", comicBookId))
            textBookId = null
            comicBookId = null
            val after = readHealth()
            val clean = after.textBooks == before.textBooks && after.imageBooks == before.imageBooks
            result.copy(health = after, shelfCleanAfterCheck = clean)
        } finally {
            textBookId?.let { id -> runCatching { call("library.remove", JSONObject().put("book_id", id)) } }
            comicBookId?.let { id -> runCatching { call("library.remove", JSONObject().put("book_id", id)) } }
            tmpZip?.let { f -> if (f.exists()) f.delete() }
        }
    }

    private fun call(verb: String, args: JSONObject): JSONObject {
        val req = JSONObject()
            .put("v", 1)
            .put("verb", verb)
            .put("args", args)
            .toString()
        val resp = JSONObject(NativeCore.invoke(req))
        if (!resp.getBoolean("ok")) {
            val err = resp.getJSONObject("error")
            throw CoreBridgeException(err.getString("code"), err.getString("message"))
        }
        return resp.getJSONObject("data")
    }
}

class CoreBridgeException(val code: String, override val message: String) : Exception(message)
