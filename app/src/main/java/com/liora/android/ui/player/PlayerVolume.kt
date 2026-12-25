package com.liora.android.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import com.liora.android.ui.icons.LioraSoftSpeaker

/** Levanta un poco los tonos oscuros para que el acento siga legible sobre el player. */
private fun brightenVolumeAccent(color: Color): Color = Color(
    red = color.red + (1f - color.red) * 0.20f,
    green = color.green + (1f - color.green) * 0.20f,
    blue = color.blue + (1f - color.blue) * 0.20f,
    alpha = 1f,
)

/**
 * Volumen multimedia del sistema. La barra conserva la interacción y la
 * sincronización con los botones físicos; los iconos comparten el acento de portada.
 */
@Composable
internal fun PlayerVolumeBar(
    accentColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(AudioManager::class.java)
    } ?: return

    var volume by remember(audioManager) {
        mutableFloatStateOf(readMusicStreamVolume(audioManager))
    }
    var isInteracting by remember { mutableStateOf(false) }
    var lastNonZeroVolume by remember(audioManager) {
        mutableFloatStateOf(readMusicStreamVolume(audioManager).takeIf { it > 0.001f } ?: 0.35f)
    }

    val baseAccent = accentColor ?: Color(0xFF6A5E78)
    val uiTint = lerp(Color.White, baseAccent, 0.36f)

    val trackHeight by animateDpAsState(
        targetValue = if (isInteracting) 11.dp else 7.5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "altura barra de volumen",
    )

    DisposableEffect(context, audioManager) {
        fun refresh() {
            volume = readMusicStreamVolume(audioManager)
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (
                    intent.getIntExtra(
                        "android.media.EXTRA_VOLUME_STREAM_TYPE",
                        Int.MIN_VALUE,
                    ) == AudioManager.STREAM_MUSIC
                ) {
                    refresh()
                }
            }
        }

        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer,
        )
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refresh()

        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val setVolume = remember(audioManager) {
        { requested: Float ->
            val maxVolume = audioManager
                .getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                .coerceAtLeast(1)
            val target = (requested.coerceIn(0f, 1f) * maxVolume)
                .roundToInt()
                .coerceIn(0, maxVolume)
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            }
            volume = readMusicStreamVolume(audioManager)
        }
    }
    val currentSetVolume by rememberUpdatedState(setVolume)
    val animatedVolume by animateFloatAsState(
        targetValue = volume,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "volumen multimedia",
    )
    val volumeFraction = animatedVolume.coerceIn(0f, 1f)
    LaunchedEffect(volume) { if (volume > 0.001f) lastNonZeroVolume = volume }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val isMuted = volumeFraction <= 0.001f
        LioraSoftSpeaker(
            level = 0f,
            muted = isMuted,
            tint = if (isMuted) Color.White.copy(alpha = 0.72f) else uiTint.copy(alpha = 0.45f),
            height = 14.dp,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (volumeFraction <= 0.001f) {
                    currentSetVolume(lastNonZeroVolume.coerceIn(0.05f, 1f))
                } else {
                    lastNonZeroVolume = volumeFraction
                    currentSetVolume(0f)
                }
            },
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(14.dp)
                // Observa el ciclo completo del contacto sin consumir eventos:
                // los detectores de tap y arrastre siguen recibiendo el mismo gesto.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        isInteracting = true
                        try {
                            // Observa el puntero en Initial para mantener visible
                            // el estado presionado aunque otro detector consuma el movimiento.
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            isInteracting = false
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { position ->
                        if (size.width > 0) {
                            currentSetVolume((position.x / size.width).coerceIn(0f, 1f))
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { position ->
                            if (size.width > 0) {
                                currentSetVolume((position.x / size.width).coerceIn(0f, 1f))
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (size.width > 0) {
                                currentSetVolume(
                                    (change.position.x / size.width).coerceIn(0f, 1f),
                                )
                            }
                        },
                    )
                }
                .semantics {
                    contentDescription = "Volumen multimedia"
                    stateDescription = "${(animatedVolume * 100f).roundToInt()}%"
                    progressBarRangeInfo = ProgressBarRangeInfo(animatedVolume, 0f..1f)
                    setProgress { requested ->
                        currentSetVolume(requested)
                        true
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(uiTint.copy(alpha = 0.18f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(volumeFraction)
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(uiTint.copy(alpha = 0.78f)),
                )
            }
        }

        LioraSoftSpeaker(
            level = volumeFraction,
            muted = false,
            tint = uiTint.copy(alpha = 0.62f),
            height = 16.dp,
        )
    }
}

private fun readMusicStreamVolume(audioManager: AudioManager): Float {
    val maxVolume = audioManager
        .getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        .coerceAtLeast(1)
    return (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
        .coerceIn(0f, 1f)
}
