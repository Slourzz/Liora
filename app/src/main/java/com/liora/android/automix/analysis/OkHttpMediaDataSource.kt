package com.liora.android.automix.analysis

import android.media.MediaDataSource
import android.os.SystemClock
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class OkHttpMediaDataSource(
    baseClient: OkHttpClient,
    private val url: String,
    private val headers: Map<String, String>,
    private val totalSizeBytes: Long,
    private val chunkSize: Int = 512 * 1024, // 512 KiB reduce a la mitad los Range requests
    private val cacheKey: String = url.substringBefore("?"),
) : MediaDataSource() {

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    init {
        var mutableTotal = totalSizeBytes
        if (mutableTotal <= 0L) {
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .head()
                headers.forEach { (k, v) -> req.header(k, v) }
                client.newCall(req.build()).execute().use { resp ->
                    val len = resp.header("Content-Length")?.toLongOrNull()
                    if (len != null && len > 0L) {
                        mutableTotal = len
                    } else {
                        val contentRange = resp.header("Content-Range")
                        if (contentRange != null && contentRange.contains("/")) {
                            contentRange.substringAfterLast("/").toLongOrNull()?.let {
                                if (it > 0L) mutableTotal = it
                            }
                        }
                    }
                }
            }
        }
    }

    override fun getSize(): Long = if (totalSizeBytes > 0L) totalSizeBytes else -1L

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size <= 0) return 0
        if (totalSizeBytes > 0L && position >= totalSizeBytes) return -1

        val chunkIndex = position / chunkSize
        val chunkOffset = (position % chunkSize).toInt()
        val data = fetchChunk(chunkIndex) ?: return -1

        if (chunkOffset >= data.size) return -1
        val toCopy = minOf(size, data.size - chunkOffset)
        System.arraycopy(data, chunkOffset, buffer, offset, toCopy)
        return toCopy
    }

    private fun fetchChunk(chunkIndex: Long): ByteArray? {
        AutoMixChunkCache.get(cacheKey, chunkSize, chunkIndex)?.let { cached ->
            return cached
        }

        val start = chunkIndex * chunkSize
        val end = if (totalSizeBytes > 0L) {
            minOf(start + chunkSize - 1L, totalSizeBytes - 1L)
        } else {
            start + chunkSize - 1L
        }
        if (totalSizeBytes > 0L && start >= totalSizeBytes) return null

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=$start-$end")
        headers.forEach { (k, v) ->
            if (!k.equals("Range", ignoreCase = true)) reqBuilder.header(k, v)
        }

        val t0 = SystemClock.elapsedRealtime()
        val response = client.newCall(reqBuilder.build()).execute()
        val elapsed = SystemClock.elapsedRealtime() - t0
        Log.i(
            "LioraAutoMix",
            "Fetch chunk: key=$cacheKey, idx=$chunkIndex, bytes=$start-$end, code=${response.code}, ${elapsed}ms"
        )
        response.use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                throw IOException("Range request falló con ${resp.code} en bytes=$start-$end")
            }
            val bytes = resp.body?.bytes() ?: byteArrayOf()
            AutoMixChunkCache.put(cacheKey, chunkSize, chunkIndex, bytes)
            return bytes
        }
    }

    override fun close() {
        // No limpiamos AutoMixChunkCache aquí porque el motor PCM reutilizará estos chunks.
    }
}
