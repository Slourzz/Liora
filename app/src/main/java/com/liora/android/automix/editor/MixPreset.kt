package com.liora.android.automix.editor

import com.liora.android.automix.dsp.CurveType
import com.liora.android.automix.dsp.MixParameter

/** Recetas temporizadas de Cloud. Usan las mismas lanes y el mismo motor. */
enum class MixPreset(val label: String) {
    FADE("Fade"),
    RISE("Rise"),
    BLEND("Blend"),
    WAVE("Wave"),
    MELT("Melt"),
    SLAM("Slam");

    fun lanes(): List<TransitionLane> {
        fun lane(parameter: MixParameter, vararg points: TransitionPoint) =
            TransitionLane(parameter, points.toList())

        fun point(
            at: Double,
            value: Double,
            curve: CurveType = CurveType.LINEAR,
        ) = TransitionPoint(at, value, curve)

        fun gainA(vararg points: TransitionPoint) =
            lane(MixParameter.A_GAIN, *points)

        fun gainB(vararg points: TransitionPoint) =
            lane(MixParameter.B_GAIN, *points)

        val startA = point(0.0, 1.0)
        val endA = point(1.0, 0.0)
        val startB = point(0.0, 0.0)
        val endB = point(1.0, 1.0)
        return when (this) {
            FADE -> listOf(
                gainA(startA.copy(curve = CurveType.EASE_OUT), endA),
                gainB(startB.copy(curve = CurveType.EASE_IN), endB),
            )
            RISE -> listOf(
                gainA(startA, point(0.45, 0.75, CurveType.EASE_OUT), endA),
                gainB(startB.copy(curve = CurveType.EASE_IN), point(0.45, 0.15, CurveType.EASE_IN), endB),
                lane(MixParameter.B_HPF, point(0.0, 1400.0), point(1.0, 20.0)),
                lane(MixParameter.B_HPF_WET, point(0.0, 1.0), point(1.0, 0.0)),
                lane(MixParameter.B_LOW, point(0.0, -12.0), point(1.0, 0.0)),
            )
            BLEND -> listOf(
                gainA(point(0.0, 1.0, CurveType.SMOOTH_STEP), point(0.5, 0.6, CurveType.SMOOTH_STEP), endA),
                gainB(point(0.0, 0.0, CurveType.SMOOTH_STEP), point(0.5, 0.6, CurveType.SMOOTH_STEP), endB),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(1.0, -10.0)),
                lane(MixParameter.B_LOW, point(0.0, -10.0), point(1.0, 0.0)),
            )
            WAVE -> listOf(
                gainA(startA, point(0.35, 0.6), point(0.65, 0.7), endA),
                gainB(startB, point(0.35, 0.35), point(0.65, 0.25), endB),
                lane(MixParameter.B_LPF, point(0.0, 600.0), point(1.0, 20_000.0)),
                lane(MixParameter.B_LPF_WET, point(0.0, 1.0), point(1.0, 0.0)),
            )
            MELT -> listOf(
                gainA(TransitionPoint(0.0, 1.0, CurveType.BEZIER, 0.35, 0.0, 0.70, 0.80), endA),
                gainB(TransitionPoint(0.0, 0.0, CurveType.BEZIER, 0.18, 0.08, 0.65, 1.0), endB),
                lane(MixParameter.A_LPF, point(0.0, 20_000.0), point(1.0, 1200.0)),
                lane(MixParameter.A_LPF_WET, point(0.0, 0.0), point(1.0, 1.0)),
            )
            SLAM -> listOf(
                gainA(startA, point(0.42, 1.0, CurveType.SMOOTH_STEP), point(0.62, 0.0), endA),
                gainB(startB, point(0.42, 0.0, CurveType.SMOOTH_STEP), point(0.62, 1.0), endB),
                lane(MixParameter.B_HPF, point(0.0, 1000.0), point(1.0, 20.0)),
                lane(MixParameter.B_HPF_WET, point(0.0, 1.0), point(1.0, 0.0)),
            )
        }
    }
}
