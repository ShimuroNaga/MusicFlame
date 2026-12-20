package com.music.musicflame

import androidx.activity.viewModels
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.*
import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    internal val wrappedVm: com.music.musicflame.wrapped.WrappedViewModel by viewModels()
    internal lateinit var playerManager: MusicPlayerManager
    internal lateinit var togetherManager: com.music.musicflame.together.TogetherManager
    internal lateinit var playlistRepo: PlaylistRepository
    internal lateinit var favoritesRepo: FavoritesRepository
    internal lateinit var songCustomizationRepo: SongCustomizationRepository
    internal var selectedPlaylistForCover: String? = null

    internal val importM3ULauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { playlistRepo.importFromM3U(this, it) }
    }

    internal val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            try {
                contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);}

            selectedPlaylistForCover?.let { playlistId ->
                when (playlistId) {
                    "favorites" -> favoritesRepo.saveCoverUri(it.toString())
                    SmartPlaylistIds.MOST_PLAYED -> SettingsRepository(this).saveMostPlayedCoverUri(it.toString())
                    SmartPlaylistIds.NEVER_PLAYED -> SettingsRepository(this).saveNeverPlayedCoverUri(it.toString())
                    else -> playlistRepo.updatePlaylistCover(playlistId, it.toString())
                }
                selectedPlaylistForCover = null
            }
        }
    }

    // Idioma elegido en Ajustes > Apariencia > Idioma (Android 12/12L; en 13+ lo aplica el sistema).
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.music.musicflame.data.LanguageManager.wrap(newBase))
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ajustes (DataStore): la carga arranca en MusicFlameApp.onCreate, así que normalmente ya
        // terminó. Esperarla aquí, ANTES de setContent, evita que el tema por defecto se vea un
        // instante antes del tema del usuario (tope de 4 s; si no, se usa el archivo viejo).
        com.music.musicflame.data.SettingsStore.get(this).awaitLoaded()
        // Compras desbloqueadas (fuentes/colores de pago): mismo motivo. Sin esto, el primer frame
        // se dibuja con los valores gratis y un instante después "salta" a los del usuario.
        com.music.musicflame.data.ProStatusHolder.awaitReady()

        // Precarga de la librería lo antes posible (antes de que cualquier pantalla
        // la pida) + observador de MediaStore para que las canciones nuevas
        // aparezcan solas sin salir y volver a entrar a la app.
        com.music.musicflame.data.SongLibraryHolder.start(this)
        // Carga (y, la primera vez, migra a Room) el caché de carátulas en segundo plano.
        com.music.musicflame.data.ArtworkCacheRepository.preload(this)
        com.music.musicflame.data.StatsRepository.preload(this)
        com.music.musicflame.data.PlaylistRepository.preload(this)
        com.music.musicflame.data.SongCustomizationRepository.preload(this)
        com.music.musicflame.data.MomentsRepository.preload(this)
        com.music.musicflame.data.FavoritesRepository.preload(this)
        // Precalienta el WebView de la búsqueda manual de YouTube cuando el hilo principal queda libre
        // (después del primer frame), para no retrasar el arranque.
        android.os.Looper.myQueue().addIdleHandler {
            com.music.musicflame.ui.components.YoutubeVerifyWebViewWarmup.prewarm(this)
            false
        }
        lifecycleScope.launch {
            com.music.musicflame.data.SongLibraryHolder.refreshIfPermitted(this@MainActivity)
        }

        // --- Anti-tampering: verificación de firma ---
        if (!AppConfig.isEnvironmentReady(this)) {
            finishAffinity()
            return
        }

        playerManager = MusicPlayerManager(this)
        togetherManager = com.music.musicflame.together.TogetherManager(this, playerManager)
        handleTogetherIntent(intent)
        playlistRepo = PlaylistRepository(this)
        favoritesRepo = FavoritesRepository(this)
        songCustomizationRepo = SongCustomizationRepository(this)

        // App cerrada -> el archivo que la abrió viaja en el intent de onCreate.
        handleIncomingMusicIntent(intent)
        // Atajos de app (pulsación larga del ícono). savedInstanceState == null evita
        // que se vuelva a disparar al recrearse la Activity (rotación, etc.).
        if (savedInstanceState == null) handleShortcutIntent(intent)

        setContent {
            MainContent(this@MainActivity)
        }
    }

    // App abierta (en foreground o en background, gracias a singleTask en el
    // manifest) -> el archivo que la abrió llega acá en vez de por onCreate.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent) // getIntent() debe quedar apuntando al intent más reciente
        handleTogetherIntent(intent)
        handleIncomingMusicIntent(intent)
        handleShortcutIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        if (!SettingsRepository(this).getPlayInBackground()) playerManager.pause()
    }

    override fun onResume() {
        super.onResume()
        // Al volver a la app (desde el explorador de archivos, de descargar música,
        // o tras conceder el permiso de audio) se revisa si hay canciones nuevas.
        lifecycleScope.launch {
            com.music.musicflame.data.SongLibraryHolder.refreshIfPermitted(this@MainActivity)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::togetherManager.isInitialized) togetherManager.release()
        playerManager.release()
    }

    companion object {
        // Offset negativo bien grande para que los ids sintéticos de canciones
        // externas (abiertas por Intent) nunca choquen con los ids reales,
        // siempre positivos, de MediaStore.
        internal const val EXTERNAL_SONG_ID_BASE = -1_000_000_000L
    }
}
