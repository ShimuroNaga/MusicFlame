# Permisos y componentes exportados (auditoría)

## Permisos

| Permiso | Uso real | Decisión |
|---|---|---|
| `MANAGE_EXTERNAL_STORAGE` | Era solo de `RealTagWriter`. Ahora el guardado de etiquetas pide acceso con `MediaStore.createWriteRequest` (diálogo del sistema) | **Eliminado** |
| `READ_EXTERNAL_STORAGE` | Leer la biblioteca en Android 12/12L (API 31-32) | `maxSdkVersion="32"` (en 33+ se usa `READ_MEDIA_AUDIO`) |
| `WRITE_EXTERNAL_STORAGE` | Nada: sin efecto con minSdk 31. Era usado por la exportación M3U vía `File`, ahora con `MediaStore.Downloads` | **Eliminado** |
| `SYSTEM_ALERT_WINDOW` | Solo `WakeLauncher`: ventana de 1×1 px para que "oye <nombre>" pueda abrir `VoiceAssistantActivity` desde segundo plano | **Se queda** (ver abajo) |
| `RECEIVE_BOOT_COMPLETED` | `WakeBootReceiver`: tras reiniciar/actualizar avisa que hay que reactivar la escucha (el micrófono no puede arrancar solo) | Se queda; el receiver ya no está exportado |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Pantalla de permisos del onboarding y Ajustes (con explicación) para que la reproducción/escucha no la mate el sistema | Se queda |
| `RECORD_AUDIO` | Visualizador (`Visualizer`), asistente de voz, escucha "oye <nombre>"; se pide en tiempo de ejecución en cada flujo con su explicación | Se queda |
| `FOREGROUND_SERVICE_MICROPHONE` | `WakeWordService` (`foregroundServiceType="microphone"`), que comprueba `RECORD_AUDIO` antes de arrancar | Se queda |

### Cómo se reemplazó `MANAGE_EXTERNAL_STORAGE`
`RealTagWriter.applyTags` ya no escribe por ruta. Para cada edición: (1) el diálogo recibe el acceso con `MediaStore.createWriteRequest`
(un solo diálogo del sistema por lote), (2) copia el audio a `cache/tagwork`, (3) JAudioTagger etiqueta la copia, (4) la reescribe por su
Uri con `openOutputStream(uri, "rwt")`; si falla a mitad se restaura el contenido original. Sigue existiendo el respaldo `tag_backups`.
Solo funciona con canciones de la biblioteca (MediaStore); las abiertas desde otra app no se etiquetan en disco, como antes con el formato `.aac`.

### Por qué se queda `SYSTEM_ALERT_WINDOW`
Android 10+ bloquea abrir actividades desde segundo plano; una ventana visible (aunque de 1 px) es la excepción. Las alternativas no
sirven: `USE_FULL_SCREEN_INTENT` es un permiso especial restringido por Google Play a llamadas/alarmas, y una notificación obliga a un
toque extra. Es opcional: sin él, "oye <nombre>" muestra una notificación para tocar y el asistente sigue abriéndose desde el tile.

## Componentes con `android:exported="true"` (17 → 16)

| Componente | Por qué está exportado | Decisión |
|---|---|---|
| `MainActivity` | Launcher y filtros `VIEW`: `musicflame://sala/…`, audio, `.orbita` | Se queda. Entradas validadas (ver abajo) |
| `IconDefault`, `IconClassic`, `IconCookies`, `IconRemixFlame`, `IconMusicPika`, `IconMusicBear`, `IconStoneFlame` (alias) | `LAUNCHER`: el lanzador necesita poder iniciarlos | Se quedan (requisito de Android) |
| `data.MusicPlaybackService` | `MediaSessionService`: notificación, bloqueo, Bluetooth, Android Auto | Se queda. `onConnect` ahora solo da control total a controladores de confianza (la app, notificación, sistema, Auto); los demás no pueden cambiar la cola ni usar comandos propios |
| `tile.PlayPauseTileService`, `tile.VoiceTileService`, `tile.ShuffleTileService` | Quick Settings | Se quedan; ya tienen `BIND_QUICK_SETTINGS_TILE` |
| `voice.VoiceAssistantActivity` | `ASSIST` (el sistema la lanza) | Se queda. Ya no se trata como "abierta por la palabra de activación" (sobre el bloqueo, enciende pantalla) salvo que el intent traiga la ficha por proceso `WakeWord.launchToken` |
| `voice.VoiceAssistService`, `voice.VoiceAssistSessionService` | Interacción por voz | Se quedan; ya tienen `BIND_VOICE_INTERACTION` |
| `widget.MusicFlameWidgetProvider`, `widget.MusicFlameVinylWidgetProvider` | `AppWidgetProvider` | Se quedan; solo atienden `APPWIDGET_UPDATE` (no definen acciones propias) |
| `voice.wake.WakeBootReceiver` | `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` | **`exported="false"`**: los envía el sistema, que no necesita exportación |

Ya estaban en `false`: `WidgetActionReceiver` (solo recibe sus propios `PendingIntent`; valida la acción), `TogetherUploadReceiver`,
`WakeWordService`, `WakeReactivateActivity`, `VoiceAssistStubRecognizer` y el `FileProvider`.

### PendingIntent
Los 15 `PendingIntent.get*` del código usan `FLAG_IMMUTABLE`; ninguno usa `FLAG_MUTABLE`.

### URIs externas
- `musicflame://sala/…`: el código se valida con `^[A-HJ-NP-Z2-9]{6}$` y se pide confirmación (Tarea 3).
- Parámetro `path` de las Uris internas de carátula (`AlbumArt.kt`, `SongArtLoader.kt`): ahora pasa por `SafePaths`, que solo acepta
  rutas absolutas ya resueltas (sin `..` ni enlaces simbólicos) bajo `/storage`, el almacenamiento externo o el caché de la app.
  Los `file://` pasan por la misma validación.
- `.orbita` (`OrbitaRepository.readPreview`): tope de 8 MB (ya existía), versión exacta, máx. 20 canciones, y ahora topes por campo
  (texto 200, nota 500, autor 100) y carátula solo si es base64 ≤ 100 000 caracteres con dimensiones ≤ 512 px (evita bombas de
  descompresión). Las canciones importadas no guardan ruta ni id: solo texto y carátula.
