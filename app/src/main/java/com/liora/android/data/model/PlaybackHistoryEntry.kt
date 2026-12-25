package com.liora.android.data.model

import com.liora.android.extensions.model.ProviderTrack

/**
 * Una reproducción registrada en el historial local de Liora.
 *
 * Las pistas locales se identifican por [localSongId]; las pistas de
 * proveedores conservan su ficha para poder volver a resolverlas al pulsar
 * una entrada del historial.
 */
data class PlaybackHistoryEntry(
    val key: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String? = null,
    val providerTrack: ProviderTrack? = null,
    val localSongId: Long? = null,
    val playedAt: Long = 0L,
)
