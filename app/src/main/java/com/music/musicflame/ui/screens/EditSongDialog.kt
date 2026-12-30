package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import com.music.musicflame.R
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import com.music.musicflame.data.RealTagWriter
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.data.Song
import com.music.musicflame.data.SongCustomizationRepository
import com.music.musicflame.data.SongLibraryHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.music.musicflame.data.getDefaultAlbumArtUri
import com.music.musicflame.data.getOriginalSongMeta
import com.music.musicflame.data.getOriginalSongTitle
import com.music.musicflame.data.getOriginalSongArtist
import com.music.musicflame.data.getOriginalSongAlbum
import com.music.musicflame.ui.components.AlbumArt

/**
 * Resultado de una edición: qué canción cambió y cuáles son sus valores FINALES
 * (no deltas), para que SongsScreen pueda aplicarlos al instante sobre la lista
 * que ya tiene en memoria, sin tener que releer todo el dispositivo de nuevo.
 * null en cualquier campo significa "ese campo no cambió".
 */
data class SongEditPatch(
    val songId: Long,
    val newTitle: String? = null,
    val newCoverUri: String? = null,
    // --- NUEVO: editor de etiquetas/metadata ---
    val newArtist: String? = null,
    val newAlbum: String? = null,
    // NUEVO: título de visualización con códigos §. null = no cambió;
    // string vacío = se borró (queda sin formato); string no vacío = nuevo valor.
    val newDisplayTitleFormatted: String? = null
)

/**
 * Diálogo de "Editar carátula y nombre", accesible desde la selección múltiple
 * de canciones (menú de Opciones > Editar carátula y nombre).
 *
 * - Si se seleccionó UNA sola canción: permite cambiar su nombre, artista,
 *   álbum y carátula (imagen o GIF), con opción de restablecer cada campo a
 *   su valor original.
 * - Si se seleccionaron VARIAS: aplica la misma carátula y/o el mismo nombre
 *   de álbum a todas a la vez (para juntarlas en un solo álbum de una sola
 *   pasada). El nombre y el artista no se editan en modo por lote, porque
 *   cada canción necesita el suyo propio.
 */
@Composable
fun EditSongDialog(
    selectedSongs: List<Song>,
    customizationRepo: SongCustomizationRepository,
    settingsRepo: SettingsRepository,
    onDismiss: () -> Unit,
    onSaved: (List<SongEditPatch>) -> Unit
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Si el usuario activó el switch en Ajustes > Canciones y ya tiene el
    // permiso concedido, además de guardar la personalización en la app,
    // escribimos de verdad los tags ID3 en el archivo .mp3 en disco.
    val writeRealTags = settingsRepo.isRealTagWritingEnabled()
    val requestWriteAccess = rememberWriteAccessRequest()
    val isSingle = selectedSongs.size == 1
    val song = selectedSongs.firstOrNull()
    val existingCustomization = remember(song?.id) { song?.let { customizationRepo.getCustomization(it.id) } }

    val titleTextState = remember(song?.id) { mutableStateOf(song?.title ?: "") }
    var titleText by titleTextState
    val pickedCoverUriState = remember { mutableStateOf<String?>(null) }
    var pickedCoverUri by pickedCoverUriState
    val resetCoverState = remember { mutableStateOf<Boolean>(false) }
    var resetCover by resetCoverState
    val resetTitleState = remember { mutableStateOf(false) }
    var resetTitle by resetTitleState
    // --- NUEVO: editor de etiquetas/metadata (artista y álbum) ---
    val artistTextState = remember(song?.id) { mutableStateOf(song?.artist ?: "") }
    var artistText by artistTextState
    // En modo lote (varias canciones) el álbum arranca vacío: no asumimos que
    // todas comparten el mismo álbum de origen, y solo se aplica si el usuario
    // escribe algo explícitamente.
    val albumTextState = remember(song?.id) { mutableStateOf(if (isSingle) song?.album ?: "" else "") }
    var albumText by albumTextState
    // --- NUEVO: título de visualización con códigos § (solo visual, nunca al mp3 real) ---
    val displayTitleState = remember(song?.id) {
        mutableStateOf(existingCustomization?.displayTitleFormatted ?: "")
    }
    val displayTitleFormatted by displayTitleState
    val resetArtistState = remember { mutableStateOf(false) }
    var resetArtist by resetArtistState
    val resetAlbumState = remember { mutableStateOf(false) }
    var resetAlbum by resetAlbumState

    val pickCoverLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);}
            pickedCoverUri = it.toString()
            resetCover = false
        }
    }

    // Lo que se ve en la vista previa del diálogo
    val previewCoverUri = when {
        pickedCoverUri != null -> pickedCoverUri
        resetCover -> song?.let { getDefaultAlbumArtUri(context, it.id) }
        isSingle -> song?.albumArtUri
        else -> null
    }

    // La vista previa es una carátula "personalizada" (y no debe competir con
    // la carátula embebida del archivo) cuando el usuario acaba de elegir una
    // imagen nueva, o cuando la canción ya tenía una carátula personalizada
    // guardada y no se pidió resetearla.
    val previewIsCustomCover = pickedCoverUri != null ||
            (isSingle && !resetCover && song?.hasCustomCover == true)

    // Bug corregido: antes esta bandera no consideraba el "Subtítulo de
    // visualización" (displayTitleFormatted), así que escribir solo ahí
    // dejaba el botón stringResource(R.string.action_save) deshabilitado hasta tocar otro campo.
    val displayTitleChanged = displayTitleFormatted != (existingCustomization?.displayTitleFormatted ?: "")

    val hasChanges = pickedCoverUri != null || resetCover ||
            (isSingle && (
                    resetTitle || (titleText.isNotBlank() && titleText != song?.title) ||
                            resetArtist || (artistText.isNotBlank() && artistText != song?.artist) ||
                            resetAlbum || (albumText.isNotBlank() && albumText != song?.album) ||
                            displayTitleChanged
                    )) ||
            (!isSingle && albumText.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isSingle) stringResource(R.string.es_edit_tags_cover)
                else stringResource(R.string.es_edit_cover_n, selectedSongs.size)
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                AlbumArt(previewCoverUri, 96.dp, 14.dp, filePath = song?.path, isCustomCover = previewIsCustomCover)

                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickCoverLauncher.launch("image/*") }) {
                        Icon(Icons.Filled.Image, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.es_pick_image))
                        // Nota: las imágenes estáticas (jpg/png/webp/etc.) ahora
                        // abren el recortador antes de aplicarse; los GIF se
                        // usan directo, sin recorte, para no perder la animación.
                    }
                }

                EditSongDialogSeccion2(selectedSongs, customizationRepo, pickedCoverUriState, resetCoverState)
                Spacer(Modifier.height(8.dp))

                if (isSingle) {
                    EditSongSingleFields(
                        song, existingCustomization, titleTextState, artistTextState, albumTextState,
                        displayTitleState, resetTitleState, resetArtistState, resetAlbumState
                    )
                } else {
                    EditSongBatchFields(selectedSongs.size, albumTextState, resetAlbumState)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = hasChanges,
                onClick = {
                    scope.launch {
                        val form = EditSongForm(
                            titleText, artistText, albumText, displayTitleFormatted, displayTitleChanged,
                            pickedCoverUri, resetCover, resetTitle, resetArtist, resetAlbum
                        )
                        onSaved(
                            saveSongEdits(
                                context, composeResources, scope, selectedSongs, form,
                                customizationRepo, writeRealTags, requestWriteAccess
                            )
                        )
                    }
                }
            ) { Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

/** Valores del diálogo en el momento de pulsar Guardar. */
private data class EditSongForm(
    val titleText: String,
    val artistText: String,
    val albumText: String,
    val displayTitleFormatted: String,
    val displayTitleChanged: Boolean,
    val pickedCoverUri: String?,
    val resetCover: Boolean,
    val resetTitle: Boolean,
    val resetArtist: Boolean,
    val resetAlbum: Boolean
)

/** Guarda la edición y devuelve los cambios que la lista debe aplicar. */
private suspend fun saveSongEdits(
    context: android.content.Context,
    composeResources: android.content.res.Resources,
    scope: kotlinx.coroutines.CoroutineScope,
    selectedSongs: List<Song>,
    form: EditSongForm,
    customizationRepo: SongCustomizationRepository,
    writeRealTags: Boolean,
    requestWriteAccess: suspend (List<Uri>) -> Boolean,
): List<SongEditPatch> {
    val albumText = form.albumText
    val pickedCoverUri = form.pickedCoverUri
    val resetCover = form.resetCover
    val resetTitle = form.resetTitle
    val resetArtist = form.resetArtist
    val resetAlbum = form.resetAlbum
    val song = selectedSongs.firstOrNull()
    val isSingle = selectedSongs.size == 1
    // Consultas a MediaStore (restablecer) fuera del hilo principal; el resto del guardado
    // sigue en Main porque usa Toast y el estado de Compose.
    val sid = song?.id
    val batchIds = selectedSongs.map { it.id }
    // Un solo cursor a MediaStore para título, artista y álbum originales
    val origMeta = if ((resetTitle || resetArtist || resetAlbum) && sid != null) withContext(Dispatchers.IO) { getOriginalSongMeta(context, sid) } else null
    val origTitle = if (resetTitle) origMeta?.title else null
    val origArtist = if (resetArtist) origMeta?.artist else null
    val origAlbum = if (resetAlbum) origMeta?.album else null
    val defaultCovers: Map<Long, String?> = if (resetCover) {
        withContext(Dispatchers.IO) {
            (listOfNotNull(sid) + batchIds).distinct().associateWith { getDefaultAlbumArtUri(context, it) }
        }
    } else emptyMap()
    val patches = mutableListOf<SongEditPatch>()

    if (isSingle && song != null) {
        saveSingleSongEdit(
            context, composeResources, scope, song, form, origTitle, origArtist, origAlbum,
            defaultCovers, patches, customizationRepo, writeRealTags, requestWriteAccess
        )
    } else if (selectedSongs.isNotEmpty() && (pickedCoverUri != null || resetCover || albumText.isNotBlank())) {
        saveBatchSongEdit(
            context, composeResources, scope, selectedSongs, form,
            defaultCovers, patches, customizationRepo, writeRealTags, requestWriteAccess
        )
    }
    return patches
}

private suspend fun saveSingleSongEdit(
    context: android.content.Context,
    composeResources: android.content.res.Resources,
    scope: kotlinx.coroutines.CoroutineScope,
    song: Song,
    form: EditSongForm,
    origTitle: String?,
    origArtist: String?,
    origAlbum: String?,
    defaultCovers: Map<Long, String?>,
    patches: MutableList<SongEditPatch>,
    customizationRepo: SongCustomizationRepository,
    writeRealTags: Boolean,
    requestWriteAccess: suspend (List<Uri>) -> Boolean,
) {
    val titleText = form.titleText
    val artistText = form.artistText
    val albumText = form.albumText
    val displayTitleFormatted = form.displayTitleFormatted
    val displayTitleChanged = form.displayTitleChanged
    val pickedCoverUri = form.pickedCoverUri
    val resetCover = form.resetCover
    val resetTitle = form.resetTitle
    val resetArtist = form.resetArtist
    val resetAlbum = form.resetAlbum
    // Solo mandamos cada campo si el usuario realmente lo cambió;
    // así no creamos una personalización redundante que sea igual al original.
    val newTitle = if (!resetTitle && titleText.isNotBlank() && titleText != song.title) titleText else null
    val newArtist = if (!resetArtist && artistText.isNotBlank() && artistText != song.artist) artistText else null
    val newAlbum = if (!resetAlbum && albumText.isNotBlank() && albumText != song.album) albumText else null
    customizationRepo.setCustomization(
        songId = song.id,
        title = newTitle,
        coverUri = pickedCoverUri,
        artist = newArtist,
        album = newAlbum,
        displayTitleFormatted = displayTitleFormatted.takeIf { it.isNotBlank() },
        clearDisplayTitleFormatted = displayTitleFormatted.isBlank(),
        clearTitle = resetTitle,
        clearCover = resetCover,
        clearArtist = resetArtist,
        clearAlbum = resetAlbum
    )
    // Invalida el cache compartido para que el resto de pantallas
    // (no solo esta lista, que ya se actualiza al instante vía patches)
    // vean la personalización nueva la próxima vez que la lean.
    scope.launch { SongLibraryHolder.refresh(context) }

    // --- Guardado real en el archivo (si el switch de Ajustes está activo) ---
    // Nota: solo aplica a valores NUEVOS (no a "restablecer"), y solo a .mp3;
    // ver limitaciones documentadas en RealTagWriter.
    if (writeRealTags && (newTitle != null || newArtist != null || newAlbum != null || pickedCoverUri != null)) {
        val mediaUri = RealTagWriter.mediaUriFor(song.id)
        val wroteOk = mediaUri != null &&
            RealTagWriter.isSupportedFile(song.path) &&
            requestWriteAccess(listOf(mediaUri)) &&
            withContext(Dispatchers.IO) {
                RealTagWriter.applyTags(
                    context = context,
                    uri = mediaUri,
                    path = song.path,
                    title = newTitle,
                    artist = newArtist,
                    album = newAlbum,
                    coverUri = pickedCoverUri?.let { Uri.parse(it) }
                )
            }
        if (!wroteOk) {
            Toast.makeText(
                context,
                composeResources.getString(R.string.es_write_failed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Valores FINALES a mostrar ya mismo en la lista (sin releer MediaStore):
    val finalTitle = newTitle ?: origTitle
    val finalCover = pickedCoverUri ?: defaultCovers[song.id]
    val finalArtist = newArtist ?: origArtist
    val finalAlbum = newAlbum ?: origAlbum
    // displayTitleFormatted no tiene botón de "restablecer" propio: si
    // cambió, se manda tal cual (vacío = se borró el formato).
    val finalDisplayTitleFormatted = if (displayTitleChanged) displayTitleFormatted else null
    if (finalTitle != null || finalCover != null || finalArtist != null || finalAlbum != null ||
        finalDisplayTitleFormatted != null
    ) {
        patches.add(
            SongEditPatch(
                songId = song.id,
                newTitle = finalTitle,
                newCoverUri = finalCover,
                newArtist = finalArtist,
                newAlbum = finalAlbum,
                newDisplayTitleFormatted = finalDisplayTitleFormatted
            )
        )
    }
}

private suspend fun saveBatchSongEdit(
    context: android.content.Context,
    composeResources: android.content.res.Resources,
    scope: kotlinx.coroutines.CoroutineScope,
    selectedSongs: List<Song>,
    form: EditSongForm,
    defaultCovers: Map<Long, String?>,
    patches: MutableList<SongEditPatch>,
    customizationRepo: SongCustomizationRepository,
    writeRealTags: Boolean,
    requestWriteAccess: suspend (List<Uri>) -> Boolean,
) {
    val albumText = form.albumText
    val pickedCoverUri = form.pickedCoverUri
    val resetCover = form.resetCover
    val batchAlbum = albumText.takeIf { it.isNotBlank() }

    customizationRepo.setCoverForSongs(
        songIds = selectedSongs.map { it.id },
        coverUri = pickedCoverUri,
        clearCover = resetCover
    )
    if (batchAlbum != null) {
        customizationRepo.setAlbumForSongs(
            songIds = selectedSongs.map { it.id },
            album = batchAlbum
        )
    }
    scope.launch { SongLibraryHolder.refresh(context) }
    selectedSongs.forEach { s ->
        val finalCover = pickedCoverUri ?: defaultCovers[s.id]
        if (finalCover != null || batchAlbum != null) {
            patches.add(SongEditPatch(s.id, newCoverUri = finalCover, newAlbum = batchAlbum))
        }
    }

    // --- Guardado real en el archivo, para cada canción del lote ---
    if (writeRealTags && (pickedCoverUri != null || batchAlbum != null)) {
        val coverUriParsed = pickedCoverUri?.let { Uri.parse(it) }
        var anyFailed = false
        // Solo los formatos soportados y de la biblioteca; un único diálogo del sistema para todos.
        val targets = selectedSongs.mapNotNull { s ->
            val u = RealTagWriter.mediaUriFor(s.id)
            if (u != null && RealTagWriter.isSupportedFile(s.path)) s to u else null
        }
        if (targets.isNotEmpty()) {
            if (!requestWriteAccess(targets.map { it.second })) {
                anyFailed = true // el usuario rechazó el acceso: no se escribió ninguno
            } else {
                withContext(Dispatchers.IO) {
                    targets.forEach { (s, u) ->
                        val ok = RealTagWriter.applyTags(
                            context = context,
                            uri = u,
                            path = s.path,
                            album = batchAlbum,
                            coverUri = coverUriParsed
                        )
                        if (!ok) anyFailed = true
                    }
                }
            }
        }
        if (anyFailed) {
            Toast.makeText(context, composeResources.getString(R.string.es_some_failed), Toast.LENGTH_LONG).show()
        }
    }

}

@Composable
private fun EditSongSingleFields(
    song: Song?,
    existingCustomization: com.music.musicflame.data.SongCustomization?,
    titleTextState: MutableState<String>,
    artistTextState: MutableState<String>,
    albumTextState: MutableState<String>,
    displayTitleState: MutableState<String>,
    resetTitleState: MutableState<Boolean>,
    resetArtistState: MutableState<Boolean>,
    resetAlbumState: MutableState<Boolean>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var titleText by titleTextState
    var artistText by artistTextState
    var albumText by albumTextState
    var displayTitleFormatted by displayTitleState
    var resetTitle by resetTitleState
    var resetArtist by resetArtistState
    var resetAlbum by resetAlbumState

    OutlinedTextField(
        value = titleText,
        onValueChange = { titleText = it; resetTitle = false },
        label = { Text(stringResource(R.string.es_song_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (existingCustomization?.title != null) {
        TextButton(onClick = {
            resetTitle = true
            val originalId = requireNotNull(song) { "song es null" }.id
            scope.launch { titleText = withContext(Dispatchers.IO) { getOriginalSongTitle(context, originalId) } }
        }) {
            Icon(Icons.Filled.RestartAlt, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.es_reset_name))
        }
    }

    Spacer(Modifier.height(8.dp))

    // --- NUEVO: título de visualización con códigos § (solo dentro de
    // la app, nunca se escribe al tag real del mp3 vía RealTagWriter) ---
    com.music.musicflame.ui.components.DisplayTitleField(
        value = displayTitleFormatted,
        onValueChange = { displayTitleFormatted = it },
    )

    Spacer(Modifier.height(8.dp))

    // --- NUEVO: editor de etiquetas/metadata (artista) ---
    OutlinedTextField(
        value = artistText,
        onValueChange = { artistText = it; resetArtist = false },
        label = { Text(stringResource(R.string.es_artist)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (existingCustomization?.artist != null) {
        TextButton(onClick = {
            resetArtist = true
            val originalId = requireNotNull(song) { "song es null" }.id
            scope.launch { artistText = withContext(Dispatchers.IO) { getOriginalSongArtist(context, originalId) } }
        }) {
            Icon(Icons.Filled.RestartAlt, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.es_reset_artist))
        }
    }

    Spacer(Modifier.height(8.dp))

    // --- NUEVO: editor de etiquetas/metadata (álbum) ---
    OutlinedTextField(
        value = albumText,
        onValueChange = { albumText = it; resetAlbum = false },
        label = { Text(stringResource(R.string.es_album)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (existingCustomization?.album != null) {
        TextButton(onClick = {
            resetAlbum = true
            val originalId = requireNotNull(song) { "song es null" }.id
            scope.launch { albumText = withContext(Dispatchers.IO) { getOriginalSongAlbum(context, originalId) } }
        }) {
            Icon(Icons.Filled.RestartAlt, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.es_reset_album))
        }
    }
}

/**
 * Acceso de escritura a los archivos: lo concede el usuario en un diálogo del sistema (createWriteRequest).
 * La respuesta llega por el launcher y se espera desde la corrutina de guardado.
 */
@Composable
private fun rememberWriteAccessRequest(): suspend (List<Uri>) -> Boolean {
    val context = LocalContext.current
    val writeGrant = remember { arrayOfNulls<kotlinx.coroutines.CompletableDeferred<Boolean>>(1) }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        writeGrant[0]?.complete(r.resultCode == android.app.Activity.RESULT_OK)
    }
    val requestWriteAccess: suspend (List<Uri>) -> Boolean = { uris ->
        if (uris.isEmpty()) false else {
            val d = kotlinx.coroutines.CompletableDeferred<Boolean>()
            writeGrant[0] = d
            try {
                writeLauncher.launch(
                    androidx.activity.result.IntentSenderRequest.Builder(RealTagWriter.writeRequest(context, uris)).build()
                )
                d.await()
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); false }
        }
    }
    return requestWriteAccess
}

@Composable
private fun EditSongBatchFields(
    songCount: Int,
    albumTextState: MutableState<String>,
    resetAlbumState: MutableState<Boolean>,
) {
    var albumText by albumTextState
    var resetAlbum by resetAlbumState
    EditSongDialogSeccion1()
    Spacer(Modifier.height(8.dp))

    // Álbum en lote: para juntar varias canciones (p. ej. varios
    // singles de un mismo artista) en un solo álbum de una vez,
    // en lugar de tener que editar canción por canción.
    OutlinedTextField(
        value = albumText,
        onValueChange = { albumText = it; resetAlbum = false },
        label = { Text(stringResource(R.string.es_album_n, songCount)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        text = stringResource(R.string.es_cover_all_hint, songCount),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun EditSongDialogSeccion2(
    selectedSongs: List<Song>,
    customizationRepo: SongCustomizationRepository,
    pickedCoverUriState: androidx.compose.runtime.MutableState<String?>,
    resetCoverState: androidx.compose.runtime.MutableState<Boolean>,
) {
    val song = selectedSongs.firstOrNull()
    val existingCustomization = remember(song?.id) { song?.let { customizationRepo.getCustomization(it.id) } }
    val hadCustomCover = existingCustomization?.coverUri != null
    var pickedCoverUri by pickedCoverUriState
    var resetCover by resetCoverState
    val isSingle = selectedSongs.size == 1
    if (hadCustomCover || pickedCoverUri != null) {
        TextButton(onClick = {
            pickedCoverUri = null
            resetCover = true
        }) {
            Icon(Icons.Filled.RestartAlt, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (isSingle) stringResource(R.string.es_reset_cover) else stringResource(R.string.es_remove_custom_cover_all))
        }
    }

}

@Composable
private fun EditSongDialogSeccion1(
) {
    Text(
        text = stringResource(R.string.es_single_only),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 4.dp)
    )

}