package app.stackview.reader.core.input

import android.view.KeyEvent

/** Hardware volume-key turn gate for feature.* readers (no ui.prototype dependency). */
object VolumeKeyTurnGate {
    @Volatile var enabled: Boolean = false
    @Volatile var onTurn: ((Int) -> Unit)? = null

    fun handle(event: KeyEvent): Boolean {
        if (!enabled) return false
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            onTurn?.invoke(event.keyCode)
        }
        return true
    }
}
