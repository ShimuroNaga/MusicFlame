<div align="center">

# 🔥 MusicFlame

**Reproductor de música para Android con tu biblioteca local, YouTube, ecualizador pro,
escucha en compañía, asistente de voz e IA.**

![Versión](https://img.shields.io/badge/versión-3.25-orange?style=for-the-badge)
![Android](https://img.shields.io/badge/Android-12%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Estado](https://img.shields.io/badge/estado-descanso_navide%C3%B1o-2e8b57?style=for-the-badge)
![Licencia](https://img.shields.io/badge/licencia-todos_los_derechos_reservados-red?style=for-the-badge)
[![Página oficial](https://img.shields.io/badge/p%C3%A1gina-oficial-D61A1A?style=for-the-badge&logo=netlify&logoColor=white)](https://musicflame-shimuronaga.netlify.app/)

🌐 Español · English · Português (Brasil) — selector dentro de la app

[⬇️ Descargar](../../releases) · [🌐 Página oficial](https://musicflame-shimuronaga.netlify.app/) · [🔒 Privacidad](PRIVACY.md) · [📄 Licencia](LICENSE) · [💬 Contacto](#-comunidad-y-contacto)

</div>

---

## ✨ Lo más destacado

| 🎧 Escucha | 🎚️ Sonido | 👥 Social | 🤖 Inteligente |
|---|---|---|---|
| Biblioteca local + YouTube | Ecualizador de 5 bandas con efectos | **En compañía**: salas para escuchar juntos | Asistente de voz con "oye ‹nombre›" |
| Letras sincronizadas | **Ecualizador Pro de 10 bandas**, A/B y presets | Cola compartida, votos para saltar y chat | Chat de IA local (offline) u online |
| Mix diario, Momentos y **Órbita** | Crossfade y automix | Enlace https y código QR de la sala | Acciones sobre tu biblioteca por voz |

---

## 🎵 Reproducción y biblioteca

* **Fuentes:** buscador local y de YouTube, Mix diario (40 canciones) y letras sincronizadas.
* **Biblioteca:** Álbumes, Artistas y Géneros; filtros por duración y formato; playlists; papelera con auto-borrado a 30 días y detector de anomalías (carátulas rotas, metadata faltante, formatos no soportados).
* **Momentos:** marca tu fragmento favorito (por ejemplo el coro), reprodúcelo en *Highlights*, crea la "Mezcla de Momentos" y compártelo como video vertical.
* **Órbita:** un espacio personal con aspecto de nebulosa donde colocas hasta **100 canciones** como nodos flotantes que puedes arrastrar; no es una playlist ordenada, es tu propio mapa de música. Cercanos entre sí, los nodos se unen con líneas punteadas tipo constelación. Puedes tener varias órbitas, **exportarlas como archivo `.orbita`** y compartirlas; quien lo recibe puede importarlo y verlo en modo solo lectura. Funciona sin internet y el archivo no incluye audio, solo la lista y las carátulas.
* **Metadatos reales:** edita carátula, álbum, artista y título directamente en el archivo (mp3, flac, ogg, wav, m4a, wma, aiff, dsf, opus) con respaldo automático.
* **Transiciones:** crossfade y análisis de automix.

## 🎚️ Ecualizador y visualizador

* **Ecualizador normal** de 5 bandas con Bass Boost, Virtualizer, Reverb y presets.
* **Ecualizador Pro de 10 bandas** con preamp, comparación A/B, presets y normalización de volumen entre canciones.
* **Audio 8D** con ajustes propios.
* **12 estilos de visualizador** con audio real: barras, doble espejado, ondas, círculo pulsante, partículas, barras finas, VU meter retro, osciloscopio, ondas concéntricas, constelación, pelea de stickmen y más. Cantidad de barras configurable y modo **Arcoíris**.

## 👥 En compañía

Escucha música a la vez con otras personas, cerca o a distancia.

* Salas con **código, enlace https y QR**; hasta 8 miembros.
* Hasta 4 propietarios (anfitrión + 3) que eligen canciones; el resto sigue la reproducción.
* **Cola de espera compartida**, reordenable por propietarios, y **votos para saltar**.
* Si a alguien le falta la canción, el anfitrión puede subirla (con permiso y notificación) y se borra al cerrar la sala.
* **Chat** de la sala, expulsión de miembros y avatares *blobatar* para quien no tiene imagen.

## 🤖 IA y voz

* **Chat de IA local** con Gemma 4 E2B (funciona sin internet) o **IA online** con tu propia clave de Groq: MusicFlame no tiene servidor en medio ni recibe tus conversaciones.
* **Asistente de voz** con acciones sobre tu biblioteca, nombre elegido por ti y activación opcional con **"oye ‹nombre›"** (detección local; no se envía audio hasta detectarlo). Con tu clave de Groq transcribe con Whisper y responde con IA; sin clave usa el reconocimiento de voz de Android.
* **Acciones del teléfono por voz** (llamar, preparar SMS, alarmas y ajustes), solo cuando tú las pides; cada permiso se concede por separado.

## 🎨 Personalización

* **Temas:** Claro, Oscuro, AMOLED y Material You, además de paletas propias.
* **Barra inferior en 6 estilos:** clásica, vidrio con muesca, vidrio burbuja, píldora deslizante, bulto líquido e ícono relleno.
* **Carátulas:** editor de diseño (figura, redondeado, lados y transparencia), también en el reproductor expandido.
* **Reproductor:** fondo propio independiente, color de texto y ecualizador, tipografías y tamaño de letra, títulos con formato (códigos §) solo como capa visual.
* **Íconos alternativos** de la app y mascota interactiva con onboarding guiado (*Hogar de Shimuro*).
* **Copia de seguridad** de la configuración (`.json`) y respaldo de música en **Google Drive**.

## 📱 Integración con Android

* Widget clásico y **widget de vinilo** giratorio.
* Tiles de Reproducir/Pausar y Mezclar en el panel del celular.
* Atajos al mantener pulsado el ícono: reanudar, mezclar todo y favoritas.
* Notificación y tarjeta de reproducción del sistema.

---

## 🆕 Novedades 3.25

<details>
<summary><b>Ver todo lo nuevo</b></summary>

* **Idiomas:** español, inglés y portugués de Brasil.
* **En compañía:** salas con cola, propietarios, votos, chat, QR y enlace https.
* **Momentos y Mix:** Momentos, Highlights, Mezcla de Momentos y Mix diario de 40 canciones.
* **Órbita:** espacio de hasta 100 canciones como nodos flotantes, varias órbitas y archivos `.orbita` para exportar e importar.
* **Ecualizador Pro de 10 bandas**, Audio 8D y más presets.
* **Visualizador:** 12 estilos y modo Arcoíris.
* **IA y voz:** chat local u online, asistente de voz y activación por nombre.
* **Barra inferior:** 6 estilos, incluidos los de vidrio.
* **Carátulas:** editor de diseño de figura y transparencia.
* **Fondo propio** para el reproductor expandido.
* **Accesos rápidos:** tiles y atajos del ícono.
* **Cuenta:** inicio de sesión con Google, copia de seguridad de configuración e información del dispositivo.
* **Compras vía Ko-fi** (PayPal) por packs de personalización, con "Restaurar compras".
* **Rendimiento:** perfil base, cachés de red y de búsquedas, comprobación de actualizaciones con límite de frecuencia y menos recomposiciones en el reproductor.
* **Código:** `FullScreenPlayer`, `TogetherManager` y `MainActivity` divididos en archivos más pequeños.
* Licencias de terceros dentro de la app y [política de privacidad](PRIVACY.md).

</details>

---

## 🎄 Estado del proyecto

**Descanso navideño.** El desarrollo está en pausa por las fiestas: no habrá versiones nuevas durante este periodo. La versión 3.25 es la actual y puede descargarse en [Releases](../../releases). Los reportes y sugerencias que lleguen por correo, Discord o *issues* se atienden al volver.

---

## 📥 Instalación

> ### ⚠️ Si ya tenías MusicFlame instalada
> Cambié la **firma digital** de la app. Android no permite actualizar una app firmada con una llave distinta, así que **no podrás instalar esta versión encima de la anterior**. Para pasarte a la nueva:
>
> 1. **Haz una copia de seguridad antes de desinstalar:** en **Ajustes** guarda tu configuración (`.json`) fuera de la app (por ejemplo en Descargas o en Drive) y, si quieres, respalda tu música en Google Drive.
> 2. **Desinstala** la versión anterior. Se borran sus datos locales.
> 3. **Instala** el `.apk` nuevo desde [Releases](../../releases).
> 4. **Restaura** tu copia desde la app. Si compraste packs en Ko-fi, usa **Restaurar compras** con el correo que usaste.
>
> Es un cambio de una sola vez: las siguientes versiones se actualizarán normalmente.

1. Abre [Releases](../../releases) y descarga el `.apk` más reciente desde **Assets**.
2. Ábrelo en tu Android (puede pedir permiso para instalar de orígenes desconocidos).
3. Concede el permiso de audio y listo.

**Requisitos:** Android 12 (API 31) o superior.

---

## 🛠️ Tecnología

Kotlin · Jetpack Compose · Material 3 · Media3 (ExoPlayer) · Room · DataStore · WorkManager · Coil · OkHttp / Retrofit · Firebase (Realtime Database, Auth) · Google Sign-In · ONNX Runtime · LiteRT-LM · TagLib · ZXing.

La lista completa con sus licencias está dentro de la app, en **Ajustes → Licencias de terceros**.

---

## 💬 Comunidad y contacto

* **Desarrollador:** ShimuroNaga
* **Correo:** oomo87284@gmail.com
* **Discord:** enlace de invitación dentro de la app (si caducó, escríbeme)

### 🧪 Testers

Gracias a **naofresita18** por su ayuda con las pruebas y el reporte de errores.

---

## 📄 Licencia y privacidad

Copyright © 2026 ShimuroNaga. **Todos los derechos reservados.**
El código es visible solo para consulta; no es software de código abierto. La licencia cubre el código, los binarios oficiales, los recursos gráficos, la marca y los componentes de terceros. Ver [LICENSE](LICENSE).

Política de privacidad: [PRIVACY.md](PRIVACY.md). Notas de seguridad para Android: [docs/seguridad-android.md](docs/seguridad-android.md).

> ### 📢 Aviso de uso y redistribución
> El código de MusicFlame es visible **solo en este repositorio**. Antes de redistribuir, republicar o promocionar la app en otra tienda, canal, página o red social deben respetarse estas condiciones (detalle en [LICENSE](LICENSE)):
>
> * **Contacto previo obligatorio:** se requiere autorización previa del desarrollador.
> * **Reparto de ingresos:** si genera ingresos de cualquier tipo (anuncios, donaciones, suscripciones, etc.), el 50 % se entrega al desarrollador original, previo acuerdo.
> * **Créditos intactos:** no se puede eliminar, ocultar ni modificar el nombre del desarrollador, la identidad de la app ni su firma digital.
> * **Sin venta no autorizada:** no puede venderse ni ofrecerse como producto de pago sin consentimiento explícito y por escrito.
> * **Incumplimiento:** toda redistribución no autorizada será reportada (incluso por DMCA) y removida, y el responsable quedará vetado de futuras versiones, actualizaciones y soporte.
>
> Para solicitar autorización o coordinar una colaboración, escribe por correo, Discord o GitHub.

<sub>Última actualización del README: 10 de diciembre de 2026 (versión 3.25).</sub>
