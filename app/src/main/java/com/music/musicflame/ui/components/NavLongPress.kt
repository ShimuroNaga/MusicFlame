package com.music.musicflame.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Detecta una pulsación larga SIN competir con el clic del hijo (p. ej. NavigationBarItem, que no
 * expone onLongClick). Observa en la fase Initial; si se cumple el tiempo de pulsación larga sin
 * mover el dedo, llama a [onLongPress] y consume el resto del gesto para que el ítem no navegue al soltar.
 */
@Composable
fun Modifier.longPressPassive(onLongPress: () -> Unit): Modifier {
    val callback = rememberUpdatedState(onLongPress)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val slop = viewConfiguration.touchSlop
            val endedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var tracking = true
                while (tracking) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed ||
                        (change.position - down.position).getDistance() > slop
                    ) tracking = false
                }
                true
            }
            if (endedEarly == null) {
                callback.value.invoke()
                var held = true
                while (held) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    held = event.changes.any { it.pressed }
                }
            }
        }
    }
}
