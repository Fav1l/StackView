package app.stackview.reader.core

/**
 * Thin JNI façade over the Rust shared core.
 *
 * All calls must run from a background dispatcher; no network, database or decode
 * work may run on the main thread.
 */
object NativeCore {
    init {
        System.loadLibrary("stackview_core")
    }

    external fun appId(): String

    external fun coreVersion(): String

    /** Parse a user-picked TXT in Rust; returns TxtImport JSON or {error}. */
    external fun importTxt(filename: String, bytes: ByteArray): String

    /**
     * M2 target versioned JSON command envelope:
     * request  {"v":1,"verb":"...","args":{...}}
     * response {"ok":true,"v":1,"data":...} or {"ok":false,"v":1,"error":{...}}
     */
    external fun invoke(requestJson: String): String

    fun linkLabel(): String = runCatching {
        "Rust 核心已连接 · v" + coreVersion() + " · " + appId()
    }.getOrElse {
        "Rust 核心未加载（仅 UI 壳）"
    }
}
