package com.music.musicflame.ui.palette

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Matemática de color SIN dependencias (ni Compose ni Android): trabaja con enteros ARGB.
 *
 * Se usa CIE L*a*b* / LCh (D65) como aproximación de HCT de Material 3: el "tono" (tone) es
 * exactamente L*, que es lo que usa HCT, así que los tonos 40/80/90... de la guía de Material
 * dan la misma luminosidad. El matiz y el croma difieren un poco de CAM16, pero visualmente
 * es muy cercano y evita añadir material-color-utilities / material-kolor al proyecto.
 *
 * Al ser puro Kotlin lo pueden usar tanto Theme.kt como los widgets (RemoteViews) y los tests JVM.
 */
internal object ColorMath {

    // ---- sRGB <-> RGB lineal ----
    private fun toLinear(c: Double): Double = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun fromLinear(c: Double): Double =
        if (c <= 0.0031308) c * 12.92 else 1.055 * c.pow(1.0 / 2.4) - 0.055

    private const val XN = 0.95047
    private const val YN = 1.0
    private const val ZN = 1.08883
    private const val EPS = 0.008856
    private const val KAPPA_INV = 7.787

    private fun f(t: Double): Double = if (t > EPS) cbrt(t) else KAPPA_INV * t + 16.0 / 116.0
    private fun fInv(t: Double): Double {
        val t3 = t * t * t
        return if (t3 > EPS) t3 else (t - 16.0 / 116.0) / KAPPA_INV
    }

    fun red(argb: Int) = (argb shr 16) and 0xFF
    fun green(argb: Int) = (argb shr 8) and 0xFF
    fun blue(argb: Int) = argb and 0xFF
    fun alpha(argb: Int) = (argb ushr 24) and 0xFF
    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Devuelve el mismo color pero con la opacidad indicada (0..255). */
    fun withAlpha(argb: Int, a: Int): Int = (argb and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
    fun opaque(argb: Int): Int = withAlpha(argb, 255)

    /** @return [L*, a*, b*] del color (se ignora la opacidad). */
    fun toLab(argb: Int): DoubleArray {
        val r = toLinear(red(argb) / 255.0)
        val g = toLinear(green(argb) / 255.0)
        val b = toLinear(blue(argb) / 255.0)
        val x = 0.4124564 * r + 0.3575761 * g + 0.1804375 * b
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = 0.0193339 * r + 0.1191920 * g + 0.9503041 * b
        val fx = f(x / XN)
        val fy = f(y / YN)
        val fz = f(z / ZN)
        return doubleArrayOf(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }

    /** @return [L* (tono), C (croma), h (matiz en grados 0..360)] */
    fun toLch(argb: Int): DoubleArray {
        val lab = toLab(argb)
        val c = hypot(lab[1], lab[2])
        var h = Math.toDegrees(atan2(lab[2], lab[1]))
        if (h < 0) h += 360.0
        return doubleArrayOf(lab[0], c, h)
    }

    /** RGB lineal sin recortar (puede salirse de 0..1 si el color está fuera de gamut). */
    private fun labToLinear(l: Double, a: Double, b: Double): DoubleArray {
        val fy = (l + 16.0) / 116.0
        val fx = fy + a / 500.0
        val fz = fy - b / 200.0
        val x = fInv(fx) * XN
        val y = fInv(fy) * YN
        val z = fInv(fz) * ZN
        return doubleArrayOf(
            3.2404542 * x - 1.5371385 * y - 0.4985314 * z,
            -0.9692660 * x + 1.8760108 * y + 0.0415560 * z,
            0.0556434 * x - 0.2040259 * y + 1.0572252 * z
        )
    }

    private fun inGamut(rgb: DoubleArray): Boolean = rgb.all { it >= -0.0005 && it <= 1.0005 }

    private fun linearToArgb(rgb: DoubleArray): Int {
        fun ch(v: Double) = (fromLinear(v.coerceIn(0.0, 1.0)) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        return argb(255, ch(rgb[0]), ch(rgb[1]), ch(rgb[2]))
    }

    /**
     * Color con tono [tone] (L*, 0..100), croma [chroma] y matiz [hue]. Si ese croma no cabe en sRGB
     * a ese tono, se baja el croma (búsqueda binaria) conservando tono y matiz: igual que hace HCT.
     */
    fun fromTone(hue: Double, chroma: Double, tone: Double): Int {
        val l = tone.coerceIn(0.0, 100.0)
        if (l <= 0.0) return 0xFF000000.toInt()
        if (l >= 100.0) return 0xFFFFFFFF.toInt()
        val rad = Math.toRadians(hue)
        fun lab(c: Double) = labToLinear(l, c * cos(rad), c * sin(rad))
        val full = lab(chroma)
        if (chroma <= 0.0 || inGamut(full)) return linearToArgb(full)
        var lo = 0.0
        var hi = chroma
        repeat(24) {
            val mid = (lo + hi) / 2.0
            if (inGamut(lab(mid))) lo = mid else hi = mid
        }
        return linearToArgb(lab(lo))
    }

    /** Luminancia relativa WCAG (0..1). */
    fun luminance(argb: Int): Double {
        val r = toLinear(red(argb) / 255.0)
        val g = toLinear(green(argb) / 255.0)
        val b = toLinear(blue(argb) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** Relación de contraste WCAG entre dos colores (1..21). Ignora la opacidad. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Mezcla lineal en sRGB: 0f = [a], 1f = [b]. Conserva la opacidad de [a]. */
    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun m(x: Int, y: Int) = (x + (y - x) * k + 0.5f).toInt()
        return argb(alpha(a), m(red(a), red(b)), m(green(a), green(b)), m(blue(a), blue(b)))
    }

    /** true si el color es casi gris (croma muy bajo): el matiz no significa nada. */
    fun isAchromatic(argb: Int): Boolean = toLch(argb)[1] < 8.0
}
