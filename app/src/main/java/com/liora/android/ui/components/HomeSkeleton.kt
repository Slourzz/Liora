package com.liora.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * La plantilla de carga del Inicio.
 *
 * No es una lista genérica: conserva la cabecera editorial y la cuadrícula
 * compacta de accesos rápidos mientras llegan las portadas del Inicio. Así
 * la plantilla pertenece a esta pantalla y no cambia su estructura al cargar.
 */
@Composable
fun HomeSkeleton(
    modifier: Modifier = Modifier,
    /** La plantilla tapa la barra de arriba cuando sustituye toda la página. */
    includeTopBar: Boolean = false,
    /** Conserva el mismo título de la sección que se mostrará al terminar. */
    recentTitle: String = "Para ti",
    /** Compatibilidad con llamadas anteriores que todavía habiliten un saludo. */
    includeGreeting: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (includeTopBar) {
            TopBarSkeleton()
        }

        RecentsHeaderSkeleton(title = recentTitle)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .shimmerWhileWorking(durationMs = 1300, baseAlpha = 1f),
            userScrollEnabled = false,
        ) {
            item { RecentsCardsSkeleton() }
            item { CompactShelfSkeleton() }
            item { CompactShelfSkeleton() }
            item { CompactShelfSkeleton() }
            item { LocalShelfSkeleton() }
        }
    }
}

/** Cabecera de Inicio: título grande y acciones circulares. */
@Composable
private fun TopBarSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(62.dp)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Escuchar Ahora",
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 29.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.weight(1f),
        )
        CircleButtonSkeleton(icon = Icons.Default.Download)
        CircleButtonSkeleton(icon = Icons.Default.AccountCircle)
    }
}

/** Un botón circular de la barra superior, con su icono atenuado. */
@Composable
private fun CircleButtonSkeleton(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = CircleShape,
            )
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(21.dp),
        )
    }
}

/** Cabecera de accesos rápidos, con el mismo ritmo que el contenido real. */
@Composable
private fun RecentsHeaderSkeleton(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            SkeletonBlock(
                modifier = Modifier.width(170.dp).height(10.dp),
                shape = RoundedCornerShape(5.dp),
            )
        }
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.List,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Cuadrícula de dos columnas de accesos rápidos, como en el Inicio real. */
@Composable
private fun RecentsCardsSkeleton() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                repeat(2) {
                    Row(
                        modifier = Modifier.weight(1f).height(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        SkeletonBlock(
                            modifier = Modifier.size(54.dp),
                            shape = RoundedCornerShape(10.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SkeletonBlock(
                                modifier = Modifier.fillMaxWidth(0.92f).height(10.dp),
                                shape = RoundedCornerShape(5.dp),
                            )
                            SkeletonBlock(
                                modifier = Modifier.fillMaxWidth(0.62f).height(8.dp),
                                shape = RoundedCornerShape(5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Una estantería compacta del catálogo: título y tres tarjetas cuadradas. */
@Composable
private fun CompactShelfSkeleton() {
    SkeletonBlock(
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 9.dp)
            .width(142.dp)
            .height(20.dp),
        shape = RoundedCornerShape(6.dp),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 12.dp),
    ) {
        repeat(3) {
            SquareCardSkeleton()
        }
    }
}

/** Una fila local, como "Canciones más escuchadas" o "Álbumes". */
@Composable
private fun LocalShelfSkeleton() {
    SkeletonBlock(
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 9.dp)
            .width(158.dp)
            .height(20.dp),
        shape = RoundedCornerShape(6.dp),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        repeat(3) {
            SquareCardSkeleton()
        }
    }
}

/** La tarjeta cuadrada de una estantería, con sus dos líneas de texto. */
@Composable
private fun SquareCardSkeleton() {
    Column(
        modifier = Modifier.width(138.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        SkeletonBlock(
            modifier = Modifier.size(138.dp),
            shape = RoundedCornerShape(11.dp),
        )
        SkeletonBlock(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .height(12.dp),
            shape = RoundedCornerShape(5.dp),
        )
        SkeletonBlock(
            modifier = Modifier
                .fillMaxWidth(0.48f)
                .height(10.dp),
            shape = RoundedCornerShape(5.dp),
        )
    }
}

/**
 * La fila que aparece al final del Inicio mientras se pide la página
 * siguiente del catálogo. Es más corta que [HomeSkeleton] para no tapar las
 * estanterías que ya están en pantalla.
 */
@Composable
fun HomeFeedMoreSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .shimmerWhileWorking(durationMs = 1300, baseAlpha = 1f),
    ) {
        SkeletonBlock(
            modifier = Modifier
                .padding(top = 20.dp, bottom = 12.dp)
                .width(148.dp)
                .height(20.dp),
            shape = RoundedCornerShape(6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                SquareCardSkeleton()
            }
        }
    }
}

/** Un bloque de la plantilla. */
@Composable
private fun SkeletonBlock(
    modifier: Modifier,
    shape: Shape,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}
