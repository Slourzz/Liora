package com.liora.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

@Stable
class LioraOverlayHostState {
    internal val entries = mutableStateMapOf<Any, @Composable () -> Unit>()

    fun set(key: Any, content: @Composable () -> Unit) {
        entries[key] = content
    }

    fun remove(key: Any) {
        entries.remove(key)
    }
}

val LocalLioraOverlayHost = compositionLocalOf<LioraOverlayHostState?> { null }

@Composable
fun rememberLioraOverlayHostState(): LioraOverlayHostState = remember { LioraOverlayHostState() }

@Composable
fun LioraOverlayHostLayer(
    state: LioraOverlayHostState,
    modifier: Modifier = Modifier,
) {
    if (state.entries.isEmpty()) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(20f),
    ) {
        CompositionLocalProvider(LocalLioraOverlayHost provides null) {
            state.entries.forEach { (id, entry) ->
                key(id) {
                    entry()
                }
            }
        }
    }
}

@Composable
fun LioraOverlayPortal(
    content: @Composable () -> Unit,
) {
    val host = LocalLioraOverlayHost.current
    if (host == null) {
        content()
        return
    }
    val portalKey = remember { Any() }
    val currentContent = rememberUpdatedState(content)
    DisposableEffect(host, portalKey) {
        host.set(portalKey) { currentContent.value() }
        onDispose { host.remove(portalKey) }
    }
}