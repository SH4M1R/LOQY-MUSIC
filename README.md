# LOQY Music 1.0 — Reproductor de audio Android

Aplicación Android personal, **sin anuncios, sin cuenta, sin backend, sin acceso a Internet y sin analítica**. Se inspira en el esquema de navegación de reproductores modernos como Spotify, pero utiliza la identidad LOQY (fondo negro/azul marino, cian `#00B8D4` y azul eléctrico `#168FFF`).

## Qué funciona en el proyecto

- Indexación de canciones y audios de tu dispositivo con `MediaStore` (incluye la carpeta de descargas que Android indexe).
- Importar archivos individuales por medio del selector seguro de archivos de Android (`ACTION_OPEN_DOCUMENT`).
- Archivos MP3, M4A, AAC, FLAC, WAV, OGG y otros **si el códec del dispositivo los admite**.
- Reproducción local con `Media3 / ExoPlayer` y notificación multimedia del sistema.
- Sigue reproduciendo al bloquear la pantalla o cambiar de aplicación.
- Reproducir / pausar, siguiente / anterior, buscar posición, reproducción aleatoria y repetición.
- Velocidad 0.75×, 1×, 1.25×, 1.5×, 2× (útil para audios de voz).
- Biblioteca con canciones, favoritos, playlists, artistas y álbumes.
- Crear y eliminar playlists; agregar y quitar canciones sin eliminar los archivos físicos.
- Búsqueda por título, artista y álbum.
- Carátula embebida, cuando el archivo disponga de ella.
- Historial de audios reproducidos y sección de recientes, todo guardado localmente.

**No incluye** streaming de Spotify, acceso a bibliotecas de otras cuentas, servidor remoto, descargas de videos, extracción de DRM ni descarga automática de carátulas desde Internet.

## Diseño de la interfaz

Interfaz limpia inspirada en la estructura de Spotify, conservando la paleta LOQY:

- **Inicio**: saludo según la hora, accesos rápidos en cuadrícula, estante horizontal de recientes y lista de lo último añadido.
- **Buscar**: campo de búsqueda claro y tarjetas "Explorar todo".
- **Biblioteca**: filtros tipo píldora, orden, y filas con carátula (circular para artistas).
- **Álbum / artista / playlist**: cabecera con degradado tomado de la carátula, aleatorio y botón de reproducir.
- **Reproductor**: carátula grande, fondo con el color de la carátula, barra de progreso fina y controles claros.
- **Mini reproductor** con Me gusta, progreso y color de la carátula.
- Botón "Atrás" del sistema funciona dentro del reproductor y de las colecciones.
- Carátulas con caché en memoria y consulta de posición solo mientras suena algo (menos batería).

## Funciones añadidas (v3)

- **Cola de reproducción**: ver, reordenar, quitar y saltar a cualquier canción; "Reproducir a continuación" y "Añadir a la cola" en el menú ⋮.
- **Temporizador de apagado**: 15 a 90 minutos o al terminar la canción.
- **Retoma tu última sesión**: cola y posición, en pausa, al abrir la app.
- **Ecualizador** (presets, bandas y graves) y **saltar silencios**.
- **Playlists**: renombrar y reordenar canciones.
- **Tus más escuchadas** en Inicio (contador de reproducciones).
- **Carpetas** como filtro de la biblioteca y **separación de audios cortos** (Ajustes).
- **Editar información** (título, artista, álbum) sin tocar el archivo de audio.
- **Letras**: importa un `.lrc` (sincronizado) o `.txt` por canción.
- **Gestos**: desliza la carátula o el mini reproductor para cambiar de canción; desliza hacia arriba el mini reproductor para abrirlo.
- **Ajustes**: tamaño del texto y **copia de seguridad** exportable/restaurable (JSON).

## Funciones añadidas (v4)
- **Logo propio**: tu logo redondo es el icono de la app (adaptable + monocromo), el logo de Inicio y Biblioteca y el del widget.
- **Mezcla** (Inicio): cola automática con canciones parecidas a la actual, tus más escuchadas y favoritas.
- **Listas inteligentes**: añadidas esta semana, nunca escuchadas, olvidadas (+60 días) y audios largos.
- **Historial** completo con borrado y **Tu resumen** (estilo Wrapped, 100 % local).
- **Marcador en audios largos** (más de 20 min): retoma donde lo dejaste.
- **Buscador de duplicados** (se ocultan, no se borran archivos) y opción de mostrarlos otra vez.
- **Normalizar volumen** (ReplayGain si el archivo lo trae) y **fundido suave** al pausar/reanudar.
- **Repetir A-B**, saltos de -10 s / +30 s en el reproductor.
- **Ecualizador por salida** (altavoz, cables, Bluetooth).
- **Selección múltiple** (mantén pulsada una canción), **índice A-Z** (orden por Nombre), **compartir canción**.
- **Estilo de reproductor** con fondo difuminado, **color de acento**, **modo claro/oscuro/sistema**.
- **Widget** de pantalla de inicio (anterior / play-pausa / siguiente).
- **M3U**: importar listas y exportar playlists.

## DJ LOQY (v5)
- Botón **DJ LOQY** en Inicio: elige un set (Mezcla de todo, Tus clásicos, Redescubre, Más de este artista).
- Arma la cola con tus hábitos (reproducciones, favoritas, historial), evita repetir artista seguido y la rellena sola.
- **Habla entre canciones** con la voz de Android (sin Internet) y baja la música mientras habla. Ajustes → DJ LOQY: activar voz y cuánto habla.
- No usa IA ni servidores: las frases salen de plantillas con tus propios datos. Si tu teléfono no tiene voz en español instalada, usará el idioma del sistema.

## Borrar música y límite de duración (v6)
- **Eliminar del teléfono**: menú ⋮ de cada canción, o selección múltiple (mantén pulsada) → icono de papelera. Android pide confirmación; los audios importados a mano solo se quitan de LOQY.
- **Límite de duración** (Ajustes → Biblioteca): por defecto 1 min. Lo más corto no cuenta como música (Canciones, Buscar, Mezcla, DJ, carpetas) y queda en “Audios cortos”, desde donde puedes borrarlo.

## Novedades v7
- **DJ LOQY mejorado**: bloques de 4 canciones con cierre y apertura, frases con tus datos (añadida hace un año, artista del mes, rachas, día de la semana), aprende de tus saltos y cambia de aire, pedidos en texto ("algo tranquilo", "para entrenar", un artista), sets por etiqueta, modos Para dormir (se apaga en 30 min) y Para despertar, y voz configurable (voz, velocidad, tono).
- **Etiquetas y estados de ánimo** propios, **valoración con estrellas** y "No usar en DJ" (menú ⋮ → Etiquetas y valoración). Filtro Etiquetas en Biblioteca y lista inteligente "Mejor valoradas".
- **Fundido entre canciones** (Ajustes → Reproducción): baja el final y sube el inicio. No es una mezcla con solapamiento real.
- **Visualizador** de espectro en el reproductor (pide permiso de micrófono; solo lee el audio de LOQY).
- **Despertador con música** (Ajustes → Herramientas): alarma del sistema, volumen que sube poco a poco.
- **Recortar audio** (menú ⋮): guarda un fragmento como archivo nuevo en Música/LOQY. MP3 y M4A/AAC, Android 10+.
- **Limpiar títulos** en masa y **Estadísticas** (horas, días, rachas, artistas del mes).

## Internet y DJ (v9)
- **Ajustes → Internet**: activa la música de Internet (apagada por defecto) y pega tu `client_id` gratuito de Jamendo (devportal.jamendo.com). Las radios no necesitan clave.
- **Jamendo** y **Radio** (Inicio): busca, filtra por género y reproduce. En Radio puedes marcar emisoras favoritas con la estrella.
- **DJ LOQY con Internet** (aparece al activar la música de Internet): *Jamendo*, *Tu música + Jamendo* y *Radio por Internet* (cambia de emisora cada 10 min y la presenta). Si le pides algo que no hay en tu teléfono ("algo de jazz"), busca en Jamendo.
- Las canciones de Internet no cuentan en tu historial ni en tus estadísticas, y no se pueden guardar en playlists.
- Las radios usan HTTP además de HTTPS, por eso el manifiesto permite tráfico sin cifrar.

## Requisitos

- Android **8.0 o superior** (API 26). Compilado para SDK 35 y probado solo mediante validaciones estáticas; **no se pudo compilar ni ejecutar un APK en este entorno**.
- Android Studio compatible con Android Gradle Plugin 8.7.3.
- JDK 17.
- Conexión a Internet en el ordenador **solo en la primera compilación** para obtener Gradle y dependencias. La app no tiene permiso de Internet.

## Generar APK con Android Studio (Windows)

1. Extraer el ZIP en una carpeta, por ejemplo `D:\LOQY_Music`. No abrir el ZIP directamente.
2. En Android Studio: **File > Open** y elegir la carpeta `LOQY_Music` (la que contiene `settings.gradle.kts`).
3. Dejar que Android Studio sincronice el proyecto. Instalar Android SDK Platform 35 si lo solicita. Seleccionar **Gradle JDK 17**.
4. Menú **Build > Build App Bundle(s) / APK(s) > Build APK(s)** (o **Build > Build APK(s)** según versión).
5. Localizar `app\build\outputs\apk\debug\app-debug.apk`.
6. Copiar el archivo APK al celular e instalarlo. Conceder permiso de audio cuando la app lo solicite.

También puedes compilarlo en Windows desde terminal:

```bat
gradlew.bat assembleDebug
```

El archivo `gradlew.bat` descarga el **Gradle Wrapper oficial 8.9** desde `services.gradle.org` si hace falta y verifica su SHA-256. Gradle después descarga la distribución 8.9 y verifica su SHA-256 indicado en `gradle-wrapper.properties`.

## Uso con LOQY Downloader

1. Guarda tus MP3 en `Descargas/LOQY` con LOQY Downloader.
2. En LOQY Music concede acceso a los audios del dispositivo.
3. Pulsa **Actualizar biblioteca**; Android puede tardar en indexar algunos archivos.
4. Si no aparece un archivo, toca **Importar audio** y selecciónalo manualmente. Se conserva el permiso de lectura de los documentos elegidos cuando el proveedor Android lo permite.

## Privacidad y permisos

- `READ_MEDIA_AUDIO` (Android 13+) o `READ_EXTERNAL_STORAGE` (Android 8–12): para encontrar audios del dispositivo.
- `FOREGROUND_SERVICE` y `FOREGROUND_SERVICE_MEDIA_PLAYBACK`: para mantener el audio mientras usas otras aplicaciones o bloqueas el teléfono.
- **Sin** `INTERNET`, **sin** acceso a contactos, cámara, ubicación o micrófono.
- Favoritos, historial y playlists se guardan en preferencias privadas de la aplicación.
- Eliminar una playlist **no borra** tus archivos de música.

## Archivos principales

```
app/src/main/java/com/loqy/music/
├── MainActivity.kt            # Permisos, control multimedia, estado Compose
├── data/MusicRepository.kt    # MediaStore, importación, favoritos, playlists
├── playback/MusicService.kt   # MediaSessionService + ExoPlayer
└── ui/
    ├── MusicApp.kt            # Pantallas Home, Buscar, Biblioteca, Reproductor
    └── Theme.kt               # Paleta LOQY
```

## Personalización

- Colores: `ui/Theme.kt`.
- Nombre de la app: `AndroidManifest.xml` (`android:label`).
- Identificador de paquete: `app/build.gradle.kts` (`applicationId`).
- Icono de la app: recursos `mipmap-*` y `drawable/ic_launcher_foreground.png`.
- Archivo `ICONO_LOQY_MUSIC.png` incluido como recurso visual en el ZIP.

## Límites conocidos de la versión 1.0

- No sincroniza bibliotecas ni playlists con Internet.
- No es un cliente del servicio Spotify.
- La clasificación de descargas depende del escaneo multimedia de Android; el selector de archivos es el respaldo.
- No elimina ni edita los metadatos físicos de los audios.
- No se realizó compilación en un dispositivo real en este entorno; si Android Studio muestra algún error de dependencias o SDK, el mensaje exacto permite corregirlo.

Código entregado para **uso personal**. Esta versión no contiene contenido musical ni material protegido de terceros.

## v11
- Jamendo eliminado. Inicio tiene "YouTube" y "Radio". DJ LOQY: un toque y empieza (otro toque lo detiene). Radio: descarta listas .m3u8/.pls y estaciones caídas.

## YouTube + diseño tipo Spotify (v10)
- **Buscar** (Inicio → Jamendo/Radio): pantalla rediseñada con buscador redondeado, estante "Popular ahora", cuadrícula "Explorar todo" por género, "Mejor resultado" y lista de canciones. Pestañas: Música (Jamendo), Radio y **YouTube**.
- **YouTube (solo audio)**: usa NewPipeExtractor dentro del teléfono (sin servidor). La canción se guarda como `youtube:VIDEO_ID`; la URL real se resuelve al reproducir (ResolvingDataSource en MusicService) y se cachea 3 h. Si un enlace falla, se reintenta una vez y luego pasa a la siguiente.
- Requiere Gradle sync (JitPack + desugaring). Licencia de NewPipeExtractor: GPL-3.0. Uso sujeto a los términos de YouTube; puede romperse si YouTube cambia su sistema (actualiza la versión de la librería).

## v12
- DJ LOQY mezcla tu música con descubrimientos de YouTube según tus artistas más escuchados (sin repetir lo que ya tienes). Quitados Álbumes y Artistas. Resumen y Estadísticas ahora están en Ajustes → Tu música.

## v13
- YouTube cuenta en playlists, historial, estadísticas y favoritos (se guardan título/artista/duración al reproducir).
- Pega un enlace de video o playlist de YouTube en Buscar → YouTube; botón "Guardar playlist".
- "Buscar «…» en YouTube" desde la pestaña Buscar.
- Letras sincronizadas automáticas (lrclib.net) cuando no hay letra guardada.
- DJ: botón de micrófono (pedir por voz) y chips Gimnasio/Estudio/Fiesta/Relax/Dormir.
- Menú ⋮ → "Iniciar radio de esta canción".
- Temporizador: "Después de 3/5/10 canciones".

## v14
- DJ LOQY (con Internet): bloques de 5 canciones = 3 tuyas + 2 nuevas de YouTube (tuya, tuya, nueva, tuya, nueva). Cada bloque usa otra búsqueda (artistas que escuchas o géneros distintos) para no repetir género. El DJ cierra el bloque cada 5 canciones.
- Perfil: Ajustes → Perfil (nombre y foto). Sale en Inicio y DJ Loki te saluda por tu nombre.

## v15
- DJ: ya no se queda en silencio. Revisa la cola cada 20 s, rellena si se acaba (con tu música al instante) y un bloque online atascado se libera a los 45 s.
