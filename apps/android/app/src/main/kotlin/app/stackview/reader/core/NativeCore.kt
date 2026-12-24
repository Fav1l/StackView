package app.stackview.reader.core

/**
 * Thin JNI façade over the Rust shared core.
 *
 * The Rust library only exposes a few stable verbs.  All calls are made from
 * a background dispatcher; no network, database or decode work may run on the
 * main thread.
 */
object NativeCore {
    init {
        System.loadLibrary("stackview_core")
    }

    external fun appId(): String

    external fun coreVersion(): String

    /** Parse a user-picked TXT in Rust; returns TxtImport JSON or {error}. */
    external fun importTxt(filename: String, bytes: ByteArray): String

    /** Safe for previews and hosts where the Android .so is not present. */
    fun linkLabel(): String = runCatching {
        "Rust 核心已连接 · v${coreVersion()} · ${appId()}"
    }.getOrElse {
        "Rust 核心未加载（仅 UI 壳）"
    }
}
