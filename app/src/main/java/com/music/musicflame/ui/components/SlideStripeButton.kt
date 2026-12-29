// From Uiverse.io by Mike11jr - https://uiverse.io/Mike11jr/warm-zebra-80
// MIT License, Copyright (c) Mike11jr (Mike Grün)

package com.music.musicflame.ui.components

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.tan

/**
 * Animación de Uiverse.io "warm-zebra-80" (franja deslizante) aplicada a los botones
 * NORMALES de Material 3. El aspecto en reposo NO cambia: son el mismo Button /
 * OutlinedButton de siempre (misma forma, tamaño, relleno, texto y ripple); estos
 * wrappers solo les agregan la animación:
 *  - Al TOCAR el botón (un toque basta, sin hover ni mantener pulsado): el fondo y el texto cambian de color en 0.3s y una
 *    franja inclinada 30° cruza el botón de izquierda a derecha en 0.5s (0.1s de
 *    retraso al entrar; al salir vuelve sin retraso).
 *  - Al presionar se encoge a 0.9 (con un spring, movimiento expresivo de M3E).
 *
 * Tienen los mismos parámetros que Button/OutlinedButton, así que se usan igual.
 * Tonos rojizos del tema (roles de error de Material You) en vez de azul:
 *  - la franja es error.
 *  - [SlideStripeButton]: reposo primary/onPrimary -> activo errorContainer.
 *  - [SlideStripeOutlinedButton]: reposo transparente con borde outline y texto
 *    primary -> activo relleno error/onError.
 */
@Composable
fun SlideStripeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) = SlideStripeButtonImpl(false, onClick, modifier, enabled, contentPadding, content)

@Composable
fun SlideStripeOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) = SlideStripeButtonImpl(true, onClick, modifier, enabled, contentPadding, content)

@Composable
private fun SlideStripeButtonImpl(
    outlined: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = ButtonDefaults.shape
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    // La animación se dispara con un simple TOQUE (no hace falta mantener pulsado, ni hay
    // hover): al tocar, la animación corre COMPLETA aunque el dedo se suelte al instante.
    // [trigger] sube en cada toque y reinicia la animación; [playing] la mantiene activa
    // el tiempo que dura (franja 0.1s + 0.5s, y un poco más para que el color se asiente).
    val scope = rememberCoroutineScope()
    var trigger by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            playing = true
            delay(900)
            playing = false
        }
    }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { if (it is PressInteraction.Press) trigger++ }
    }
    val active = enabled && playing

    // Al terminar el toque se ejecuta la acción del botón. Se retrasa ~300ms para que se
    // alcance a ver la animación antes de que la acción cambie de pantalla (por ejemplo
    // abrir el navegador o el selector de cuentas).
    var clickPending by remember { mutableStateOf(false) }
    val animatedOnClick: () -> Unit = {
        if (!clickPending) {
            clickPending = true
            if (!playing) trigger++ // clic sin toque (teclado/accesibilidad)
            scope.launch {
                delay(300)
                clickPending = false
                onClick()
            }
        }
    }

    // --- Colores (transition: all 0.3s) ---
    val containerTarget = when {
        !enabled -> if (outlined) Color.Transparent else scheme.onSurface.copy(alpha = 0.12f)
        outlined -> if (active) scheme.error else Color.Transparent
        else -> if (active) scheme.errorContainer else scheme.primary
    }
    val contentTarget = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.38f)
        outlined -> if (active) scheme.onError else scheme.primary
        else -> if (active) scheme.onErrorContainer else scheme.onPrimary
    }
    val colorSpec = tween<Color>(durationMillis = 300)
    val container by animateColorAsState(containerTarget, colorSpec, label = "slide_btn_container")
    val contentColor by animateColorAsState(contentTarget, colorSpec, label = "slide_btn_content")
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.onSurface.copy(alpha = 0.12f)
            active -> scheme.error
            else -> scheme.outline
        },
        animationSpec = colorSpec,
        label = "slide_btn_border"
    )
    val stripeColor = scheme.error

    // --- Franja: 0.5s, con 0.1s de retraso solo al entrar (transition-delay del :hover) ---
    val stripeProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 500, delayMillis = if (active) 100 else 0),
        label = "slide_btn_stripe"
    )

    // --- :active { transform: scale(0.9) } con spring expresivo ---
    val pressScale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.9f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "slide_btn_scale"
    )

    // El fondo animado y la franja se dibujan DETRÁS del botón real (que queda con
    // fondo transparente), recortados a su misma forma; así el texto y el ripple
    // siguen encima y el botón conserva exactamente su tamaño y forma.
    val animModifier = modifier
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .clip(shape)
        .drawBehind { drawSlideStripe(container, stripeColor, stripeProgress) }

    if (outlined) {
        OutlinedButton(
            onClick = animatedOnClick,
            modifier = animModifier,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = contentColor,
                disabledContentColor = contentColor
            ),
            border = BorderStroke(1.dp, borderColor),
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content
        )
    } else {
        Button(
            onClick = animatedOnClick,
            modifier = animModifier,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = contentColor,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = contentColor
            ),
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content
        )
    }
}


private fun DrawScope.drawSlideStripe(container: Color, stripeColor: Color, progress: Float) {
    drawRect(container)
    val p = progress
    if (p <= 0f || p >= 1f) return
    // Franja de 100dp de ancho, 120% del alto y sesgada 30° (skewX(30deg)).
    val w = 100.dp.toPx()
    val h = size.height * 1.2f
    val top = (size.height - h) / 2f
    val halfSkew = (h / 2f) * tan(Math.toRadians(30.0)).toFloat()
    // Recorre de fuera por la izquierda a fuera por la derecha del botón.
    val startX = -w - halfSkew
    val endX = size.width + halfSkew
    val x = startX + (endX - startX) * p
    val stripe = Path().apply {
        moveTo(x + halfSkew, top)
        lineTo(x + halfSkew + w, top)
        lineTo(x - halfSkew + w, top + h)
        lineTo(x - halfSkew, top + h)
        close()
    }
    drawPath(stripe, stripeColor)
}
