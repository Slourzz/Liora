package com.liora.android.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.model.Song

/**
 * Recuerda la portada de una canción para pintarla en la interfaz.
 *
 * La búsqueda (etiqueta del archivo, teléfono o tienda) se hace en fondo, así
 * que las listas no se frenan: mientras llega devuelve null y quien la use
 * enseña su propio hueco. [sizePx] es el lado que se necesita, para no cargar
 * copias más grandes de lo que se va a dibujar.
 */
@Composable
fun rememberSongArtwork(song: Song, sizePx: Int = 256): ImageBitmap? =
    rememberSongArtworkState(song, sizePx).bitmap

/** El resultado de buscar la portada: la imagen y si la búsqueda terminó. */
internal data class SongArtworkState(
    val bitmap: ImageBitmap? = null,
    val loading: Boolean = true,
    /** Color dominante de la portada, para el hueco mientras carga. */
    val placeholderColor: Color? = null,
)

@Composable
internal fun rememberSongArtworkState(song: Song, sizePx: Int): SongArtworkState {
    val context = LocalContext.current
    val tracker = LocalHomeArtworkTracker.current
    // Cambiar el proveedor de portadas sube esta revisión: la portada se vuelve
    // a pedir sin reiniciar la app.
    val coverRevision by ArtworkRepository.coverRevision.collectAsState()
    val cacheIdentity = remember(song.id, song.contentUri, song.albumArtUri, song.dateModified) {
        listOf(song.id, song.contentUri, song.albumArtUri, song.dateModified)
    }
    var state by remember(cacheIdentity, sizePx, coverRevision) {
        val cached = if (sizePx > 0) {
            ArtworkRepository.peekDisplayArtwork(song, sizePx)?.asImageBitmap()
        } else {
            null
        }
        mutableStateOf(SongArtworkState(bitmap = cached, loading = cached == null))
    }

    // El color ya calculado se reutiliza al instante (también entre canciones
    // del mismo álbum). Si aún no existe, se saca de una miniatura de 96 px
    // mientras la portada grande termina de cargar; en cuanto la portada de
    // pantalla existe, el color se muestrea de su bitmap sin decodificar.
    var placeholderColor by remember(cacheIdentity, coverRevision) {
        mutableStateOf(ArtworkRepository.peekSeedColor(song))
    }
    LaunchedEffect(cacheIdentity, coverRevision) {
        if (placeholderColor == null) {
            placeholderColor = ArtworkRepository.seedColor(context, song)
        }
    }
    LaunchedEffect(state.bitmap) {
        if (placeholderColor == null) {
            state.bitmap?.let { shown ->
                placeholderColor = ArtworkRepository.seedColorForBitmap(song, shown.asAndroidBitmap())
            }
        }
    }

    LaunchedEffect(cacheIdentity, sizePx, tracker, coverRevision) {
        if (sizePx <= 0) return@LaunchedEffect
        val key = "song:${song.id}@$sizePx"
        tracker?.register(key)
        try {
            // Si la fila sale y vuelve a entrar al viewport, la portada ya
            // está en la caché global y se pinta desde el primer frame.
            if (state.bitmap == null) {
                val artwork = ArtworkRepository.displayArtwork(context, song, sizePx)?.asImageBitmap()
                state = SongArtworkState(bitmap = artwork, loading = false)
            }
        } finally {
            tracker?.complete(key)
        }
    }
    return state.copy(placeholderColor = placeholderColor)
}

/** El color dominante de la portada, disponible antes que la imagen. */
@Composable
fun rememberSongArtworkPlaceholderColor(song: Song?): Color? =
    song?.let { rememberSongArtworkState(it, sizePx = 0).placeholderColor }

/**
 * La portada de una canción, con su hueco mientras no llega.
 *
 * Es el mismo componente que usan las listas y las tarjetas del inicio. El
 * hueco brilla mientras se busca la imagen; si al final no hay portada, se
 * queda la nota musical.
 */
@Composable
fun SongArtworkBox(
    song: Song,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    var targetSizePx by remember(song.id, song.contentUri, song.albumArtUri, song.dateModified) {
        mutableIntStateOf(0)
    }
    val state = rememberSongArtworkState(song, sizePx = targetSizePx)
    val artwork = state.bitmap
    val placeholder = state.placeholderColor
    Box(
        modifier = modifier
            .onSizeChanged { measured ->
                val nextSize = ArtworkRepository.displaySizeForCard(measured.width, measured.height)
                if (nextSize > 0 && nextSize != targetSizePx) targetSizePx = nextSize
            }
            .background(placeholder ?: MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            artwork != null -> Image(
                bitmap = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(placeholder ?: MaterialTheme.colorScheme.surfaceContainerHighest)
                    .then(
                        if (placeholder == null) {
                            Modifier.shimmerWhileWorking(durationMs = 1200, baseAlpha = 1f)
                        } else {
                            Modifier
                        },
                    ),
            )

            else -> Icon(
                imageVector = LioraIcons.Default.MusicNote,
                contentDescription = null,
                tint = tint,
            )
        }
    }
}
