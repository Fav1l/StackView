package app.stackview.reader.ui.prototype

import android.view.KeyEvent

/**
 * Narrow gate so hardware volume keys can turn pages only while a reader
 * explicitly opts in. MainActivity intercepts before the system volume UI.
 */
object VolumeKeyGate {
    @Volatile var enabled: Boolean = false
    @Volatile var onTurn: ((Int) -> Unit)? = null

    fun handle(event: KeyEvent): Boolean {
        if (!enabled) return false
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            onTurn?.invoke(event.keyCode)
        }
        // Consume both down and up so the system volume HUD does not appear.
        return true
    }
}
