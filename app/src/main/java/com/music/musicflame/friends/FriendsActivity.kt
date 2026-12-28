package com.music.musicflame.friends

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseNetworkException
import com.music.musicflame.R
import com.music.musicflame.data.LanguageManager
import com.music.musicflame.data.ProfileLook
import com.music.musicflame.ui.components.NoteBubble
import com.music.musicflame.ui.components.profileRing
import com.music.musicflame.ui.theme.MusicFlameTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

class FriendsActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // Mismo tema que el resto de la app (paleta, claro/oscuro, AMOLED, tipo de letra).
            MusicFlameTheme {
                Surface(Modifier.fillMaxSize()) { FriendsScreen() }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun FriendsScreen() {
        val context = this
        val scope = rememberCoroutineScope()
        var version by remember { mutableIntStateOf(0) }
        var busy by remember { mutableStateOf(false) }
        // Borradores por amigo: viven fuera de la lista para no perderse si llega un aviso mientras escribes.
        val drafts = remember { mutableStateMapOf<String, String>() }
        var code by remember { mutableStateOf("") }

        fun launchTask(block: suspend () -> Unit) {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    block()
                } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                    val message = friendsErrorMessage(e)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
                busy = false
                version++
            }
        }

        LaunchedEffect(Unit) { launchTask { FriendsRepository.sync(context) } }

        // Si llega un aviso (solicitud nueva, amigo que cambió de canción) mientras la pantalla está abierta,
        // se redibuja sola. El scroll vive fuera de key(version) para no volver arriba en cada refresco.
        val scroll = rememberScrollState()
        DisposableEffect(Unit) {
            val prefs = context.getSharedPreferences("friends", Context.MODE_PRIVATE)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
                if (changed == "friends" || changed == "code") version++
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }

        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            FriendsRepository.setLockNotification(context, granted)
            version++
        }

        // Jalar hacia abajo = volver a bajar amigos y solicitudes del servidor.
        PullToRefreshBox(
            isRefreshing = busy,
            onRefresh = { launchTask { FriendsRepository.sync(context) } },
            modifier = Modifier.fillMaxSize().safeDrawingPadding()
        ) {
            // Leer version redibuja sin recrear los campos (así el teclado no se cierra).
            @Suppress("UNUSED_VARIABLE") val redraw = version
            val myCode = FriendsRepository.code(context)
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.friends_title), style = MaterialTheme.typography.headlineSmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

                Text(stringResource(R.string.friends_my_code))
                SelectionContainer {
                    Text(myCode.ifBlank { "…" }, style = MaterialTheme.typography.headlineMedium)
                }
                // Mismo interruptor que Ajustes > Cuenta: cambia al instante y, sin internet, se aplica al volver la conexión.
                SwitchRow(stringResource(R.string.friends_share), FriendsRepository.sharing(context)) { on ->
                    FriendsRepository.setOnline(context, on)
                    version++
                }
                SwitchRow(stringResource(R.string.friends_lock), FriendsRepository.lockNotification(context)) { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        FriendsRepository.setLockNotification(context, on)
                        version++
                    }
                }

                AvatarPicker(FriendsRepository.avatarPref(context), onPick = { kind ->
                    FriendsRepository.setAvatarPref(context, kind)
                    // Al sincronizar se publica el icono nuevo y los amigos reciben el aviso.
                    launchTask { FriendsRepository.sync(context) }
                })

                HorizontalDivider()
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(8) },
                    label = { Text(stringResource(R.string.friends_friend_code)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(enabled = code.length == 8, onClick = { launchTask { FriendsRepository.add(context, code); code = "" } }) {
                    Text(stringResource(R.string.friends_add))
                }

                FriendsRepository.friends(context).forEach { friend ->
                    key(friend.uid) {
                        FriendCard(
                            friend,
                            relation = FriendsRepository.relation(context, friend.uid),
                            draft = drafts[friend.uid] ?: friend.myNote,
                            onDraft = { drafts[friend.uid] = it },
                            onRun = { launchTask(it) }
                        )
                    }
                }

                TextButton(onClick = { launchTask { FriendsRepository.deleteMyData(context); finish() } }) {
                    Text(stringResource(R.string.friends_delete_data), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    /** Qué icono te representa en el widget de tus amigos (y en el tuyo): foto de Google, icono de En compañía o Blobatar. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun AvatarPicker(current: String, onPick: (String) -> Unit) {
        val context = this
        // Es el mismo bitmap que se pinta en el widget, así la vista previa no puede mentir.
        val preview = remember(current) { FriendAvatars.bitmapOfMine(context, 144).asImageBitmap() }
        val options = listOf(
            FriendAvatars.AUTO to R.string.friends_avatar_auto,
            FriendAvatars.GOOGLE to R.string.friends_avatar_google,
            FriendAvatars.ICON to R.string.friends_avatar_icon,
            FriendAvatars.BLOBATAR to R.string.friends_avatar_blobatar
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.friends_avatar_title), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(preview, contentDescription = null, modifier = Modifier.size(48.dp).clip(CircleShape))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (kind, label) ->
                        FilterChip(
                            selected = current == kind,
                            onClick = { onPick(kind) },
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
            }
            Text(stringResource(R.string.friends_avatar_note), style = MaterialTheme.typography.bodySmall)
        }
    }

    @Composable
    private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun FriendCard(
        friend: Friend,
        relation: FriendRelation,
        draft: String,
        onDraft: (String) -> Unit,
        onRun: (suspend () -> Unit) -> Unit
    ) {
        val context = this
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                val look = remember(friend.look) { ProfileLook.decode(friend.look) }
                // Lo que ese amigo me escribió solo a mí.
                if (friend.accepted) NoteBubble(friend.note, maxWidth = 240.dp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val icon = remember(friend.avatarKind, friend.avatarUrl, friend.avatarSeed, friend.avatarRev, friend.name) {
                        FriendAvatars.bitmapOf(context, friend, 120).asImageBitmap()
                    }
                    Box(Modifier.size(52.dp)) {
                        Image(
                            icon, contentDescription = null,
                            modifier = Modifier.fillMaxSize().profileRing(look.colors).clip(CircleShape)
                        )
                    }
                    Text(friend.name, style = MaterialTheme.typography.titleMedium)
                }
                if (!friend.accepted) {
                    if (friend.incoming) {
                        Row {
                            TextButton(onClick = { onRun { FriendsRepository.respond(context, friend.uid, true) } }) {
                                Text(stringResource(R.string.friends_accept))
                            }
                            TextButton(onClick = { onRun { FriendsRepository.respond(context, friend.uid, false) } }) {
                                Text(stringResource(R.string.friends_reject))
                            }
                        }
                    } else {
                        Text(stringResource(R.string.friends_pending))
                        TextButton(onClick = { onRun { FriendsRepository.remove(context, friend.uid) } }) {
                            Text(stringResource(R.string.friends_remove))
                        }
                    }
                } else {
                    Text(FriendWidgetProvider.friendsSince(context, friend.since, relation))
                    // Familiar / pareja / amigo / mejores amigos: es tu etiqueta, solo se guarda en tu teléfono.
                    Text(stringResource(R.string.friends_relation_title), style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FriendRelation.values().forEach { option ->
                            FilterChip(
                                selected = relation == option,
                                onClick = { onRun { FriendsRepository.setRelation(context, friend.uid, option) } },
                                label = { Text(stringResource(option.label)) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { onDraft(ProfileLook.clip(it, ProfileLook.MAX_NOTE)) },
                        label = { Text(stringResource(R.string.friends_msg_label, friend.name)) },
                        supportingText = { Text("${draft.length}/${ProfileLook.MAX_NOTE}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = draft.trim() != friend.myNote,
                        onClick = { onRun { FriendsRepository.setNote(context, friend.uid, draft) } }
                    ) { Text(stringResource(R.string.friends_msg_save)) }
                    Row {
                        TextButton(onClick = {
                            FriendsRepository.select(context, friend.uid)
                            Toast.makeText(context, R.string.friends_selected, Toast.LENGTH_SHORT).show()
                        }) { Text(stringResource(R.string.friends_show_in_widget)) }
                        TextButton(onClick = {
                            val date = com.music.musicflame.data.runLogged { LocalDate.parse(friend.since) }.getOrDefault(LocalDate.now())
                            DatePickerDialog(context, { _, y, m, d ->
                                onRun { FriendsRepository.setSince(context, friend.uid, LocalDate.of(y, m + 1, d).toString()) }
                            }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
                                datePicker.maxDate = System.currentTimeMillis()
                            }.show()
                        }) { Text(stringResource(R.string.friends_change_date)) }
                    }
                    TextButton(onClick = { onRun { FriendsRepository.remove(context, friend.uid) } }) {
                        Text(stringResource(R.string.friends_remove))
                    }
                }
            }
        }
    }
}

/** Texto del aviso según qué falló: código del servidor, red del teléfono o inicio de sesión de Firebase. */
private fun friendsErrorMessage(e: Exception): Int = when {
    e is FriendsException -> when (e.code) {
        "not_found" -> R.string.friends_error_not_found
        "limit" -> R.string.friends_error_limit
        "invalid_token", "auth" -> R.string.friends_error_session
        "server", "not_configured", "not_registered" -> R.string.friends_error_server
        else -> R.string.friends_error_generic
    }
    // Sin internet, DNS caído o tiempo agotado (todas son IOException) y fallo de red de Firebase Auth.
    e is java.io.IOException || e is FirebaseNetworkException -> R.string.friends_error_network
    else -> R.string.friends_error_generic
}
