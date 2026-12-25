package com.liora.android.service

import android.content.Context
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.common.audio.AudioProcessor

/** Renderers de Liora con el procesador espacial en la cadena PCM de Media3. */
@OptIn(UnstableApi::class)
internal class LioraSpatialRenderersFactory(
    context: Context,
    private val spatial: SpatialAudioProcessor,
    private val extraProcessors: List<AudioProcessor> = emptyList(),
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .setAudioProcessors((listOf(spatial) + extraProcessors).toTypedArray())
            .build()
}
