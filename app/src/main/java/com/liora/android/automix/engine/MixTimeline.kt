package com.liora.android.automix.engine
data class MixTimeline(
    val sampleRate: Int,
    val transitionStartFrame: Long,
    val transitionFrames: Long,
    val endFrame: Long,
    val masterGain: Float = 1.0f,
    val edgeRampFrames: Int = 240,
) {
    init {
        require(sampleRate in 8000..192_000 && transitionStartFrame >= 0 && transitionFrames > 0)
        require(transitionStartFrame <= Long.MAX_VALUE - transitionFrames)
        require(endFrame >= transitionStartFrame + transitionFrames)
        require(masterGain.isFinite() && masterGain in 0f..2.5f && edgeRampFrames >= 0)
    }

    val aFrames: Long get() = transitionStartFrame + transitionFrames
    val bFrames: Long get() = endFrame - transitionStartFrame
}
