package com.music.musicflame.data

import android.net.Uri
import java.io.File

/**
 * Las rutas de archivo no se pueden pasar por Uri.parse: un '#' o '?' en el nombre ("Track #01.mp3") corta la
 * ruta y la canción no abre. content://, http... se dejan como están.
 */
fun mediaUriFor(path: String): Uri = if (path.startsWith("/")) Uri.fromFile(File(path)) else Uri.parse(path)
