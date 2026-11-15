package com.liora.android.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.data.art.ArtworkDiskCache
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.ui.screens.ProviderArtworkLoader
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Una portada que puede ser de tres sitios: una URL de proveedor, una foto
 * copiada a la carpeta privada de Liora o la carátula de una canción local.
 *
 * Las playlists necesitan las tres: la portada elegida por el usuario es un
 * archivo, pero si no eligen ninguna se usa la de su primera canción.
 */
@Composable
fun SmartArtwork(
    source: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    @Suppress("UNUSED_PARAMETER") maxSizePx: Int = 512,
) {
    val context = LocalContext.current
    val remote = source?.startsWith("http", ignoreCase = true) == true
    var targetSizePx by remember(source) { mutableIntStateOf(0) }
    val cachedLocal = remember(source, targetSizePx, remote) {
        if (remote || targetSizePx <= 0) null
        else SmartArtworkLoader.peek(source, targetSizePx)?.asImageBitmap()
    }
    var local by remember(source, targetSizePx) { mutableStateOf(cachedLocal) }

    LaunchedEffect(source, targetSizePx, remote) {
        if (source.isNullOrBlank() || remote || targetSizePx <= 0) {
            local = null
        } else if (local == null) {
            local = runCatching {
                withContext(Dispatchers.IO) {
                    SmartArtworkLoader.load(context, source, targetSizePx)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    if (remote) {
        com.liora.android.ui.screens.ProviderArtwork(
            artworkUrl = source,
            modifier = modifier,
            iconSize = iconSize,
            maxSizePx = maxSizePx,
        )
        return
    }

    Box(
        modifier = modifier
            .onSizeChanged { measured ->
                val nextSize = ArtworkRepository.displaySizeForCard(measured.width, measured.height)
                if (nextSize > 0 && nextSize != targetSizePx) targetSizePx = nextSize
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val image = local
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

private fun loadLocal(context: Context, source: String, maxSizePx: Int): Bitmap? = runCatching {
    val uri = Uri.parse(source)
    val file = when (uri.scheme?.lowercase()) {
        "file" -> uri.path?.let(::File)
        null -> File(source)
        else -> null
    }

    // Los archivos se decodifican directamente desde disco; para content:// se
    // abren dos streams (bounds y bitmap) y no se carga el archivo entero en RAM.
    if (file != null) {
        if (!file.isFile) return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxSizePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(file.absolutePath, options)
    } else if (uri.scheme.equals("content", ignoreCase = true)) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxSizePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    } else {
        null
    }
}.getOrNull()

private fun sampleSizeFor(width: Int, height: Int, maxSizePx: Int): Int {
    if (width <= 0 || height <= 0 || maxSizePx <= 0) return 1
    var sample = 1
    while (width / (sample * 2) >= maxSizePx && height / (sample * 2) >= maxSizePx) {
        sample *= 2
    }
    return sample
}

/** Carga una portada remota o local, para pantallas que necesitan su color. */
object SmartArtworkLoader {
    private val localCacheLimitBytes = (
        Runtime.getRuntime().maxMemory() / 56L
    ).coerceIn(3L * 1024 * 1024, 10L * 1024 * 1024).toInt()

    private val localCache = object : LruCache<String, Bitmap>(localCacheLimitBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            value.allocationByteCount.coerceAtLeast(1)
    }
    private val localLoads = ConcurrentHashMap<String, FutureTask<Bitmap?>>()

    /** Consulta rápida de una portada local ya decodificada. */
    fun peek(source: String?, maxSizePx: Int = 512): Bitmap? {
        if (source.isNullOrBlank() || source.startsWith("http", ignoreCase = true)) return null
        return localCache.get(cacheKey(source, maxSizePx))
    }

    private fun cacheKey(source: String, maxSizePx: Int): String {
        val uri = Uri.parse(source)
        val modified = when (uri.scheme?.lowercase()) {
            "file" -> uri.path?.let(::File)?.lastModified() ?: 0L
            null -> File(source).lastModified()
            else -> 0L
        }
        return "$source|$modified|$maxSizePx"
    }

    fun load(context: Context, source: String?, maxSizePx: Int = 512): Bitmap? {
        if (source.isNullOrBlank()) return null
        if (source.startsWith("http", ignoreCase = true)) {
            return ProviderArtworkLoader.load(context, source, maxSizePx)
        }

        val key = cacheKey(source, maxSizePx)
        localCache.get(key)?.let { return it }

        val candidate = object : FutureTask<Bitmap?>({
            localCache.get(key) ?: ArtworkDiskCache.readBitmap(context, "local", key, maxSizePx)
                ?.also { localCache.put(key, it) }
                ?: loadLocal(context, source, maxSizePx)?.also { bitmap ->
                    localCache.put(key, bitmap)
                    ArtworkDiskCache.writeBitmap(context, "local", key, bitmap)
                }
        }) {
            override fun done() {
                localLoads.remove(key, this)
            }
        }
        val active = localLoads.putIfAbsent(key, candidate) ?: candidate.also { it.run() }
        return try {
            active.get()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } catch (_: ExecutionException) {
            null
        }
    }
}
