package com.liora.android.automix.engine

/** Posiciones de origen en el reloj PCM normalizado, no en paquetes de códec. */
data class MixDeckSource(val cueFrame: Long = 0) {
    init {
        require(cueFrame >= 0)
    }
}
