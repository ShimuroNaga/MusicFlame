package com.music.musicflame.ui.screens

import android.icu.text.CompactDecimalFormat
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import java.util.Locale

/** "3:45" o "1:02:03". */
internal fun formatVideoDuration(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Número compacto según el idioma del teléfono: "1,2 M", "845 mil", "1.2M". */
internal fun formatCompactCount(value: Long, locale: Locale = Locale.getDefault()): String =
    CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).format(value)

/** "hace 3 días" / "3 days ago", localizado por ICU (sin strings propios). */
internal fun formatTimeAgo(
    publishedMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    locale: Locale = Locale.getDefault()
): String {
    val fmt = RelativeDateTimeFormatter.getInstance(locale)
    val minutes = ((nowMillis - publishedMillis).coerceAtLeast(0L)) / 60_000L
    val hours = minutes / 60
    val days = hours / 24
    fun ago(n: Long, unit: RelativeUnit) = fmt.format(n.coerceAtLeast(1L).toDouble(), Direction.LAST, unit)
    return when {
        minutes < 60 -> ago(minutes, RelativeUnit.MINUTES)
        hours < 24 -> ago(hours, RelativeUnit.HOURS)
        days < 7 -> ago(days, RelativeUnit.DAYS)
        days < 30 -> ago(days / 7, RelativeUnit.WEEKS)
        days < 365 -> ago(days / 30, RelativeUnit.MONTHS)
        else -> ago(days / 365, RelativeUnit.YEARS)
    }
}
