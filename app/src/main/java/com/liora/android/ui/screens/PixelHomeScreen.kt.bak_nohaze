package com.liora.android.ui.screens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.data.model.Song
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderHomeItem
import com.liora.android.extensions.model.ProviderHomeShelf
import com.liora.android.R
import com.liora.android.ui.launch.launchMarkTarget
import com.liora.android.ui.components.SmartArtwork
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import com.liora.android.ui.components.LioraIcons
/**
 * Inicio con estética Pixel / Material You.
 *
 * Toma la estructura del inicio de Mochy: una portada a sangre completa que se
 * pasa sola entre recomendaciones, con el logo y el avatar flotando encima,
 * una etiqueta que explica por qué aparece cada tarjeta, un título grande y un
 * botón para entrar. Debajo, las secciones usan el lenguaje de Material You
 * (colores tonales, esquinas redondeadas, filas compactas) en vez del negro
 * plano del original.
 *
 * Se muestra solo cuando el usuario tiene activos los temas de color; el inicio
 * clásico sigue intacto para el estilo Glass.
 */
@Composable
internal fun PixelHomeContent(
    songs: List<Song>,
    currentSong: Song?,
    playbackHistory: List<PlaybackHistoryEntry>,
    avatarUri: String?,
    providerShelves: List<ProviderHomeShelf>,
    bottomPadding: Dp,
    collapseConnection: NestedScrollConnection,
    onOpenSearch: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAccount: () -> Unit,
    onPlay: (Song) -> Unit,
    onPlayHistoryEntry: (PlaybackHistoryEntry) -> Unit,
    onOpenProviderItem: (ProviderHomeItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val recentSongs = remember(playbackHistory, songs) {
        val byId = songs.associateBy { it.id }
        playbackHistory
            .distinctBy { entry ->
                val song = entry.localSongId?.let(byId::get)
                val title = (song?.title ?: entry.title).trim().lowercase()
                val artist = (song?.artist ?: entry.artist).trim().lowercase()
                "$title|$artist"
            }
            .take(12)
            .map { entry -> entry to entry.localSongId?.let(byId::get) }
    }
    val shelves = remember(providerShelves) {
        providerShelves.filter { shelf ->
            val title = shelf.title.lowercase()
            !title.contains("video") && !title.contains("vídeo")
        }
    }
    val albums = remember(songs) {
        songs.groupBy { it.album }.entries
            .filter { it.key.isNotBlank() }
            .take(10)
            .map { it.key to it.value }
    }
    val heroItems = remember(currentSong?.id, recentSongs, shelves) {
        // El hero se llena primero con las recomendaciones de YouTube Music:
        // artistas, álbumes, listas y mixes. Lo escuchado recientemente solo
        // rellena hueco si el proveedor no ha devuelto suficientes tarjetas.
        val recommended = buildList {
            shelves.forEach { shelf ->
                shelf.items.forEach { item ->
                    if (item.track != null || item.collection != null) {
                        val reason = shelf.title.trim()
                        val label = when {
                            reason.isNotBlank() -> reason
                            item.collection?.kind == ProviderCollectionKind.ARTIST ->
                                "Artista recomendado"
                            item.collection?.kind == ProviderCollectionKind.PLAYLIST ->
                                "Lista recomendada"
                            item.collection?.kind == ProviderCollectionKind.ALBUM ->
                                "Álbum recomendado"
                            else -> "Recomendado para ti"
                        }
                        add(
                            PixelHeroItem(
                                label = label,
                                title = item.title,
                                subtitle = item.subtitle,
                                artworkUrl = item.artworkUrl,
                                isCollection = item.track == null,
                                onClick = { onOpenProviderItem(item) },
                            ),
                        )
                    }
                }
            }
        }
        val listened = buildList {
            currentSong?.let { song ->
                add(
                    PixelHeroItem(
                        label = "Sigue escuchando",
                        title = song.title,
                        subtitle = song.artist,
                        artworkUrl = song.albumArtUri?.toString(),
                        isCollection = false,
                        onClick = { onPlay(song) },
                    ),
                )
            }
            recentSongs.forEachIndexed { index, (entry, song) ->
                val label = when (index) {
                    0 -> "Porque lo escuchaste"
                    1 -> "Vuelve a sonar"
                    else -> "Para ti"
                }
                add(
                    PixelHeroItem(
                        label = label,
                        title = song?.title ?: entry.title,
                        subtitle = song?.artist ?: entry.artist,
                        artworkUrl = song?.albumArtUri?.toString() ?: entry.artworkUrl,
                        isCollection = false,
                        onClick = { onPlayHistoryEntry(entry) },
                    ),
                )
            }
        }
        (recommended.distinctBy {
            "${it.title.trim().lowercase()}|${it.subtitle.trim().lowercase()}"
        } + listened.distinctBy {
            "${it.title.trim().lowercase()}|${it.subtitle.trim().lowercase()}"
        })
            .take(12)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(collapseConnection),
            contentPadding = PaddingValues(bottom = bottomPadding + 32.dp),
        ) {
            item(key = "pixel-hero") {
                PixelHero(
                    items = heroItems,
                    avatarUri = avatarUri,
                    onOpenSearch = onOpenSearch,
                    onOpenDownloads = onOpenDownloads,
                    onOpenAccount = onOpenAccount,
                )
            }

            if (recentSongs.isNotEmpty()) {
                item(key = "pixel-recents-title") {
                    PixelSectionTitle(title = "Escuchado recientemente")
                }
                item(key = "pixel-recents") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = recentSongs,
                            key = { (entry, _) -> "pixel-recent-${entry.key}" },
                        ) { (entry, song) ->
                            PixelMediaCard(
                                title = song?.title ?: entry.title,
                                subtitle = song?.artist ?: entry.artist,
                                artworkUrl = song?.albumArtUri?.toString() ?: entry.artworkUrl,
                                onClick = { onPlayHistoryEntry(entry) },
                            )
                        }
                    }
                }
            }

            // Cuadrícula compacta de dos columnas, como las filas de pistas del
            // inicio de Mochy: portada pequeña, título y artista, mucho aire.
            if (songs.isNotEmpty()) {
                item(key = "pixel-library-title") {
                    PixelSectionTitle(title = "En tu biblioteca", label = "Escucha lo que ya tienes")
                }
                item(key = "pixel-library-grid") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        songs.take(8).chunked(2).forEach { rowSongs ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowSongs.forEach { song ->
                                    PixelTrackRow(
                                        title = song.title,
                                        subtitle = song.artist,
                                        artworkUrl = song.albumArtUri?.toString(),
                                        onClick = { onPlay(song) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowSongs.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Si el proveedor todavía no trajo nada, se muestran los álbumes
            // locales para que el inicio nunca quede vacío.
            if (shelves.isEmpty() && albums.isNotEmpty()) {
                item(key = "pixel-albums-title") {
                    PixelSectionTitle(title = "Tus álbumes")
                }
                item(key = "pixel-albums") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(albums, key = { "pixel-album-${it.first}" }) { (album, albumSongs) ->
                            PixelMediaCard(
                                title = album,
                                subtitle = albumSongs.first().artist,
                                artworkUrl = albumSongs.first().albumArtUri?.toString(),
                                onClick = { onPlay(albumSongs.first()) },
                            )
                        }
                    }
                }
            }

            shelves.forEach { shelf ->
                item(key = "pixel-shelf-title-${shelf.title}") {
                    PixelSectionTitle(title = shelf.title.ifBlank { "Para ti" })
                }
                item(key = "pixel-shelf-${shelf.title}") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = shelf.items,
                            key = { item ->
                                "pixel-item-${item.track?.id ?: item.collection?.id ?: item.title}"
                            },
                        ) { item ->
                            PixelMediaCard(
                                title = item.title,
                                subtitle = item.subtitle,
                                artworkUrl = item.artworkUrl,
                                onClick = { onOpenProviderItem(item) },
                            )
                        }
                    }
                }
            }

            if (songs.isEmpty() && providerShelves.isEmpty()) {
                item(key = "pixel-empty") {
                    PixelEmptyState()
                }
            }
        }
    }
}

private data class PixelHeroItem(
    val label: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val isCollection: Boolean,
    val onClick: () -> Unit,
)

/** Altura del hero: algo más de media pantalla, como el inicio de Mochy. */
private val PixelHeroHeight = 470.dp

@Composable
private fun PixelHero(
    items: List<PixelHeroItem>,
    avatarUri: String?,
    onOpenSearch: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Estado compartido de la zona del hero para que los botones flotantes
    // (buscar, descargas y avatar) se pinten con un material Haze real: no un
    // blanco translúcido plano, sino el desenfoque de la portada que hay
    // detrás.
    val controlsHazeState = remember { HazeState() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PixelHeroHeight),
    ) {
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(scheme.primaryContainer, scheme.primary, scheme.background),
                        ),
                    ),
            )
        } else {
            val count = items.size
            val pagerState = rememberPagerState(
                initialPage = if (count <= 1) 0 else Int.MAX_VALUE / 2 - ((Int.MAX_VALUE / 2) % count),
                pageCount = { if (count <= 1) 1 else Int.MAX_VALUE },
            )
            val dragged by pagerState.interactionSource.collectIsDraggedAsState()

            LaunchedEffect(pagerState, count, dragged) {
                if (count <= 1 || dragged) return@LaunchedEffect
                while (true) {
                    delay(5600)
                    if (!pagerState.isScrollInProgress) {
                        pagerState.animateScrollToPage(
                            page = pagerState.currentPage + 1,
                            animationSpec = tween(
                                durationMillis = 1150,
                                easing = CubicBezierEasing(0.32f, 0f, 0.15f, 1f),
                            ),
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(controlsHazeState),
            ) { page ->
                val pageOffset = {
                    (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pixelPageWipe(pageOffset),
                ) {
                    PixelHeroPage(
                        item = items[page % count],
                        pageOffset = pageOffset,
                    )
                }
            }
        }

        // Controles fijos sobre el hero: logo a la izquierda, acciones y
        // avatar a la derecha. No se mueven al cambiar de tarjeta.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 20.dp, end = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_notification_liora),
                contentDescription = null,
                tint = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color.White else Color.Black,
                modifier = Modifier
                    .size(28.dp)
                    .launchMarkTarget(),
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .heroHazeMaterial(controlsHazeState)
                    .background(Color.White.copy(alpha = 0.18f))
                    .clickable(onClick = onOpenAccount),
                contentAlignment = Alignment.Center,
            ) {
                if (!avatarUri.isNullOrBlank()) {
                    SmartArtwork(
                        source = avatarUri,
                        maxSizePx = 128,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                } else {
                    Icon(
                        imageVector = LioraIcons.Default.AccountCircle,
                        contentDescription = "Cuenta",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun PixelHeroIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    hazeState: HazeState,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .heroHazeMaterial(hazeState)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(21.dp),
        )
    }
}

/**
 * Material Haze compartido por los controles flotantes del hero. Usa el
 * estilo `thin` de Haze, el mismo de la barra de navegación, para que el
 * botón desenfone lo que tiene detrás en vez de ser solo un velo blanco.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun Modifier.heroHazeMaterial(hazeState: HazeState): Modifier =
    hazeBlur(
        input = HazeInput.Sources(hazeState),
        style = HazeMaterials.thin(),
    )

/**
 * El cambio de tarjeta del hero, calcado del de Mochy.
 *
 * Las páginas quedan fijas en su sitio (se anula el desplazamiento normal del
 * pager) y lo que se mueve es una máscara circular con borde difuminado que
 * barre desde la derecha. La página que entra se revela detrás del borde y la
 * que sale se queda atrás, así nunca se ven dos portadas montadas a la vez.
 */
private fun Modifier.pixelPageWipe(pageOffset: () -> Float): Modifier = this
    .graphicsLayer {
        val d = pageOffset()
        // Fija la página: el pager sigue gestionando el gesto, pero el
        // movimiento visible lo marca la máscara, no un desplazamiento.
        translationX = -d * size.width
        alpha = if (kotlin.math.abs(d) >= 0.999f) 0f else 1f
        // Necesario para que el recorte con DstOut solo afecte a esta página.
        compositingStrategy = CompositingStrategy.Offscreen
    }
    .drawWithContent {
        drawContent()
        val d = pageOffset()
        val distance = kotlin.math.abs(d)
        if (distance < 0.001f || distance >= 0.999f) return@drawWithContent
        val w = size.width
        val h = size.height
        val feather = w * 0.55f
        val off = w * 0.6f
        val progress = if (d > 0f) 1f - d else -d
        val from = off - feather
        val to = kotlin.math.hypot(w + off, h / 2f)
        val radius = from + (to - from) * progress
        val outer: Float
        val inner: Float
        if (d > 0f) {
            // Entra: opaca por dentro, desaparece hacia fuera.
            inner = radius
            outer = radius + feather
        } else {
            // Sale: desaparece por dentro y se queda fuera.
            inner = radius - feather * 0.25f
            outer = inner + feather
        }
        if (outer <= 0f) return@drawWithContent
        val stop = (inner / outer).coerceIn(0f, 0.995f)
        val stops = if (d > 0f) {
            arrayOf(
                0f to Color.Transparent,
                stop to Color.Transparent,
                1f to Color.Black,
            )
        } else {
            arrayOf(
                0f to Color.Black,
                stop to Color.Black,
                1f to Color.Transparent,
            )
        }
        drawRect(
            brush = Brush.radialGradient(
                *stops,
                center = Offset(w + off, h / 2f),
                radius = outer,
            ),
            blendMode = BlendMode.DstOut,
        )
    }

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun PixelHeroPage(
    item: PixelHeroItem,
    pageOffset: () -> Float,
) {
    val scheme = MaterialTheme.colorScheme
    // Estado de Haze propio de cada página: la portada se desenfoca en la
    // franja inferior y se funde con el fondo sólido, como la máscara del
    // hero de Mochy, en vez de cortar con un degradado plano.
    val hazeState = remember { HazeState() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = item.onClick),
    ) {
        // La portada se mueve un poco más despacio que la página y crece lo
        // justo para que sus bordes no se vean nunca: el mismo «drift» del
        // hero de Mochy.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val d = pageOffset().coerceIn(-1f, 1f)
                    val scale = 1f + 2f * 0.18f * kotlin.math.abs(d)
                    scaleX = scale
                    scaleY = scale
                    translationX = d * size.width * 0.18f
                },
        ) {
            SmartArtwork(
                source = largeProviderArtwork(item.artworkUrl, 1024),
                maxSizePx = 1024,
                iconSize = 64.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState),
            )
            // 1) Desenfoque progresivo sobre la parte baja de la portada.
            PixelHeroBottomBlur(
                hazeState = hazeState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        // 2) Velo oscuro que garantiza legibilidad y termina en el color de
        //    fondo, de modo que el hero no tiene un borde duro.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.22f),
                        0.28f to Color.Black.copy(alpha = 0.04f),
                        0.58f to Color.Black.copy(alpha = 0.05f),
                        0.76f to Color.Black.copy(alpha = 0.40f),
                        0.90f to scheme.background.copy(alpha = 0.72f),
                        1.0f to scheme.background,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .graphicsLayer {
                    // El texto viaja más que la portada y se apaga antes de
                    // llegar a la mitad: los títulos nunca se pisan.
                    val d = pageOffset()
                    translationX = d * size.width * 0.60f
                    alpha = (1f - kotlin.math.abs(d) * 1.9f).coerceIn(0f, 1f)
                }
                .padding(start = 24.dp, end = 24.dp, bottom = 30.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.label,
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                SmartArtwork(
                    source = item.artworkUrl,
                    maxSizePx = 96,
                    iconSize = 10.dp,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape),
                )
                if (item.subtitle.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.subtitle,
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .hazeBlur(
                        input = HazeInput.Sources(hazeState),
                        style = HazeMaterials.thin(),
                    )
                    .background(Color.White.copy(alpha = 0.18f))
                    .clickable(onClick = item.onClick)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (item.isCollection) {
                        LioraIcons.AutoMirrored.Filled.KeyboardArrowRight
                    } else {
                        LioraIcons.Default.PlayArrow
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (item.isCollection) "Ver" else "Reproducir",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * Franja de desenfoque sobre la parte baja de la portada. La intensidad sube
 * de arriba abajo, así que la imagen se mantiene nítida y se va difuminando
 * hasta fundirse con el fondo sólido, igual que la máscara del hero de Mochy.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun PixelHeroBottomBlur(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val style = remember {
        HazeBlurStyle {
            blurEnabled(true)
            blurRadius(34.dp)
            noiseFactor(0f)
            progressive(
                HazeProgressive.verticalGradient(
                    startIntensity = 0f,
                    endIntensity = 1f,
                ),
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(300.dp)
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = style,
                performanceMode = HazePerformanceMode.Performance,
                expandLayerBounds = true,
            ),
    )
}

@Composable
private fun PixelSectionTitle(
    title: String,
    label: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 12.dp),
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
        }
        Text(
            text = title,
            color = scheme.onBackground,
            fontSize = 23.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PixelMediaCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 2.dp),
    ) {
        SmartArtwork(
            source = artworkUrl,
            maxSizePx = 384,
            iconSize = 30.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(22.dp)),
        )
        Text(
            text = title,
            color = scheme.onBackground,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp),
        )
        Text(
            text = subtitle,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PixelTrackRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartArtwork(
            source = artworkUrl,
            maxSizePx = 192,
            iconSize = 20.dp,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = scheme.onBackground,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PixelEmptyState() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Default.MusicNote,
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Todavía no hay canciones",
            color = scheme.onBackground,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Copia música a tu teléfono y vuelve a abrir Liora.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
