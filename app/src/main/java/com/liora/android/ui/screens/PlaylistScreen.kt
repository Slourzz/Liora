package com.liora.android.ui.screens

import com.liora.android.data.prefs.LioraPrefs
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.downloadKeys
import com.liora.android.data.downloads.keys
import com.liora.android.data.downloads.playbackUri
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.LioraAddToQueueIcon
import com.liora.android.ui.components.LioraCircleDownloadIcon
import com.liora.android.ui.components.LioraEditSquareIcon
import com.liora.android.ui.components.LioraFilterBarsIcon
import com.liora.android.ui.components.LioraGlassMenu
import com.liora.android.ui.components.LioraGlassMenuDivider
import com.liora.android.ui.components.LioraGlassMenuItem
import com.liora.android.ui.components.LioraPencilEditIcon
import com.liora.android.ui.components.QueueSwipeBox
import com.liora.android.ui.components.PlaylistAutoArtwork
import com.liora.android.ui.components.LioraPlayNextQueueIcon
import com.liora.android.ui.components.LioraTrashBinIcon
import androidx.compose.foundation.Image
import com.liora.android.ui.components.rememberSongArtwork
import com.liora.android.ui.components.SmartArtwork
import androidx.compose.foundation.Image
import com.liora.android.ui.components.rememberSongArtwork
import com.liora.android.ui.components.SmartArtworkLoader
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.components.lioraGlass
import com.liora.android.ui.components.lioraHazeThinStyle
import com.liora.android.ui.components.softerQueueSwipeBandColor
import com.liora.android.ui.components.lioraMenuAnchor
import com.liora.android.ui.components.prismalButtonPress
import com.liora.android.ui.components.prismalButtonScale
import com.liora.android.ui.components.rememberPrismalButtonPhysics
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.icons.LioraTransportIcons

internal enum class PlaylistSortMode {
    DATE_ADDED_DESC,
    DATE_ADDED_ASC,
    DEFAULT,
    ALPHA_ASC,
    ALPHA_DESC;

    fun applyTo(tracks: List<PlaylistTrack>): List<PlaylistTrack> = when (this) {
        DEFAULT -> tracks
        DATE_ADDED_DESC -> tracks.sortedByDescending { it.addedAt }
        DATE_ADDED_ASC -> tracks.sortedBy { it.addedAt }
        ALPHA_ASC -> tracks.sortedBy { it.title.lowercase() }
        ALPHA_DESC -> tracks.sortedByDescending { it.title.lowercase() }
    }

    fun applyToProvider(tracks: List<ProviderTrack>): List<ProviderTrack> = when (this) {
        DEFAULT, DATE_ADDED_DESC, DATE_ADDED_ASC -> tracks
        ALPHA_ASC -> tracks.sortedBy { it.title.lowercase() }
        ALPHA_DESC -> tracks.sortedByDescending { it.title.lowercase() }
    }
}

internal data class VividPlaylistGradient(
    val topColor: Color,
    val middleColor: Color,
    val bottomColor: Color,
)

internal data class PlaylistBackdropSample(
    val accentColor: Color?,
    val isLightCover: Boolean,
    val neutralStrength: Float,
    val ambientBlur: ImageBitmap?,
)

private fun boxBlurPass(
    src: IntArray,
    dst: IntArray,
    w: Int,
    h: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val div = radius * 2 + 1
    if (horizontal) {
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                for (dx in -radius..radius) {
                    val cx = (x + dx).coerceIn(0, w - 1)
                    val c = src[row + cx]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                dst[row + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
    } else {
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in -radius..radius) {
                    val cy = (y + dy).coerceIn(0, h - 1)
                    val c = src[cy * w + x]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                dst[y * w + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
    }
}

internal fun samplePlaylistBackdrop(bitmap: Bitmap): PlaylistBackdropSample {
    val light = isTopArtworkLight(bitmap)
    val w = 64
    val h = 64
    val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
    val srcPixels = IntArray(w * h)
    scaled.getPixels(srcPixels, 0, w, 0, 0, w, h)
    if (scaled !== bitmap) scaled.recycle()

    // Muestreo ponderado hacia la franja inferior (sin descartar negros reales)
    val startY = (h * 0.42f).toInt()
    val endY = (h * 0.96f).toInt()
    val spanY = (endY - startY).coerceAtLeast(1).toFloat()

    val bins = 24
    val hueWeight = FloatArray(bins)
    val sumR = FloatArray(bins)
    val sumG = FloatArray(bins)
    val sumB = FloatArray(bins)
    val hsv = FloatArray(3)

    var totalBottomW = 0f
    var darkNeutralW = 0f
    var totalChromaW = 0f

    for (y in startY until endY) {
        val rowT = ((y - startY) / spanY).coerceIn(0f, 1f)
        val rowWeight = 0.25f + 0.75f * rowT * rowT
        val inBottomZone = y >= (h * 0.56f).toInt()
        val rowOffset = y * w
        for (x in 0 until w) {
            val c = srcPixels[rowOffset + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            val v = maxC / 255f
            val chroma = (maxC - minC) / 255f

            if (inBottomZone) {
                totalBottomW += rowWeight
                if (v < 0.12f && (chroma < 0.09f || v < 0.055f)) {
                    darkNeutralW += rowWeight
                }
            }

            if (v < 0.09f || chroma < 0.06f) continue
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val valFactor = if (v > 0.95f && sat < 0.14f) 0.10f else 1f
            val pw = rowWeight * (0.20f + 0.80f * sat * sat) * valFactor
            val bin = ((hsv[0] / 360f) * bins).toInt().coerceIn(0, bins - 1)
            hueWeight[bin] += pw
            sumR[bin] += r * pw
            sumG[bin] += g * pw
            sumB[bin] += b * pw
            totalChromaW += pw
        }
    }

    val darkFraction = if (totalBottomW > 0f) darkNeutralW / totalBottomW else 0f
    val rawNeutral = ((darkFraction - 0.14f) / 0.24f).coerceIn(0f, 1f)

    val accentColor: Color?
    val neutralStrength: Float
    if (totalChromaW < 0.5f) {
        accentColor = Color(0xFF1C1C1E)
        neutralStrength = 1f
    } else {
        val smoothed = FloatArray(bins) { i ->
            val prev = hueWeight[(i - 1 + bins) % bins]
            val next = hueWeight[(i + 1) % bins]
            prev * 0.25f + hueWeight[i] * 0.50f + next * 0.25f
        }
        var bestBin = 0
        var bestScore = -1f
        for (i in 0 until bins) {
            if (smoothed[i] > bestScore) {
                bestScore = smoothed[i]
                bestBin = i
            }
        }
        var accW = 0f
        var accR = 0f
        var accG = 0f
        var accB = 0f
        for (d in -1..1) {
            val idx = (bestBin + d + bins) % bins
            accW += hueWeight[idx]
            accR += sumR[idx]
            accG += sumG[idx]
            accB += sumB[idx]
        }
        accentColor = if (accW > 0f) {
            Color(
                red = (accR / accW / 255f).coerceIn(0f, 1f),
                green = (accG / accW / 255f).coerceIn(0f, 1f),
                blue = (accB / accW / 255f).coerceIn(0f, 1f),
                alpha = 1f,
            )
        } else {
            null
        }
        neutralStrength = rawNeutral
    }

    // 3 pasadas de box blur separable (~1 ms) para la continuación 2D suave
    val blurA = srcPixels.copyOf()
    val blurB = IntArray(w * h)
    repeat(3) {
        boxBlurPass(blurA, blurB, w, h, radius = 5, horizontal = true)
        boxBlurPass(blurB, blurA, w, h, radius = 5, horizontal = false)
    }
    val ambientBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    ambientBitmap.setPixels(blurA, 0, w, 0, 0, w, h)

    return PlaylistBackdropSample(
        accentColor = accentColor,
        isLightCover = light,
        neutralStrength = neutralStrength,
        ambientBlur = ambientBitmap.asImageBitmap(),
    )
}

internal fun computeVividPlaylistGradient(
    accentColor: Color?,
    isLightCover: Boolean = false,
    isDarkTheme: Boolean = true,
    neutralStrength: Float = 0f,
): VividPlaylistGradient {
    val base = accentColor ?: Color(0xFF8A3B8C)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgb(), hsv)
    val n = neutralStrength.coerceIn(0f, 1f)
    val chromaKeep = (1f - n) * (1f - n)

    if (isDarkTheme) {
        val baseSat = if (hsv[1] < 0.08f) hsv[1] else (hsv[1] * 1.32f).coerceIn(0.56f, 0.96f)
        val effSat = (baseSat * chromaKeep).coerceIn(0f, 0.96f)

        val topRaw = (hsv[2] * 0.86f).coerceIn(0.36f, 0.62f)
        val midRaw = (hsv[2] * 0.48f).coerceIn(0.26f, 0.38f)
        val botRaw = (hsv[2] * 0.32f).coerceIn(0.15f, 0.25f)

        val topVal = topRaw + (0.135f - topRaw) * n
        val midVal = midRaw + (0.105f - midRaw) * n
        val botVal = botRaw + (0.075f - botRaw) * n

        val topColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], (effSat * 0.94f).coerceIn(0f, 0.92f), topVal)))
        val middleColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], (effSat * 1.02f).coerceIn(0f, 0.94f), midVal)))
        val bottomColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], (effSat * 1.06f).coerceIn(0f, 0.95f), botVal)))

        return VividPlaylistGradient(topColor, middleColor, bottomColor)
    } else {
        val lightSat = if (hsv[1] < 0.08f) hsv[1] else (hsv[1] * 1.10f).coerceIn(0.28f, 0.72f) * chromaKeep
        val topVal = (hsv[2] * 1.1f).coerceIn(0.70f, 0.92f)
        val topColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], lightSat * 0.45f, topVal)))

        val midVal = (hsv[2] * 0.85f).coerceIn(0.50f, 0.78f)
        val middleColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], lightSat * 0.30f, midVal)))

        val bottomColor = Color(0xFFF2F2F7)
        return VividPlaylistGradient(topColor, middleColor, bottomColor)
    }
}

internal fun computePlaylistPageBackground(accentColor: Color?, isLightCover: Boolean): Color {
    return computeVividPlaylistGradient(accentColor, isLightCover, true).middleColor
}

private fun isTrackDownloaded(
    track: PlaylistTrack,
    downloadedUriByKey: Map<String, String>,
    downloadedKeys: Set<String> = emptySet(),
): Boolean = track.isMarkedDownloaded(downloadedKeys, downloadedUriByKey)

@Composable
internal fun LioraPlaylistScreen(
    playlist: LioraPlaylist,
    downloads: List<DownloadedTrack>,
    downloading: Map<String, Float>,
    downloadedKeys: Set<String> = emptySet(),
    bottomPadding: Dp,
    liquidGlass: Boolean = true,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    themesEnabled: Boolean? = null,
    isOnline: Boolean,
    activeAccountName: String = "YouTube",
    onBack: () -> Unit,
    onPlay: (tracks: List<PlaylistTrack>, index: Int) -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (PlaylistTrack) -> Unit,
    onAddToPlaylist: (ProviderTrack) -> Unit,
    onDownloadAll: () -> Unit,
    onApplyEdit: (title: String, description: String, coverPath: String?, tracks: List<PlaylistTrack>) -> Unit,
    onQueueAll: (tracks: List<PlaylistTrack>, playNext: Boolean) -> Unit,
    onAddToQueue: (PlaylistTrack) -> Unit = {},
    onPlayNext: (PlaylistTrack) -> Unit = {},
    onSwipeToLike: (PlaylistTrack) -> Unit = {},
    onDownloadTrack: (ProviderTrack) -> Unit = {},
    collapseConnection: NestedScrollConnection = remember { object : NestedScrollConnection {} },
) {
    val effectiveThemesEnabled = themesEnabled ?: LioraPrefs(LocalContext.current).themesEnabled
    val context = LocalContext.current
    val listState = rememberLazyListState()

    // En la playlist de Me gusta no tiene sentido volver a añadir: ya está todo.
    val isLikedPlaylist = playlist.id == "liora-liked-songs" ||
        playlist.title.trim().lowercase() in setOf("me gusta", "me gusta de liora", "liked songs")

    var filterMenuExpanded by remember { mutableStateOf(false) }
    var optionsMenuExpanded by remember { mutableStateOf(false) }
    var filterAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var optionsAnchorBounds by remember { mutableStateOf(Rect.Zero) }

    var sortMode by remember { mutableStateOf(PlaylistSortMode.DEFAULT) }
    var confirmDeletePlaylist by remember { mutableStateOf(false) }
    var editSheetOpen by remember { mutableStateOf(false) }

    val downloadedUriByKey = remember(downloads) {
        buildMap {
            downloads.forEach { saved ->
                val uri = saved.playbackUri()?.toString() ?: return@forEach
                saved.keys().forEach { key -> putIfAbsent(key, uri) }
            }
        }
    }

    val displayedTracks = remember(playlist.tracks, sortMode) {
        sortMode.applyTo(playlist.tracks)
    }

    var accentColor by remember(playlist.coverUrl) { mutableStateOf<Color?>(null) }
    var isLightCover by remember(playlist.coverUrl) { mutableStateOf(false) }
    var neutralStrength by remember(playlist.coverUrl) { mutableStateOf(0f) }
    var ambientBlur by remember(playlist.coverUrl) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(playlist.coverUrl) {
        accentColor = null
        isLightCover = false
        neutralStrength = 0f
        ambientBlur = null
        val url = playlist.coverUrl ?: return@LaunchedEffect
        val analysis: PlaylistBackdropSample? = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = SmartArtworkLoader.load(context, url, 512) ?: return@runCatching null
                samplePlaylistBackdrop(bitmap)
            }.getOrNull()
        }
        if (analysis != null) {
            accentColor = analysis.accentColor
            isLightCover = analysis.isLightCover
            neutralStrength = analysis.neutralStrength
            ambientBlur = analysis.ambientBlur
        }
    }

    val gradient = computeVividPlaylistGradient(accentColor, isLightCover, true, neutralStrength)
    val topColor by animateColorAsState(gradient.topColor, label = "playlist-top")
    val middleColor by animateColorAsState(gradient.middleColor, label = "playlist-mid")
    val bottomColor by animateColorAsState(gradient.bottomColor, label = "playlist-bot")
    val pageBackground = middleColor

    val topFadeAlpha by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 520f).coerceIn(0f, 1f)
        }
    }

    val downloadableTracks = remember(playlist.tracks) {
        playlist.tracks.mapNotNull { it.asProviderTrack() }
    }
    val isDownloadingAny = downloadableTracks.any { it.downloadKey() in downloading }
    val allDownloaded = playlist.tracks.isNotEmpty() && playlist.tracks.all { track ->
        isTrackDownloaded(track, downloadedUriByKey, downloadedKeys)
    }
    val dimDownloadArrow = playlist.tracks.isNotEmpty() && allDownloaded
    val downloadProgress = if (downloadableTracks.isEmpty()) 0f else {
        downloadableTracks.map { provider ->
            downloading[provider.downloadKey()]
                ?: if (provider.keys().any { it in downloadedUriByKey || it in downloadedKeys }) 1f else 0f
        }.average().toFloat()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState, scrollableState = listState)
                .background(
                    Brush.verticalGradient(
                        0.0f to topColor,
                        0.36f to lerp(topColor, middleColor, 0.55f),
                        0.60f to middleColor,
                        1.0f to bottomColor,
                    ),
                ),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(collapseConnection),
                contentPadding = PaddingValues(bottom = bottomPadding + 28.dp),
            ) {
                item(key = "playlist-full-bleed-hero") {
                    PlaylistFullBleedHeader(
                        playlist = playlist,
                        tracks = displayedTracks,
                        pageBackground = pageBackground,
                        isLightCover = isLightCover,
                        ambientBlur = ambientBlur,
                        downloadedUriByKey = downloadedUriByKey,
                        downloadedKeys = downloadedKeys,
                        isOnline = isOnline,
                        isDownloadingAny = isDownloadingAny,
                        allDownloaded = allDownloaded,
                        dimDownloadArrow = dimDownloadArrow,
                        downloadProgress = downloadProgress,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        activeAccountName = activeAccountName,
                        onPlay = { index -> onPlay(displayedTracks, index) },
                        onShuffle = {
                            val playable = displayedTracks.filter { track ->
                                val provider = track.asProviderTrack()
                                isTrackDownloaded(track, downloadedUriByKey, downloadedKeys) ||
                                        (isOnline && provider != null)
                            }
                            if (playable.isNotEmpty()) {
                                // Se baraja la lista completa y se coloca una
                                // canción al azar al principio: así el orden de
                                // toda la playlist queda aleatorio y la primera
                                // en sonar también lo es, en vez de saltar solo
                                // a una pista suelta.
                                val shuffled = playable.shuffled()
                                val start = shuffled.indices.random()
                                val ordered = shuffled.drop(start) + shuffled.take(start)
                                onPlay(ordered, 0)
                            }
                        },
                        onDownloadAll = onDownloadAll,
                    )
                }

                if (displayedTracks.isEmpty()) {
                    item(key = "playlist-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Esta playlist está vacía",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Añade canciones desde Buscar, un álbum o el reproductor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = displayedTracks,
                        key = { _, track -> track.key },
                    ) { index, track ->
                        val provider = track.asProviderTrack()
                        val isDownloaded = isTrackDownloaded(track, downloadedUriByKey, downloadedKeys)
                        val localUri = track.localUri
                            ?: provider?.keys()?.firstNotNullOfOrNull { downloadedUriByKey[it] }
                        val playable = isDownloaded || localUri != null || (isOnline && provider != null)
                        val progress = provider?.let { downloading[it.downloadKey()] }

                        PlaylistCleanTrackRow(
                            track = track,
                            playable = playable,
                            downloaded = isDownloaded,
                            progress = progress,
                            isOnline = isOnline,
                            canDownload = provider != null && !isDownloaded,
                            showDivider = index < displayedTracks.lastIndex,
                            backdrop = backdrop,
                            hazeState = hazeState,
                            liquidGlass = liquidGlass,
                            themesEnabled = effectiveThemesEnabled,
                            playlistCoverUrl = playlist.coverUrl,
                            isLightCover = isLightCover,
                            pageBackground = pageBackground,
                            onPlay = { onPlay(displayedTracks, index) },
                            onDownload = { provider?.let(onDownloadTrack) },
                            onSwipeToQueue = { onAddToQueue(track) },
                            onSwipeToLike = if (isLikedPlaylist) null else ({ onSwipeToLike(track) }),
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onRemove = { onRemoveTrack(track) },
                            onAddToOtherPlaylist = provider?.let { p -> { onAddToPlaylist(p) } },
                        )
                    }
                }
            }
        }

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = pageBackground,
            alpha = topFadeAlpha,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        PlaylistAdaptiveTopBar(
            isLightCover = isLightCover,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            showEdit = true,
            onBack = onBack,
            onEdit = { editSheetOpen = true },
            onFilterBoundsChanged = { filterAnchorBounds = it },
            onOptionsBoundsChanged = { optionsAnchorBounds = it },
            onOpenFilter = { filterMenuExpanded = true },
            onOpenOptions = { optionsMenuExpanded = true },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        PlaylistFilterGlassMenu(
            expanded = filterMenuExpanded,
            onDismissRequest = { filterMenuExpanded = false },
            anchorBounds = filterAnchorBounds,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            themesEnabled = effectiveThemesEnabled,
            sortMode = sortMode,
            showAddedDate = true,
            playlistTitle = playlist.title,
            onSelectSortMode = { sortMode = it },
        )

        PlaylistGlobalOptionsGlassMenu(
            expanded = optionsMenuExpanded,
            onDismissRequest = { optionsMenuExpanded = false },
            anchorBounds = optionsAnchorBounds,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            themesEnabled = effectiveThemesEnabled,
            displayedTracks = displayedTracks,
            allDownloaded = allDownloaded,
            playlistTitle = playlist.title,
            playlistCoverUrl = playlist.coverUrl,
            onPlayNextAll = { onQueueAll(displayedTracks, true) },
            onAddToQueueAll = { onQueueAll(displayedTracks, false) },
            onDownloadAll = onDownloadAll,
            onEditPlaylist = { editSheetOpen = true },
            onDeletePlaylist = { confirmDeletePlaylist = true },
        )
    }

    if (confirmDeletePlaylist) {
        GlassStackedConfirmDialog(
            title = "¿Eliminar esta playlist?",
            message = "¿Estás seguro de que quieres eliminar esta playlist?",
            confirmLabel = "ELIMINAR PLAYLIST",
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onDismiss = { confirmDeletePlaylist = false },
            onConfirm = {
                confirmDeletePlaylist = false
                onDelete()
            },
        )
    }

    if (editSheetOpen) {
        PlaylistEditBottomSheet(
            playlist = playlist,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            themesEnabled = effectiveThemesEnabled,
            onDismiss = { editSheetOpen = false },
            onSave = { newTitle: String, newDescription: String, newCoverPath: String?, updatedTracks: List<PlaylistTrack> ->
                editSheetOpen = false
                onApplyEdit(newTitle, newDescription, newCoverPath, updatedTracks)
            },
        )
    }
}

@Composable
private fun PlaylistFullBleedHeader(
    playlist: LioraPlaylist,
    tracks: List<PlaylistTrack>,
    pageBackground: Color,
    isLightCover: Boolean,
    ambientBlur: ImageBitmap? = null,
    downloadedUriByKey: Map<String, String>,
    downloadedKeys: Set<String> = emptySet(),
    isOnline: Boolean,
    isDownloadingAny: Boolean,
    allDownloaded: Boolean,
    dimDownloadArrow: Boolean,
    downloadProgress: Float,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    activeAccountName: String = "YouTube",
    onPlay: (Int) -> Unit,
    onShuffle: () -> Unit,
    onDownloadAll: () -> Unit,
) {
    var bioExpanded by remember(playlist.id) { mutableStateOf(false) }
    val playableIndices = remember(tracks, downloadedUriByKey, downloadedKeys, isOnline) {
        tracks.indices.filter { index ->
            val track = tracks[index]
            val provider = track.asProviderTrack()
            val isDownloaded = isTrackDownloaded(track, downloadedUriByKey, downloadedKeys)
            isDownloaded || (isOnline && provider != null)
        }
    }

    val creatorText = remember(playlist.subtitle, playlist.remotePlaylistId, playlist.authorName, activeAccountName) {
        val storedAuthor = playlist.authorName?.trim()?.takeIf { it.isNotBlank() }
        if (storedAuthor != null) {
            storedAuthor
        } else {
            val explicitCreator = playlist.subtitle
                .split("·", "•")
                .map { it.trim() }
                .firstOrNull { part ->
                    part.isNotBlank() &&
                            !part.equals("Playlist", ignoreCase = true) &&
                            !part.equals("Lista", ignoreCase = true) &&
                            !part.endsWith("pistas", ignoreCase = true) &&
                            !part.endsWith("pista", ignoreCase = true) &&
                            !part.endsWith("canciones", ignoreCase = true) &&
                            !part.endsWith("canción", ignoreCase = true) &&
                            !part.equals("Sin canciones", ignoreCase = true)
                }

            if (explicitCreator != null && explicitCreator != "Liora") {
                explicitCreator
            } else if (playlist.remotePlaylistId != null) {
                activeAccountName
            } else {
                "Tú"
            }
        }
    }
    val trackCountText = if (tracks.size == 1) "1 pista" else "${tracks.size} pistas"
    val descriptionText = playlist.description.trim()

    val sideButtonFill = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.13f),
            Color.White.copy(alpha = 0.08f),
        ),
    )
    val sideButtonRim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.06f),
            Color.White.copy(alpha = 0.14f),
        ),
    )
    val nonGlassBg = Color.White.copy(alpha = 0.08f)
    val playInkTint = lerp(pageBackground, Color.Black, 0.42f)
    val playIconTint = playInkTint
    val playLabelTint = playInkTint
    val shufflePhysics = rememberPrismalButtonPhysics()
    val downloadPhysics = rememberPrismalButtonPhysics()

    Box(modifier = Modifier.fillMaxWidth()) {
        if (ambientBlur != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black,
                                0.50f to Color.Black.copy(alpha = 0.88f),
                                0.78f to Color.Black.copy(alpha = 0.44f),
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                Image(
                    bitmap = ambientBlur,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.52f to Color.Black.copy(alpha = 0.12f),
                                0.85f to Color.Black.copy(alpha = 0.24f),
                                1.0f to Color.Black.copy(alpha = 0.30f),
                            ),
                        ),
                )
            }
        }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.84f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black,
                                0.30f to Color.Black,
                                0.56f to Color.Black.copy(alpha = 0.60f),
                                0.78f to Color.Black.copy(alpha = 0.18f),
                                0.94f to Color.Transparent,
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                if (playlist.generatedCoverUrls.isNotEmpty()) {
                    PlaylistAutoArtwork(
                        artworkUrls = playlist.generatedCoverUrls,
                        maxSizePx = 1024,
                        iconSize = 72.dp,
                        cornerRadius = 0.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    SmartArtwork(
                        source = playlist.coverUrl,
                        maxSizePx = 1024,
                        iconSize = 72.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = playlist.title,
                    fontSize = 25.sp,
                    lineHeight = 30.sp,
                    letterSpacing = (-0.2).sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "$creatorText • $trackCountText",
                    fontSize = 13.sp,
                    color = lerp(pageBackground, Color.White, 0.72f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        ) {
            Box(
                modifier = Modifier
                    .then(
                        if (liquidGlass) {
                            Modifier
                                .prismalButtonScale(shufflePhysics, pressLift = 3.dp)
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(sideButtonFill)
                                .border(0.5.dp, sideButtonRim, CircleShape)
                                .prismalButtonPress(shufflePhysics)
                        } else {
                            val hazeBlurStyle = HazeBlurStyle {
                                blurEnabled(true)
                                blurRadius(20.dp)
                                noiseFactor(0f)
                                backgroundColor(nonGlassBg)
                                colorEffects(emptyList())
                            }
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .then(if (LioraPrefs(LocalContext.current).themesEnabled) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = hazeBlurStyle, performanceMode = HazePerformanceMode.Performance))
                                .then(if (LioraPrefs(LocalContext.current).themesEnabled) Modifier else Modifier.background(nonGlassBg, CircleShape))
                                .border(0.5.dp, sideButtonRim, CircleShape)
                        },
                    )
                    .clickable(enabled = playableIndices.isNotEmpty(), onClick = onShuffle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraTransportIcons.Shuffle,
                    contentDescription = "Aleatorio",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }

                        Box(
                modifier = Modifier
                    .height(52.dp)
                    .widthIn(min = 192.dp)
                    .clip(CircleShape)
                    .clickable(enabled = playableIndices.isNotEmpty()) {
                        playableIndices.firstOrNull()?.let(onPlay)
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Capa base blanca con recorte real (DstOut) para el icono y el texto
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.White),
                    )
                    Row(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            modifier = Modifier.graphicsLayer(blendMode = BlendMode.DstOut),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Reproducir",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.Black,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .then(
                        if (liquidGlass) {
                            Modifier
                                .prismalButtonScale(downloadPhysics, pressLift = 3.dp)
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(sideButtonFill)
                                .border(0.5.dp, sideButtonRim, CircleShape)
                                .prismalButtonPress(downloadPhysics)
                        } else {
                            val hazeBlurStyle = HazeBlurStyle {
                                blurEnabled(true)
                                blurRadius(20.dp)
                                noiseFactor(0f)
                                backgroundColor(nonGlassBg)
                                colorEffects(emptyList())
                            }
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .then(if (LioraPrefs(LocalContext.current).themesEnabled) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = hazeBlurStyle, performanceMode = HazePerformanceMode.Performance))
                                .then(if (LioraPrefs(LocalContext.current).themesEnabled) Modifier else Modifier.background(nonGlassBg, CircleShape))
                                .border(0.5.dp, sideButtonRim, CircleShape)
                        },
                    )
                    .clickable(
                        enabled = tracks.isNotEmpty() && !allDownloaded,
                        onClick = onDownloadAll,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isDownloadingAny -> DownloadProgressRing(
                        progress = downloadProgress,
                        size = 22.dp,
                        color = Color.White,
                    )
                    allDownloaded -> Icon(
                        imageVector = LioraIcons.Rounded.Check,
                        contentDescription = "Descargadas",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                    else -> Icon(
                        imageVector = LioraIcons.Rounded.ArrowDownward,
                        contentDescription = "Descargar todo",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        if (descriptionText.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            PlaylistExpandableBio(
                text = descriptionText,
                expanded = bioExpanded,
                tintBase = pageBackground,
                onToggle = { bioExpanded = !bioExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp),
                thickness = 0.5.dp,
                color = lerp(pageBackground, Color.White, 0.16f),
            )
            Spacer(Modifier.height(4.dp))
        } else {
            Spacer(Modifier.height(6.dp))
        }

        if (!isOnline) {
            Text(
                text = "Sin conexión: solo se pueden reproducir las pistas descargadas.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
    }
}

@Composable
internal fun PlaylistExpandableBio(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    tintBase: Color = Color.Black,
    modifier: Modifier = Modifier,
) {
    val showMorePrompt = !expanded && text.length > 118
    val displayAnnotated = remember(text, expanded, showMorePrompt) {
        buildAnnotatedString {
            if (showMorePrompt) {
                val preview = text.take(110).trimEnd()
                withStyle(SpanStyle(color = lerp(tintBase, Color.White, 0.62f))) {
                    append("$preview... ")
                }
                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
                    append("MÁS")
                }
            } else {
                withStyle(SpanStyle(color = lerp(tintBase, Color.White, 0.68f))) {
                    append(text)
                }
            }
        }
    }

    Text(
        text = displayAnnotated,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        textAlign = TextAlign.Start,
        maxLines = if (expanded) Int.MAX_VALUE else 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .animateContentSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            ),
    )
}

@Composable
internal fun PlaylistAdaptiveTopBar(
    isLightCover: Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    showEdit: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onFilterBoundsChanged: (Rect) -> Unit,
    onOptionsBoundsChanged: (Rect) -> Unit,
    onOpenFilter: () -> Unit,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconTint = if (isLightCover) Color(0xFF16161A) else Color.White
    val glassSurfaceTint = if (isLightCover) {
        Color.White.copy(alpha = 0.36f)
    } else {
        Color(0xFF141414).copy(alpha = 0.24f)
    }
    val backPhysics = rememberPrismalButtonPhysics()
    val glassSurfaceModifier = if (liquidGlass) {
        Modifier.lioraGlass(
            liquidGlass = true,
            backdrop = backdrop,
            hazeState = hazeState,
            surfaceColor = glassSurfaceTint,
            shape = CircleShape,
            refractionHeight = 12.dp,
            refractionAmount = 26.dp,
            showShadow = false,
        )
    } else {
        if (LioraPrefs(LocalContext.current).themesEnabled) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = lioraHazeThinStyle(), performanceMode = HazePerformanceMode.Performance)
            .background(glassSurfaceTint, CircleShape)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .prismalButtonScale(backPhysics, pressLift = 4.dp)
                .size(42.dp)
                .clip(CircleShape)
                .then(glassSurfaceModifier)
                .prismalButtonPress(backPhysics)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.ChevronLeft,
                contentDescription = "Volver",
                tint = iconTint,
                modifier = Modifier.size(26.dp),
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .height(42.dp)
                .clip(CircleShape)
                .then(glassSurfaceModifier)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (showEdit) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    LioraEditSquareIcon(tint = iconTint)
                }
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .lioraMenuAnchor(onFilterBoundsChanged)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenFilter),
                contentAlignment = Alignment.Center,
            ) {
                LioraFilterBarsIcon(tint = iconTint)
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .lioraMenuAnchor(onOptionsBoundsChanged)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenOptions),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.MoreVert,
                    contentDescription = "Más opciones",
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaylistCleanTrackRow(
    track: PlaylistTrack,
    playable: Boolean,
    downloaded: Boolean,
    progress: Float?,
    isOnline: Boolean,
    canDownload: Boolean,
    showDivider: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    playlistCoverUrl: String?,
    isLightCover: Boolean,
    pageBackground: Color,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onSwipeToQueue: () -> Unit,
    onSwipeToLike: (() -> Unit)?,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onRemove: () -> Unit,
    onAddToOtherPlaylist: (() -> Unit)?,
) {
    var menuOpen by remember(track.key) { mutableStateOf(false) }
    var menuAnchor by remember(track.key) { mutableStateOf(Rect.Zero) }

    QueueSwipeBox(
        key = track.key,
        onAddToQueue = onSwipeToQueue,
        onSwipeToLike = onSwipeToLike,
        bandColor = softerQueueSwipeBandColor(pageBackground),
    ) { swipeModifier ->
        Column(
            modifier = swipeModifier
                .graphicsLayer {
                    alpha = if (playable || progress != null) 1f else 0.40f
                }
                .clickable(enabled = playable, onClick = onPlay)
                .padding(start = 20.dp, end = 12.dp),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val song = remember(track.key) { track.asSong() }
            val songBitmap = rememberSongArtwork(song, 192)

            if (songBitmap != null) {
                Image(
                    bitmap = songBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            } else {
                SmartArtwork(
                    source = track.artworkUrl ?: track.asProviderTrack()?.artworkUrl,
                    maxSizePx = 192,
                    iconSize = 20.dp,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (track.artist.isNotBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = track.artist,
                        fontSize = 12.5.sp,
                        color = lerp(pageBackground, Color.White, 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when {
                progress != null -> DownloadProgressRing(
                    progress = progress,
                    size = 18.dp,
                    color = pageBackground,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                downloaded -> Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(lerp(pageBackground, Color.White, 0.70f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.ArrowDownward,
                        contentDescription = "Descargada",
                        tint = lerp(pageBackground, Color.Black, 0.38f),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .lioraMenuAnchor { menuAnchor = it }
                    .clip(CircleShape)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.MoreVert,
                    contentDescription = "Más opciones",
                    tint = lerp(pageBackground, Color.White, 0.64f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(end = 8.dp),
                thickness = 0.5.dp,
                color = lerp(pageBackground, Color.White, 0.16f),
            )
        }
        }
    }

    LioraPlaylistTrackMenu(
        expanded = menuOpen,
        onDismissRequest = { menuOpen = false },
        anchorBounds = menuAnchor,
        backdrop = backdrop,
        hazeState = hazeState,
        liquidGlass = liquidGlass,
        themesEnabled = themesEnabled,
        trackTitle = track.title,
        trackArtist = track.artist,
        trackArtworkUrl = track.artworkUrl ?: playlistCoverUrl,
        isLightCover = isLightCover,
        canDownload = canDownload,
        isOnline = isOnline,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onDownload = onDownload,
        onAddToOtherPlaylist = onAddToOtherPlaylist,
        onRemove = onRemove,
    )
}

@Composable
internal fun GlassStackedConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    liquidGlass: Boolean = true,
    backdrop: PrismalGlassLayer? = null,
    hazeState: HazeState? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val dialogShape = RoundedCornerShape(20.dp)
    val glassFill = Brush.verticalGradient(
        listOf(
            Color(0xFF26282E).copy(alpha = 0.68f),
            Color(0xFF181A1F).copy(alpha = 0.76f),
        ),
    )
    val glassRim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.12f),
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.30f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 250.dp, max = 276.dp)
                .shadow(20.dp, dialogShape, clip = false)
                .clip(dialogShape)
                .then(
                    if (liquidGlass && backdrop != null) {
                        Modifier.lioraGlass(
                            liquidGlass = true,
                            backdrop = backdrop,
                            hazeState = hazeState,
                            surfaceColor = Color(0xFF1E2026).copy(alpha = 0.52f),
                            shape = dialogShape,
                            refractionHeight = 10.dp,
                            refractionAmount = 20.dp,
                            showShadow = false,
                        )
                    } else {
                        Modifier
                    },
                )
                .background(glassFill)
                .border(1.dp, glassRim, dialogShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.14f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismiss)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "CANCELAR",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF7FA6F0),
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.14f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onConfirm)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = confirmLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE56B6F),
                )
            }
        }
    }
}

@Composable
internal fun PlaylistSortItems(
    current: PlaylistSortMode,
    showAddedDate: Boolean,
    textColor: Color = Color.White,
    dividerColor: Color = Color.White.copy(alpha = 0.14f),
    onSelect: (PlaylistSortMode) -> Unit,
) {
    val itemStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
    val isDateActive = current == PlaylistSortMode.DATE_ADDED_DESC ||
            current == PlaylistSortMode.DATE_ADDED_ASC

    if (showAddedDate) {
        LioraGlassMenuItem(
            text = "Fecha añadida",
            textStyle = itemStyle,
            textColor = textColor,
            selected = false,
            trailingIcon = if (isDateActive) {
                {
                    Icon(
                        imageVector = if (current == PlaylistSortMode.DATE_ADDED_DESC) {
                            LioraIcons.Default.ArrowDownward
                        } else {
                            LioraIcons.Default.ArrowUpward
                        },
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                null
            },
            onClick = {
                val next = if (current == PlaylistSortMode.DATE_ADDED_DESC) {
                    PlaylistSortMode.DATE_ADDED_ASC
                } else {
                    PlaylistSortMode.DATE_ADDED_DESC
                }
                onSelect(next)
            },
        )
        LioraGlassMenuDivider(color = dividerColor)
    }

    LioraGlassMenuItem(
        text = "Orden predeterminado",
        textStyle = itemStyle,
        textColor = textColor,
        selected = current == PlaylistSortMode.DEFAULT,
        selectedColor = textColor,
        onClick = { onSelect(PlaylistSortMode.DEFAULT) },
    )
    LioraGlassMenuDivider(color = dividerColor)

    LioraGlassMenuItem(
        text = "Alfabético (A a la Z)",
        textStyle = itemStyle,
        textColor = textColor,
        selected = current == PlaylistSortMode.ALPHA_ASC,
        selectedColor = textColor,
        onClick = { onSelect(PlaylistSortMode.ALPHA_ASC) },
    )
    LioraGlassMenuDivider(color = dividerColor)

    LioraGlassMenuItem(
        text = "Alfabético (Z a la A)",
        textStyle = itemStyle,
        textColor = textColor,
        selected = current == PlaylistSortMode.ALPHA_DESC,
        selectedColor = textColor,
        onClick = { onSelect(PlaylistSortMode.ALPHA_DESC) },
    )
}

@Composable
internal fun PlaylistMenuIcon(
    icon: ImageVector,
    tint: Color = Color.White,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(19.dp),
    )
}

internal fun isTopArtworkLight(bitmap: Bitmap): Boolean {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return false
    val startX = (width * 0.14f).toInt()
    val endX = (width * 0.86f).toInt().coerceAtLeast(startX + 1)
    val startY = (height * 0.04f).toInt()
    val endY = (height * 0.56f).toInt().coerceAtLeast(startY + 1)
    val stepX = ((endX - startX) / 18).coerceAtLeast(1)
    val stepY = ((endY - startY) / 16).coerceAtLeast(1)
    var sumLuminance = 0f
    var samples = 0
    for (y in startY until endY step stepY) {
        for (x in startX until endX step stepX) {
            val pixel = bitmap.getPixel(x, y)
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            sumLuminance += (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            samples++
        }
    }
    return samples > 0 && (sumLuminance / samples) > 0.44f
}

internal fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val secStr = seconds.toString().padStart(2, '0')
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:$secStr"
    } else {
        "$minutes:$secStr"
    }
}