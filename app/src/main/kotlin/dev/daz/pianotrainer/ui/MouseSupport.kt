package dev.daz.pianotrainer.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Intercepts mouse secondary-button (right-click) presses for desktop / ChromeOS context menus.
 */
internal fun Modifier.onSecondaryClick(
    key: Any? = Unit,
    pass: PointerEventPass = PointerEventPass.Initial,
    onClick: (Offset) -> Unit,
): Modifier = pointerInput(key, pass) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(pass)
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                val change = event.changes.firstOrNull() ?: continue
                if (!change.isConsumed) {
                    val pos = change.position
                    event.changes.forEach { it.consume() }
                    onClick(pos)
                }
            }
        }
    }
}
