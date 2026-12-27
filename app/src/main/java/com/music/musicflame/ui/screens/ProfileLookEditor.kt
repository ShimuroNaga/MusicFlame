package com.music.musicflame.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.music.musicflame.R
import com.music.musicflame.data.ProfileLook
import com.music.musicflame.friends.FriendsRepository
import com.music.musicflame.together.TogetherManager
import com.music.musicflame.ui.components.NoteBubble
import com.music.musicflame.ui.components.profileRing
import com.music.musicflame.ui.icons.Icon

@Composable
internal fun ProfileLookEditor(photoUrl: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val saved = remember { ProfileLook.load(context) }
    var colors by remember { mutableStateOf(saved.colors) }
    var note by remember { mutableStateOf(saved.note) }
    // Índice del color que se está eligiendo (== colors.size para añadir uno nuevo).
    var picking by remember { mutableStateOf<Int?>(null) }
    val fallback = MaterialTheme.colorScheme.primary

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.look_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    NoteBubble(note)
                    Box(Modifier.size(96.dp)) {
                        Box(Modifier.fillMaxSize().profileRing(colors, width = 4.dp, gap = 3.dp)) {
                            if (!photoUrl.isNullOrEmpty()) {
                                AsyncImage(
                                    model = photoUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            } else {
                                Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = ProfileLook.clip(it, ProfileLook.MAX_NOTE) },
                    label = { Text(stringResource(R.string.look_note)) },
                    supportingText = { Text("${note.length}/${ProfileLook.MAX_NOTE}") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.look_ring_colors))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    colors.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Color(c))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { picking = i }
                        )
                    }
                    if (colors.size < ProfileLook.MAX_COLORS) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { picking = colors.size },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Filled.Add, stringResource(R.string.look_add_color)) }
                    }
                }
                if (colors.isNotEmpty()) {
                    TextButton(onClick = { colors = colors.dropLast(1) }) {
                        Text(stringResource(R.string.look_remove_color))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                ProfileLook.save(context, ProfileLook(colors, note))
                TogetherManager.current?.refreshLook()
                FriendsRepository.syncInBackground(context)
                onDismiss()
            }) { Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )

    picking?.let { index ->
        PaletteColorPickerDialog(
            title = stringResource(R.string.look_color_n, index + 1),
            initial = colors.getOrNull(index) ?: fallback.toArgb(),
            allowAlpha = false,
            onAuto = null,
            onConfirm = { c ->
                colors = if (index < colors.size) colors.toMutableList().also { it[index] = c } else colors + c
                picking = null
            },
            onDismiss = { picking = null }
        )
    }
}
