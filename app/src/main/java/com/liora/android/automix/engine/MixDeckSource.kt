package com.liora.android.automix.engine

/** Posiciones de origen en el reloj PCM normalizado, no en paquetes de códec. */
data class MixDeckSource(
    val cueFrame: Long = 0L,
    val loopStartFrame: Long? = null,
    val loopEndFrame: Long? = null,
    val loopRepeats: Int = 0,
    val loopCrossfadeFrames: Int = 480, // 10 ms a 48 kHz
) {
    init {
        require(cueFrame >= 0)
    }
}
