package com.music.musicflame.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.musicflame.data.MusicPlayerManager

// Tamaño del aro del estilo "Círculo pulsante" (EqualizerStyle.PULSE_CIRCLE) cuando
// rodea al botón de Play/Pause (vista normal) o flota solo (vista de Letra). 118dp
// deja ~21dp de aire alrededor del botón real de 76dp para que el aro se note sin
// invadir los botones de Anterior/Siguiente de al lado.
internal val PULSE_CIRCLE_RING_SIZE = 118.dp

// Tamaño del área de "Ondas concéntricas" (EqualizerStyle.CONCENTRIC_RIPPLES) cuando
// vive centrada detrás del botón de Play/Pause (vista normal) o flotando sola (vista
// de Letra). Más grande que el aro de Círculo pulsante porque los anillos necesitan
// espacio real para expandirse antes de desvanecerse, no solo un borde ajustado.
internal val CONCENTRIC_RIPPLES_SIZE = 160.dp

/** Doble espejado: fila de ARRIBA, pegada al borde REAL de la pantalla (primer hijo del Box exterior). */
@Composable
internal fun BoxScope.PlayerMirroredTopRow(
    eq: PlayerEqualizerSettings,
    showLyrics: Boolean
) {
    val isMirroredStyle = eq.isMirroredStyle
    val equalizerStyle = eq.style
    val equalizerColorMode = eq.colorMode
    val equalizerCustomColorHex = eq.customColorHex
    val equalizerAdaptiveColor = eq.adaptiveColor
    val mirroredEqualizerSpectrum = eq.mirroredSpectrum
    // --- DOBLE ESPEJADO: fila de ARRIBA, pegada al borde REAL de la pantalla ---
    // Se declara ACÁ (primer hijo del Box exterior, justo después del
    // fondo) a propósito: en Compose, el primer hijo de un Box se dibuja
    // PRIMERO, o sea queda DETRÁS de los hijos siguientes. Queda encima
    // del fondo sólido (se ve) pero debajo de la carátula/letras/botones
    // (no los tapa).
    if (isMirroredStyle && mirroredEqualizerSpectrum != null) {
        // FIX (cuadro negro que tapaba la mitad derecha de la fila de arriba):
        // antes el Canvas se dimensionaba con .fillMaxWidth().fillMaxHeight(0.16f)
        // directamente sobre sí mismo, dentro del Box exterior. En ciertos casos
        // (recomposición al cambiar de canción, AnimatedContent corriendo al
        // mismo tiempo, etc.) esa resolución de medidas quedaba corta y el
        // Canvas terminaba con un ancho real menor al de la pantalla — las
        // barras se dibujan igual (matemáticamente ocupan TODO el ancho del
        // Canvas), pero como el Canvas mismo no llegaba al borde derecho, se
        // veía como un bloque negro sólido tapando esa zona.
        // Ahora: un Box exterior fija el área exacta (ancho completo, 16% del
        // alto) y el Canvas usa .matchParentSize(), que copia el tamaño YA
        // RESUELTO de ese Box en vez de resolver su propio tamaño — así queda
        // garantizado que siempre llega de punta a punta, sin importar qué esté
        // pasando alrededor. SIN zIndex a propósito: un zIndex positivo lo subía por
        // encima de TODO lo demás (incluida la pantalla de la Cola, que tiene fondo
        // opaco); sin él, el orden de declaración lo deja atrás, como la fila de abajo:
        // detrás de las letras/carátula (que se declaran después, más adelante
        // en este mismo árbol) pero por delante del fondo sólido.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                // Alto chico a propósito (16% de la pantalla COMPLETA, no solo
                // del área segura): es una franja angosta pegada arriba, no un
                // segundo protagonista — el protagonista sigue siendo la fila de
                // abajo, igual que en el resto de los estilos.
                .fillMaxHeight(0.16f)
        ) {
            EqualizerRainbowColor(
                mode = equalizerColorMode,
                customHex = equalizerCustomColorHex,
                adaptiveColor = equalizerAdaptiveColor,
                alpha = if (showLyrics) 0.28f else 0.55f
            ) { color ->
                if (equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.MIRRORED_WAVE) {
                    com.music.musicflame.ui.components.MirroredWaveTopRowCanvas(
                        spectrum = mirroredEqualizerSpectrum,
                        color = color,
                        modifier = Modifier
                            .matchParentSize()
                            .padding(horizontal = 8.dp)
                    )
                } else {
                    com.music.musicflame.ui.components.MirroredBarsTopRowCanvas(
                        spectrum = mirroredEqualizerSpectrum,
                        color = color,
                        modifier = Modifier
                            .matchParentSize()
                            .padding(horizontal = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * Doble espejado de FULL_COVER, fila que MIRA HACIA ABAJO: la de arriba quedaba tapada por la carátula, así que
 * cuelga del borde superior del panel inferior (el de la curva, donde va el título). El panel ya recorta su
 * contenido con su forma redondeada, así que las barras/onda siguen la curva solas. La fila que mira hacia
 * arriba sigue siendo la de siempre, pegada al borde de abajo (ver PlayerEqualizerLayers).
 */
@Composable
internal fun PlayerMirroredHangingRow(
    eq: PlayerEqualizerSettings,
    modifier: Modifier = Modifier
) {
    val spectrum = eq.mirroredSpectrum
    if (!eq.isMirroredStyle || spectrum == null) return
    val isWave = eq.style == com.music.musicflame.ui.components.EqualizerStyle.MIRRORED_WAVE
    EqualizerRainbowColor(
        mode = eq.colorMode,
        customHex = eq.customColorHex,
        adaptiveColor = eq.adaptiveColor,
        alpha = 0.55f
    ) { color ->
        Box(modifier = modifier.fillMaxWidth()) {
            if (isWave) {
                com.music.musicflame.ui.components.MirroredWaveTopRowCanvas(
                    spectrum = spectrum,
                    color = color,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                com.music.musicflame.ui.components.MirroredBarsTopRowCanvas(
                    spectrum = spectrum,
                    color = color,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    }
}

/** Ecualizador de fondo, aros flotantes de la vista de Letra y degradado de difuminado. */
@Composable
internal fun BoxScope.PlayerEqualizerLayers(
    eq: PlayerEqualizerSettings,
    showLyrics: Boolean,
    isPlaying: Boolean,
    hasRecordAudioPermission: Boolean,
    playerManager: MusicPlayerManager,
    effectiveHasBg: Boolean,
    bgColor: Color
) {
    val isMirroredStyle = eq.isMirroredStyle
    val equalizerStyle = eq.style
    val equalizerColorMode = eq.colorMode
    val equalizerCustomColorHex = eq.customColorHex
    val equalizerAdaptiveColor = eq.adaptiveColor
    val mirroredEqualizerSpectrum = eq.mirroredSpectrum
    val equalizerBarCount = eq.barCount
    // --- ECUALIZADOR DE FONDO ---
    // Vive DETRÁS de todo (carátula/controles Y letra): un solo Composable
    // persistente, en vez de uno adentro de cada rama del AnimatedContent
    // de abajo. Así:
    //  - Nunca se re-crea (ni pierde su estado del Visualizer) al cambiar
    //    entre la vista normal y la Letra.
    //  - Se ve incluso mientras la Letra está abierta (más tenue, para no
    //    pelear con el texto), en vez de desaparecer.
    // Ocupa todo el ancho y se estira desde el fondo de la pantalla hacia
    // arriba, respetando ya el inset real de la barra de navegación (gestos
    // o 3 botones) porque este Box padre ya tiene .safeScreenPadding().
    // NOTA (círculo pulsante): este estilo NO se dibuja acá. A diferencia del
    // resto de los estilos (que sí funcionan bien como franja ambiental de
    // fondo), el círculo pulsante ahora se dibuja pegado al botón de
    // Play/Pause (vista normal) o flotando solo, sin botón detrás (vista de
    // Letra) — ver PULSE_CIRCLE_RING_SIZE más abajo, donde se usa.
    // NOTA (doble espejado): antes tenía su propio bloque aparte, con las
    // dos filas en cajas independientes pegadas a los bordes reales de
    // arriba y abajo de la pantalla. Se sacó ese tratamiento especial: el
    // usuario pidió que el doble espejado viva en la MISMA caja/posición
    // que el resto de los estilos (la franja de abajo, 26% de alto), así
    // que ahora pasa por acá igual que BARS/WATER_WAVE/etc. — usa
    // MirroredBarsEqualizerCanvas por dentro (ver EqualizerCanvas), que ya
    // dibuja las dos filas con su hueco en el medio dentro de una sola caja.
    if (isMirroredStyle) {
        // DOBLE ESPEJADO — fila de ABAJO: vuelve a vivir en su propia caja
        // independiente (como al principio), pero en la MISMA posición que
        // el resto de los estilos usa (26% de alto, pegada al borde de
        // abajo del área segura) — o sea, a nivel de los 3 botones de
        // control, que es "donde debe" ir. Dibuja con BarsEqualizerCanvas
        // (el mismo trazo que el estilo clásico), a partir del espectro
        // compartido calculado arriba.
        EqualizerRainbowColor(
            mode = equalizerColorMode,
            customHex = equalizerCustomColorHex,
            adaptiveColor = equalizerAdaptiveColor,
            alpha = if (showLyrics) 0.28f else 0.55f
        ) { color ->
            val bottomRowModifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.26f)
                .padding(horizontal = 8.dp)
            if (equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.MIRRORED_WAVE) {
                com.music.musicflame.ui.components.WaterWaveEqualizerCanvas(
                    spectrum = requireNotNull(mirroredEqualizerSpectrum) { "mirroredEqualizerSpectrum es null" },
                    color = color,
                    modifier = bottomRowModifier
                )
            } else {
                com.music.musicflame.ui.components.BarsEqualizerCanvas(
                    spectrum = requireNotNull(mirroredEqualizerSpectrum) { "mirroredEqualizerSpectrum es null" },
                    color = color,
                    modifier = bottomRowModifier
                )
            }
        }
    } else if (equalizerStyle != com.music.musicflame.ui.components.EqualizerStyle.PULSE_CIRCLE &&
        equalizerStyle != com.music.musicflame.ui.components.EqualizerStyle.CONCENTRIC_RIPPLES
    ) {
        EqualizerRainbowColor(
            mode = equalizerColorMode,
            customHex = equalizerCustomColorHex,
            adaptiveColor = equalizerAdaptiveColor,
            alpha = if (showLyrics) 0.28f else 0.55f
        ) { color ->
            com.music.musicflame.ui.components.GraphicEqualizer(
                style = equalizerStyle,
                audioSessionId = playerManager.audioSessionId.value,
                isPlaying = isPlaying,
                hasRecordAudioPermission = hasRecordAudioPermission,
                // Antes: opacidad completa en la vista normal, compitiendo visualmente con
                // los botones de control que quedan por encima. Bajado a 0.55 acá (y sigue
                // en 0.28 con la Letra abierta) para que se sienta "detrás", más ambiente
                // que protagonista — y sumado al degradado de abajo, que lo termina de
                // difuminar del todo justo donde arrancan los botones.
                color = color,
                // Cantidad de barras elegida en Ajustes > Apariencia (antes no se pasaba
                // este parámetro, así que el slider no tenía ningún efecto acá).
                barCount = equalizerBarCount,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // 26% del alto disponible (ya sin status bar/nav bar, por el
                    // .safeScreenPadding() del Box padre): mucho más grande que el
                    // strip fijo de 48dp de antes, pero sin tragarse el slider de
                    // arriba. Es solo un número -> fácil de subir/bajar a gusto.
                    .fillMaxHeight(0.26f)
                    // FIX (Constelación quedaba por arriba de la barra de progreso):
                    // Canvas no recorta su dibujo a los límites de su propio tamaño
                    // por default, así que un estilo con formas grandes (como
                    // Constelación, que puede extenderse bastante desde su centro)
                    // podía pintar fuera de esta franja de 26% y colarse encima del
                    // slider/controles de arriba, aunque en el orden de composición
                    // ya esté "atrás". clipToBounds() lo manda de verdad para atrás:
                    // lo que no entra en la franja simplemente no se dibuja.
                    .clipToBounds()
                    .padding(horizontal = 8.dp)
            )
        }
    }

    // --- CÍRCULO PULSANTE flotando en la vista de Letra ---
    // En la vista normal el aro se dibuja pegado al botón de Play/Pause (ver
    // más abajo, en la Row de controles). Acá, en cambio, no hay ningún botón
    // de Play/Pause (la Letra ocupa toda la pantalla), así que el aro flota
    // solo, anclado abajo al centro, para que la sensación de "el círculo
    // rodea el play/pause" se mantenga aunque el botón no esté visible.
    if (equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.PULSE_CIRCLE && showLyrics) {
        EqualizerRainbowColor(
            mode = equalizerColorMode,
            customHex = equalizerCustomColorHex,
            adaptiveColor = equalizerAdaptiveColor,
            alpha = 0.55f
        ) { color ->
            com.music.musicflame.ui.components.GraphicEqualizer(
                style = com.music.musicflame.ui.components.EqualizerStyle.PULSE_CIRCLE,
                audioSessionId = playerManager.audioSessionId.value,
                isPlaying = isPlaying,
                hasRecordAudioPermission = hasRecordAudioPermission,
                color = color,
                barCount = equalizerBarCount,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .size(PULSE_CIRCLE_RING_SIZE)
            )
        }
    }

    // --- ONDAS CONCÉNTRICAS flotando en la vista de Letra ---
    // En la vista normal, las ondas se dibujan centradas DETRÁS del botón de
    // Play/Pause (ver más abajo, en la Row de controles). Acá, en la Letra, no
    // hay ningún botón de Play/Pause visible (la Letra ocupa toda la pantalla),
    // así que las ondas flotan solas, centradas horizontalmente y ancladas
    // abajo, para que la sensación de "las ondas nacen del centro del
    // reproductor" se mantenga aunque el botón no esté a la vista.
    if (equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.CONCENTRIC_RIPPLES && showLyrics) {
        EqualizerRainbowColor(
            mode = equalizerColorMode,
            customHex = equalizerCustomColorHex,
            adaptiveColor = equalizerAdaptiveColor,
            alpha = 0.55f
        ) { color ->
            com.music.musicflame.ui.components.GraphicEqualizer(
                style = com.music.musicflame.ui.components.EqualizerStyle.CONCENTRIC_RIPPLES,
                audioSessionId = playerManager.audioSessionId.value,
                isPlaying = isPlaying,
                hasRecordAudioPermission = hasRecordAudioPermission,
                color = color,
                barCount = equalizerBarCount,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .size(CONCENTRIC_RIPPLES_SIZE)
            )
        }
    }

    // --- DEGRADADO DE DIFUMINADO (fila de abajo) ---
    // Se dibuja ENCIMA del ecualizador, ocupando la misma franja de abajo. Va de
    // "color de fondo real de la pantalla" (bgColor) arriba del todo — tapando/
    // difuminando las barras justo donde arrancan los botones de control — a
    // totalmente transparente abajo, dejando las barras bien vivas cerca del
    // borde inferior de la pantalla. Así el ecualizador se ve grande y vivo, pero
    // sin pelearle protagonismo visual a los botones que quedan por encima.
    // Con PULSE_CIRCLE no aplica (ya no hay ninguna franja de fondo ahí abajo
    // que difuminar). Con MIRRORED_BARS sí aplica ahora — ya no tiene su
    // propio bloque aparte, así que usa este mismo degradado como el resto.
    // Con imagen/GIF de fondo NO se dibuja: se veía como una franja negra detrás de
    // los botones de control. Sin fondo propio sigue igual que antes (el degradado
    // usa el color de fondo de la pantalla, así que no se nota como banda).
    if (!effectiveHasBg &&
        equalizerStyle != com.music.musicflame.ui.components.EqualizerStyle.PULSE_CIRCLE &&
        equalizerStyle != com.music.musicflame.ui.components.EqualizerStyle.CONCENTRIC_RIPPLES
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.26f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(bgColor, Color.Transparent),
                        startY = 0f,
                        endY = Float.POSITIVE_INFINITY
                    )
                )
        )
    }
}
