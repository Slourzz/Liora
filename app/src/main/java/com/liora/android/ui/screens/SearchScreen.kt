package com.liora.android.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.R
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.isMarkedDownloaded
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderArtist
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.youtube.YoutubeResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.liora.android.ui.components.AddToPlaylistSheet
import com.liora.android.ui.components.GlassTopBar
import com.liora.android.ui.components.LocalHomeArtworkTracker
import com.liora.android.ui.components.LocalSongRow
import com.liora.android.ui.components.SearchSkeleton
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.components.lioraGlass
import com.liora.android.ui.components.lioraGlassTint
import com.liora.android.ui.components.shimmerWhileWorking
import com.liora.android.ui.theme.isDark
import com.liora.android.ui.viewmodel.MusicViewModel
import com.liora.android.ui.viewmodel.UiState
import dev.chrisbanes.haze.HazeState

/** Texto de ayuda del campo vacío. */
private const val SearchHint = "Canciones, artistas o álbumes"

/** Deja sitio a la barra superior (estado + título). */
private val SearchFieldTop = 96.dp

/** Alto del campo de búsqueda. */
private val SearchFieldHeight = 54.dp

/** Qué se está buscando: en el telefono o en todo lo que dan los proveedores. */
private enum class SearchScope(val label: String) {
    LIBRARY("Biblioteca"),
    GLOBAL("Global"),
}

/**
 * Pantalla de búsqueda: filtra la biblioteca por título, artista o álbum
 * mientras se escribe, y además busca en los proveedores de las extensiones.
 *
 * Abajo del campo hay dos filtros: **Biblioteca** (lo que hay en el teléfono)
 * y **Global** (lo que devuelven los proveedores externos, que se puede
 * reproducir aunque la canción no esté descargada).
 */
@Composable
fun SearchScreen(
    viewModel: MusicViewModel,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    collapseConnection: NestedScrollConnection,
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val providerResults by viewModel.providerResults.collectAsState()
    val providerSearching by viewModel.providerSearching.collectAsState()
    val providerCollection by viewModel.providerCollection.collectAsState()
    val searchFilter by viewModel.searchFilter.collectAsState()
    val searchSuggestions by viewModel.searchSuggestions.collectAsState()
    val searchLoadingMore by viewModel.searchLoadingMore.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val downloadedKeys by viewModel.downloadedKeys.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val youtubeLikeBusy by viewModel.youtubeLikeBusy.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf(SearchScope.LIBRARY) }
    var showSuggestions by remember { mutableStateOf(true) }
    var addTrack by remember { mutableStateOf<PlaylistTrack?>(null) }
    var selectedProviderOptions by remember { mutableStateOf<ProviderTrack?>(null) }
    var artistPage by remember { mutableStateOf<ArtistPageData?>(null) }
    var artistDiscography by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current

    val songs = (uiState as? UiState.Success)?.songs.orEmpty()
    val needle = query.trim()
    val results = remember(needle, songs) {
        if (needle.isEmpty()) {
            emptyList()
        } else {
            songs.filter { song ->
                song.title.contains(needle, ignoreCase = true) ||
                    song.artist.contains(needle, ignoreCase = true) ||
                    song.album.contains(needle, ignoreCase = true)
            }
        }
    }

    // Las fichas de artista y de álbum viven encima de la búsqueda: el campo
    // y el teclado desaparecen mientras están abiertas, y el gesto de volver
    // cierra primero la ficha más profunda.
    BackHandler(
        enabled = selectedProviderOptions != null || providerCollection != null || artistPage != null,
    ) {
        when {
            selectedProviderOptions != null -> selectedProviderOptions = null
            providerCollection != null -> viewModel.closeProviderCollection()
            artistDiscography -> artistDiscography = false
            else -> artistPage = null
        }
    }

    val openCollection = providerCollection
    if (openCollection != null) {
        // Tocar una pista de un álbum o una lista no reproduce solo esa
        // canción: arma la cola completa desde esa posición para que el disco
        // siga solo hasta el final.
        val playFromCollection: (ProviderTrack) -> Unit = { track ->
            val tracks = openCollection.tracks
            if (tracks.isEmpty()) {
                viewModel.playProviderTrack(track)
            } else {
                val index = tracks.indexOfFirst {
                    it.id == track.id && it.providerId == track.providerId
                }.takeIf { it >= 0 }
                    ?: tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                viewModel.playProviderQueue(tracks, index)
            }
        }
        ProviderCollectionScreen(
            page = openCollection,
            bottomPadding = bottomPadding,
            downloading = downloadProgress,
            downloaded = downloadedKeys,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onBack = { viewModel.closeProviderCollection() },
            onRetry = { viewModel.openProviderCollection(openCollection.collection) },
            onPlay = playFromCollection,
            onDownload = { viewModel.downloadProviderTrack(it) },
            onDownloadCollection = { viewModel.downloadProviderCollection(openCollection) },
            onAddToQueue = viewModel::addProviderTrackToQueue,
            onPlayNext = viewModel::playProviderTrackNext,
        )
        return
    }

    val selectedArtist = artistPage
    if (selectedArtist != null) {
        if (artistDiscography) {
            ArtistDiscographyScreen(
                data = selectedArtist,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = { artistDiscography = false },
                onOpenCollection = { viewModel.openProviderCollection(it) },
            )
        } else {
            ArtistProfileScreen(
                data = selectedArtist,
                bottomPadding = bottomPadding,
                downloading = downloadProgress,
                downloaded = downloadedKeys,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = { artistPage = null },
                onOpenDiscography = { artistDiscography = true },
                onOpenCollection = { viewModel.openProviderCollection(it) },
                onPlay = { viewModel.playProviderTrack(it) },
                onDownload = { viewModel.downloadProviderTrack(it) },
                onAddToQueue = viewModel::addProviderTrackToQueue,
                onPlayNext = viewModel::playProviderTrackNext,
            )
        }
        return
    }

    // El teclado aparece solo: entrar a buscar es querer escribir.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // Ademas de la biblioteca, se busca en los proveedores de las extensiones
    // instaladas: lo que el usuario no tiene en el telefono tambien se puede
    // buscar. Se espera un poco antes de preguntarles para no llamar a un
    // proveedor con cada tecla.
    LaunchedEffect(needle, scope) {
        if (scope == SearchScope.GLOBAL && needle.length >= 2) {
            viewModel.searchProviders(needle)
        } else {
            viewModel.searchProviders("")
        }
    }

    // Las sugerencias se piden solo mientras el usuario escribe y está en la
    // búsqueda global; al elegir una o enviar, el desplegable se cierra.
    LaunchedEffect(needle, showSuggestions, scope) {
        if (scope == SearchScope.GLOBAL && showSuggestions && needle.length >= 2) {
            viewModel.loadSearchSuggestions(needle)
        } else {
            viewModel.clearSearchSuggestions()
        }
    }

    // Al llegar al final de la lista se pide la página siguiente. Solo aplica
    // a los filtros, porque «Todo» ya reparte la consulta en varias categorías.
    LaunchedEffect(listState, searchLoadingMore, searchFilter, scope) {
        if (scope != SearchScope.GLOBAL ||
            searchFilter == YoutubeResolver.SearchFilter.ALL
        ) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val layout = listState.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) to layout.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (!searchLoadingMore && total > 0 && lastVisible >= total - 3) {
                viewModel.loadMoreProviderSearch()
            }
        }
    }

    // Misma estructura que la búsqueda de BitChord: una cabecera fija con el
    // campo y los filtros, y debajo una única lista que se lleva el scroll. Las
    // sugerencias viven dentro de esa lista, así que empujan el contenido en
    // vez de taparlo, y desaparecen al elegir una o al enviar la búsqueda.
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
        Spacer(modifier = Modifier.height(SearchFieldTop))

        SearchField(
            query = query,
            onQueryChange = {
                query = it
                showSuggestions = true
            },
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            focusRequester = focusRequester,
            onSubmit = {
                showSuggestions = false
                keyboard?.hide()
            },
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .height(SearchFieldHeight),
        )

        Spacer(modifier = Modifier.height(10.dp))

        ScopeBar(
            scope = scope,
            onSelect = { scope = it },
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        if (scope == SearchScope.GLOBAL) {
            Spacer(modifier = Modifier.height(8.dp))
            ProviderFilterBar(
                filter = searchFilter,
                onSelect = { filter ->
                    showSuggestions = false
                    viewModel.setSearchFilter(filter)
                },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),
        ) {
            when {
                uiState !is UiState.Success -> SearchMessage(
                    title = "Todavía no podemos buscar",
                    message = "Concede el permiso de audio y vuelve a intentarlo.",
                    icon = Icons.Default.Search,
                )

                scope == SearchScope.LIBRARY && needle.isEmpty() -> SearchMessage(
                    title = "¿Qué quieres escuchar?",
                    message = "Busca entre ${songs.size} canciones por título, artista o álbum.",
                    icon = Icons.Default.Search,
                )

                scope == SearchScope.GLOBAL && needle.isEmpty() -> SearchMessage(
                    title = "Buscar en todo",
                    message = "Busca en los proveedores que hayas instalado: " +
                        "las canciones que no tienes descargadas también se pueden reproducir.",
                    icon = Icons.Default.Search,
                )

                scope == SearchScope.LIBRARY && results.isEmpty() -> SearchMessage(
                    title = "Sin resultados",
                    message = "No hay nada que coincida con «$needle».",
                    icon = Icons.Default.MusicNote,
                )

                scope == SearchScope.GLOBAL && providerResults.isEmpty && !providerSearching ->
                    SearchMessage(
                        title = "Sin resultados",
                        message = "Ningún proveedor ha encontrado «$needle».",
                        icon = Icons.Default.MusicNote,
                    )

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(collapseConnection),
                    contentPadding = PaddingValues(
                        bottom = bottomPadding + 8.dp,
                    ),
                ) {
                    // Sugerencias como filas de la propia lista: misma
                    // mecánica que el typeahead de BitChord, sin desplegable
                    // flotante sobre los resultados.
                    val inlineSuggestions = if (
                        scope == SearchScope.GLOBAL &&
                        showSuggestions &&
                        needle.length >= 2 &&
                        !providerSearching
                    ) {
                        searchSuggestions.take(6)
                    } else {
                        emptyList()
                    }
                    if (inlineSuggestions.isNotEmpty()) {
                        item(key = "search-suggestions-title") {
                            SearchSectionHeader("Sugerencias")
                        }
                        items(
                            items = inlineSuggestions,
                            key = { "suggestion-$it" },
                        ) { suggestion ->
                            SuggestionRow(
                                term = suggestion,
                                onClick = {
                                    query = suggestion
                                    showSuggestions = false
                                    keyboard?.hide()
                                },
                            )
                        }
                        item(key = "search-suggestions-divider") {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }

                    if (scope == SearchScope.LIBRARY && results.isNotEmpty()) {
                        item(key = "library-title") {
                            SearchSectionHeader("En tu biblioteca", results.size)
                        }
                        items(
                            items = results,
                            key = { it.id },
                        ) { song ->
                            LocalSongRow(
                                song = song,
                                onClick = { viewModel.playSong(song) },
                                liquidGlass = liquidGlass,
                                backdrop = backdrop,
                                onAddToPlaylist = { addTrack = PlaylistTrack.from(it) },
                                onAddToQueue = viewModel::addSongToQueue,
                                onPlayNext = viewModel::playSongNext,
                                modifier = Modifier.searchResultCard(),
                                subtitle = song.subtitle,
                                isCurrent = song.id == currentSong?.id,
                                isPlaying = isPlaying,
                            )
                        }
                    }

                    if (providerSearching && providerResults.isEmpty) {
                        item {
                            SearchSkeleton(
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }

                    if (!providerResults.isEmpty) {
                        val hero = providerResults.artist
                            ?: providerResults.tracks
                                .firstOrNull { it.artist.isNotBlank() }
                                ?.let {
                                    ProviderArtist(
                                        name = it.artist,
                                        artworkUrl = it.artworkUrl,
                                        providerId = it.providerId,
                                    )
                                }
                        if (hero != null) {
                            item(key = "provider-artist") {
                                ProviderArtistHeader(
                                    artist = hero,
                                    onClick = {
                                        artistPage = ArtistPageData.from(hero, providerResults)
                                        artistDiscography = false
                                        keyboard?.hide()
                                    },
                                )
                            }
                        }

                        if (providerResults.albums.isNotEmpty()) {
                            item(key = "provider-albums-title") {
                                SearchSectionHeader("Álbumes", providerResults.albums.size)
                            }
                            item(key = "provider-albums") {
                                ProviderCollectionRow(
                                    collections = providerResults.albums,
                                    onClick = { collection ->
                                        viewModel.openProviderCollection(collection)
                                        keyboard?.hide()
                                    },
                                )
                            }
                        }

                        if (providerResults.playlists.isNotEmpty()) {
                            item(key = "provider-playlists-title") {
                                SearchSectionHeader("Listas", providerResults.playlists.size)
                            }
                            item(key = "provider-playlists") {
                                ProviderCollectionRow(
                                    collections = providerResults.playlists,
                                    onClick = { collection ->
                                        viewModel.openProviderCollection(collection)
                                        keyboard?.hide()
                                    },
                                )
                            }
                        }

                        if (providerResults.tracks.isNotEmpty()) {
                            item(key = "provider-songs-title") {
                                SearchSectionHeader("Canciones", providerResults.tracks.size)
                            }
                            items(
                                items = providerResults.tracks,
                                key = { "ext-${it.providerId}-${it.id}" },
                            ) { track ->
                                ProviderRow(
                                    title = track.title,
                                    subtitle = listOf(track.artist, track.album)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • "),
                                    artworkUrl = track.artworkUrl,
                                    onClick = { viewModel.playProviderTrack(track) },
                                    onAddToQueue = { viewModel.addProviderTrackToQueue(track) },
                                    onMore = { selectedProviderOptions = track },
                                    modifier = Modifier.searchResultCard(),
                                )
                            }
                        }

                        if (scope == SearchScope.GLOBAL &&
                            searchFilter != YoutubeResolver.SearchFilter.ALL &&
                            searchLoadingMore
                        ) {
                            item(key = "provider-loading-more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }

                    item(key = "results-bottom-air") {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
        } // cierra la columna de cabecera + lista

        GlassTopBar(
            title = "Buscar",
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    val optionsTrack = selectedProviderOptions
    if (optionsTrack != null) {
        val likedPlaylist = playlists.firstOrNull {
            it.id == "liora-liked-songs" || it.title.equals("Me gusta", ignoreCase = true)
        }
        val isLiked = likedPlaylist?.contains(PlaylistTrack.from(optionsTrack)) == true
        val matchingAlbum = providerResults.albums.firstOrNull {
            it.title.equals(optionsTrack.album, ignoreCase = true) &&
                (it.providerId.isBlank() || optionsTrack.providerId.isBlank() || it.providerId == optionsTrack.providerId)
        } ?: providerResults.albums.firstOrNull {
            it.title.equals(optionsTrack.album, ignoreCase = true)
        }
        ProviderTrackOptionsSheet(
            track = optionsTrack,
            isLiked = isLiked,
            likeBusy = youtubeLikeBusy,
            downloaded = optionsTrack.isMarkedDownloaded(downloadedKeys),
            downloadProgress = downloadProgress[optionsTrack.downloadKey()],
            canOpenAlbum = matchingAlbum != null,
            onDismiss = { selectedProviderOptions = null },
            onOpenAlbum = {
                selectedProviderOptions = null
                matchingAlbum?.let {
                    viewModel.openProviderCollection(it)
                    keyboard?.hide()
                }
            },
            onOpenArtist = {
                val artistName = optionsTrack.artist.trim()
                if (artistName.isNotEmpty()) {
                    val artist = providerResults.artist?.takeIf {
                        it.name.equals(artistName, ignoreCase = true) &&
                            (it.providerId.isBlank() || optionsTrack.providerId.isBlank() || it.providerId == optionsTrack.providerId)
                    } ?: ProviderArtist(
                        name = artistName,
                        artworkUrl = optionsTrack.artworkUrl,
                        providerId = optionsTrack.providerId,
                    )
                    val artistTracks = (
                        providerResults.tracks.filter { it.artist.equals(artistName, ignoreCase = true) } + optionsTrack
                    ).distinctBy { "${it.providerId}:${it.id}" }
                    val artistAlbums = providerResults.albums.filter {
                        it.subtitle.contains(artistName, ignoreCase = true) ||
                            it.title.equals(optionsTrack.album, ignoreCase = true)
                    }
                    val artistResults = providerResults.copy(
                        tracks = artistTracks,
                        albums = artistAlbums,
                        artist = artist,
                    )
                    artistPage = ArtistPageData.from(artist, artistResults)
                    artistDiscography = false
                    keyboard?.hide()
                }
                selectedProviderOptions = null
            },
            onAddToQueue = {
                viewModel.addProviderTrackToQueue(optionsTrack)
                selectedProviderOptions = null
            },
            onPlayNext = {
                viewModel.playProviderTrackNext(optionsTrack)
                selectedProviderOptions = null
            },
            onAddToPlaylist = {
                addTrack = PlaylistTrack.from(optionsTrack)
                selectedProviderOptions = null
            },
            onToggleLike = {
                viewModel.toggleProviderTrackLiked(optionsTrack, isLiked)
                selectedProviderOptions = null
            },
            onDownload = {
                viewModel.downloadProviderTrack(optionsTrack)
                selectedProviderOptions = null
            },
        )
    }

    AddToPlaylistSheet(
        track = addTrack,
        playlists = playlists,
        onDismiss = { addTrack = null },
        onConfirm = { selected ->
            val track = addTrack
            addTrack = null
            if (track != null) viewModel.addTrackToPlaylists(selected, track)
        },
    )
}

/** La fila de filtros: biblioteca o todo. Pastillas planas, como BitChord. */
@Composable
private fun ScopeBar(
    scope: SearchScope,
    onSelect: (SearchScope) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SearchScope.entries.forEach { option ->
            val selected = option == scope
            val background by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                },
                animationSpec = tween(durationMillis = 180),
                label = "filtro de búsqueda",
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.background
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(durationMillis = 180),
                label = "texto del filtro",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(background)
                    .clickable { onSelect(option) },
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Los filtros de tipo de resultado de YouTube Music, también planos. */
@Composable
private fun ProviderFilterBar(
    filter: YoutubeResolver.SearchFilter,
    onSelect: (YoutubeResolver.SearchFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            items = YoutubeResolver.SearchFilter.entries,
            key = { it.name },
        ) { option ->
            val selected = option == filter
            val background by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                },
                animationSpec = tween(durationMillis = 180),
                label = "filtro del proveedor",
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.background
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(durationMillis = 180),
                label = "texto del proveedor",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(background)
                    .clickable { onSelect(option) }
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * Una sugerencia dentro de la lista, con la misma forma que las filas del
 * typeahead de BitChord: lupa, texto y la flecha para llevarlo al campo sin
 * lanzar la búsqueda todavía.
 */
@Composable
private fun SuggestionRow(
    term: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = term,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Cabecera de una sección de resultados, con su contador. */
@Composable
private fun SearchSectionHeader(
    title: String,
    count: Int? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        if (count != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Tarjeta de un resultado. Vive dentro del contenido que se copia al backdrop,
 * así que es superficie Material y nunca Prismal: una lente que muestrea la
 * capa que la contiene recrearía el ciclo de RenderNode.
 */
@Composable
private fun Modifier.searchResultCard(): Modifier = this
    .padding(horizontal = 12.dp, vertical = 3.dp)
    .clip(RoundedCornerShape(18.dp))
    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f))
    .border(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
        shape = RoundedCornerShape(18.dp),
    )

/** Campo de búsqueda de cristal: lupa, texto y botón para borrar. */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fieldTint = lioraGlassTint()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .lioraGlass(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                surfaceColor = fieldTint,
                shape = RoundedCornerShape(27.dp),
                showShadow = true,
                shadowRadius = 10.dp,
            )
            .padding(horizontal = 16.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))

        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = SearchHint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }

        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Default.Clear,
                contentDescription = "Borrar búsqueda",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onQueryChange("") },
            )
        }
    }
}

/**
 * La cabecera del artista con el mismo reparto que la plantilla de carga:
 * círculo grande a la izquierda y nombre/descripción a la derecha.
 */
@Composable
private fun ProviderArtistHeader(
    artist: ProviderArtist,
    onClick: () -> Unit,
) {
    val description = artist.subtitle
        .substringAfter("•", artist.subtitle)
        .trim()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f),
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
                shape = RoundedCornerShape(22.dp),
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        ProviderArtwork(
            artworkUrl = artist.artworkUrl,
            iconSize = 32.dp,
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape),
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = "ARTISTA",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = artist.name,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** La fila horizontal de álbumes o listas. */
@Composable
private fun ProviderCollectionRow(
    collections: List<ProviderCollection>,
    onClick: (ProviderCollection) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = collections,
            key = { "collection-${it.providerId}-${it.id}" },
        ) { collection ->
            ProviderCollectionCard(
                collection = collection,
                onClick = { onClick(collection) },
            )
        }
    }
}

/** Una tarjeta de álbum o lista, con el mismo aire que las del inicio. */
@Composable
private fun ProviderCollectionCard(
    collection: ProviderCollection,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(140.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.48f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        ProviderArtwork(
            artworkUrl = collection.artworkUrl,
            iconSize = 28.dp,
            modifier = Modifier
                .size(124.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = collection.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (collection.subtitle.isNotBlank()) {
            Text(
                text = collection.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Una fila de resultado de un proveedor externo. */
@Composable
private fun ProviderRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    onAddToQueue: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentAddToQueue by rememberUpdatedState(onAddToQueue)
    val swipeThresholdPx = with(density) { 82.dp.toPx() }
    var dragOffset by remember(title) { mutableFloatStateOf(0f) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = dragOffset }
            .pointerInput(title) {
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
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderArtwork(
            artworkUrl = artworkUrl,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onMore) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "Más opciones",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

/**
 * Menú contextual compartido para las pistas de Búsqueda global.
 * La portada de la pista seleccionada compone el fondo del panel; fuera de
 * la hoja no se aplica scrim ni efecto backdrop.
 */
@Composable
private fun ProviderTrackOptionsSheet(
    track: ProviderTrack,
    isLiked: Boolean,
    likeBusy: Boolean,
    downloaded: Boolean,
    downloadProgress: Float?,
    canOpenAlbum: Boolean,
    onDismiss: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    Box(modifier = Modifier.fillMaxSize()) {
        // Capa táctil transparente: permite cerrar tocando fuera sin oscurecer
        // ni aplicar el backdrop de cristal sobre la pantalla de búsqueda.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.88f)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { },
        ) {
            SmartArtwork(
                source = track.artworkUrl,
                iconSize = 48.dp,
                maxSizePx = 512,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 1.22f
                        scaleY = 1.22f
                    }
                    .blur(38.dp),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.34f),
                            0.42f to Color.Black.copy(alpha = 0.70f),
                            1f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.88f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 26.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.52f)),
                    )
                }
                Row(
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 17.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmartArtwork(
                        source = track.artworkUrl,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(11.dp)),
                        iconSize = 24.dp,
                        maxSizePx = 192,
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOf(track.artist, track.album)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    ProviderTrackOptionRow(
                        icon = R.drawable.solar_library_outline,
                        title = "Ir al álbum",
                        subtitle = track.album.takeIf { it.isNotBlank() },
                        enabled = canOpenAlbum,
                        onClick = onOpenAlbum,
                    )
                    ProviderTrackOptionRow(
                        icon = R.drawable.solar_user_circle_bold,
                        title = "Ir al artista",
                        subtitle = track.artist,
                        enabled = track.artist.isNotBlank(),
                        onClick = onOpenArtist,
                    )
                    ProviderTrackOptionsDivider()
                    ProviderTrackOptionRow(
                        icon = R.drawable.solar_list_plus_outline,
                        title = "Agregar a la cola",
                        onClick = onAddToQueue,
                    )
                    ProviderTrackOptionRow(
                        icon = R.drawable.solar_playlist_outline,
                        title = "Reproducir después",
                        onClick = onPlayNext,
                    )
                    ProviderTrackOptionsDivider()
                    ProviderTrackOptionRow(
                        icon = R.drawable.solar_playlist_minimalistic_2_outline,
                        title = "Agregar a playlist",
                        onClick = onAddToPlaylist,
                    )
                    ProviderTrackOptionRow(
                        icon = if (isLiked) R.drawable.solar_heart_crack_outline else R.drawable.solar_heart_outline,
                        title = if (isLiked) "Eliminar de Me gusta" else "Agregar a tus me gusta",
                        enabled = !likeBusy,
                        onClick = onToggleLike,
                    )
                    ProviderTrackOptionsDivider()
                    ProviderTrackOptionRow(
                        icon = R.drawable.solar_download_outline,
                        title = when {
                            downloaded -> "Ya descargada"
                            downloadProgress != null -> "Descargando canción…"
                            else -> "Descargar canción"
                        },
                        enabled = !downloaded && downloadProgress == null,
                        onClick = onDownload,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderTrackOptionRow(
    icon: Int,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(enabled = enabled, onClick = onClick)
            // Más aire vertical entre opciones, como pidió el usuario.
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White.copy(alpha = if (enabled) 0.94f else 0.34f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(17.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.42f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    color = Color.White.copy(alpha = if (enabled) 0.60f else 0.28f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProviderTrackOptionsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .height(1.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.20f)),
    )
}

/**
 * La portada de una pista de un proveedor.
 *
 * La baja la propia app (no la extensión): el proveedor solo dice de dónde
 * es, y la app se encarga de cogerla y de cachearla.
 */
@Composable
internal fun ProviderArtwork(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    maxSizePx: Int = 256,
) {
    val context = LocalContext.current
    val tracker = LocalHomeArtworkTracker.current
    var bitmap by remember(artworkUrl, maxSizePx) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(artworkUrl, maxSizePx) {
        mutableStateOf(!artworkUrl.isNullOrBlank())
    }

    LaunchedEffect(artworkUrl, maxSizePx, tracker) {
        val key = artworkUrl
            ?.takeIf(String::isNotBlank)
            ?.let { "provider:$it@$maxSizePx" }
        if (key != null) tracker?.register(key)
        loading = !artworkUrl.isNullOrBlank()
        try {
            bitmap = artworkUrl?.let { url ->
                runCatching {
                    withContext(Dispatchers.IO) {
                        ProviderArtworkLoader.load(context, url, maxSizePx)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        } finally {
            loading = false
            if (key != null) tracker?.complete(key)
        }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        when {
            image != null -> Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Mientras la portada viaja, la tarjeta enseña un bloque con
            // brillo en vez de la nota musical: así se lee como que está
            // cargando y no como que no hay imagen.
            loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .shimmerWhileWorking(durationMs = 1200, baseAlpha = 1f),
            )

            else -> Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** Mensaje centrado para los estados sin lista (pista, sin resultados…). */
@Composable
private fun SearchMessage(
    title: String,
    message: String,
    icon: ImageVector,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, top = 24.dp),
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f),
                    shape = CircleShape,
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.weight(1.4f))
    }
}
