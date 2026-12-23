package com.liora.android.ui.screens

import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistCoverStore
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.LioraDragTwoBarsIcon
import com.liora.android.ui.components.SmartArtwork
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.liora.android.ui.components.LioraIcons

private val SheetTopShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Immutable
private data class AppleMusicEditorPalette(
    val background: Color,
    val draggedRowBackground: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    val accent: Color,
    val checkboxBorder: Color,
    val checkboxCheckedFill: Color,
    val checkboxCheckedIcon: Color,
    val dragHandle: Color,
)

private fun appleMusicEditorPalette(darkTheme: Boolean): AppleMusicEditorPalette = if (darkTheme) {
    AppleMusicEditorPalette(
        background = Color(0xFF1C1C1E),
        draggedRowBackground = Color(0xFF2C2C2E),
        label = Color(0xFFFFFFFF),
        secondaryLabel = Color(0xFF8E8E93),
        separator = Color(0xFF38383A),
        accent = Color(0xFF0A84FF),
        checkboxBorder = Color(0xFF636366),
        checkboxCheckedFill = Color(0xFFFFFFFF),
        checkboxCheckedIcon = Color(0xFF1C1C1E),
        dragHandle = Color(0xFF636366),
    )
} else {
    AppleMusicEditorPalette(
        background = Color(0xFFF9F9FB),
        draggedRowBackground = Color(0xFFEEEEF0),
        label = Color(0xFF000000),
        secondaryLabel = Color(0xFF8E8E93),
        separator = Color(0xFFD1D1D6),
        accent = Color(0xFF007AFF),
        checkboxBorder = Color(0xFF3C3C43).copy(alpha = 0.72f),
        checkboxCheckedFill = Color(0xFF000000),
        checkboxCheckedIcon = Color(0xFFFFFFFF),
        dragHandle = Color(0xFFC7C7CC),
    )
}

private data class EditablePlaylistTrackItem<T>(
    val key: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val payload: T,
)

@Composable
internal fun PlaylistEditBottomSheet(
    playlist: LioraPlaylist,
    backdrop: PrismalGlassLayer? = null,
    hazeState: HazeState? = null,
    liquidGlass: Boolean = backdrop != null,
    themesEnabled: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, coverPath: String?, tracks: List<PlaylistTrack>) -> Unit,
) {
    val initialItems = remember(playlist.id, playlist.tracks) {
        playlist.tracks.map { track ->
            EditablePlaylistTrackItem(
                key = track.key,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl ?: track.asProviderTrack()?.artworkUrl,
                payload = track,
            )
        }
    }
    PlaylistEditorSheetContent(
        playlistId = playlist.id,
        initialTitle = playlist.title,
        initialDescription = playlist.description,
        initialCoverPath = playlist.coverPath,
        fallbackArtworkUrl = playlist.coverUrl,
        initialTracks = initialItems,
        themesEnabled = themesEnabled,
        onDismiss = onDismiss,
        onSave = { newTitle, newDescription, newCoverPath, items ->
            onSave(newTitle, newDescription, newCoverPath, items.map { it.payload })
        },
    )
}

@Composable
internal fun PlaylistEditBottomSheet(
    collection: ProviderCollection,
    tracks: List<ProviderTrack>,
    initialDescription: String = "",
    initialCoverPath: String? = null,
    backdrop: PrismalGlassLayer? = null,
    hazeState: HazeState? = null,
    liquidGlass: Boolean = backdrop != null,
    themesEnabled: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, coverPath: String?, tracks: List<ProviderTrack>) -> Unit,
) {
    val initialItems = remember(collection.id, tracks) {
        tracks.mapIndexed { idx, track ->
            EditablePlaylistTrackItem(
                key = "${track.providerId}-${track.id}-${track.remoteSetVideoId ?: idx}",
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                payload = track,
            )
        }
    }
    PlaylistEditorSheetContent(
        playlistId = collection.id,
        initialTitle = collection.title,
        initialDescription = initialDescription,
        initialCoverPath = initialCoverPath,
        fallbackArtworkUrl = collection.artworkUrl,
        initialTracks = initialItems,
        themesEnabled = themesEnabled,
        onDismiss = onDismiss,
        onSave = { newTitle, newDescription, newCoverPath, items ->
            onSave(newTitle, newDescription, newCoverPath, items.map { it.payload })
        },
    )
}

@Composable
private fun <T> PlaylistEditorSheetContent(
    playlistId: String,
    initialTitle: String,
    initialDescription: String,
    initialCoverPath: String?,
    fallbackArtworkUrl: String?,
    initialTracks: List<EditablePlaylistTrackItem<T>>,
    themesEnabled: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, coverPath: String?, tracks: List<EditablePlaylistTrackItem<T>>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val darkTheme = isSystemInDarkTheme()
    val applePalette = remember(darkTheme) { appleMusicEditorPalette(darkTheme) }

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val progress = remember { Animatable(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    val dismissThresholdPx = with(density) { 88.dp.toPx() }
    val defaultRowPitchPx = with(density) { if (themesEnabled) 64.dp.toPx() else 64.5.dp.toPx() }
    val autoScrollEdgePx = with(density) { 88.dp.toPx() }
    val maxAutoScrollPxPerSec = with(density) { 560.dp.toPx() }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = if (reduceMotion) {
                tween(durationMillis = 120, easing = LinearEasing)
            } else {
                spring(
                    dampingRatio = 0.88f,
                    stiffness = 430f,
                )
            },
        )
    }

    val originalCoverPath = remember(playlistId, initialCoverPath) { initialCoverPath }
    var title by remember(playlistId) { mutableStateOf(initialTitle) }
    var description by remember(playlistId) { mutableStateOf(initialDescription) }
    var coverPath by remember(playlistId, initialCoverPath) { mutableStateOf(initialCoverPath) }
    var importingCover by remember { mutableStateOf(false) }

    val editableTracks = remember(playlistId) {
        mutableStateListOf<EditablePlaylistTrackItem<T>>().apply { addAll(initialTracks) }
    }
    val selectedKeys = remember(playlistId) { mutableStateListOf<String>() }
    var confirmBatchDelete by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    fun processTrackDragMovement(activeKey: String) {
        val currentIdx = editableTracks.indexOfFirst { it.key == activeKey }
        if (currentIdx < 0) return

        val measuredPitch = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == activeKey }
            ?.size
            ?.toFloat()
            ?.takeIf { it > 0f }
            ?: defaultRowPitchPx

        var idx = currentIdx
        while (dragOffsetY > measuredPitch * 0.55f && idx < editableTracks.lastIndex) {
            val moved = editableTracks.removeAt(idx)
            idx += 1
            editableTracks.add(idx, moved)
            dragOffsetY -= measuredPitch
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        while (dragOffsetY < -measuredPitch * 0.55f && idx > 0) {
            val moved = editableTracks.removeAt(idx)
            idx -= 1
            editableTracks.add(idx, moved)
            dragOffsetY += measuredPitch
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }

        // Límite elástico suave al llegar al inicio o final absoluto de la lista
        if (idx == 0 && dragOffsetY < -measuredPitch * 0.35f) {
            dragOffsetY = -measuredPitch * 0.35f
        } else if (idx == editableTracks.lastIndex && dragOffsetY > measuredPitch * 0.35f) {
            dragOffsetY = measuredPitch * 0.35f
        }
    }

    // Auto-scroll continuo al mantener la canción arrastrada cerca del borde superior o inferior
    LaunchedEffect(draggedKey) {
        val activeKey = draggedKey ?: return@LaunchedEffect
        var lastFrameNanos = withFrameNanos { it }
        while (isActive && draggedKey == activeKey) {
            val frameNanos = withFrameNanos { it }
            val dtSeconds = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastFrameNanos = frameNanos

            val layoutInfo = listState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
            if (itemInfo != null && dtSeconds > 0f) {
                val viewportStart = layoutInfo.viewportStartOffset.toFloat()
                val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
                val visualCenterY = itemInfo.offset + (itemInfo.size * 0.5f) + dragOffsetY

                val requestedScroll = when {
                    visualCenterY > viewportEnd - autoScrollEdgePx && listState.canScrollForward -> {
                        val intensity = ((visualCenterY - (viewportEnd - autoScrollEdgePx)) / autoScrollEdgePx)
                            .coerceIn(0.18f, 1.5f)
                        maxAutoScrollPxPerSec * intensity * dtSeconds
                    }
                    visualCenterY < viewportStart + autoScrollEdgePx && listState.canScrollBackward -> {
                        val intensity = (((viewportStart + autoScrollEdgePx) - visualCenterY) / autoScrollEdgePx)
                            .coerceIn(0.18f, 1.5f)
                        -maxAutoScrollPxPerSec * intensity * dtSeconds
                    }
                    else -> 0f
                }

                if (requestedScroll != 0f) {
                    val consumed = listState.scrollBy(requestedScroll)
                    if (consumed != 0f) {
                        dragOffsetY += consumed
                        processTrackDragMovement(activeKey)
                    }
                }
            }
        }
    }

    val previewCoverSource = coverPath?.takeIf { it.isNotBlank() }
        ?: fallbackArtworkUrl?.takeIf { it.isNotBlank() }
        ?: editableTracks.firstOrNull()?.artworkUrl?.takeIf { it.isNotBlank() }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importingCover = true
            val imported = PlaylistCoverStore.import(context, uri, playlistId)
            if (imported != null) {
                if (coverPath != null && coverPath != originalCoverPath) {
                    PlaylistCoverStore.delete(coverPath)
                }
                coverPath = imported
            }
            importingCover = false
        }
    }

    fun clearCustomCover() {
        if (coverPath != null && coverPath != originalCoverPath) {
            PlaylistCoverStore.delete(coverPath)
        }
        coverPath = null
    }

    fun animateAndFinish(action: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = if (reduceMotion) 100 else 190,
                    easing = FastOutSlowInEasing,
                ),
            )
            action()
        }
    }

    fun cancelEdit() {
        animateAndFinish {
            if (coverPath != null && coverPath != originalCoverPath) {
                PlaylistCoverStore.delete(coverPath)
            }
            onDismiss()
        }
    }

    fun commitSave() {
        val cleanTitle = title.trim().ifBlank { initialTitle }
        val cleanDescription = description.trim()
        val finalCover = coverPath
        val finalTracks = editableTracks.toList()
        animateAndFinish {
            onSave(cleanTitle, cleanDescription, finalCover, finalTracks)
        }
    }

    Dialog(
        onDismissRequest = {
            when {
                confirmBatchDelete -> confirmBatchDelete = false
                selectedKeys.isNotEmpty() -> selectedKeys.clear()
                else -> cancelEdit()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { win ->
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                win.setDimAmount(0f)
                @Suppress("DEPRECATION")
                win.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                win.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Scrim sobre toda la pantalla (incluida la barra de navegación)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = ::cancelEdit,
                    ),
            )

            // Sheet inferior
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        val p = progress.value
                        val baseOffset = lerp(size.height.coerceAtLeast(1f), 0f, p)
                        translationY = baseOffset + dragOffsetPx
                        alpha = if (reduceMotion) p.coerceIn(0f, 1f) else 1f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .fillMaxWidth()
                    .then(
                        if (themesEnabled) {
                            Modifier.fillMaxHeight(0.86f)
                        } else {
                            Modifier
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(top = 8.dp)
                                .fillMaxHeight()
                        },
                    )
                    .clip(SheetTopShape)
                    .background(if (themesEnabled) scheme.surfaceContainerLow else applePalette.background)
                    .pointerInput(Unit) {},
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .imePadding(),
                ) {
                    if (themesEnabled) {
                        // ---------------- MODO PIXEL / MATERIAL YOU EXPRESSIVE ----------------
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onVerticalDrag = { change, amount ->
                                            dragOffsetPx = (dragOffsetPx + amount).coerceAtLeast(0f)
                                            change.consume()
                                        },
                                        onDragEnd = {
                                            if (dragOffsetPx >= dismissThresholdPx) {
                                                cancelEdit()
                                            } else {
                                                scope.launch {
                                                    val anim = Animatable(dragOffsetPx)
                                                    anim.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.84f,
                                                            stiffness = Spring.StiffnessMediumLow,
                                                        ),
                                                    ) {
                                                        dragOffsetPx = value
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = { dragOffsetPx = 0f },
                                    )
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(scheme.onSurfaceVariant.copy(alpha = 0.38f)),
                                )
                            }

                            AnimatedContent(
                                targetState = selectedKeys.isNotEmpty(),
                                transitionSpec = {
                                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                                },
                                label = "pixelPlaylistEditorHeaderMode",
                            ) { selectionMode ->
                                if (selectionMode) {
                                    PixelSelectionHeaderBar(
                                        selectedCount = selectedKeys.size,
                                        totalCount = editableTracks.size,
                                        onClearSelection = { selectedKeys.clear() },
                                        onToggleSelectAll = {
                                            if (selectedKeys.size == editableTracks.size) {
                                                selectedKeys.clear()
                                            } else {
                                                selectedKeys.clear()
                                                selectedKeys.addAll(editableTracks.map { it.key })
                                            }
                                        },
                                        onDeleteSelected = { confirmBatchDelete = true },
                                    )
                                } else {
                                    PixelNormalHeaderBar(
                                        trackCount = editableTracks.size,
                                        saveEnabled = !importingCover && !closing,
                                        onCancel = ::cancelEdit,
                                        onSave = ::commitSave,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        LazyColumn(
                            state = listState,
                            userScrollEnabled = draggedKey == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            item(key = "pixel-metadata-editor") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    PixelMetadataHeroEditor(
                                        title = title,
                                        onTitleChange = { title = it.take(80) },
                                        description = description,
                                        onDescriptionChange = { description = it.take(500) },
                                        coverSource = previewCoverSource,
                                        hasCustomCover = !coverPath.isNullOrBlank(),
                                        importingCover = importingCover,
                                        onPickCover = { if (!importingCover) imagePicker.launch("image/*") },
                                        onClearCustomCover = ::clearCustomCover,
                                    )

                                    Spacer(Modifier.height(18.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Canciones",
                                            color = scheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = editableTracks.size.toString(),
                                            color = scheme.primary,
                                            style = TextStyle(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(scheme.primaryContainer)
                                                .padding(horizontal = 10.dp, vertical = 3.dp),
                                        )
                                    }

                                    Spacer(Modifier.height(6.dp))
                                }
                            }

                            if (editableTracks.isEmpty()) {
                                item(key = "pixel-empty-tracks") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(scheme.surfaceContainerHigh)
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "Esta playlist no tiene canciones.",
                                            color = scheme.onSurfaceVariant,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = editableTracks,
                                    key = { _, track -> track.key },
                                ) { index, track ->
                                    val isSelected = track.key in selectedKeys
                                    val isDragging = draggedKey == track.key
                                    val currentTrackKey by rememberUpdatedState(track.key)

                                    val itemShape = when {
                                        editableTracks.size == 1 -> RoundedCornerShape(20.dp)
                                        index == 0 -> RoundedCornerShape(
                                            topStart = 20.dp,
                                            topEnd = 20.dp,
                                            bottomStart = 6.dp,
                                            bottomEnd = 6.dp,
                                        )
                                        index == editableTracks.lastIndex -> RoundedCornerShape(
                                            topStart = 6.dp,
                                            topEnd = 6.dp,
                                            bottomStart = 20.dp,
                                            bottomEnd = 20.dp,
                                        )
                                        else -> RoundedCornerShape(6.dp)
                                    }

                                    Row(
                                        modifier = Modifier
                                            .then(if (isDragging) Modifier else Modifier.animateItem())
                                            .fillMaxWidth()
                                            .zIndex(if (isDragging) 12f else 0f)
                                            .graphicsLayer {
                                                translationY = if (isDragging) dragOffsetY else 0f
                                                shadowElevation = if (isDragging) 18f else 0f
                                                scaleX = if (isDragging) 1.015f else 1f
                                                scaleY = if (isDragging) 1.015f else 1f
                                            }
                                            .clip(if (isDragging) RoundedCornerShape(18.dp) else itemShape)
                                            .background(
                                                when {
                                                    isDragging -> scheme.surfaceContainerHighest
                                                    isSelected -> scheme.secondaryContainer
                                                    else -> scheme.surfaceContainerHigh
                                                },
                                            )
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (isSelected) scheme.primary else Color.Transparent)
                                                .border(
                                                    width = if (isSelected) 0.dp else 1.5.dp,
                                                    color = if (isSelected) {
                                                        Color.Transparent
                                                    } else {
                                                        scheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                    },
                                                    shape = RoundedCornerShape(6.dp),
                                                )
                                                .clickable {
                                                    if (isSelected) {
                                                        selectedKeys.remove(track.key)
                                                    } else {
                                                        selectedKeys.add(track.key)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = LioraIcons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = scheme.onPrimary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }

                                        Spacer(Modifier.width(12.dp))

                                        SmartArtwork(
                                            source = track.artworkUrl,
                                            maxSizePx = 160,
                                            iconSize = 18.dp,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )

                                        Spacer(Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isSelected) {
                                                    scheme.onSecondaryContainer
                                                } else {
                                                    scheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (track.artist.isNotBlank()) {
                                                Spacer(Modifier.height(1.dp))
                                                Text(
                                                    text = track.artist,
                                                    fontSize = 12.sp,
                                                    color = if (isSelected) {
                                                        scheme.onSecondaryContainer.copy(alpha = 0.78f)
                                                    } else {
                                                        scheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }

                                        Spacer(Modifier.width(6.dp))

                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .pointerInput(track.key) {
                                                    detectVerticalDragGestures(
                                                        onDragStart = {
                                                            draggedKey = currentTrackKey
                                                            dragOffsetY = 0f
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onVerticalDrag = { change, dragAmount ->
                                                            change.consume()
                                                            val activeKey = draggedKey
                                                                ?: return@detectVerticalDragGestures
                                                            dragOffsetY += dragAmount
                                                            processTrackDragMovement(activeKey)
                                                        },
                                                        onDragEnd = {
                                                            draggedKey = null
                                                            dragOffsetY = 0f
                                                        },
                                                        onDragCancel = {
                                                            draggedKey = null
                                                            dragOffsetY = 0f
                                                        },
                                                    )
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            LioraDragTwoBarsIcon(
                                                tint = if (isDragging) {
                                                    scheme.primary
                                                } else {
                                                    scheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // ---------------- MODO APPLE MUSIC (PARA HAZE Y LIQUID GLASS) ----------------
                        val isSelectionMode = selectedKeys.isNotEmpty()
                        val topBarBg by animateColorAsState(
                            targetValue = if (isSelectionMode) applePalette.accent else applePalette.background,
                            animationSpec = tween(180),
                            label = "appleMusicTopBarBg",
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(topBarBg)
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onVerticalDrag = { change, amount ->
                                            dragOffsetPx = (dragOffsetPx + amount).coerceAtLeast(0f)
                                            change.consume()
                                        },
                                        onDragEnd = {
                                            if (dragOffsetPx >= dismissThresholdPx) {
                                                cancelEdit()
                                            } else {
                                                scope.launch {
                                                    val anim = Animatable(dragOffsetPx)
                                                    anim.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.84f,
                                                            stiffness = Spring.StiffnessMediumLow,
                                                        ),
                                                    ) {
                                                        dragOffsetPx = value
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = { dragOffsetPx = 0f },
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            AnimatedContent(
                                targetState = isSelectionMode,
                                transitionSpec = {
                                    fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                                },
                                label = "appleMusicHeaderSwitch",
                            ) { selectionActive ->
                                if (selectionActive) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable { selectedKeys.clear() },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = LioraIcons.Rounded.Close,
                                                contentDescription = "Cancelar selección",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }

                                        Spacer(Modifier.width(8.dp))

                                        Text(
                                            text = if (selectedKeys.size == 1) {
                                                "1 canción seleccionada"
                                            } else {
                                                "${selectedKeys.size} canciones seleccionadas"
                                            },
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Medium,
                                            letterSpacing = (-0.3).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )

                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable { confirmBatchDelete = true },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = LioraIcons.Outlined.Delete,
                                                contentDescription = "Eliminar seleccionadas",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable(onClick = ::cancelEdit),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = LioraIcons.Rounded.Close,
                                                contentDescription = "Cancelar",
                                                tint = applePalette.label,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }

                                        Spacer(Modifier.weight(1f))

                                        val saveReady = !importingCover && !closing
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = saveReady, onClick = ::commitSave),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = LioraIcons.Rounded.Check,
                                                contentDescription = "Guardar",
                                                tint = if (saveReady) {
                                                    applePalette.accent
                                                } else {
                                                    applePalette.secondaryLabel
                                                },
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            state = listState,
                            userScrollEnabled = draggedKey == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
                        ) {
                            item(key = "apple-music-metadata") {
                                AppleMusicMetadataSection(
                                    title = title,
                                    onTitleChange = { title = it.take(80) },
                                    description = description,
                                    onDescriptionChange = { description = it.take(500) },
                                    coverSource = previewCoverSource,
                                    hasCustomCover = !coverPath.isNullOrBlank(),
                                    importingCover = importingCover,
                                    palette = applePalette,
                                    onPickCover = { if (!importingCover) imagePicker.launch("image/*") },
                                    onClearCustomCover = ::clearCustomCover,
                                )
                                Spacer(Modifier.height(14.dp))
                            }

                            if (editableTracks.isEmpty()) {
                                item(key = "apple-music-empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 32.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "Esta playlist no tiene canciones.",
                                            color = applePalette.secondaryLabel,
                                            fontSize = 15.sp,
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = editableTracks,
                                    key = { _, track -> track.key },
                                ) { index, track ->
                                    val isSelected = track.key in selectedKeys
                                    val isDragging = draggedKey == track.key
                                    val currentTrackKey by rememberUpdatedState(track.key)

                                    Box(
                                        modifier = Modifier
                                            .then(if (isDragging) Modifier else Modifier.animateItem())
                                            .fillMaxWidth()
                                            .zIndex(if (isDragging) 12f else 0f)
                                            .graphicsLayer {
                                                translationY = if (isDragging) dragOffsetY else 0f
                                                shadowElevation = if (isDragging) 16f else 0f
                                            }
                                            .background(
                                                if (isDragging) {
                                                    applePalette.draggedRowBackground
                                                } else {
                                                    applePalette.background
                                                },
                                            ),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 18.dp, end = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        haptics.performHapticFeedback(
                                                            HapticFeedbackType.TextHandleMove,
                                                        )
                                                        if (isSelected) {
                                                            selectedKeys.remove(track.key)
                                                        } else {
                                                            selectedKeys.add(track.key)
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(
                                                            if (isSelected) {
                                                                applePalette.checkboxCheckedFill
                                                            } else {
                                                                Color.Transparent
                                                            },
                                                        )
                                                        .border(
                                                            width = if (isSelected) 0.dp else 1.6.dp,
                                                            color = if (isSelected) {
                                                                Color.Transparent
                                                            } else {
                                                                applePalette.checkboxBorder
                                                            },
                                                            shape = RoundedCornerShape(4.dp),
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = LioraIcons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = applePalette.checkboxCheckedIcon,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                }
                                            }

                                            Spacer(Modifier.width(12.dp))

                                            SmartArtwork(
                                                source = track.artworkUrl,
                                                maxSizePx = 160,
                                                iconSize = 18.dp,
                                                modifier = Modifier
                                                    .padding(vertical = 8.dp)
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(6.dp)),
                                            )

                                            Spacer(Modifier.width(12.dp))

                                            Column(
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 11.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = track.title,
                                                            fontSize = 15.5.sp,
                                                            fontWeight = FontWeight.Normal,
                                                            letterSpacing = (-0.2).sp,
                                                            color = applePalette.label,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (track.artist.isNotBlank()) {
                                                            Spacer(Modifier.height(2.dp))
                                                            Text(
                                                                text = track.artist,
                                                                fontSize = 13.sp,
                                                                color = applePalette.secondaryLabel,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }

                                                    Spacer(Modifier.width(8.dp))

                                                    Box(
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .pointerInput(track.key) {
                                                                detectVerticalDragGestures(
                                                                    onDragStart = {
                                                                        draggedKey = currentTrackKey
                                                                        dragOffsetY = 0f
                                                                        haptics.performHapticFeedback(
                                                                            HapticFeedbackType.LongPress,
                                                                        )
                                                                    },
                                                                    onVerticalDrag = { change, dragAmount ->
                                                                        change.consume()
                                                                        val activeKey = draggedKey
                                                                            ?: return@detectVerticalDragGestures
                                                                        dragOffsetY += dragAmount
                                                                        processTrackDragMovement(activeKey)
                                                                    },
                                                                    onDragEnd = {
                                                                        draggedKey = null
                                                                        dragOffsetY = 0f
                                                                    },
                                                                    onDragCancel = {
                                                                        draggedKey = null
                                                                        dragOffsetY = 0f
                                                                    },
                                                                )
                                                            },
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            imageVector = LioraIcons.Rounded.Reorder,
                                                            contentDescription = "Reordenar",
                                                            tint = if (isDragging) {
                                                                applePalette.label
                                                            } else {
                                                                applePalette.dragHandle
                                                            },
                                                            modifier = Modifier.size(22.dp),
                                                        )
                                                    }
                                                }

                                                if (index < editableTracks.lastIndex && !isDragging) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(0.5.dp)
                                                            .background(applePalette.separator),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (confirmBatchDelete) {
                        val count = selectedKeys.size
                        GlassStackedConfirmDialog(
                            title = if (count == 1) "¿Eliminar 1 canción?" else "¿Eliminar $count canciones?",
                            message = if (count == 1) {
                                "¿Quieres eliminar esta canción de la playlist?"
                            } else {
                                "¿Quieres eliminar $count canciones de esta playlist?"
                            },
                            confirmLabel = if (count == 1) "ELIMINAR CANCIÓN" else "ELIMINAR CANCIONES",
                            liquidGlass = false,
                            backdrop = null,
                            hazeState = null,
                            onDismiss = { confirmBatchDelete = false },
                            onConfirm = {
                                val toRemove = selectedKeys.toSet()
                                editableTracks.removeAll { it.key in toRemove }
                                selectedKeys.clear()
                                confirmBatchDelete = false
                            },
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Apple Music Metadata Section

@Composable
private fun AppleMusicMetadataSection(
    title: String,
    onTitleChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    coverSource: String?,
    hasCustomCover: Boolean,
    importingCover: Boolean,
    palette: AppleMusicEditorPalette,
    onPickCover: () -> Unit,
    onClearCustomCover: () -> Unit,
) {
    val coverShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(176.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = coverShape,
                    ambientColor = Color.Black.copy(alpha = 0.22f),
                    spotColor = Color.Black.copy(alpha = 0.22f),
                )
                .clip(coverShape)
                .background(palette.separator.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !importingCover,
                    onClick = onPickCover,
                ),
            contentAlignment = Alignment.Center,
        ) {
            SmartArtwork(
                source = coverSource,
                maxSizePx = 512,
                iconSize = 44.dp,
                modifier = Modifier.fillMaxSize(),
            )
            if (importingCover) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !importingCover, onClick = onPickCover)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Outlined.CameraAlt,
                    contentDescription = "Cambiar portada",
                    tint = palette.secondaryLabel,
                    modifier = Modifier.size(19.dp),
                )
            }

            if (hasCustomCover && !importingCover) {
                Text(
                    text = "Restaurar",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onClearCustomCover)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        BasicTextField(
            value = title,
            onValueChange = onTitleChange,
            singleLine = true,
            cursorBrush = SolidColor(palette.accent),
            textStyle = TextStyle(
                color = palette.label,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (title.isEmpty()) {
                        Text(
                            text = "Título de la playlist",
                            color = palette.secondaryLabel,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    innerTextField()
                }
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(0.5.dp)
                .background(palette.separator),
        )

        BasicTextField(
            value = description,
            onValueChange = onDescriptionChange,
            maxLines = 4,
            cursorBrush = SolidColor(palette.accent),
            textStyle = TextStyle(
                color = palette.label,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                letterSpacing = (-0.2).sp,
                textAlign = TextAlign.Start,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            decorationBox = { innerTextField ->
                if (description.isEmpty()) {
                    Text(
                        text = "Descripción",
                        color = palette.secondaryLabel,
                        fontSize = 15.sp,
                        letterSpacing = (-0.2).sp,
                    )
                }
                innerTextField()
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(0.5.dp)
                .background(palette.separator),
        )
    }
}

// ------------------------------------------------------------------ Pixel / Material You Expressive Helpers

@Composable
private fun PixelMetadataHeroEditor(
    title: String,
    onTitleChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    coverSource: String?,
    hasCustomCover: Boolean,
    importingCover: Boolean,
    onPickCover: () -> Unit,
    onClearCustomCover: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val coverShape = RoundedCornerShape(22.dp)
    var titleFocused by remember { mutableStateOf(false) }
    var descFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !importingCover,
                    onClick = onPickCover,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = 16.dp,
                        shape = coverShape,
                        ambientColor = Color.Black.copy(alpha = 0.34f),
                        spotColor = Color.Black.copy(alpha = 0.34f),
                    )
                    .clip(coverShape)
                    .background(scheme.surfaceContainerHigh)
                    .border(0.5.dp, scheme.outlineVariant.copy(alpha = 0.55f), coverShape),
                contentAlignment = Alignment.Center,
            ) {
                SmartArtwork(
                    source = coverSource,
                    maxSizePx = 512,
                    iconSize = 36.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                if (importingCover) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = scheme.primary,
                        )
                    }
                }
            }

            if (hasCustomCover && !importingCover) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-6).dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHighest)
                        .border(1.dp, scheme.surfaceContainerLow, CircleShape)
                        .clickable(onClick = onClearCustomCover),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.Close,
                        contentDescription = "Quitar portada personalizada",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 10.dp)
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer)
                    .border(1.5.dp, scheme.surfaceContainerLow, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = LioraIcons.Outlined.CameraAlt,
                    contentDescription = "Cambiar portada",
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "Portada",
                    color = scheme.onSecondaryContainer,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = 20.dp,
                            bottomStart = 6.dp,
                            bottomEnd = 6.dp,
                        ),
                    )
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Título",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (titleFocused) scheme.primary else scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = title,
                        onValueChange = onTitleChange,
                        singleLine = true,
                        cursorBrush = SolidColor(scheme.primary),
                        textStyle = TextStyle(
                            color = scheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { titleFocused = it.isFocused },
                        decorationBox = { innerTextField ->
                            if (title.isEmpty()) {
                                Text(
                                    text = "Nombre de la playlist",
                                    color = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            innerTextField()
                        },
                    )
                    if (titleFocused && title.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(scheme.surfaceContainerHighest)
                                .clickable { onTitleChange("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.Close,
                                contentDescription = "Limpiar título",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            topStart = 6.dp,
                            topEnd = 6.dp,
                            bottomStart = 20.dp,
                            bottomEnd = 20.dp,
                        ),
                    )
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Descripción",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (descFocused) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (descFocused || description.isNotEmpty()) {
                        Text(
                            text = "${description.length}/500",
                            style = TextStyle(
                                fontSize = 11.sp,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                BasicTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    maxLines = 3,
                    cursorBrush = SolidColor(scheme.primary),
                    textStyle = TextStyle(
                        color = scheme.onSurface,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { descFocused = it.isFocused },
                    decorationBox = { innerTextField ->
                        if (description.isEmpty()) {
                            Text(
                                text = "Añade una descripción opcional...",
                                color = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                                fontSize = 14.sp,
                            )
                        }
                        innerTextField()
                    },
                )
            }
        }
    }
}

@Composable
private fun PixelNormalHeaderBar(
    trackCount: Int,
    saveEnabled: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.Close,
                contentDescription = "Cancelar",
                tint = scheme.onSurface,
                modifier = Modifier.size(19.dp),
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Editar playlist",
                color = scheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (trackCount == 1) "1 canción" else "$trackCount canciones",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(if (saveEnabled) scheme.primary else scheme.surfaceContainerHigh)
                .clickable(enabled = saveEnabled, onClick = onSave)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Guardar",
                color = if (saveEnabled) scheme.onPrimary else scheme.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun PixelSelectionHeaderBar(
    selectedCount: Int,
    totalCount: Int,
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(scheme.secondaryContainer)
                .clickable(onClick = onClearSelection),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.Close,
                contentDescription = "Limpiar selección",
                tint = scheme.onSecondaryContainer,
                modifier = Modifier.size(19.dp),
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (selectedCount == 1) {
                    "1 seleccionada"
                } else {
                    "$selectedCount seleccionadas"
                },
                color = scheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "de $totalCount en la lista",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .clickable(onClick = onToggleSelectAll),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.SelectAll,
                contentDescription = "Seleccionar todo",
                tint = scheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }

        Spacer(Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(scheme.errorContainer)
                .clickable(onClick = onDeleteSelected),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Outlined.Delete,
                contentDescription = "Eliminar seleccionadas",
                tint = scheme.onErrorContainer,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}