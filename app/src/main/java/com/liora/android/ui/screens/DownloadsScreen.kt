package com.liora.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.data.downloads.ActiveDownload
import com.liora.android.data.downloads.DownloadKind
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.LioraCircleAction
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.viewmodel.MusicViewModel
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Qué descargas se quieren ver en la lista. */
private enum class DownloadFilter(val label: String) {
    ALL("Todas"),
    SONG("Canciones"),
    ALBUM("Álbumes"),
    SINGLE("Sencillos"),
    PLAYLIST("Playlists"),
}

/**
 * El menú de descargas.
 *
 * Se abre desde el botón de descargas del inicio. Arriba quedan las descargas
 * en curso (con su progreso y su botón para cancelarlas); debajo, el historial,
 * que se puede filtrar por tipo y por artista y ordenar de más antiguo a más
 * reciente. Cada descarga se puede borrar del teléfono.
 */
@Composable
fun DownloadsScreen(
    viewModel: MusicViewModel,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    onBack: () -> Unit,
) {
    val downloads by viewModel.downloads.collectAsState()
    val active by viewModel.activeDownloads.collectAsState()
    val progress by viewModel.downloadProgress.collectAsState()

    var filter by rememberSaveable { mutableStateOf(DownloadFilter.ALL) }
    var oldestFirst by rememberSaveable { mutableStateOf(true) }
    var selectedArtist by rememberSaveable { mutableStateOf<String?>(null) }
    var artistMenuOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<DownloadedTrack?>(null) }

    val artists = remember(downloads) {
        downloads.map { it.artist }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filtered = remember(downloads, filter, selectedArtist, oldestFirst) {
        downloads
            .asSequence()
            .filter { selectedArtist == null || it.artist == selectedArtist }
            .filter {
                when (filter) {
                    DownloadFilter.ALL -> true
                    DownloadFilter.SONG -> it.kind == DownloadKind.SONG
                    DownloadFilter.ALBUM -> it.kind == DownloadKind.ALBUM
                    DownloadFilter.SINGLE -> it.kind == DownloadKind.SINGLE
                    DownloadFilter.PLAYLIST -> it.kind == DownloadKind.PLAYLIST
                }
            }
            .sortedBy { it.downloadedAt }
            .let { if (oldestFirst) it.toList() else it.toList().reversed() }
    }
    val activeList = remember(active) { active.values.sortedBy { it.startedAt } }
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val listState = rememberLazyListState()
    val topFadeAlpha by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else {
                val headerHeight = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == 0 }?.size?.toFloat() ?: 0f
                if (headerHeight <= 0f) 0f
                else (listState.firstVisibleItemScrollOffset / headerHeight).coerceIn(0f, 1f)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState)
                .background(MaterialTheme.colorScheme.background),
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .hazeSource(hazeState),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        ) {
            item(key = "downloads-top") {
                DownloadsTopBar(
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    count = downloads.size,
                    onBack = onBack,
                )
            }

            if (activeList.isNotEmpty()) {
                item(key = "downloads-active-title") {
                    DownloadSectionTitle("En curso", activeList.size)
                }
                items(
                    items = activeList,
                    key = { "active-${it.key}" },
                ) { task ->
                    ActiveDownloadRow(
                        task = task,
                        progress = progress[task.key] ?: 0f,
                        onCancel = { viewModel.cancelDownload(task.key) },
                    )
                }
                item(key = "downloads-active-gap") { Spacer(Modifier.height(8.dp)) }
            }

            item(key = "downloads-filters") {
                DownloadFilters(
                    filter = filter,
                    onFilterChange = { filter = it },
                    oldestFirst = oldestFirst,
                    onToggleSort = { oldestFirst = !oldestFirst },
                    selectedArtist = selectedArtist,
                    artists = artists,
                    artistMenuOpen = artistMenuOpen,
                    onArtistMenuOpenChange = { artistMenuOpen = it },
                    onSelectArtist = { selectedArtist = it },
                )
            }

            item(key = "downloads-title") {
                DownloadSectionTitle(
                    title = if (selectedArtist == null) {
                        "Descargas"
                    } else {
                        selectedArtist.orEmpty()
                    },
                    count = filtered.size,
                )
            }

            if (filtered.isEmpty()) {
                item(key = "downloads-empty") {
                    DownloadEmpty(
                        hasDownloads = downloads.isNotEmpty(),
                        onClearFilters = {
                            filter = DownloadFilter.ALL
                            selectedArtist = null
                        },
                    )
                }
            } else {
                items(
                    items = filtered,
                    key = { "${it.providerId}:${it.trackId}:${it.uri}" },
                ) { track ->
                    DownloadRow(
                        track = track,
                        dateLabel = if (track.downloadedAt > 0L) {
                            dateFormat.format(Date(track.downloadedAt))
                        } else {
                            ""
                        },
                        onDelete = { pendingDelete = track },
                    )
                }
            }

            item(key = "downloads-bottom") { Spacer(Modifier.height(16.dp)) }
        }
        TopFadeBlur(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            alpha = topFadeAlpha,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    pendingDelete?.let { track ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("¿Borrar la descarga?") },
            text = {
                Text(
                    "Se borrará «${track.title}» del teléfono y dejará de aparecer " +
                        "en Descargas. Esta acción no se puede deshacer.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        viewModel.deleteDownloadedTrack(track)
                    },
                ) {
                    Text("Borrar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun DownloadsTopBar(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    count: Int,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LioraCircleAction(
            onClick = onBack,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            size = 46.dp,
            nonGlassBackground = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Descargas",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (count == 1) "1 canción guardada" else "$count canciones guardadas",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Default.Download,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun DownloadSectionTitle(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadFilters(
    filter: DownloadFilter,
    onFilterChange: (DownloadFilter) -> Unit,
    oldestFirst: Boolean,
    onToggleSort: () -> Unit,
    selectedArtist: String?,
    artists: List<String>,
    artistMenuOpen: Boolean,
    onArtistMenuOpenChange: (Boolean) -> Unit,
    onSelectArtist: (String?) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DownloadFilter.entries.forEach { option ->
                val selected = option == filter
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        )
                        .clickable { onFilterChange(option) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onToggleSort) {
                Icon(
                    imageVector = Icons.Default.Sort,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (oldestFirst) "Más antiguos" else "Más recientes")
            }
            Spacer(Modifier.weight(1f))
            Box {
                TextButton(onClick = { onArtistMenuOpenChange(true) }) {
                    Text(
                        text = selectedArtist ?: "Todos los artistas",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 170.dp),
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                    )
                }
                DropdownMenu(
                    expanded = artistMenuOpen,
                    onDismissRequest = { onArtistMenuOpenChange(false) },
                ) {
                    DropdownMenuItem(
                        text = { Text("Todos los artistas") },
                        onClick = {
                            onSelectArtist(null)
                            onArtistMenuOpenChange(false)
                        },
                    )
                    artists.forEach { artist ->
                        DropdownMenuItem(
                            text = { Text(artist) },
                            onClick = {
                                onSelectArtist(artist)
                                onArtistMenuOpenChange(false)
                            },
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun ActiveDownloadRow(
    task: ActiveDownload,
    progress: Float,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DownloadProgressRing(
            progress = progress,
            size = 30.dp,
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.5.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(task.artist, task.album, task.kind.label)
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "${(progress * 100f).toInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(onClick = onCancel) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Cancelar descarga",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun DownloadRow(
    track: DownloadedTrack,
    dateLabel: String,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                ProviderArtwork(
                    artworkUrl = track.artworkUrl,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 20.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(track.artist, track.album)
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(track.kind.label, track.format.orEmpty(), dateLabel)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Borrar descarga",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun DownloadEmpty(
    hasDownloads: Boolean,
    onClearFilters: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.Download,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (hasDownloads) "No hay descargas con ese filtro" else "Todavía no hay descargas",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (hasDownloads) {
                "Prueba con otro tipo o con otro artista."
            } else {
                "Descarga una canción o un álbum desde una búsqueda y aparecerá aquí."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hasDownloads) {
            TextButton(onClick = onClearFilters) {
                Text("Quitar filtros")
            }
        }
    }
}
