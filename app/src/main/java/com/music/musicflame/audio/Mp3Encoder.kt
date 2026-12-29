package com.music.musicflame.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder

/**
 * Convierte un archivo de audio (M4A de YouTube, también fragmentado) a MP3: decodifica con MediaCodec y
 * codifica con LAME (LGPL, libmfmp3.so). Bloqueante: llamar fuera del hilo principal.
 */
object Mp3Encoder {
    private const val TIMEOUT_US = 10_000L
    private const val CHUNK_FRAMES = 4096
    private const val MAX_STALLS = 1000 // ~10 s sin que el códec avance

    init { System.loadLibrary("mfmp3") }

    private external fun nativeInit(sampleRate: Int, channels: Int, kbps: Int): Long
    private external fun nativeEncode(handle: Long, pcm: ShortArray, frames: Int, out: ByteArray): Int
    private external fun nativeFlush(handle: Long, out: ByteArray): Int
    private external fun nativeInfoFrame(handle: Long, out: ByteArray): Int
    private external fun nativeClose(handle: Long)

    fun convert(src: File, dst: File, kbps: Int = 192, onProgress: (Float) -> Unit = {}) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var lame = 0L
        try {
            extractor.setDataSource(src.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IllegalStateException("El archivo no tiene audio")
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            val durationUs =
                if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L

            val decoder = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)) { "format.getString es null" })
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            // HE-AAC puede duplicar la frecuencia: vale la del formato de SALIDA.
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val info = MediaCodec.BufferInfo()
            val pcm = ShortArray(CHUNK_FRAMES * 2)
            val mp3 = ByteArray(CHUNK_FRAMES * 5 / 4 + 7200) // tamaño que pide LAME
            var inputDone = false
            var outputDone = false
            var stalls = 0

            dst.outputStream().buffered().use { out ->
                while (!outputDone) {
                    if (!inputDone) {
                        val i = decoder.dequeueInputBuffer(TIMEOUT_US)
                        if (i >= 0) {
                            val size = extractor.readSampleData(requireNotNull(decoder.getInputBuffer(i)) { "decoder.getInputBuffer es null" }, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val o = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = decoder.outputFormat
                        val newRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        val newChannels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        check(lame == 0L || (newRate == rate && newChannels == channels)) { "El audio cambió de formato" }
                        check(
                            !f.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                                f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT
                        ) { "Formato PCM no soportado" }
                        rate = newRate
                        channels = newChannels
                    } else if (o >= 0) {
                        stalls = 0
                        if (info.size > 0) {
                            if (lame == 0L) {
                                check(channels in 1..2) { "Canales no soportados: $channels" }
                                lame = nativeInit(rate, channels, kbps)
                                check(lame != 0L) { "No se pudo iniciar el codificador MP3" }
                            }
                            val bytes = requireNotNull(decoder.getOutputBuffer(o)) { "decoder.getOutputBuffer es null" }
                            bytes.position(info.offset)
                            bytes.limit(info.offset + info.size)
                            val shorts = bytes.order(ByteOrder.nativeOrder()).asShortBuffer()
                            while (shorts.remaining() >= channels) {
                                val frames = minOf(shorts.remaining() / channels, CHUNK_FRAMES)
                                shorts.get(pcm, 0, frames * channels)
                                val n = nativeEncode(lame, pcm, frames, mp3)
                                check(n >= 0) { "Error al codificar MP3 ($n)" }
                                out.write(mp3, 0, n)
                            }
                            if (durationUs > 0) onProgress((info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 1f))
                        }
                        decoder.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    } else if (inputDone) {
                        check(++stalls < MAX_STALLS) { "El decodificador dejó de responder" }
                    }
                }
                check(lame != 0L) { "El audio salió vacío" }
                val n = nativeFlush(lame, mp3)
                check(n >= 0) { "Error al cerrar el MP3 ($n)" }
                out.write(mp3, 0, n)
            }

            val header = nativeInfoFrame(lame, mp3)
            if (header > 0) RandomAccessFile(dst, "rw").use { it.write(mp3, 0, header) }
        } finally {
            if (lame != 0L) nativeClose(lame)
            try { codec?.stop() } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e) }
            codec?.release()
            extractor.release()
        }
    }
}
