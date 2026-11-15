package com.liora.android.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.isMarkedDownloaded
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderArtist
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.youtube.YoutubeResolver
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Texto de ayuda del campo vacío. */
private const val SearchHint = "Canciones, artistas o álbumes"

/** Deja sitio a la barra superior (estado + título). */
private val SearchFieldTop = 96.dp

/** Alto del campo de búsqueda. */
private val SearchFieldHeight = 54.dp

/** Margen lateral de la página, como el PAGE_GUTTER de BitChord. */
private val PageGutter = 20.dp

/** Dónde empieza el texto de una fila con portada de 52 dp: el divisor arranca aquí. */
private val RowDividerInset = 86.dp

/** Cuántas búsquedas recientes se guardan. */
private const val HistoryMax = 12

/** Cuántos álbumes y listas se enseñan en «Todo» antes de pasar a su filtro. */
private const val ShelfPreview = 4

/** Qué se está buscando: en el telefono o en todo lo que dan los proveedores. */
private enum class SearchScope(val label: String) {
    LIBRARY("Biblioteca"),
    GLOBAL("Global"),
}

/**
 * Las búsquedas recientes, guardadas en el teléfono como texto. La más nueva
 * va primero y no se repite.
 */
private class SearchHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("liora_search_history", Context.MODE_PRIVATE)

    fun read(): List<String> =
        prefs.getString("items", "").orEmpty()
            .split(SEPARATOR)
            .filter { it.isNotBlank() }

    fun write(items: List<String>) {
        prefs.edit().putString("items", items.joinToString(SEPARATOR)).apply()
    }

    private companion object {
        const val SEPARATOR = "\u001F"
    }
}

/**
 * Pantalla de búsqueda, con la estructura de la de BitChord: campo y filtros
 * fijos arriba y una única lista debajo.
 *
 * - Vacía: búsquedas recientes.
 * - Escribiendo: sugerencias con la flecha que las lleva al campo.
 * - Resultados: «Mejor resultado», y después Canciones, Artistas, Álbumes y
 *   Listas como filas planas con divisores finos.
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

    // Búsquedas recientes: se guardan al enviar, al elegir una sugerencia y al
    // abrir o reproducir un resultado.
    val appContext = LocalContext.current
    val historyStore = remember { SearchHistoryStore(appContext) }
    var history by remember { mutableStateOf(historyStore.read()) }
    fun commitSearch(term: String) {
        val clean = term.trim()
        if (clean.length < 2) return
        history = (listOf(clean) + history.filterNot { it.equals(clean, ignoreCase = true) })
            .take(HistoryMax)
        historyStore.write(history)
    }
    fun removeFromHistory(term: String) {
        history = history.filterNot { it == term }
        historyStore.write(history)
    }
    fun clearHistory() {
        history = emptyList()
        historyStore.write(history)
    }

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
    // búsqueda global; al elegir una o enviar, se cierran.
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

    // Lo que se escribe pasa a la lista como sugerencias (máximo 4, sin repetir
    // el propio texto), igual que el typeahead de BitChord.
    val inlineSuggestions = if (
        scope == SearchScope.GLOBAL && showSuggestions && needle.length >= 2
    ) {
        searchSuggestions.filterNot { it.equals(needle, ignoreCase = true) }.take(4)
    } else {
        emptyList()
    }

    val runSearch: (String) -> Unit = { term ->
        query = term
        showSuggestions = false
        commitSearch(term)
        keyboard?.hide()
    }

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
                    commitSearch(needle)
                    showSuggestions = false
                    keyboard?.hide()
                },
                modifier = Modifier
                    .padding(horizontal = PageGutter)
                    .height(SearchFieldHeight),
            )

            Spacer(modifier = Modifier.height(10.dp))

            PillSegmentedControl(
                options = SearchScope.entries.map { it.label },
                selectedIndex = scope.ordinal,
                onSelect = { scope = SearchScope.entries[it] },
                modifier = Modifier
                    .padding(horizontal = PageGutter)
                    .fillMaxWidth(),
                height = 40.dp,
            )

            // Los filtros solo significan algo cuando hay algo que filtrar.
            AnimatedVisibility(
                visible = scope == SearchScope.GLOBAL && needle.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val filters = YoutubeResolver.SearchFilter.entries
                Box(modifier = Modifier.padding(top = 8.dp)) {
                    PillSegmentedControl(
                        options = filters.map { it.label },
                        selectedIndex = filters.indexOf(searchFilter),
                        onSelect = { index ->
                            showSuggestions = false
                            viewModel.setSearchFilter(filters[index])
                        },
                        modifier = Modifier
                            .padding(horizontal = PageGutter)
                            .fillMaxWidth(),
                        height = 36.dp,
                        scrollable = true,
                    )
                }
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

                    needle.isEmpty() && history.isEmpty() && scope == SearchScope.LIBRARY -> SearchMessage(
                        title = "¿Qué quieres escuchar?",
                        message = "Busca entre ${songs.size} canciones por título, artista o álbum.",
                        icon = Icons.Default.Search,
                    )

                    needle.isEmpty() && history.isEmpty() -> SearchMessage(
                        title = "Buscar en todo",
                        message = "Busca en los proveedores que hayas instalado: " +
                                "las canciones que no tienes descargadas también se pueden reproducir.",
                        icon = Icons.Default.Search,
                    )

                    // Inicio: las búsquedas recientes.
                    needle.isEmpty() -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(collapseConnection),
                        contentPadding = PaddingValues(bottom = bottomPadding + 8.dp),
                    ) {
                        item(key = "recent-header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageGutter, vertical = 10.dp),
                            ) {
                                Text(
                                    text = "Búsquedas recientes",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "Borrar",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { clearHistory() }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        items(history, key = { "recent-$it" }) { term ->
                            TermRow(
                                leadingIcon = Icons.Rounded.History,
                                term = term,
                                onClick = { runSearch(term) },
                                trailingIcon = Icons.Rounded.Close,
                                trailingDescription = "Quitar «$term» de las recientes",
                                onTrailing = { removeFromHistory(term) },
                            )
                        }
                    }

                    scope == SearchScope.LIBRARY && results.isEmpty() -> SearchMessage(
                        title = "Sin resultados",
                        message = "No hay nada que coincida con «$needle».",
                        icon = Icons.Default.MusicNote,
                    )

                    scope == SearchScope.GLOBAL &&
                            providerResults.isEmpty &&
                            !providerSearching &&
                            inlineSuggestions.isEmpty() -> SearchMessage(
                        title = "Sin resultados",
                        message = "Ningún proveedor ha encontrado «$needle».",
                        icon = Icons.Default.MusicNote,
                    )

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(collapseConnection),
                        contentPadding = PaddingValues(bottom = bottomPadding + 8.dp),
                    ) {
                        // Sugerencias: tocar el texto busca; la flecha lo lleva
                        // al campo para seguir escribiendo.
                        if (inlineSuggestions.isNotEmpty()) {
                            item(key = "suggestions-inset") { Spacer(Modifier.height(4.dp)) }
                            items(
                                items = inlineSuggestions,
                                key = { "suggestion-$it" },
                            ) { suggestion ->
                                TermRow(
                                    leadingIcon = Icons.Default.Search,
                                    term = suggestion,
                                    onClick = { runSearch(suggestion) },
                                    trailingIcon = Icons.Rounded.NorthWest,
                                    trailingDescription = "Usar «$suggestion» en el campo",
                                    onTrailing = {
                                        query = suggestion
                                        showSuggestions = true
                                    },
                                )
                            }
                            item(key = "suggestions-divider") {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 4.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                )
                            }
                        }

                        if (scope == SearchScope.LIBRARY && results.isNotEmpty()) {
                            item(key = "library-title") {
                                SearchSectionHeader("En tu biblioteca")
                            }
                            items(
                                items = results,
                                key = { it.id },
                            ) { song ->
                                LocalSongRow(
                                    song = song,
                                    onClick = {
                                        commitSearch(needle)
                                        viewModel.playSong(song)
                                    },
                                    liquidGlass = liquidGlass,
                                    backdrop = backdrop,
                                    onAddToPlaylist = { addTrack = PlaylistTrack.from(it) },
                                    onAddToQueue = viewModel::addSongToQueue,
                                    onPlayNext = viewModel::playSongNext,
                                    modifier = Modifier,
                                    subtitle = song.subtitle,
                                    isCurrent = song.id == currentSong?.id,
                                    isPlaying = isPlaying,
                                )
                            }
                        }

                        if (providerSearching && providerResults.isEmpty) {
                            item(key = "provider-skeleton") {
                                SearchSkeleton(
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }

                        if (!providerResults.isEmpty) {
                            val isAll = searchFilter == YoutubeResolver.SearchFilter.ALL
                            val tracks = providerResults.tracks

                            // «Mejor resultado»: solo en Todo, con la primera pista.
                            val topTrack = if (isAll) tracks.firstOrNull() else null
                            val songRows = if (topTrack != null) tracks.drop(1) else tracks

                            if (topTrack != null) {
                                item(key = "top-result") {
                                    TopResultCard(
                                        track = topTrack,
                                        onPlay = {
                                            commitSearch(needle)
                                            viewModel.playProviderTrack(topTrack)
                                        },
                                        onPlaylist = { addTrack = PlaylistTrack.from(topTrack) },
                                        onMore = { selectedProviderOptions = topTrack },
                                    )
                                }
                            }

                            if (songRows.isNotEmpty()) {
                                if (isAll) {
                                    item(key = "provider-songs-title") {
                                        SearchSectionHeader("Canciones")
                                    }
                                }
                                itemsIndexed(
                                    items = songRows,
                                    key = { _, track -> "ext-${track.providerId}-${track.id}" },
                                ) { index, track ->
                                    Column {
                                        ProviderRow(
                                            title = track.title,
                                            subtitle = listOf(track.artist, track.album)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            artworkUrl = track.artworkUrl,
                                            onClick = {
                                                commitSearch(needle)
                                                viewModel.playProviderTrack(track)
                                            },
                                            onAddToQueue = { viewModel.addProviderTrackToQueue(track) },
                                            onMore = { selectedProviderOptions = track },
                                        )
                                        if (index < songRows.lastIndex) RowDivider()
                                    }
                                }
                            }

                            // El artista: en Todo sale siempre (si el proveedor no lo
                            // trae, se deduce de la primera pista); con otros
                            // filtros, solo si el proveedor lo devolvió.
                            val hero = providerResults.artist
                                ?: if (isAll) {
                                    tracks.firstOrNull { it.artist.isNotBlank() }?.let {
                                        ProviderArtist(
                                            name = it.artist,
                                            artworkUrl = it.artworkUrl,
                                            providerId = it.providerId,
                                        )
                                    }
                                } else {
                                    null
                                }
                            if (hero != null) {
                                if (isAll) {
                                    item(key = "provider-artist-title") {
                                        SearchSectionHeader("Artistas")
                                    }
                                }
                                item(key = "provider-artist") {
                                    BrowseRow(
                                        title = hero.name,
                                        subtitle = hero.subtitle.ifBlank { "Artista" },
                                        artworkUrl = hero.artworkUrl,
                                        circular = true,
                                        onClick = {
                                            commitSearch(needle)
                                            artistPage = ArtistPageData.from(hero, providerResults)
                                            artistDiscography = false
                                            keyboard?.hide()
                                        },
                                    )
                                }
                            }

                            val albums = if (isAll) {
                                providerResults.albums.take(ShelfPreview)
                            } else {
                                providerResults.albums
                            }
                            if (albums.isNotEmpty()) {
                                if (isAll) {
                                    item(key = "provider-albums-title") {
                                        SearchSectionHeader("Álbumes")
                                    }
                                }
                                itemsIndexed(
                                    items = albums,
                                    key = { _, c -> "album-${c.providerId}-${c.id}" },
                                ) { index, collection ->
                                    Column {
                                        BrowseRow(
                                            title = collection.title,
                                            subtitle = collection.subtitle.ifBlank { "Álbum" },
                                            artworkUrl = collection.artworkUrl,
                                            circular = false,
                                            onClick = {
                                                commitSearch(needle)
                                                viewModel.openProviderCollection(collection)
                                                keyboard?.hide()
                                            },
                                        )
                                        if (index < albums.lastIndex) RowDivider()
                                    }
                                }
                            }

                            val lists = if (isAll) {
                                providerResults.playlists.take(ShelfPreview)
                            } else {
                                providerResults.playlists
                            }
                            if (lists.isNotEmpty()) {
                                if (isAll) {
                                    item(key = "provider-playlists-title") {
                                        SearchSectionHeader("Listas")
                                    }
                                }
                                itemsIndexed(
                                    items = lists,
                                    key = { _, c -> "playlist-${c.providerId}-${c.id}" },
                                ) { index, collection ->
                                    Column {
                                        BrowseRow(
                                            title = collection.title,
                                            subtitle = collection.subtitle.ifBlank { "Lista" },
                                            artworkUrl = collection.artworkUrl,
                                            circular = false,
                                            onClick = {
                                                commitSearch(needle)
                                                viewModel.openProviderCollection(collection)
                                                keyboard?.hide()
                                            },
                                        )
                                        if (index < lists.lastIndex) RowDivider()
                                    }
                                }
                            }

                            if (!isAll && searchLoadingMore) {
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

/**
 * El selector de BitChord: una pista redondeada con una píldora que se desliza
 * hasta la opción elegida. Con [scrollable] las opciones toman su ancho natural
 * y la pista se desplaza; sin él, se reparten el ancho a partes iguales.
 */
@Composable
private fun PillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    scrollable: Boolean = false,
) {
    if (options.isEmpty()) return
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.isDark
    val trackColor = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
    val pillColor = if (dark) Color.White.copy(alpha = 0.20f) else Color.White

    // Dónde está y cuánto mide cada opción, medido en el propio layout.
    val starts = remember(options.size) {
        mutableStateListOf<Int>().apply { repeat(options.size) { add(0) } }
    }
    val widths = remember(options.size) {
        mutableStateListOf<Int>().apply { repeat(options.size) { add(0) } }
    }
    val index = selectedIndex.coerceIn(0, options.lastIndex)
    val ready = widths[index] > 0

    // La primera medición coloca la píldora de golpe; los cambios siguientes
    // la deslizan con un muelle.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(ready) { if (ready) settled = true }
    val spec: AnimationSpec<Int> = if (settled) {
        spring<Int>(dampingRatio = 0.82f, stiffness = 520f)
    } else {
        snap<Int>()
    }
    val pillX by animateIntAsState(starts[index], spec, label = "píldora x")
    val pillWidth by animateIntAsState(widths[index], spec, label = "píldora ancho")
    val scroll = rememberScrollState()

    val body: @Composable () -> Unit = {
        Box(modifier = if (scrollable) Modifier.fillMaxHeight() else Modifier.fillMaxSize()) {
            if (ready) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(pillX, 0) }
                        .width(with(density) { pillWidth.toDp() })
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(pillColor),
                )
            }
            Row(modifier = if (scrollable) Modifier.fillMaxHeight() else Modifier.fillMaxSize()) {
                options.forEachIndexed { i, label ->
                    val selected = i == index
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .then(if (scrollable) Modifier else Modifier.weight(1f))
                            .fillMaxHeight()
                            .onGloballyPositioned { coordinates ->
                                starts[i] = coordinates.positionInParent().x.roundToInt()
                                widths[i] = coordinates.size.width
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(i) }
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
            .padding(3.dp),
    ) {
        if (scrollable) {
            Box(modifier = Modifier.fillMaxHeight().horizontalScroll(scroll)) { body() }
        } else {
            body()
        }
    }
}

/**
 * Una fila de texto: una sugerencia o una búsqueda reciente. Tocar el texto
 * lanza la búsqueda; el botón del final hace lo suyo (llevar al campo o quitar).
 */
@Composable
private fun TermRow(
    leadingIcon: ImageVector,
    term: String,
    onClick: () -> Unit,
    trailingIcon: ImageVector,
    trailingDescription: String,
    onTrailing: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = PageGutter, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = term,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onTrailing),
        ) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = trailingDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Cabecera de una sección de resultados. */
@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = PageGutter,
            end = PageGutter,
            top = 16.dp,
            bottom = 6.dp,
        ),
    )
}

/** El divisor fino entre filas, que arranca a la altura del texto. */
@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = RowDividerInset),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

/**
 * La tarjeta «Mejor resultado» de BitChord: portada grande, título, artista y
 * dos botones, Reproducir y Playlist.
 */
@Composable
private fun TopResultCard(
    track: ProviderTrack,
    onPlay: () -> Unit,
    onPlaylist: () -> Unit,
    onMore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PageGutter, end = 8.dp, top = 18.dp, bottom = 8.dp),
    ) {
        Text(
            text = "Mejor resultado",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onPlay),
        ) {
            ProviderArtwork(
                artworkUrl = track.artworkUrl,
                iconSize = 28.dp,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOf(track.artist, track.album)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onMore) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Más opciones",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onPlay,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reproducir")
            }
            OutlinedButton(
                onClick = onPlaylist,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Playlist")
            }
        }
    }
}

/**
 * Una fila de artista, álbum o lista: portada de 52 dp (circular en los
 * artistas), título y subtítulo, como el BrowseRow de BitChord.
 */
@Composable
private fun BrowseRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    circular: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PageGutter, vertical = 8.dp),
    ) {
        ProviderArtwork(
            artworkUrl = artworkUrl,
            iconSize = 22.dp,
            modifier = Modifier
                .size(52.dp)
                .clip(if (circular) CircleShape else RoundedCornerShape(8.dp)),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Campo de búsqueda de cristal. La lupa es también el botón de buscar, y la X
 * borra el texto y deja el teclado listo para escribir otra cosa.
 */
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
    val keyboard = LocalSoftwareKeyboardController.current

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
            .padding(start = 8.dp, end = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(enabled = query.isNotBlank(), onClick = onSubmit),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Buscar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))

        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = SearchHint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable {
                        onQueryChange("")
                        // Borrar es editar, no irse: el teclado queda listo.
                        focusRequester.requestFocus()
                        keyboard?.show()
                    },
            ) {
                Icon(
                    imageVector = Icons.Default.Clear,
                    contentDescription = "Borrar búsqueda",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Una fila de resultado de un proveedor externo: plana, con portada de 52 dp. */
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
            .padding(start = PageGutter, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderArtwork(
            artworkUrl = artworkUrl,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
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
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)),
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