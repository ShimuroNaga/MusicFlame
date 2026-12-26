package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.musicflame.R

/** Botón pequeño del buscador de YouTube / YouTube Music que abre las opciones de descarga. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YoutubeOptionsButton(tint: Color) {
    var open by remember { mutableStateOf(false) }

    IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Filled.Tune, stringResource(R.string.section_youtube), modifier = Modifier.size(20.dp), tint = tint)
    }

    if (open) {
        val scheme = MaterialTheme.colorScheme
        val style = SettingsStyle(
            highEmphasis = scheme.onSurface,
            mediumEmphasis = scheme.onSurfaceVariant,
            trailingColor = scheme.primary,
            listItemColors = ListItemDefaults.colors(containerColor = Color.Transparent),
            dividerColor = scheme.outlineVariant,
            groupColor = scheme.surfaceContainerHigh,
            translucent = false
        )
        ModalBottomSheet(onDismissRequest = { open = false }) {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                settingsYoutubeSection(style)
            }
        }
    }
}
