# Portadas animadas

Extensión opcional que sustituye la carátula quieta por la portada animada de
Apple Music mientras suena una canción. Está basada en
[apple-music-animated-artworks](https://github.com/m8tec/apple-music-animated-artworks)
y se puede activar, desactivar o desinstalar como cualquier otra extensión.

## Por qué es una extensión

No forma parte del reproductor: Liora no sabe de dónde salen las animaciones,
solo pregunta al contrato `ArtworkProvider`. Si la extensión no está instalada
o está apagada, no se hace ninguna petición y todo sigue como antes. Así el
usuario decide si quiere el tráfico y las dependencias externas.

- Tipo de proveedor: `ProviderType.ARTWORK` (`artwork_provider`).
- Extensión integrada: `app/src/main/assets/extensions/animated-artwork/`.
- Dominios permitidos: `artwork.m8tec.top`, `itunes.apple.com` y
  `*.itunes.apple.com`.
- Al arrancar se siembra en `files/extensiones/instaladas/` si falta. Si el
  usuario la desinstala, `removedBundledExtensions` evita que vuelva sola. Si
  cambia la versión empaquetada, se actualiza y se vacía la caché.

## Cómo se resuelve una portada

La API del proyecto busca por **artista y álbum**, no por canción. Por eso la
extensión hace dos pasos:

1. Si la pista trae un álbum que no es solo el título del sencillo, pregunta
   directamente a `https://artwork.m8tec.top/api/v1/artwork/search`.
2. Si no hay resultado, usa el catálogo de iTunes
   (`https://itunes.apple.com/search?term=…&entity=song`) para traducir
   título + artista a los álbumes probables y vuelve a preguntar a la API. Se
   prueban como mucho cuatro álbumes, priorizando la coincidencia exacta del
   título.

La respuesta trae `url` (cuadrada) y `url_tall` (vertical). Liora comprueba
que el dominio de la URL está permitido antes de reproducirla.

Algunas canciones no tienen portada animada: en ese caso se devuelve `null` y
se mantiene la carátula normal.

## Caché

`AnimatedArtworkCache` guarda el resultado por canción (título + artista +
álbum) en dos niveles:

- `LruCache` en memoria, para cambiar de canción y volver sin repetir.
- `SharedPreferences` (`liora_animated_artwork`), para conservarlo entre
  arranques.

Una portada encontrada vale 30 días; un «no hay» se reintenta a las 6 horas.
La caché se vacía al activar/desactivar la extensión, al desinstalarla y al
actualizar la extensión integrada. Sin proveedor activo ni siquiera se lee.

## Reproducción y UI

`AnimatedArtworkSurface` crea un `ExoPlayer` propio, silenciado, en bucle y con
la pista de audio desactivada, sobre un `HlsMediaSource`. Es independiente del
reproductor de música: no toca la cola, el reloj ni el estado de reproducción.

- La carátula estática se queda debajo como respaldo: si el HLS tarda o falla,
  se sigue viendo la portada de siempre.
- Solo se pinta en modo audio; el vídeo musical manda cuando está activo.
- Con portada animada se fuerza la **portada inmersiva** y se desactiva el
  gesto de mantener pulsado que vibra y cambia de modo. Al desactivar la
  extensión, el modo vuelve a obedecer al ajuste del usuario y el gesto vuelve.
- En modo inmersivo la portada animada hereda el mismo fundido que la carátula
  quieta para integrarse con el fondo.

## Criterios de aceptación

- Con la extensión activa, una canción con portada animada (por ejemplo
  «Blinding Lights» de The Weeknd) muestra el HLS en bucle en modo inmersivo.
- El gesto de mantener pulsado no cambia de modo mientras hay animación.
- Al desactivar la extensión, la animación desaparece al instante y el gesto
  vuelve a funcionar.
- La segunda reproducción de la misma canción no repite la petición a la API.
- Sin álbum fiable, la resolución por iTunes encuentra el disco o se queda en
  la carátula estática sin romper la reproducción.
