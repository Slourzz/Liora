package com.liora.android.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
)

@Composable
internal fun rememberSongArtworkState(song: Song, sizePx: Int): SongArtworkState {
    val context = LocalContext.current
    val tracker = LocalHomeArtworkTracker.current
    val cacheIdentity = remember(song.id, song.contentUri, song.albumArtUri, song.dateModified) {
        listOf(song.id, song.contentUri, song.albumArtUri, song.dateModified)
    }
    var state by remember(cacheIdentity, sizePx) {
        val cached = if (sizePx > 0) {
            ArtworkRepository.peekDisplayArtwork(song, sizePx)?.asImageBitmap()
        } else {
            null
        }
        mutableStateOf(SongArtworkState(bitmap = cached, loading = cached == null))
    }

    LaunchedEffect(cacheIdentity, sizePx, tracker) {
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
    return state
}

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
    Box(
        modifier = modifier
            .onSizeChanged { measured ->
                val nextSize = ArtworkRepository.displaySizeForCard(measured.width, measured.height)
                if (nextSize > 0 && nextSize != targetSizePx) targetSizePx = nextSize
            }
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val state = rememberSongArtworkState(song, sizePx = targetSizePx)
        val artwork = state.bitmap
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
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .shimmerWhileWorking(durationMs = 1200, baseAlpha = 1f),
            )

            else -> Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = tint,
            )
        }
    }
}
