package com.liora.android.automix.dsp

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToLong

enum class CurveType { LINEAR, EASE_IN, EASE_OUT, SMOOTH_STEP, BEZIER, STEP }

enum class MixParameter(
    val defaultValue: Double,
    val minimum: Double,
    val maximum: Double,
    val logarithmic: Boolean = false,
) {
    A_GAIN(1.0, 0.0, 2.0), B_GAIN(1.0, 0.0, 2.0),
    A_LOW(0.0, -60.0, 12.0), A_MID(0.0, -60.0, 12.0), A_HIGH(0.0, -60.0, 12.0),
    B_LOW(0.0, -60.0, 12.0), B_MID(0.0, -60.0, 12.0), B_HIGH(0.0, -60.0, 12.0),
    A_HPF(20.0, 20.0, 20_000.0, true), A_LPF(20_000.0, 20.0, 20_000.0, true),
    B_HPF(20.0, 20.0, 20_000.0, true), B_LPF(20_000.0, 20.0, 20_000.0, true),
    A_HPF_WET(0.0, 0.0, 1.0), A_LPF_WET(0.0, 0.0, 1.0),
    B_HPF_WET(0.0, 0.0, 1.0), B_LPF_WET(0.0, 0.0, 1.0),
    A_ECHO_SEND(0.0, 0.0, 1.0), B_ECHO_SEND(0.0, 0.0, 1.0),
}

/** El control pertenece al segmento que empieza en este punto. */
data class AutomationPoint(
    val beatPosition: Double,
    val value: Double,
    val curve: CurveType = CurveType.LINEAR,
    val x1: Double = 0.25,
    val y1: Double = 0.1,
    val x2: Double = 0.75,
    val y2: Double = 0.9,
)

data class FramePoint(
    val frame: Long,
    val value: Double,
    val curve: CurveType = CurveType.LINEAR,
    val x1: Double = 0.25,
    val y1: Double = 0.1,
    val x2: Double = 0.75,
    val y2: Double = 0.9,
)

class AutomationLane(val parameter: MixParameter, points: List<AutomationPoint>) {
    private val points = points.toList()

    /** Los anclajes de beat deben venir medidos; nunca se derivan de la duración. */
    fun compile(beatFrames: LongArray): FrameLane {
        require(beatFrames.size >= 2 && beatFrames.first() >= 0)
        require((1 until beatFrames.size).all { beatFrames[it] > beatFrames[it - 1] })
        return FrameLane(
            parameter,
            points.map {
                val beat = it.beatPosition
                require(beat.isFinite() && beat >= 0 && beat <= beatFrames.lastIndex)
                val index = floor(beat).toInt()
                val frame = if (index == beatFrames.lastIndex) {
                    beatFrames[index]
                } else {
                    beatFrames[index] +
                        ((beatFrames[index + 1] - beatFrames[index]) * (beat - index))
                            .roundToLong()
                }
                FramePoint(frame, it.value, it.curve, it.x1, it.y1, it.x2, it.y2)
            },
        )
    }
}

/** Lane compilada e inmutable. Búsqueda pura por frame, idéntica con cualquier bloque. */
class FrameLane(val parameter: MixParameter, points: List<FramePoint>) {
    private val points = points.toTypedArray()

    init {
        require(this.points.isNotEmpty())
        this.points.forEachIndexed { index, point ->
            require(point.frame >= 0 && (index == 0 || point.frame > this.points[index - 1].frame))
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

    fun valueAt(frame: Long): Double {
        if (frame <= points.first().frame) return points.first().value
        if (frame >= points.last().frame) return points.last().value
        var low = 0
        var high = points.lastIndex
        while (high - low > 1) {
            val mid = (low + high) ushr 1
            if (points[mid].frame <= frame) low = mid else high = mid
        }
        val a = points[low]
        val b = points[high]
        val t = (frame - a.frame).toDouble() / (b.frame - a.frame)
        val shaped = when (a.curve) {
            CurveType.LINEAR -> t
            CurveType.EASE_IN -> t * t
            CurveType.EASE_OUT -> t * (2 - t)
            CurveType.SMOOTH_STEP -> t * t * (3 - 2 * t)
            CurveType.STEP -> 0.0
            CurveType.BEZIER -> {
                var left = 0.0
                var right = 1.0
                repeat(24) {
                    val u = (left + right) * 0.5
                    if (cubic(u, a.x1, a.x2) < t) left = u else right = u
                }
                cubic((left + right) * 0.5, a.y1, a.y2)
            }
        }
        return if (parameter.logarithmic) {
            exp(ln(a.value) + ln(b.value / a.value) * shaped)
        } else {
            a.value + (b.value - a.value) * shaped
        }
    }

    private fun cubic(t: Double, p1: Double, p2: Double): Double =
        3 * (1 - t) * (1 - t) * t * p1 + 3 * (1 - t) * t * t * p2 + t * t * t
}
