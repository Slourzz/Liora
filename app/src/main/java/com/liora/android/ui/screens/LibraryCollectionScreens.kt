package com.liora.android.ui.screens

import com.liora.android.ui.components.LioraMenuHeader
import com.liora.android.ui.components.LioraMenuHost
import com.liora.android.ui.components.LioraMenuItem
import com.liora.android.ui.components.LioraMenuQuickAction
import com.liora.android.ui.components.LioraMenuRole
import androidx.compose.ui.geometry.Rect
import com.liora.android.ui.components.lioraMenuAnchor
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.keys
import com.liora.android.data.downloads.playbackUri
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.DownloadedCheck
import com.liora.android.ui.components.LioraCircleAction
import com.liora.android.ui.components.LocalQueueSwipeBandColor
import com.liora.android.ui.components.QueueSwipeBox
import com.liora.android.ui.components.softerQueueSwipeBandColor
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.SmartArtworkLoader
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.theme.isDark
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.liora.android.ui.components.LioraIcons

/**
 * La ficha de un álbum o sencillo de la Biblioteca.
 *
 * Reutiliza el lenguaje visual de las fichas de proveedor: portada centrada y
 * nítida, fondo teñido con su color, metadatos, acciones y pistas numeradas.
 * Si la pista no está descargada y no hay red, se apaga y no se puede tocar.
 */
@Composable
internal fun LibraryReleaseScreen(
    release: LibraryReleaseItem,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    isOnline: Boolean,
    downloadable: Boolean,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    onBack: () -> Unit,
    onPlay: (index: Int) -> Unit,
    onDownloadTrack: (ProviderTrack) -> Unit,
    onDownloadAll: () -> Unit,
    onAddToPlaylist: (ProviderTrack) -> Unit,
    onAddToQueue: (ProviderTrack) -> Unit = {},
    onPlayNext: (ProviderTrack) -> Unit = {},
    onSwipeToLike: (ProviderTrack) -> Unit = {},
) {
    val listState = rememberLazyListState()

    Box(modifier = Modifier.fillMaxSize()) {
        CollectionSurface(
            coverUrl = release.artworkUrl,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            scrollableState = listState,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = 64.dp, bottom = bottomPadding + 24.dp),
            ) {
            item(key = "release-header") {
                ReleaseHeader(
                    release = release,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    downloading = downloading,
                    downloaded = downloaded,
                    downloadable = downloadable,
                    isOnline = isOnline,
                    onPlay = onPlay,
                    onDownloadAll = onDownloadAll,
                )
            }
            itemsIndexed(
                items = release.tracks,
                key = { _, track -> track.key },
            ) { index, track ->
                val playable = track.playable(isOnline)
                val progress = track.providerTrack?.let { downloading[it.downloadKey()] }
                LibraryTrackRow(
                    index = index,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                    playable = playable,
                    downloaded = track.offlinePlayable && track.providerTrack != null,
                    progress = progress,
                    isOnline = isOnline,
                    canDownload = downloadable && track.providerTrack != null,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    onPlay = { onPlay(index) },
                    onDownload = { track.providerTrack?.let(onDownloadTrack) },
                    onSwipeToQueue = track.providerTrack?.let { provider -> { onAddToQueue(provider) } },
                    onSwipeToLike = track.providerTrack?.let { provider -> { onSwipeToLike(provider) } },
                    headerArtworkUrl = release.artworkUrl,
                    quickActions = track.providerTrack?.let { provider ->
                        { dismiss ->
                            listOf(
                                LioraMenuQuickAction(
                                    label = "Siguiente",
                                    popoverLabel = "Reproducir a continuación",
                                    icon = LioraIcons.Rounded.QueuePlayNext,
                                    role = LioraMenuRole.Accent,
                                    onClick = { dismiss(); onPlayNext(provider) },
                                ),
                                LioraMenuQuickAction(
                                    label = "En cola",
                                    popoverLabel = "Añadir a la cola",
                                    icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                                    onClick = { dismiss(); onAddToQueue(provider) },
                                ),
                            )
                        }
                    },
                    actionGroups = track.providerTrack?.let { provider ->
                        { dismiss ->
                            listOf(
                                listOf(
                                    LioraMenuItem(
                                        label = "Añadir a playlist",
                                        icon = LioraIcons.AutoMirrored.Rounded.PlaylistAdd,
                                        onClick = { dismiss(); onAddToPlaylist(provider) },
                                    ),
                                ),
                            )
                        }
                    },
                )
            }
            }
        }
        // Botón flotante: se mantiene fuera de la capa que captura el scroll.
        // Así refracta las portadas y filas que pasan por debajo sin capturarse a sí mismo.
        LibraryBackBar(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopStart),
        )
    }
}

@Composable
private fun ReleaseHeader(
    release: LibraryReleaseItem,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    downloadable: Boolean,
    isOnline: Boolean,
    onPlay: (Int) -> Unit,
    onDownloadAll: () -> Unit,
) {
    val playableIndices = release.tracks.indices.filter { release.tracks[it].playable(isOnline) }
    val progress = if (release.tracks.isEmpty()) {
        0f
    } else {
        release.tracks.map { track ->
            track.providerTrack?.let { downloading[it.downloadKey()] }
                ?: if (track.offlinePlayable) 1f else 0f
        }.average().toFloat()
    }
    val active = release.tracks.any { track ->
        track.providerTrack?.let { it.downloadKey() in downloading } == true
    }
    val minutes = ((release.totalDurationMs + 59_999L) / 60_000L).toInt()
    val metadata = buildList {
        add(release.kind.label)
        add(if (release.tracks.size == 1) "1 pista" else "${release.tracks.size} pistas")
        if (minutes > 0) add("$minutes min")
        if (!release.isLocal) add("${release.downloadedCount} descargadas")
    }.joinToString(" · ")

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SmartArtwork(
                source = release.artworkUrl,
                maxSizePx = 1024,
                iconSize = 72.dp,
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(1f)
                    .shadow(28.dp, RoundedCornerShape(22.dp), clip = false)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        1.dp,
                        Color.White.copy(alpha = 0.18f),
                        RoundedCornerShape(22.dp),
                    ),
            )
        }
        Text(
            text = release.title,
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
        if (release.artist.isNotBlank()) {
            Text(
                text = release.artist,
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
                onClick = {
                    playableIndices.randomOrNull()?.let(onPlay)
                },
            ) {
                Icon(
                    imageVector = LioraIcons.Default.Shuffle,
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
                    .clickable {
                        playableIndices.firstOrNull()?.let(onPlay)
                    }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.PlayArrow,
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

            if (!release.isLocal) {
                CollectionCircleButton(
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    onClick = onDownloadAll,
                ) {
                    when {
                        active -> DownloadProgressRing(progress = progress, size = 24.dp)
                        release.allDownloaded && release.tracks.isNotEmpty() -> DownloadedCheck(
                            size = 24.dp,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )

                        else -> Icon(
                            imageVector = LioraIcons.Default.Download,
                            contentDescription = "Descargar",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }

        if (!isOnline) {
            Text(
                text = "Sin conexión: solo se pueden reproducir las pistas descargadas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 0.dp),
            )
        }
    }
}

/**
 * La ficha de una playlist. Comparte portada centrada, degradado, acciones y
 * pistas numeradas con los álbumes; añade editar, borrar y quitar canciones.
 */
@Composable
internal fun PlaylistScreen(
    playlist: LioraPlaylist,
    downloads: List<DownloadedTrack>,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    isOnline: Boolean,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (PlaylistTrack) -> Unit,
    onAddToPlaylist: (ProviderTrack) -> Unit,
    onAddToQueue: (PlaylistTrack) -> Unit = {},
    onPlayNext: (PlaylistTrack) -> Unit = {},
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val cover = playlist.coverUrl
    val listState = rememberLazyListState()

    Box(modifier = Modifier.fillMaxSize()) {
        CollectionSurface(
            coverUrl = cover,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            scrollableState = listState,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = 64.dp, bottom = bottomPadding + 24.dp),
            ) {
            item(key = "playlist-header") {
                PlaylistHeader(
                    playlist = playlist,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    isOnline = isOnline,
                    downloads = downloads,
                    onPlay = onPlay,
                    onEdit = onEdit,
                    onDelete = { confirmDelete = true },
                )
            }

            if (playlist.tracks.isEmpty()) {
                item(key = "playlist-empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = LioraIcons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(42.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Esta playlist está vacía",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Añade canciones desde Buscar, un álbum o el reproductor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = playlist.tracks,
                    key = { _, track -> track.key },
                ) { index, track ->
                    val localUri = track.localUri
                        ?: track.asProviderTrack()?.let { provider ->
                            downloads.firstOrNull { saved ->
                                saved.keys().any { it in provider.keys() }
                            }?.playbackUri()?.toString()
                        }
                    val playable = localUri != null ||
                        (isOnline && track.asProviderTrack() != null)
                    LibraryTrackRow(
                        index = index,
                        title = track.title,
                        artist = track.artist,
                        durationMs = track.durationMs,
                        playable = playable,
                        downloaded = localUri != null && track.asProviderTrack() != null,
                        progress = null,
                        isOnline = isOnline,
                        canDownload = false,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        onPlay = { onPlay(index) },
                        onDownload = {},
                        onSwipeToQueue = { onAddToQueue(track) },
                        headerArtworkUrl = playlist.coverUrl,
                        quickActions = { dismiss ->
                            listOf(
                                LioraMenuQuickAction(
                                    label = "Siguiente",
                                    popoverLabel = "Reproducir a continuación",
                                    icon = LioraIcons.Rounded.QueuePlayNext,
                                    role = LioraMenuRole.Accent,
                                    onClick = { dismiss(); onPlayNext(track) },
                                ),
                                LioraMenuQuickAction(
                                    label = "En cola",
                                    popoverLabel = "Añadir a la cola",
                                    icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                                    onClick = { dismiss(); onAddToQueue(track) },
                                ),
                            )
                        },
                        actionGroups = { dismiss ->
                            buildList {
                                track.asProviderTrack()?.let { provider ->
                                    add(
                                        listOf(
                                            LioraMenuItem(
                                                label = "Añadir a otra playlist",
                                                icon = LioraIcons.AutoMirrored.Rounded.PlaylistAdd,
                                                onClick = { dismiss(); onAddToPlaylist(provider) },
                                            ),
                                        ),
                                    )
                                }
                                add(
                                    listOf(
                                        LioraMenuItem(
                                            label = "Quitar de la playlist",
                                            icon = LioraIcons.Rounded.DeleteOutline,
                                            role = LioraMenuRole.Destructive,
                                            onClick = { dismiss(); onRemoveTrack(track) },
                                        ),
                                    ),
                                )
                            }
                        },
                    )
                }
            }
            }
        }

        LibraryBackBar(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopStart),
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar «${playlist.title}»?") },
            text = { Text("Las canciones seguirán en tu teléfono y en tus descargas.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun PlaylistHeader(
    playlist: LioraPlaylist,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    isOnline: Boolean,
    downloads: List<DownloadedTrack>,
    onPlay: (Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val playableIndices = playlist.tracks.indices.filter { index ->
        val track = playlist.tracks[index]
        val local = track.localUri ?: track.asProviderTrack()?.let { provider ->
            downloads.firstOrNull { saved -> saved.keys().any { it in provider.keys() } }
                ?.uri
                ?.isNotBlank() == true
        } == true
        local || (isOnline && track.asProviderTrack() != null)
    }
    val totalMs = playlist.tracks.sumOf { it.durationMs }
    val minutes = ((totalMs + 59_999L) / 60_000L).toInt()
    val metadata = buildList {
        add(if (playlist.tracks.size == 1) "1 canción" else "${playlist.tracks.size} canciones")
        if (minutes > 0) add("$minutes min")
    }.joinToString(" · ")

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SmartArtwork(
                source = playlist.coverUrl,
                maxSizePx = 1024,
                iconSize = 72.dp,
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(1f)
                    .shadow(28.dp, RoundedCornerShape(22.dp), clip = false)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        1.dp,
                        Color.White.copy(alpha = 0.18f),
                        RoundedCornerShape(22.dp),
                    ),
            )
        }
        Text(
            text = playlist.title,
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
                onClick = { playableIndices.randomOrNull()?.let(onPlay) },
            ) {
                Icon(
                    imageVector = LioraIcons.Default.Shuffle,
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
                    .clickable { playableIndices.firstOrNull()?.let(onPlay) }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.PlayArrow,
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
                onClick = onEdit,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.Edit,
                    contentDescription = "Editar playlist",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            CollectionCircleButton(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                onClick = onDelete,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.DeleteOutline,
                    contentDescription = "Eliminar playlist",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (!isOnline) {
            Text(
                text = "Sin conexión: las canciones que no estén descargadas no se pueden reproducir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
            )
        }
    }
}

/** Ficha de un artista de la Biblioteca, con sus álbumes y sencillos. */
@Composable
internal fun LibraryArtistScreen(
    artist: LibraryArtistItem,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onOpenRelease: (LibraryReleaseItem) -> Unit,
) {
    val listState = rememberLazyListState()

    Box(modifier = Modifier.fillMaxSize()) {
        CollectionSurface(
            coverUrl = artist.artworkUrl,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            scrollableState = listState,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = 64.dp, bottom = bottomPadding + 24.dp),
            ) {
            item(key = "artist-header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SmartArtwork(
                        source = artist.artworkUrl,
                        maxSizePx = 768,
                        iconSize = 56.dp,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(166.dp)
                            .shadow(24.dp, CircleShape, clip = false)
                            .clip(CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                    )
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp),
                    )
                    Text(
                        text = buildString {
                            append(if (artist.releases.size == 1) "1 álbum" else "${artist.releases.size} álbumes")
                            append(" · ")
                            append(if (artist.trackCount == 1) "1 canción" else "${artist.trackCount} canciones")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    Spacer(Modifier.height(18.dp))
                }
            }
            items(artist.releases, key = { it.key }) { release ->
                LibraryReleaseRow(
                    release = release,
                    onClick = { onOpenRelease(release) },
                )
            }
            }
        }
        LibraryBackBar(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopStart),
        )
    }
}

/**
 * El fondo vivo de las fichas: degradado calculado con el color de la portada,
 * y la capa que copia el cristal cuando está activo.
 */
@Composable
private fun CollectionSurface(
    coverUrl: String?,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    scrollableState: ScrollableState? = null,
    content: @Composable BoxScope.() -> Unit,
) {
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
    val base = accent ?: scheme.primary
    val dark = scheme.isDark
    val gradient = computeVividPlaylistGradient(accent ?: base, false, dark)
    val top by animateColorAsState(gradient.topColor, label = "library-top")
    val middle by animateColorAsState(gradient.middleColor, label = "library-middle")
    val bottom by animateColorAsState(gradient.bottomColor, label = "library-bottom")

    Box(modifier = Modifier.fillMaxSize()) {
        // La capa captura el fondo y el contenido desplazable. Las acciones que
        // forman parte de ese contenido usan un acabado translúcido sin leer el
        // mismo backdrop; solo LibraryBackBar, que es hermano fuera de esta capa,
        // consume el backdrop y conserva la refracción Prismal.
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (scrollableState != null) {
                        Modifier.glassSource(
                            liquidGlass = liquidGlass,
                            backdrop = backdrop,
                            hazeState = hazeState,
                            scrollableState = scrollableState,
                        )
                    } else {
                        Modifier.glassSource(
                            liquidGlass = liquidGlass,
                            backdrop = backdrop,
                            hazeState = hazeState,
                        )
                    },
                )
                .background(Brush.verticalGradient(listOf(top, middle, bottom))),
        ) {
            CompositionLocalProvider(
                LocalQueueSwipeBandColor provides softerQueueSwipeBandColor(middle),
            ) {
                content()
            }
        }
        TopFadeBlur(
            hazeState = hazeState,
            pageColor = top,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
internal fun LibraryBackBar(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .statusBarsPadding()
            .padding(start = 16.dp, top = 8.dp),
    ) {
        LioraCircleAction(
            onClick = onBack,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            size = 46.dp,
            nonGlassBackground = Color.Black.copy(alpha = 0.30f),
        ) {
            Icon(
                imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun CollectionCircleButton(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    LioraCircleAction(
        onClick = onClick,
        // Estas acciones forman parte del contenido capturado por CollectionSurface.
        // No deben consumir el mismo PrismalGlassLayer: eso crea un ciclo de RenderNode
        // al preparar el árbol gráfico. El botón Atrás Prismal vive como hermano
        // fuera de la capa y conserva la refracción.
        liquidGlass = false,
        backdrop = backdrop,
        size = 56.dp,
        nonGlassBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.34f),
        nonGlassBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
        content = content,
    )
}

/**
 * Una fila de pista de álbum o playlist.
 *
 * `playable` lo decide quien la usa: sin red y sin archivo, la fila se apaga
 * entera. El menú de la derecha solo se dibuja cuando hay acciones.
 */
@Composable
private fun LibraryTrackRow(
    index: Int,
    title: String,
    artist: String,
    durationMs: Long,
    playable: Boolean,
    downloaded: Boolean,
    progress: Float?,
    isOnline: Boolean,
    canDownload: Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    headerArtworkUrl: String? = null,
    quickActions: ((onDismiss: () -> Unit) -> List<LioraMenuQuickAction>)? = null,
    actionGroups: ((onDismiss: () -> Unit) -> List<List<LioraMenuItem>>)? = null,
    onSwipeToQueue: (() -> Unit)? = null,
    onSwipeToLike: (() -> Unit)? = null,
) {
    var menuOpen by remember(title, artist) { mutableStateOf(false) }
    var menuAnchor by remember(title, artist) { mutableStateOf(Rect.Zero) }
    QueueSwipeBox(
        key = title to artist,
        onAddToQueue = onSwipeToQueue ?: {},
        enabled = onSwipeToQueue != null,
        onSwipeToLike = onSwipeToLike,
    ) { swipeModifier ->
        Row(
            modifier = swipeModifier
                .graphicsLayer {
                    alpha = if (playable || progress != null) 1f else 0.38f
                }
                .clickable(enabled = playable, onClick = onPlay)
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
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (artist.isNotBlank()) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when {
            progress != null -> DownloadProgressRing(
                progress = progress,
                size = 22.dp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp),
            )

            downloaded -> DownloadedCheck(
                size = 20.dp,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 13.dp),
            )

            canDownload && isOnline -> IconButton(onClick = onDownload) {
                Icon(
                    imageVector = LioraIcons.Default.Download,
                    contentDescription = "Descargar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = formatDuration(durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        if (quickActions != null || actionGroups != null) {
            Box(modifier = Modifier.lioraMenuAnchor { menuAnchor = it }) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = LioraIcons.Default.MoreVert,
                        contentDescription = "Opciones",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        }
    }

    if (quickActions != null || actionGroups != null) {
        val dismiss: () -> Unit = { menuOpen = false }
        LioraMenuHost(
            expanded = menuOpen,
            anchorBoundsInWindow = menuAnchor,
            onDismiss = dismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            header = LioraMenuHeader(
                title = title,
                subtitle = artist.ifBlank { null },
                artworkUrl = headerArtworkUrl,
            ),
            quickActions = quickActions?.invoke(dismiss).orEmpty(),
            groups = actionGroups?.invoke(dismiss).orEmpty(),
        )
    }
}
@Composable
private fun LibraryReleaseRow(
    release: LibraryReleaseItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartArtwork(
            source = release.artworkUrl,
            maxSizePx = 256,
            iconSize = 26.dp,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = release.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(release.kind.label, if (release.tracks.size == 1) {
                    "1 canción"
                } else {
                    "${release.tracks.size} canciones"
                }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (release.downloadedCount > 0) {
            DownloadedCheck(
                size = 18.dp,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
