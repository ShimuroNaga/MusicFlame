# Política de privacidad de MusicFlame

*Última actualización: 10 de diciembre de 2026 (versión 3.25)*

[English version below](#privacy-policy-english)

MusicFlame es un reproductor de música para Android, desarrollado de forma independiente por ShimuroNaga. Esta página explica qué datos usa la app, para qué y cómo puedes pedir que se borren. MusicFlame no tiene anuncios, no incluye Firebase Analytics ni otros rastreadores de uso, no vende tus datos y no los comparte con terceros para publicidad.

## 1. Lo que se queda en tu celular

La mayor parte de la app funciona solo en tu dispositivo y **no envía nada a ningún servidor**:

- **Tu biblioteca de música.** La app lee los archivos de audio de tu celular (permiso de audio) para mostrarlos y reproducirlos.
- **Tus ajustes y personalizaciones:** tema, paletas, fondos, carátulas personalizadas, playlists, favoritos, Momentos, estadísticas de escucha, ecualizador y cachés. Se guardan en el almacenamiento interno de la app.
- **Copia de seguridad en archivo (.json).** Si exportas tu configuración, el archivo queda donde tú lo guardes. Tu API key de Groq no entra en la copia.
- **Análisis local de audio** (por ejemplo, normalizar volumen, armar mezclas o detectar el ritmo): se hace dentro de tu celular y sus resultados no se envían.
- **Chat de IA local** y **detección de "oye ‹nombre›"**: se ejecutan en tu celular (ver más abajo).
- **Logs de errores (Ajustes > Logs).** La app guarda en tu celular un registro de errores, bloqueos y consumo de batería (tipo de error, hora y pila técnica; claves, tokens y correos se tachan). Nunca se envía solo: únicamente si tocas **Enviar por correo** y confirmas el envío en tu app de correo. Puedes borrarlo cuando quieras.
- **Contactos, llamadas, SMS, alarmas y ajustes del sistema:** el asistente de voz los usa solo cuando le pides esa acción. La lista de contactos se consulta en tu celular y no se envía a ningún servidor.

Permisos que pide la app y para qué sirven:

| Permiso | Para qué se usa |
|---|---|
| Audio / almacenamiento | Leer tu biblioteca. Para escribir etiquetas reales (carátula, título, artista, álbum) en tus archivos, Android te pide autorización del sistema para modificarlos; la app no pide acceso a todos los archivos. |
| Micrófono | (1) Visualizador del ecualizador, que lee la señal de audio que reproduce la propia app. (2) Asistente de voz: graba solo cuando hablas con él. (3) "Oye ‹nombre›", opcional y apagado por defecto: la detección corre en tu celular y no se envía audio hasta detectarlo; mientras está activo se muestra una notificación. |
| Mostrar sobre otras apps (opcional) | Solo para que "oye ‹nombre›" pueda abrir el asistente desde segundo plano. |
| Contactos, llamadas, SMS, alarmas, modificar ajustes y No molestar | Solo cuando le pides esa acción al asistente de voz. |
| Notificaciones | Controles de reproducción y avisos de "En compañía". |
| Internet | Funciones en línea descritas abajo. |
| Ignorar optimización de batería | Que la reproducción no se corte en segundo plano. |
| Inicio del sistema | Avisarte, tras reiniciar o actualizar, que hay que reactivar "oye ‹nombre›" (el micrófono no arranca solo). |

## 2. Funciones opcionales que usan servicios en línea

### Inicio de sesión con Google (opcional)
Si inicias sesión, la app recibe el nombre y el correo de tu cuenta de Google. Se usa para:
- Identificarte en la app.
- Hacer **copias de seguridad en tu Google Drive**. La app solo tiene acceso a los archivos que ella misma crea (permiso `drive.file`), no al resto de tu Drive.
- Entrar a las salas de "En compañía".

### "En compañía" (escuchar juntos)
Usa **Firebase Authentication** y **Firebase Realtime Database** (Google) para las salas, y **Supabase Storage** para compartir archivos de audio. Para autorizar la subida o descarga de un archivo, la app envía tu token de sesión de Firebase a funciones de Supabase, que lo verifican y comprueban en Firebase tu rol en la sala; el token no se guarda. Cuando usas una sala se guardan:
- Un identificador de usuario de Firebase (si no usas Google, se crea uno anónimo).
- El **nombre que elijas mostrar** (hasta 24 caracteres; puede ser libre o el de tu cuenta de Google) y, si lo eliges, un **ícono** (imagen pequeña). Si no tienes ícono, el avatar se genera en tu celular a partir de tu identificador.
- El código de la sala, quién es anfitrión o propietario y si estás en línea.
- La cola y el estado de reproducción: título, artista, duración, quién agregó cada canción, posición y pausa/reproducción, y los votos para saltar.
- Los **mensajes de texto del chat de la sala**.
- **Archivos de audio** (máximo 25 MB cada uno), solo si un propietario permite pasar una canción a quienes no la tienen. Se guardan con nombre aleatorio y sirven únicamente para que los integrantes de la sala la escuchen.

Cuándo se borra:
- Al salir de una sala se borran tus datos de presencia y tus canciones en espera, y se eliminan los archivos de audio que subiste.
- Si el anfitrión sale o cierra la sala, se borra toda la sala, incluido su chat.
- Si la app se cierra de forma inesperada, algunos datos pueden tardar en limpiarse; los archivos subidos que hayan quedado se eliminan la próxima vez que abras la app.

El enlace y el QR de una sala solo contienen su código. Solo comparte en una sala música que tengas derecho a compartir.

### Widget de amigos (opcional)
Si abres "Amigos", se guardan en Supabase: tu identificador de Firebase, un código de amigo, tu nombre, tu frase, un token de notificaciones (Firebase Cloud Messaging), tus amistades y su fecha. Solo si activas "Compartir lo que escucho" se guarda el título y artista de la canción actual y se envía a tus amigos aceptados; nunca el archivo de audio. Si eliges un icono para el widget, también se guarda cuál elegiste (foto de Google, icono de En compañía o Blobatar), el enlace público de tu foto de Google o tu icono de En compañía reducido (según lo que elijas) y, mientras compartes, en qué segundo va tu canción para mostrar la línea de la letra. La etiqueta que le pones a cada amigo (familiar, pareja, amigo, mejores amigos) se queda solo en tu teléfono. Puedes borrar todo con "Borrar mis datos de amigos".

### Chat de IA local (opcional, sin conexión)
El chat usa un modelo local (Gemma 4 E2B, con licencia Apache 2.0) que corre en tu celular: tus mensajes, el historial y el fondo elegido nunca salen del dispositivo. Lo único que usa internet es la descarga única del modelo, que se hace desde Hugging Face (se ve tu IP, como en cualquier descarga).

### IA online con Groq (opcional)
Si activas el modo online con **tu propia API key de Groq**, el chat envía directamente de tu celular a Groq: tu mensaje, los últimos mensajes del chat, el nombre de la canción que suena y un resumen corto de canciones de tu biblioteca relacionadas con lo que preguntas (título, artista, género). No se envían tus archivos de audio ni tu cuenta de Google. MusicFlame no tiene servidor propio en medio y no recibe tus conversaciones. Tu API key se guarda cifrada en tu celular y no entra en las copias de seguridad ni en "Exportar configuración". Lo que Groq haga con los datos lo regulan sus [términos](https://groq.com/terms-of-use) y su [política de privacidad](https://groq.com/privacy-policy). No escribas datos sensibles.

### Asistente de voz
- **Con API key de Groq:** tu voz se graba en un archivo temporal y se envía a Groq (Whisper) para convertirla en texto; después, ese texto y el contexto necesario (por ejemplo, la canción actual y canciones de tu biblioteca relacionadas con tu petición) se envían a Groq para decidir la acción. El archivo temporal se borra al terminar.
- **Sin API key:** se usa el reconocimiento de voz de Android; lo procesa el servicio de voz de tu dispositivo según su propia configuración y política.
- Las respuestas habladas usan la voz del sistema (texto a voz de Android).
- **"Oye ‹nombre›":** la detección es local, con modelos ONNX que se descargan una sola vez desde el repositorio de GitHub de MusicFlame. No se envía audio hasta detectar tu nombre.
- Cualquier nombre que digas en una frase (por ejemplo, el de un contacto) viaja dentro de esa frase cuando usas Groq.

### Letras y sugerencias de búsqueda
- Para buscar letras, la app consulta **lrclib.net** y, si no hay resultado, **lyrics.ovh**, enviándoles datos de la canción (título y, según el caso, artista, álbum y duración).
- En el buscador de YouTube, lo que escribes se envía a Google (`suggestqueries.google.com`) para mostrar sugerencias.

### YouTube
La búsqueda y reproducción de YouTube usan la API y el reproductor oficiales de YouTube. Al usarlos, tus consultas y tu reproducción están sujetas a los [Términos de YouTube](https://www.youtube.com/t/terms) y a la [Política de privacidad de Google](https://policies.google.com/privacy).

### Compras (Ko-fi)
Las funciones de pago se venden a través de **Ko-fi**, que procesa el pago. MusicFlame **nunca ve ni guarda tus datos de pago**. Cuando pagas, Ko-fi avisa a un servidor de MusicFlame (Supabase) con el correo que usaste y el producto comprado, y ahí se guarda ese registro. Para restaurar tus compras, la app consulta ese servidor con el correo de la cuenta de Google que elijas en el selector de cuentas y guarda en tu celular qué productos tienes.

### Actualizaciones y meta pública
- La app consulta la API pública de GitHub (`releases/latest`) para saber si hay una versión nueva, con un límite de frecuencia.
- Puede leer un archivo público del repositorio de GitHub (`meta.json`) para mostrar una meta de ahorro.

En ambos casos es una descarga normal de una página pública: GitHub ve tu dirección IP.

## 3. Con quién se comparten los datos
Solo con los proveedores que hacen funcionar cada función: Google (inicio de sesión, Drive, Firebase, YouTube, sugerencias de búsqueda), Supabase (archivos de las salas y registro de compras), Ko-fi (pagos), GitHub (actualizaciones, meta pública y modelos de voz), Groq (solo si activas IA online o voz con tu clave), Hugging Face (descarga del modelo de IA local) y lrclib.net / lyrics.ovh (letras). Cada uno trata los datos según su propia política. No se venden ni se usan para publicidad.

## 4. Cómo borrar tus datos o pedir ayuda
- **Datos en tu celular:** desinstala la app o borra sus datos desde los ajustes de Android.
- **Salas:** salir de la sala borra tus datos de ella (ver arriba).
- **Drive:** puedes borrar los archivos de respaldo desde tu Google Drive y quitar el acceso de la app en https://myaccount.google.com/permissions.
- **Groq:** borra tu API key en la app y gestiona o elimina tu cuenta y tus datos desde tu cuenta de Groq.
- **Datos guardados en Firebase asociados a tu usuario** (por ejemplo, el identificador de usuario), o cualquier otra duda o solicitud: abre un *issue* en https://github.com/ShimuroNaga/MusicFlame/issues. No incluyas contraseñas ni datos sensibles en el issue; si hace falta, se coordina otro medio de contacto.

## 5. Menores de edad
MusicFlame no está dirigida a menores de 13 años y no recopila a propósito datos de niños. Si crees que un menor usó funciones en línea, avísanos para borrar sus datos.

## 6. Cambios a esta política
Si la app cambia lo que hace con los datos, se actualizará esta página y la fecha de arriba. Los cambios se ven en el historial del repositorio.

---

<a id="privacy-policy-english"></a>

# MusicFlame Privacy Policy

*Last updated: December 10, 2026 (version 3.25)*

MusicFlame is an Android music player independently developed by ShimuroNaga. This page explains what data the app uses, why, and how you can ask for it to be deleted. MusicFlame has no ads, does not include Firebase Analytics or other usage trackers, does not sell your data, and does not share it with third parties for advertising.

## 1. What stays on your phone

Most of the app works only on your device and **sends nothing to any server**:

- **Your music library.** The app reads the audio files on your phone (audio permission) to show and play them.
- **Your settings and customizations:** theme, palettes, backgrounds, custom cover art, playlists, favorites, Moments, listening statistics, equalizer and caches, stored in the app's internal storage.
- **Backup file (.json).** If you export your settings, the file stays wherever you save it. Your Groq API key is not included.
- **Local audio analysis** (for example, volume normalization, mixes or beat detection) runs on your phone and the results are not sent anywhere.
- **Local AI chat** and **"hey ‹name›" detection** run on your phone (see below).
- **Error logs (Settings > Logs).** The app keeps on your phone a record of errors, freezes and battery usage (error type, time and technical stack trace; keys, tokens and emails are masked). It is never sent automatically: only if you tap **Send by email** and confirm in your email app. You can clear it at any time.
- **Contacts, calls, SMS, alarms and system settings:** the voice assistant uses them only when you ask for that action. Your contact list is read on your phone and is not sent to any server.

Permissions the app requests and why:

| Permission | Purpose |
|---|---|
| Audio / storage | Read your library. To write real tags (cover, title, artist, album) into your files, Android asks for a system authorization to modify them; the app does not request all-files access. |
| Microphone | (1) Equalizer visualizer, which reads the audio signal the app itself plays. (2) Voice assistant: records only when you talk to it. (3) "Hey ‹name›", optional and off by default: detection runs on your phone and no audio is sent until it is detected; a notification is shown while it is active. |
| Display over other apps (optional) | Only so "hey ‹name›" can open the assistant from the background. |
| Contacts, calls, SMS, alarms, modify settings and Do Not Disturb | Only when you ask the voice assistant for that action. |
| Notifications | Playback controls and "Together" alerts. |
| Internet | Online features described below. |
| Ignore battery optimization | So playback is not cut off in the background. |
| System startup | Notify you, after a reboot or update, that "hey ‹name›" must be re-enabled (the microphone cannot start by itself). |

## 2. Optional features that use online services

### Google Sign-In (optional)
If you sign in, the app receives your Google account name and email. It is used to:
- Identify you in the app.
- Make **backups to your Google Drive**. The app can only access files it creates itself (`drive.file` scope), not the rest of your Drive.
- Join "Together" rooms.

### "Together" (listen together)
Uses **Firebase Authentication** and **Firebase Realtime Database** (Google) for rooms, and **Supabase Storage** to share audio files. To authorize uploading or downloading a file, the app sends your Firebase session token to Supabase functions, which verify it and check your role in the room in Firebase; the token is not stored. When you use a room, the following is stored:
- A Firebase user identifier (anonymous if you do not use Google).
- The **display name you choose** (up to 24 characters; can be free text or your Google account name) and, if you pick one, an **icon** (a small image). Without an icon, the avatar is generated on your phone from your identifier.
- The room code, who the host or owners are, and whether you are online.
- The queue and playback state: title, artist, duration, who added each song, position, play/pause state, and skip votes.
- The **text messages of the room chat**.
- **Audio files** (max 25 MB each), only if an owner allows sending a song to people who do not have it. They are stored under a random name and exist only so room members can listen.

When it is deleted:
- When you leave a room, your presence data and queued songs are removed, and the audio files you uploaded are deleted.
- If the host leaves or closes the room, the whole room is deleted, including its chat.
- If the app closes unexpectedly, some data may take a while to clean up; leftover uploaded files are removed the next time you open the app.

A room's link and QR code contain only its code. Only share music in a room that you have the right to share.

### Friends widget (optional)
If you open "Friends", Supabase stores: your Firebase identifier, a friend code, your name, your phrase, a notification token (Firebase Cloud Messaging), your friendships and their date. Only if you turn on "Share what I listen to" is the current song title and artist stored and sent to your accepted friends; never the audio file. If you pick an icon for the widget, we also store which one you picked (Google photo, Together icon or Blobatar), the public link to your Google photo or a shrunken copy of your Together icon (depending on your pick) and, while you share, the playback position of your song so the widget can show the current lyric line. The label you give each friend (family, partner, friend, best friends) stays only on your phone. You can erase everything with "Delete my friends data".

### Local AI chat (optional, offline)
The chat uses a local model (Gemma 4 E2B, under the Apache 2.0 license) that runs on your phone: your messages, history and chosen background never leave the device. The only thing that uses internet is the one-time model download from Hugging Face (your IP address is visible, as in any download).

### Online AI with Groq (optional)
If you enable online mode with **your own Groq API key**, the chat sends directly from your phone to Groq: your message, the latest chat messages, the name of the song that is playing and a short summary of songs in your library related to what you ask (title, artist, genre). Your audio files and Google account are not sent. MusicFlame has no server in between and does not receive your conversations. Your API key is stored encrypted on your phone and is not included in backups or in "Export settings". What Groq does with the data is governed by its [terms](https://groq.com/terms-of-use) and [privacy policy](https://groq.com/privacy-policy). Do not type sensitive data.

### Voice assistant
- **With a Groq API key:** your voice is recorded to a temporary file and sent to Groq (Whisper) to be turned into text; then that text and the context needed (for example, the current song and songs in your library related to your request) are sent to Groq to decide the action. The temporary file is deleted afterwards.
- **Without an API key:** Android speech recognition is used; it is processed by your device's speech service under its own settings and policy.
- Spoken replies use the system voice (Android text-to-speech).
- **"Hey ‹name›":** detection is local, using ONNX models downloaded once from MusicFlame's GitHub repository. No audio is sent until your name is detected.
- Any name you say in a sentence (for example, a contact's) travels inside that sentence when you use Groq.

### Lyrics and search suggestions
- To look up lyrics, the app queries **lrclib.net** and, if nothing is found, **lyrics.ovh**, sending them song data (title and, depending on the case, artist, album and duration).
- In YouTube search, what you type is sent to Google (`suggestqueries.google.com`) to show suggestions.

### YouTube
YouTube search and playback use the official YouTube API and player. When you use them, your queries and playback are subject to the [YouTube Terms of Service](https://www.youtube.com/t/terms) and the [Google Privacy Policy](https://policies.google.com/privacy).

### Purchases (Ko-fi)
Paid features are sold through **Ko-fi**, which processes the payment. MusicFlame **never sees or stores your payment details**. When you pay, Ko-fi notifies a MusicFlame server (Supabase) with the email you used and the product you bought, and that record is stored there. To restore your purchases, the app queries that server with the email of the Google account you choose in the account picker and stores on your phone which products you own.

### Updates and public goal file
- The app queries GitHub's public API (`releases/latest`) to check for a new version, with a frequency limit.
- It may read a public file from the GitHub repository (`meta.json`) to show a savings goal.

Both are ordinary downloads of public pages: GitHub sees your IP address.

## 3. Who data is shared with
Only with the providers that make each feature work: Google (sign-in, Drive, Firebase, YouTube, search suggestions), Supabase (room files and purchase records), Ko-fi (payments), GitHub (updates, public goal file and voice models), Groq (only if you enable online AI or voice with your key), Hugging Face (local AI model download) and lrclib.net / lyrics.ovh (lyrics). Each handles data under its own policy. Data is not sold or used for advertising.

## 4. How to delete your data or get help
- **Data on your phone:** uninstall the app or clear its data from Android settings.
- **Rooms:** leaving a room deletes your data from it (see above).
- **Drive:** you can delete backup files from your Google Drive and remove the app's access at https://myaccount.google.com/permissions.
- **Groq:** delete your API key in the app and manage or delete your account and data from your Groq account.
- **Data stored in Firebase tied to your user** (for example, the user identifier), or any other question or request: open an *issue* at https://github.com/ShimuroNaga/MusicFlame/issues. Do not include passwords or sensitive data in the issue; another contact channel can be arranged if needed.

## 5. Children
MusicFlame is not directed to children under 13 and does not knowingly collect their data. If you believe a child used the online features, let us know so their data can be deleted.

## 6. Changes to this policy
If the app changes how it handles data, this page and the date above will be updated. Changes are visible in the repository history.
