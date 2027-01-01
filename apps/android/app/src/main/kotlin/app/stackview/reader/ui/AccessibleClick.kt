package app.stackview.reader.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected

/**
 * One accessible node for a tap target: visible children no longer leak as
 * separate unlabeled/focusable semantics nodes, while TalkBack still gets the
 * click action, role, selected state, and a stable description.
 */
fun Modifier.accessibleClick(
    label: String,
    role: Role = Role.Button,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: () -> Unit,
): Modifier = this
    .clickable(enabled = enabled, role = role, onClick = onClick)
    .clearAndSetSemantics {
        contentDescription = label
        this.role = role
        if (selected != null) this.selected = selected
        if (!enabled) disabled()
        onClick {
            if (!enabled) return@onClick false
            onClick()
            true
        }
    }
