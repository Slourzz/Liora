package com.liora.android.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource

/**
 * El logotipo de Spotify.
 *
 * Se dibuja con su verde de marca y sin tinte para que se reconozca tanto en
 * Ajustes como en el diálogo de conexión.
 */
@Composable
fun SpotifyLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(LioraIcons.Res.Spotify),
        contentDescription = null,
        modifier = modifier,
    )
}
