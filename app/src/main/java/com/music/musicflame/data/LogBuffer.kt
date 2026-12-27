package com.music.musicflame.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tipos de registro de Ajustes > Logs. El nombre se guarda en disco: no renombrar. */
enum class LogKind { CRASH, ERROR, CAUGHT, FREEZE, BATTERY, SYSTEM }

/**
 * Una línea de Logs. Los eventos repetidos (misma [key]) NO crean líneas nuevas: suben [count]
 * y actualizan [lastTs], así el mismo error ocurrido 500 veces ocupa una sola línea.
 */
data class LogEntry(
    val key: String,
    val kind: LogKind,
    val tag: String,
    val message: String,
    val stack: String,
    val firstTs: Long,
    val lastTs: Long,
    val count: Int
)

/**
 * Lista en memoria de líneas de log, la más reciente primero, con tope de [maxEntries].
 * Sin dependencias de Android (se prueba en JVM). NO es thread-safe: AppLog la protege con un lock.
 */
class LogBuffer(private val maxEntries: Int = 200) {

    private val items = ArrayList<LogEntry>()

    /** Agrega un evento o, si la [key] ya existe, lo suma a su línea (count + 1, mensaje más reciente). */
    fun add(key: String, kind: LogKind, tag: String, message: String, stack: String, ts: Long): LogEntry {
        val i = items.indexOfFirst { it.key == key }
        val entry = if (i >= 0) {
            val old = items.removeAt(i)
            old.copy(
                message = message,
                stack = if (old.stack.isEmpty()) stack else old.stack,
                lastTs = maxOf(old.lastTs, ts),
                count = old.count + 1
            )
        } else {
            LogEntry(key, kind, tag, message, stack, ts, ts, 1)
        }
        items.add(0, entry)
        sortIfNeeded()
        trim()
        return entry
    }

    /** Camino rápido para errores repetidos: solo suma 1 a la línea existente. false si la key no existe. */
    fun bump(key: String, ts: Long): Boolean {
        val i = items.indexOfFirst { it.key == key }
        if (i < 0) return false
        val old = items.removeAt(i)
        items.add(0, old.copy(lastTs = maxOf(old.lastTs, ts), count = old.count + 1))
        sortIfNeeded()
        return true
    }

    /** Une líneas cargadas del disco (más antiguas) sin duplicar las keys que ya están en memoria. */
    fun mergeOlder(loaded: List<LogEntry>) {
        for (e in loaded) {
            if (items.none { it.key == e.key }) items.add(e)
        }
        items.sortByDescending { it.lastTs }
        trim()
    }

    fun snapshot(): List<LogEntry> = ArrayList(items)

    fun clear() = items.clear()

    private fun sortIfNeeded() {
        if (items.size > 1 && items[0].lastTs < items[1].lastTs) items.sortByDescending { it.lastTs }
    }

    private fun trim() {
        while (items.size > maxEntries) items.removeAt(items.size - 1)
    }
}

/** Quita claves, tokens y correos de cualquier texto antes de guardarlo o enviarlo. */
object LogRedactor {
    private val rules: List<Pair<Regex, String>> = listOf(
        Regex("(?i)(api[_-]?key|key|token|access_token|id_token|refresh_token|authorization|secret|password|passwd|pass)=([^&\\s\"'\u0001-\u0003]+)") to "$1=***",
        Regex("(?i)Bearer\\s+[A-Za-z0-9._\\-]+") to "Bearer ***",
        Regex("eyJ[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{5,}") to "***jwt***",
        Regex("AIza[0-9A-Za-z_\\-]{20,}") to "AIza***",
        Regex("gsk_[A-Za-z0-9]{10,}") to "gsk_***",
        Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}") to "***@***"
    )

    fun redact(text: String): String {
        var out = text
        for ((regex, replacement) in rules) out = regex.replace(out, replacement)
        return out
    }
}

/** Texto del reporte. [render] traduce los códigos: el correo va en español y la copia en el idioma de la app. */
object LogReport {

    private const val MAX_STACK_IN_REPORT = 1800

    private val SPANISH: Map<String, String> = mapOf(
        "r_none" to "Sin errores registrados.",
        "r_count" to "Registros: %1\$s tipos, %2\$s eventos (el más reciente primero)",
        "r_omitted" to "... %1\$s registros más antiguos omitidos por tamaño",
        "r_first" to "(primero: %1\$s)",
        "r_origin" to "Origen: %1\$s"
    )

    fun format(
        header: String, entries: List<LogEntry>, maxChars: Int,
        render: (String) -> String = { text -> LogText.render(text) { SPANISH[it] } }
    ): String {
        val sb = StringBuilder(header)
        sb.append("\n\n")
        if (entries.isEmpty()) {
            sb.append(render(LogText.of("r_none"))).append('\n')
            return sb.toString()
        }
        sb.append(render(LogText.of("r_count", entries.size, entries.sumOf { it.count }))).append("\n\n")
        var shown = 0
        for (e in entries) {
            val block = render(renderEntry(e))
            if (shown > 0 && sb.length + block.length > maxChars) break
            sb.append(block)
            shown++
        }
        if (shown < entries.size) {
            sb.append(render(LogText.of("r_omitted", entries.size - shown))).append('\n')
        }
        return sb.toString()
    }

    private fun renderEntry(e: LogEntry): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append('[').append(fmt.format(Date(e.lastTs))).append("] ").append(e.kind.name)
        if (e.count > 1) {
            sb.append(" x").append(e.count).append(' ').append(LogText.of("r_first", fmt.format(Date(e.firstTs))))
        }
        sb.append('\n')
        sb.append(LogText.of("r_origin", e.tag)).append('\n')
        sb.append(e.message).append('\n')
        if (e.stack.isNotBlank()) {
            val stack = if (e.stack.length > MAX_STACK_IN_REPORT) e.stack.take(MAX_STACK_IN_REPORT) + "\n    ..." else e.stack
            sb.append(stack).append('\n')
        }
        sb.append('\n')
        return sb.toString()
    }
}
