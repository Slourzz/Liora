package com.liora.android.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.isMarkedDownloaded
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.DownloadedCheck
import com.liora.android.ui.components.LioraCircleAction
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.SmartArtworkLoader
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.theme.isDark
import com.liora.android.ui.viewmodel.ProviderCollectionPage
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * La ficha de un álbum o una lista al estilo de la pantalla de referencia:
 * portada grande, fondo sacado de la propia portada, título, artista,
 * metadatos, acciones y la lista numerada de pistas.
 *
 * La cabecera se pinta con lo que ya trajo la búsqueda; las pistas se piden
 * por detrás y aparecen cuando están. Así tocar un álbum no espera a YouTube.
 */
@Composable
internal fun ProviderCollectionScreen(
    page: ProviderCollectionPage,
    bottomPadding: Dp,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (ProviderTrack) -> Unit,
    onDownload: (ProviderTrack) -> Unit,
    onDownloadCollection: () -> Unit,
    onAddToQueue: (ProviderTrack) -> Unit = {},
    onPlayNext: (ProviderTrack) -> Unit = {},
) {
    val collection = page.collection
    val meta = collection.meta()
    val coverUrl = largeProviderArtwork(collection.artworkUrl, size = 1024)
    val context = LocalContext.current
    var accent by remember(coverUrl) { mutableStateOf<Color?>(null) }
    LaunchedEffect(coverUrl) {
        accent = null
        if (coverUrl == null) return@LaunchedEffect
        accent = withContext(Dispatchers.IO) {
            runCatching {
                SmartArtworkLoader.load(context, coverUrl, 1024)
                    ?.let(ArtworkRepository::colorFor)
            }.getOrNull()
        }
    }

    val scheme = MaterialTheme.colorScheme
    val base = accent ?: if (collection.id.equals("VLLM", ignoreCase = true)) Color(0xFFB33380) else scheme.primary
    val dark = scheme.isDark
    val topColor = if (dark) {
        lerp(Color.Black, base, 0.62f)
    } else {
        lerp(Color.White, base, 0.34f)
    }
    val middleColor = if (dark) {
        lerp(scheme.background, base, 0.24f)
    } else {
        lerp(scheme.background, base, 0.14f)
    }
    val top by animateColorAsState(topColor, label = "collection-top")
    val middle by animateColorAsState(middleColor, label = "collection-middle")

    val minutes = ((page.tracks.sumOf { it.durationMs } + 59_999L) / 60_000L).toInt()
    val metadata = buildList {
        if (meta.type.isNotBlank()) add(meta.type)
        if (meta.year.isNotBlank()) add(meta.year)
        if (!page.loading && page.tracks.isNotEmpty()) {
            add(if (page.tracks.size == 1) "1 Pista" else "${page.tracks.size} Pistas")
            if (minutes > 0) add("$minutes min")
        }
    }.joinToString(" · ")

    val artist = meta.artist.ifBlank {
        page.tracks.firstOrNull()?.artist.orEmpty()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // La fuente Prismal contiene el fondo y la lista completa. Al desplazarse,
        // el botón Atrás refracta las portadas y filas que pasan por debajo.
        // Las acciones del encabezado usan acabado translúcido sin leer esta misma
        // fuente; el Atrás permanece como hermano fuera de la capa capturada.
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState)
                .background(
                    Brush.verticalGradient(
                        listOf(top, middle, scheme.background),
                    ),
                ),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = 64.dp, bottom = bottomPadding + 24.dp),
            ) {
            item(key = "collection-header") {
                CollectionHeader(
                    collection = collection,
                    coverUrl = coverUrl,
                    artist = artist,
                    metadata = metadata,
                    tracks = page.tracks,
                    downloading = downloading,
                    downloaded = downloaded,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    onPlay = onPlay,
                    onDownload = onDownload,
                    onDownloadCollection = onDownloadCollection,
                )
            }

            when {
                page.loading -> item(key = "collection-loading") {
                    CollectionLoading()
                }

                page.error != null -> item(key = "collection-error") {
                    CollectionError(
                        message = page.error,
                        onRetry = onRetry,
                    )
                }

                else -> itemsIndexed(
                    items = page.tracks,
                    key = { _, track -> "collection-${track.providerId}-${track.id}" },
                ) { index, track ->
                    CollectionTrackRow(
                        index = index,
                        track = track,
                        artworkFallback = coverUrl,
                        progress = downloading[track.downloadKey()],
                        downloaded = track.isMarkedDownloaded(downloaded),
                        onPlay = { onPlay(track) },
                        onDownload = { onDownload(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPlayNext = { onPlayNext(track) },
                    )
                }
            }

            item(key = "collection-bottom") { Spacer(Modifier.height(12.dp)) }
            }
        }

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = top,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        LibraryBackBar(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopStart),
        )
    }
}

@Composable
private fun CollectionHeader(
    collection: ProviderCollection,
    coverUrl: String?,
    artist: String,
    metadata: String,
    tracks: List<ProviderTrack>,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onPlay: (ProviderTrack) -> Unit,
    onDownload: (ProviderTrack) -> Unit,
    onDownloadCollection: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (collection.id.equals("VLLM", ignoreCase = true) && coverUrl.isNullOrBlank()) {
                // La playlist especial de Me gusta no siempre trae thumbnail
                // en browse; usa el mismo arte estable de su tarjeta en Library.
                LikedSongsArtwork(
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .aspectRatio(1f)
                        .shadow(28.dp, RoundedCornerShape(22.dp), clip = false)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                )
            } else {
                SmartArtwork(
                    source = coverUrl,
                    iconSize = 72.dp,
                    maxSizePx = 1024,
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .aspectRatio(1f)
                        .shadow(28.dp, RoundedCornerShape(22.dp), clip = false)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                )
            }
        }

        Text(
            text = collection.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, top = 22.dp),
        )

        if (artist.isNotBlank()) {
            Text(
                text = artist,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, top = 5.dp),
            )
        }

        if (metadata.isNotBlank()) {
            Text(
                text = metadata,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, top = 6.dp),
            )
        }

        CollectionActions(
            tracks = tracks,
            downloading = downloading,
            downloaded = downloaded,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            onPlay = onPlay,
            onDownload = onDownload,
            onDownloadCollection = onDownloadCollection,
        )
    }
}

@Composable
private fun CollectionActions(
    tracks: List<ProviderTrack>,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onPlay: (ProviderTrack) -> Unit,
    onDownload: (ProviderTrack) -> Unit,
    onDownloadCollection: () -> Unit,
) {
    val allDownloaded = tracks.isNotEmpty() &&
        tracks.all { it.isMarkedDownloaded(downloaded) }
    val active = tracks.any { downloading.containsKey(it.downloadKey()) }
    val overall = if (tracks.isEmpty()) {
        0f
    } else {
        tracks.map { track ->
            downloading[track.downloadKey()]
                ?: if (track.isMarkedDownloaded(downloaded)) 1f else 0f
        }.average().toFloat()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CollectionCircleButton(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            nonGlassBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.34f),
            nonGlassBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            onClick = { tracks.randomOrNull()?.let(onPlay) },
        ) {
            Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = "Reproducir en aleatorio",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.onSurface)
                .clickable { tracks.firstOrNull()?.let(onPlay) }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Reproducir",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.surface,
                fontWeight = FontWeight.Bold,
            )
        }

        CollectionCircleButton(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            nonGlassBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.34f),
            nonGlassBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            onClick = onDownloadCollection,
        ) {
            when {
                active -> DownloadProgressRing(progress = overall, size = 24.dp)
                allDownloaded -> DownloadedCheck(
                    size = 24.dp,
                    tint = MaterialTheme.colorScheme.onSurface,
                )

                else -> Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Descargar el álbum",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun CollectionCircleButton(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    nonGlassBackground: Color,
    nonGlassBorder: Color? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    LioraCircleAction(
        onClick = onClick,
        // El control vive dentro de la capa glassSource de la colección.
        // Usar el mismo backdrop aquí haría que el contenido se copiara a sí mismo
        // durante prepareTreeImpl del RenderThread. El botón Atrás externo sí
        // mantiene el material Prismal refractivo.
        liquidGlass = false,
        backdrop = backdrop,
        size = 56.dp,
        nonGlassBackground = nonGlassBackground,
        nonGlassBorder = nonGlassBorder,
        content = content,
    )
}

@Composable
private fun CollectionTrackRow(
    index: Int,
    track: ProviderTrack,
    artworkFallback: String?,
    progress: Float?,
    downloaded: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
) {
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentAddToQueue by rememberUpdatedState(onAddToQueue)
    val swipeThresholdPx = with(density) { 82.dp.toPx() }
    var dragOffset by remember(track.id) { mutableFloatStateOf(0f) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = dragOffset }
            .pointerInput(track.providerId, track.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount ->
                        dragOffset = (dragOffset + amount).coerceIn(0f, swipeThresholdPx * 1.3f)
                    },
                    onDragEnd = {
                        if (dragOffset >= swipeThresholdPx) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentAddToQueue()
                        }
                        dragOffset = 0f
                    },
                    onDragCancel = { dragOffset = 0f },
                )
            }
            .clickable(onClick = onPlay)
            .padding(start = 24.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp),
        )
        Spacer(Modifier.width(10.dp))
        SmartArtwork(
            source = track.artworkUrl?.takeIf(String::isNotBlank) ?: artworkFallback,
            maxSizePx = 256,
            iconSize = 18.dp,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.artist.isNotBlank()) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (progress != null) {
            DownloadProgressRing(
                progress = progress,
                size = 22.dp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        } else if (downloaded) {
            DownloadedCheck(
                size = 20.dp,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 13.dp),
            )
        }
        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Opciones de ${track.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Reproducir a continuación") },
                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                    onClick = { menuOpen = false; onPlayNext() },
                )
                DropdownMenuItem(
                    text = { Text("Añadir a la cola") },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                    onClick = { menuOpen = false; onAddToQueue() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            when {
                                downloaded -> "Ya descargada"
                                progress != null -> "Descargando…"
                                else -> "Descargar"
                            },
                        )
                    },
                    enabled = !downloaded && progress == null,
                    leadingIcon = {
                        when {
                            downloaded -> Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                            )

                            progress != null -> DownloadProgressRing(
                                progress = progress,
                                size = 18.dp,
                            )

                            else -> Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                            )
                        }
                    },
                    onClick = {
                        menuOpen = false
                        onDownload()
                    },
                )
            }
        }
    }
}

@Composable
private fun CollectionLoading() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Abriendo el álbum…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CollectionError(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onRetry) {
            Text("Reintentar")
        }
    }
}

/** Duración corta, como la enseñan las listas de música. */
internal fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0) return ""
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}
