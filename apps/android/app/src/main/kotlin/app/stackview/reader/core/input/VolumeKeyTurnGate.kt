package app.stackview.reader.core.input

import android.view.KeyEvent

/** Hardware volume-key turn gate for feature.* readers (no ui.prototype dependency). */
object VolumeKeyTurnGate {
    @Volatile var enabled: Boolean = false
    @Volatile var onTurn: ((Int) -> Unit)? = null

    /** Consume the key-down; returns true when the volume key belongs to page turning. */
    fun handleDown(keyCode: Int, repeatCount: Int): Boolean {
        if (!enabled) return false
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (repeatCount == 0) onTurn?.invoke(keyCode)
        return true
    }

    /** Swallow the matching key-up so the system volume panel never appears mid-read. */
    fun handleUp(keyCode: Int): Boolean {
        if (!enabled) return false
        return keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
    }
}
