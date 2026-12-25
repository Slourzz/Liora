package com.liora.android.ui.components

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks

enum class AudioFormatBadge(
    val label: String,
    @DrawableRes val drawableRes: Int? = null,
    val isLosslessWave: Boolean = false,
    val hasBuiltInFrame: Boolean = false,
) {
    LOSSLESS("Lossless", isLosslessWave = true, hasBuiltInFrame = false),
    DOLBY_ATMOS("Dolby Atmos", drawableRes = LioraIcons.Res.DolbyAtmos, hasBuiltInFrame = false),
    DOLBY_DIGITAL("Dolby Digital", drawableRes = LioraIcons.Res.DolbyDigital, hasBuiltInFrame = false),
    ALAC("ALAC", drawableRes = null, hasBuiltInFrame = true),
    FLAC("FLAC", drawableRes = LioraIcons.Res.FlacLogo, hasBuiltInFrame = true),
    WAV("WAV", drawableRes = LioraIcons.Res.WavLogo, hasBuiltInFrame = true),
    AAC("AAC", drawableRes = LioraIcons.Res.AacLogo, hasBuiltInFrame = true),
    M4A("M4A", drawableRes = LioraIcons.Res.M4aLogo, hasBuiltInFrame = true),
    MP3("MP3", drawableRes = LioraIcons.Res.Mp3Logo, hasBuiltInFrame = true),
    OGG("OGG", drawableRes = LioraIcons.Res.OggLogo, hasBuiltInFrame = true),
    OPUS("OPUS", drawableRes = LioraIcons.Res.OpusLogo, hasBuiltInFrame = true),
}

data class AudioStreamQualityInfo(
    val badge: AudioFormatBadge,
    val codecLabel: String,
    val sampleRateHz: Int = Format.NO_VALUE,
    val bitrateBps: Int = Format.NO_VALUE,
    val pcmEncoding: Int = Format.NO_VALUE,
    val channelCount: Int = Format.NO_VALUE,
) {
    fun formattedDetails(): String {
        val parts = mutableListOf(codecLabel)
        val bitDepth = when (pcmEncoding) {
            C.ENCODING_PCM_16BIT -> "16-bit"
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> "24-bit"
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> "32-bit"
            else -> null
        }
        val khz = if (sampleRateHz > 0) {
            val v = sampleRateHz / 1000.0
            if (v % 1.0 == 0.0) "${v.toInt()} kHz" else String.format("%.1f kHz", v)
        } else null

        if (bitDepth != null && khz != null) {
            parts.add("$bitDepth / $khz")
        } else if (khz != null) {
            parts.add(khz)
        }

        if (bitrateBps > 0 && !badge.isLosslessWave) {
            parts.add("${bitrateBps / 1000} kbps")
        }
        return parts.joinToString(" · ")
    }
}

object AudioFormatDetector {

    fun fromTracks(
        tracks: Tracks,
        sourceUri: Uri? = null,
        preferLosslessBadge: Boolean = true,
    ): AudioStreamQualityInfo? {
        val selectedAudioFormat = tracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.let { group ->
                (0 until group.length)
                    .firstOrNull { group.isTrackSelected(it) }
                    ?.let { group.getTrackFormat(it) }
            } ?: return fromUriFallback(sourceUri, preferLosslessBadge)

        return fromFormat(selectedAudioFormat, sourceUri, preferLosslessBadge)
    }

    fun fromFormat(
        format: Format,
        sourceUri: Uri? = null,
        preferLosslessBadge: Boolean = true,
    ): AudioStreamQualityInfo {
        val mime = format.sampleMimeType?.lowercase().orEmpty()
        val codecs = format.codecs?.lowercase().orEmpty()
        val ext = sourceUri?.lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase()
            .orEmpty()

        val (badge, codecName) = when {
            mime == MimeTypes.AUDIO_E_AC3_JOC ||
                    mime == MimeTypes.AUDIO_AC4 ||
                    codecs.contains("ec-3") && codecs.contains("joc") ->
                AudioFormatBadge.DOLBY_ATMOS to "Dolby Atmos"

            mime == MimeTypes.AUDIO_AC3 || mime == MimeTypes.AUDIO_E_AC3 ->
                AudioFormatBadge.DOLBY_DIGITAL to "Dolby Digital"

            mime == MimeTypes.AUDIO_FLAC ->
                (if (preferLosslessBadge) AudioFormatBadge.LOSSLESS else AudioFormatBadge.FLAC) to "FLAC"

            mime == MimeTypes.AUDIO_ALAC || codecs.contains("alac") ->
                (if (preferLosslessBadge) AudioFormatBadge.LOSSLESS else AudioFormatBadge.ALAC) to "ALAC"

            mime == MimeTypes.AUDIO_RAW || mime == MimeTypes.AUDIO_WAV || ext == "wav" ->
                (if (preferLosslessBadge) AudioFormatBadge.LOSSLESS else AudioFormatBadge.WAV) to "WAV"

            mime == MimeTypes.AUDIO_OPUS || codecs.contains("opus") || ext == "opus" ->
                AudioFormatBadge.OPUS to "Opus"

            mime == MimeTypes.AUDIO_VORBIS || mime == MimeTypes.AUDIO_OGG || ext == "ogg" ->
                AudioFormatBadge.OGG to "Ogg Vorbis"

            mime == MimeTypes.AUDIO_MPEG || ext == "mp3" ->
                AudioFormatBadge.MP3 to "MP3"

            mime == MimeTypes.AUDIO_AAC || mime == "audio/mp4a-latm" -> {
                if (ext == "aac") AudioFormatBadge.AAC to "AAC"
                else AudioFormatBadge.M4A to "AAC (M4A)"
            }

            else -> return fromUriFallback(sourceUri, preferLosslessBadge)
                ?: AudioStreamQualityInfo(AudioFormatBadge.M4A, "Audio")
        }

        return AudioStreamQualityInfo(
            badge = badge,
            codecLabel = codecName,
            sampleRateHz = format.sampleRate,
            bitrateBps = format.bitrate,
            pcmEncoding = format.pcmEncoding,
            channelCount = format.channelCount,
        )
    }

    fun fromUriFallback(
        uri: Uri?,
        preferLosslessBadge: Boolean = true,
    ): AudioStreamQualityInfo? {
        val ext = uri?.lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?: return null

        return when (ext) {
            "flac" -> AudioStreamQualityInfo(
                if (preferLosslessBadge) AudioFormatBadge.LOSSLESS else AudioFormatBadge.FLAC,
                "FLAC",
            )
            "alac" -> AudioStreamQualityInfo(
                if (preferLosslessBadge) AudioFormatBadge.LOSSLESS else AudioFormatBadge.ALAC,
                "ALAC",
            )
            "wav" -> AudioStreamQualityInfo(
                if (preferLosslessBadge) AudioFormatBadge.LOSSLESS else AudioFormatBadge.WAV,
                "WAV",
            )
            "m4a" -> AudioStreamQualityInfo(AudioFormatBadge.M4A, "M4A")
            "aac" -> AudioStreamQualityInfo(AudioFormatBadge.AAC, "AAC")
            "mp3" -> AudioStreamQualityInfo(AudioFormatBadge.MP3, "MP3")
            "ogg" -> AudioStreamQualityInfo(AudioFormatBadge.OGG, "OGG")
            "opus" -> AudioStreamQualityInfo(AudioFormatBadge.OPUS, "Opus")
            else -> null
        }
    }
}