# Plan: reproducción de vídeos musicales en Liora

Estado: lógica y reproductor de vídeo reconstruidos. Vídeo verificado en
dispositivo (VP9 y AVC a 1080p). Pendiente: pulir casos de contenido que
YouTube solo expone por SABR/HLS y valorar `TextureView` para efectos.

## Notas de depuración en dispositivo

- **Red con IPv6 roto.** La red móvil anuncia IPv6 pero no lo enruta; las
  peticiones se quedaban colgadas hasta agotar el tiempo de espera. Por eso
  ahora se usa `extensions/net/Ipv4FirstDns.kt` en el cliente Ktor de
  `YoutubeResolver` y en el OkHttp de BotGuard: las direcciones IPv4 van
  delante sin descartar IPv6. Con esto, el warm-up del PO token pasa de
  colgarse a completar en ~5 s y la búsqueda vuelve a devolver resultados.
- **Búsqueda vacía en la UI.** No era la red: la pantalla de búsqueda abre en
  la pestaña «Biblioteca». Hay que elegir «Global» para que consulte a
  YouTube Music. Con «Global» los resultados aparecen.
- **Tiempos de extracción ampliados** en redes lentas: extracción de vídeo
  30 s, prueba del CDN 8 s, PO token 30 s e inicialización del WebView 40 s.
  El warm-up se deduplica con un `Mutex` para que no se creen varios WebView
  a la vez.
- **`googlevideo` devolvía 403.** Las URLs del CDN ya vienen firmadas; mandar
  la firma OAuth del usuario (`Authorization` y `X-Goog-*`) hacía que
  respondieran 403. `PolicyHttpDataSource` ahora envía solo la `Cookie` a
  `*.googlevideo.com`, igual que la prueba del CDN que responde 206.
- **Primer fotograma lento.** En una prueba el flujo de vídeo tardó ~30 s en
  sonar (justo el `readTimeout` de 30 s de `PolicyHttpDataSource`) y luego
  arrancó sin error. Se añadieron trazas de tiempo por petición
  (`Fuente <host> respondió <código> en N ms`) para localizar qué host se
  cuelga; la sospecha es la misma red con IPv6 roto, que `HttpURLConnection`
  no puede evitar con el `Dns` de OkHttp.
- **Falso negativo al comprobar la UI.** Si otra app está en primer plano, un
  `uiautomator dump` no contiene «Pantalla completa» aunque el vídeo esté
  activo. Hay que comprobar antes que `mCurrentFocus` sea `com.liora.android`.
- **El tracking de YouTube re-resuelve el audio.** `reportPlaybackStarted`
  llama a `resolve(videoId)` sin vídeo justo al empezar a sonar; no cambia la
  pista ni el modo, pero aparece como `stream extraction started
  wantVideo=false` en los registros.

Referencia de diseño: arquitectura de vídeo de BitChord
(`bitchordreference/BitChord-main`).

## Objetivo

Reproducir el vídeo musical de la pista actual sin desincronizar audio y
vídeo, sin perder la posición ni la cola (álbum/playlist), y volviendo a
audio de forma transparente si el flujo falla.

## Arquitectura actual

- Un único `ExoPlayer` en `service/PlaybackService.kt` (fuente de verdad).
- La UI habla por `MediaController` desde `ui/viewmodel/MusicViewModel.kt`.
- `data/video/VideoPlaybackIntent.kt` guarda la intención de vídeo de toda la
  sesión (singleton de proceso). `PlaybackService` la consulta al construir
  cada fuente, de modo que las canciones que ya estaban en la cola también
  piden vídeo aunque su `MediaItem` se creara antes.
- Una pista que falla se suprime con `VideoPlaybackIntent.suppress(id)`; la
  intención global sigue activa para la siguiente canción. Al volver a pulsar
  «Ver versión en vídeo» se limpian las supresiones y se reintenta.
- Estados de la UI: `VideoModeState` (`AudioOnly / Loading / Active / Error`)
  en `data/video/VideoModeState.kt`. `Loading` y `Active` mantienen el
  reproductor de vídeo visible; al cambiar de canción se pasa a `Loading` y
  ExoPlayer lo sube a `Active` cuando llega una pista de vídeo soportada.
- Fuente combinada: `MergingMediaSource(audio, vídeo)` para flujos
  progresivos y HLS para los que lo requieren (`YouTubeVideoMediaSource`).
- Fallback: `ACTION_VIDEO_STREAM_UNAVAILABLE` → `onVideoStreamUnavailable()`
  y `onPlayerError` reconstruyen la pista actual solo como audio, en la misma
  posición y sin saltar de canción. Un segundo fallo deja de reintentar.
- Calidades: `data/video/VideoTrackPolicy.kt` limita por red (1080p en Wi-Fi,
  720p en datos) y ordena códecs con preferencia por hardware.
- PO tokens: `extensions/youtube/potoken/` genera tokens BotGuard para que
  InnerTubeX pueda elegir clientes con vídeo.

## Reproductor a pantalla completa

`FullscreenVideoPlayer` en `ui/player/PlayerUi.kt`:

- Vídeo a pantalla completa en horizontal, con fondo a pantalla completa.
- Portada de la canción arriba a la izquierda, título y artista.
- Botón de salir arriba a la derecha; botones centrales anterior / play-pausa
  / siguiente con estilo glass.
- Barra de progreso inferior con tiempo actual y restante.
- Los controles se ocultan a los 3 s mientras se reproduce y se mantienen en
  pausa. El fade/blur de los bordes solo se pinta mientras los controles están
  visibles.
- Si no hay canción siguiente (o anterior), el botón correspondiente se ve
  semitransparente y no responde.
- La pantalla completa no se cierra al cambiar de canción: si la siguiente
  pista tiene vídeo, se muestra su flujo; solo se sale si el modo vídeo deja
  de estar disponible.

## Portada al volver a audio

Al activar el vídeo se reproduce el videoclip encontrado con `resolveVideo`,
que puede ser otro upload (título y miniatura distintos). `toggleVideoVersion`
copia a esa pista el título, artista, álbum y `artworkUrl` del tema de audio
original, de modo que al volver a «Ver versión en audio» la ficha muestra la
portada de la canción (estilo YouTube Music/Apple Music) y no la miniatura del
videoclip. `ArtworkRepository.rememberArtwork` sigue ignorando las miniaturas
de `i.ytimg.com`, así que la portada del proveedor prevalece.

## Restricciones

- No crear un segundo `ExoPlayer`: audio y vídeo deben compartir reloj.
- No reemplazar la *timeline* completa al cambiar de modo (se perdería la
  cola); se reemplazan el ítem actual y los siguientes.
- La UI no puede llamar `setVideoTextureView` (es de `ExoPlayer`): con
  `MediaController` hay que pasar una `Surface`.
- El contenido de YouTube se resuelve por las extensiones existentes; no se
  añade extracción propia ni se eluden protecciones.
- Mantener intactos navegación, búsqueda, mini reproductor y el morph
  reproductor/navegación.

## Pendiente

| # | Tarea | Dónde | Riesgo |
|---|-------|-------|--------|
| 1 | Probar más contenido; algunos vídeos solo se ofrecen por SABR/HLS y caen a audio | extracción | medio |
| 2 | Valorar `TextureView` para recortar esquinas/efectos y liberar superficie en `ON_STOP` | `VideoPlayerSurface` | alto (visual) |
| 3 | Caché de vídeo solo si se añade `SimpleCache` | `PlaybackService` | bajo |

## Criterios de aceptación

- Alternar audio ↔ vídeo mantiene posición (±100 ms), estado de reproducción
  y la cola completa.
- Un fallo de vídeo devuelve a audio en la misma posición, sin saltar pista.
- La calidad elegida no rompe la reproducción en equipos sin decoder AV1.
- Cambiar de canción con vídeo no abandona la pantalla completa.
- `compileDebugKotlin` e `installDebug` correctos; sin regresiones en el
  reproductor actual.
