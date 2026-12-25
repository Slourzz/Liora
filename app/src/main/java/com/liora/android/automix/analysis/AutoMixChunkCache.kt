package com.liora.android.automix.analysis

import android.util.LruCache

object AutoMixChunkCache {
    // 12 MiB en memoria para chunks de AutoMix (24 chunks de 512 KiB)
    private const val MAX_CACHE_BYTES = 12 * 1024 * 1024

    private val cache = object : LruCache<String, ByteArray>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    private fun entryKey(cacheKey: String, chunkSize: Int, chunkIndex: Long): String {
        return "$cacheKey|$chunkSize|$chunkIndex"
    }

    fun get(cacheKey: String, chunkSize: Int, chunkIndex: Long): ByteArray? {
        return cache.get(entryKey(cacheKey, chunkSize, chunkIndex))
    }

    fun put(cacheKey: String, chunkSize: Int, chunkIndex: Long, data: ByteArray) {
        if (data.isNotEmpty()) {
            cache.put(entryKey(cacheKey, chunkSize, chunkIndex), data)
        }
    }

    fun clear() {
        cache.evictAll()
    }
}
