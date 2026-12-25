package com.liora.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * La plantilla de carga de la búsqueda.
 *
 * No es un simple spinner: dibuja la misma estructura que tendrá el resultado
 * (artista, álbumes, listas y canciones) con bloques grises. Todo el bloque
 * lleva una sola banda de luz, así que el brillo recorre la plantilla entera
 * a la vez en vez de parpadear por piezas.
 */
@Composable
fun SearchSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .shimmerWhileWorking(durationMs = 1300, baseAlpha = 1f),
    ) {
        ArtistSkeleton()

        CollectionSkeleton(titleWidth = 108.dp)
        CollectionSkeleton(titleWidth = 120.dp)
        SongsSkeleton()
    }
}

/** El círculo grande del artista con sus barras de nombre y descripción. */
@Composable
private fun ArtistSkeleton() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SkeletonShape(
            modifier = Modifier.size(104.dp),
            shape = CircleShape,
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            SkeletonShape(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(25.dp),
                shape = RoundedCornerShape(8.dp),
            )
            SkeletonShape(
                modifier = Modifier
                    .fillMaxWidth(0.46f)
                    .height(14.dp),
                shape = RoundedCornerShape(6.dp),
            )
            SkeletonShape(
                modifier = Modifier
                    .width(92.dp)
                    .height(28.dp),
                shape = RoundedCornerShape(14.dp),
            )
        }
    }
}

/** Una sección de tarjetas: álbumes o listas. */
@Composable
private fun CollectionSkeleton(titleWidth: Dp) {
    Spacer(modifier = Modifier.height(28.dp))
    SkeletonShape(
        modifier = Modifier
            .width(titleWidth)
            .height(19.dp),
        shape = RoundedCornerShape(6.dp),
    )
    Spacer(modifier = Modifier.height(13.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            Column(
                modifier = Modifier.width(104.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                SkeletonShape(
                    modifier = Modifier.size(104.dp),
                    shape = RoundedCornerShape(12.dp),
                )
                SkeletonShape(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .height(12.dp),
                    shape = RoundedCornerShape(5.dp),
                )
                SkeletonShape(
                    modifier = Modifier
                        .fillMaxWidth(0.54f)
                        .height(10.dp),
                    shape = RoundedCornerShape(5.dp),
                )
            }
        }
    }
}

/** La sección de canciones, con filas del mismo alto que las reales. */
@Composable
private fun SongsSkeleton() {
    Spacer(modifier = Modifier.height(28.dp))
    SkeletonShape(
        modifier = Modifier
            .width(112.dp)
            .height(19.dp),
        shape = RoundedCornerShape(6.dp),
    )
    Spacer(modifier = Modifier.height(8.dp))
    repeat(4) { index ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
        ) {
            SkeletonShape(
                modifier = Modifier.size(46.dp),
                shape = RoundedCornerShape(10.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                SkeletonShape(
                    modifier = Modifier
                        .fillMaxWidth(if (index % 2 == 0) 0.62f else 0.49f)
                        .height(13.dp),
                    shape = RoundedCornerShape(5.dp),
                )
                SkeletonShape(
                    modifier = Modifier
                        .fillMaxWidth(if (index % 2 == 0) 0.37f else 0.44f)
                        .height(10.dp),
                    shape = RoundedCornerShape(5.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            SkeletonShape(
                modifier = Modifier
                    .width(28.dp)
                    .height(10.dp),
                shape = RoundedCornerShape(5.dp),
            )
        }
    }
}

/** Un bloque de la plantilla. */
@Composable
private fun SkeletonShape(
    modifier: Modifier,
    shape: Shape,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}
