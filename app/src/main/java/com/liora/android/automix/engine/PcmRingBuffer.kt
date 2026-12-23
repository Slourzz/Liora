package com.liora.android.automix.engine

import java.util.concurrent.atomic.AtomicLong

/**
 * Un productor / un consumidor. Frames estéreo, almacenamiento acotado, sin
 * locks ni allocations en read/write. Los cursores publicados dan la
 * visibilidad necesaria entre el hilo del decodificador y el de render.
 */
class PcmRingBuffer(val capacityFrames: Int = 262_144) {
    init {
        require(capacityFrames > 0 && capacityFrames and (capacityFrames - 1) == 0)
    }

    private val samples = FloatArray(capacityFrames * 2)
    private val written = AtomicLong()
    private val read = AtomicLong()

    @Volatile
    var ended = false
        private set

    @Volatile
    var failure: String? = null
        private set

    val availableFrames: Int
        get() = (written.get() - read.get()).toInt()

    fun write(source: FloatArray, offsetFrames: Int, frames: Int): Int {
        require(offsetFrames >= 0 && frames >= 0 && (offsetFrames.toLong() + frames) * 2 <= source.size)
        val w = written.get()
        val count = minOf(frames, capacityFrames - (w - read.get()).toInt())
        copyIntoRing(source, offsetFrames, w, count)
        written.lazySet(w + count)
        return count
    }

    fun read(target: FloatArray, offsetFrames: Int, frames: Int): Int {
        require(offsetFrames >= 0 && frames >= 0 && (offsetFrames.toLong() + frames) * 2 <= target.size)
        val r = read.get()
        val count = minOf(frames, (written.get() - r).toInt())
        val index = (r and (capacityFrames - 1).toLong()).toInt()
        val first = minOf(count, capacityFrames - index)
        samples.copyInto(target, offsetFrames * 2, index * 2, (index + first) * 2)
        samples.copyInto(target, (offsetFrames + first) * 2, 0, (count - first) * 2)
        read.lazySet(r + count)
        return count
    }

    private fun copyIntoRing(source: FloatArray, offset: Int, w: Long, count: Int) {
        val index = (w and (capacityFrames - 1).toLong()).toInt()
        val first = minOf(count, capacityFrames - index)
        source.copyInto(samples, index * 2, offset * 2, (offset + first) * 2)
        source.copyInto(samples, 0, (offset + first) * 2, (offset + count) * 2)
    }

    fun finish(error: String? = null) {
        failure = error
        ended = true
    }
}
