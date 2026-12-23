package com.liora.android.automix.editor

import com.liora.android.automix.dsp.CurveType
import com.liora.android.automix.dsp.DeckDspConfiguration
import com.liora.android.automix.dsp.EqConfiguration
import com.liora.android.automix.dsp.FrameLane
import com.liora.android.automix.dsp.FramePoint
import com.liora.android.automix.dsp.MixDspPlan
import com.liora.android.automix.dsp.MixParameter
import com.liora.android.automix.engine.MixDeckSource
import com.liora.android.automix.engine.MixTimeline
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToLong

enum class TransitionSource { AUTO, PRESET, CUSTOM }

/** Posición normalizada dentro del overlap, no beats/compases inventados. */
data class TransitionPoint(
    val position: Double,
    val value: Double,
    val curve: CurveType = CurveType.LINEAR,
    val x1: Double = 0.25,
    val y1: Double = 0.1,
    val x2: Double = 0.75,
    val y2: Double = 0.9,
)

data class TransitionLane(
    val parameter: MixParameter,
    val points: List<TransitionPoint>,
) {
    init {
        require(points.size in 2..16)
        require(points.first().position == 0.0 && points.last().position == 1.0)
        points.forEachIndexed { index, point ->
            require(point.position.isFinite() && point.position in 0.0..1.0)
            require(index == 0 || point.position - points[index - 1].position >= 0.0001 - 1e-12)
            require(point.value.isFinite() && point.value in parameter.minimum..parameter.maximum)
            require(
                point.x1.isFinite() && point.x2.isFinite() &&
                    point.x1 in 0.0..1.0 && point.x2 in point.x1..1.0,
            )
            require(
                point.y1.isFinite() && point.y2.isFinite() &&
                    point.y1 in 0.0..1.0 && point.y2 in 0.0..1.0,
            )
        }
    }

    fun compile(start: Long, length: Long) = FrameLane(
        parameter,
        points.map {
            FramePoint(
                start + (it.position * length).roundToLong(),
                it.value,
                it.curve,
                it.x1,
                it.y1,
                it.x2,
                it.y2,
            )
        },
    )

    companion object {
        fun flat(parameter: MixParameter) = TransitionLane(
            parameter,
            listOf(
                TransitionPoint(0.0, parameter.defaultValue),
                TransitionPoint(1.0, parameter.defaultValue),
            ),
        )
    }
}

/**
 * Contrato único de una transición A → B. AutoMix, los presets y el editor
 * manual compilan este mismo objeto. Editar un resultado AUTO lo vuelve CUSTOM.
 */
data class TrackTransition(
    val fromTrackId: String,
    val toTrackId: String,
    val fromRevision: String,
    val toRevision: String,
    val contextKey: String = "liora",
    val source: TransitionSource = TransitionSource.CUSTOM,
    val preset: MixPreset? = null,
    val cueAUs: Long = 0,
    val cueBUs: Long = 0,
    val overlapUs: Long = 4_000_000,
    val tempoRatioB: Double = 1.0,
    val lanes: List<TransitionLane> = listOf(
        TransitionLane(
            MixParameter.A_GAIN,
            listOf(TransitionPoint(0.0, 1.0), TransitionPoint(1.0, 0.0)),
        ),
        TransitionLane(
            MixParameter.B_GAIN,
            listOf(TransitionPoint(0.0, 0.0), TransitionPoint(1.0, 1.0)),
        ),
    ),
    val echoBpmA: Double? = null,
    val loopStartAUs: Long? = null,
    val loopEndAUs: Long? = null,
    val loopRepeatsA: Int = 0,
) {
    init {
        require(fromTrackId.isNotBlank() && toTrackId.isNotBlank() && fromTrackId != toTrackId)
        require(
            (source != TransitionSource.PRESET || preset != null) &&
                (source != TransitionSource.CUSTOM || preset == null),
        )
        require(fromRevision.isNotBlank() && toRevision.isNotBlank() && contextKey.isNotBlank())
        require(cueAUs in 0..3_600_000_000L && cueBUs in 0..3_600_000_000L)
        require(overlapUs in 500_000..30_000_000)
        require(tempoRatioB.isFinite() && tempoRatioB in 0.9..1.1)
        require(lanes.map { it.parameter }.distinct().size == lanes.size)
    }

    fun editedOverlap(timeUs: Long, durationAUs: Long): TrackTransition {
        val atEnd = abs(cueAUs + overlapUs - durationAUs) <= 1_000L
        return copy(
            overlapUs = timeUs,
            source = TransitionSource.CUSTOM,
            preset = null,
            cueAUs = if (atEnd) {
                (durationAUs - timeUs).coerceIn(0, 3_600_000_000L)
            } else {
                cueAUs
            },
        )
    }

    companion object {
        fun atTrackEdges(
            a: String,
            b: String,
            revisionA: String,
            revisionB: String,
            durationAUs: Long,
            durationBUs: Long,
        ): TrackTransition {
            val overlap = minOf(4_000_000L, durationAUs, durationBUs - 2_000_000L)
                .coerceAtLeast(500_000L)
            return TrackTransition(
                a,
                b,
                revisionA,
                revisionB,
                cueAUs = (durationAUs - overlap).coerceIn(0, 3_600_000_000L),
                cueBUs = 0,
                overlapUs = overlap,
            )
        }
    }

    fun compile(durationAUs: Long, durationBUs: Long): TransitionPreview {
        fun frames(us: Long) = (us * 0.048).roundToLong()
        val overlap = frames(overlapUs)
        val durationAFrames = durationAUs * 48 / 1000
        val roundedCueA = frames(cueAUs)
        // El redondeo independiente de cue y overlap puede pasarse un frame del
        // final exacto aunque los timestamps sí quepan.
        val cueA = if (
            cueAUs + overlapUs <= durationAUs &&
            roundedCueA + overlap == durationAFrames + 1
        ) {
            durationAFrames - overlap
        } else {
            roundedCueA
        }
        val cueB = frames(cueBUs)
        val lead = minOf(48_000L, cueA)
        // 2 s de cola de B después del cruce: el motor termina con B sola y
        // ExoPlayer reanuda exactamente en la muestra ya consumida.
        val tailFrames = 96_000L
        val timeline = MixTimeline(
            sampleRate = 48_000,
            transitionStartFrame = lead,
            transitionFrames = overlap,
            endFrame = lead + overlap + tailFrames,
        )
        require(cueA + overlap <= durationAFrames) { "A no tiene audio suficiente desde ese cue" }
        val bEnd = cueB + timeline.bFrames
        require(bEnd <= floor(durationBUs * 0.048)) {
            "B necesita audio para la transición y 2 s de cola"
        }
        val compiled = lanes.map { it.compile(lead, overlap) }.toMutableList()
        // Editar un corte de filtro activa explícitamente ese filtro.
        for ((cutoff, wet) in listOf(
            MixParameter.A_HPF to MixParameter.A_HPF_WET,
            MixParameter.A_LPF to MixParameter.A_LPF_WET,
            MixParameter.B_HPF to MixParameter.B_HPF_WET,
            MixParameter.B_LPF to MixParameter.B_LPF_WET,
        )) {
            if (lanes.any { it.parameter == cutoff } && lanes.none { it.parameter == wet }) {
                compiled += FrameLane(wet, listOf(FramePoint(0, 1.0)))
            }
        }
        val eqA = lanes.any {
            it.parameter in listOf(MixParameter.A_LOW, MixParameter.A_MID, MixParameter.A_HIGH)
        }
        val eqB = lanes.any {
            it.parameter in listOf(MixParameter.B_LOW, MixParameter.B_MID, MixParameter.B_HIGH)
        }
        val hasEchoA = lanes.any { it.parameter == MixParameter.A_ECHO_SEND }
        val hasLoopA = loopStartAUs != null && loopEndAUs != null && loopRepeatsA > 0
        val sourceA = if (hasLoopA) {
            MixDeckSource(
                cueFrame = cueA - lead,
                loopStartFrame = frames(loopStartAUs!!),
                loopEndFrame = frames(loopEndAUs!!),
                loopRepeats = loopRepeatsA,
            )
        } else {
            MixDeckSource(cueA - lead)
        }
        return TransitionPreview(
            timeline = timeline,
            a = sourceA,
            b = MixDeckSource(cueB),
            dsp = MixDspPlan(
                DeckDspConfiguration(if (eqA) EqConfiguration() else null, echoBpm = if (hasEchoA) echoBpmA else null),
                DeckDspConfiguration(if (eqB) EqConfiguration() else null),
                compiled,
            ),
        )
    }
}

data class TransitionPreview(
    val timeline: MixTimeline,
    val a: MixDeckSource,
    val b: MixDeckSource,
    val dsp: MixDspPlan,
)
