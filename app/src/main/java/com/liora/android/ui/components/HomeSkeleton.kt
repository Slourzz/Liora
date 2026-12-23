package com.liora.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.ui.launch.launchMarkTarget
import com.liora.android.ui.launch.launchRise
import java.util.Calendar

private data class HomeSkeletonPalette(
    val background: Color,
    val primaryText: Color,
    val blockFill: Color,
    val hairlineBorder: Color,
    val divider: Color,
)

@Composable
private fun rememberHomeSkeletonPalette(): HomeSkeletonPalette {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    return remember(isDark, scheme) {
        if (isDark) {
            HomeSkeletonPalette(
                background = Color(0xFF000000),
                primaryText = Color.White,
                blockFill = Color(0xFF161618),
                hairlineBorder = Color.White.copy(alpha = 0.08f),
                divider = Color.White.copy(alpha = 0.08f),
            )
        } else {
            HomeSkeletonPalette(
                background = scheme.background,
                primaryText = scheme.onBackground,
                blockFill = scheme.surfaceContainerHighest,
                hairlineBorder = Color.Black.copy(alpha = 0.07f),
                divider = Color.Black.copy(alpha = 0.08f),
            )
        }
    }
}

private val HomeTopBarRise = 16.dp

private fun skeletonGreetingForHour(hour: Int): String = when (hour) {
    in 5..11 -> "Buenos días"
    in 12..18 -> "Buenas tardes"
    else -> "Buenas noches"
}

/**
 * La plantilla de carga del Inicio.
 *
 * Conserva el saludo, la fila de recomendaciones, las escuchas recientes y las
 * estanterías cuadradas y de vídeo mientras llegan las portadas.
 */
@Composable
fun HomeSkeleton(
    modifier: Modifier = Modifier,
    /** La plantilla tapa la barra de arriba cuando sustituye toda la página. */
    includeTopBar: Boolean = false,
    /** Compatibilidad con llamadas anteriores; el saludo se pinta siempre. */
    recentTitle: String = "Para ti",
    /** Compatibilidad con llamadas anteriores que todavía habiliten un saludo. */
    includeGreeting: Boolean = false,
) {
    val palette = rememberHomeSkeletonPalette()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        if (includeTopBar || includeGreeting) {
            TopBarSkeleton(palette = palette)
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .shimmerWhileWorking(durationMs = 1300, baseAlpha = 1f),
            userScrollEnabled = false,
        ) {
            item {
                SectionHeaderSkeleton(
                    width = 216.dp,
                    topPadding = 12.dp,
                    palette = palette,
                    modifier = Modifier.launchRise(order = 1),
                )
            }
            item { RecommendationShelfSkeleton(palette = palette, modifier = Modifier.launchRise(order = 1)) }
            item {
                SectionHeaderSkeleton(
                    width = 224.dp,
                    palette = palette,
                    modifier = Modifier.launchRise(order = 2),
                )
            }
            item { RecentRowsSkeleton(palette = palette, modifier = Modifier.launchRise(order = 2)) }
            item {
                SectionHeaderSkeleton(
                    width = 178.dp,
                    palette = palette,
                    modifier = Modifier.launchRise(order = 3),
                )
            }
            item { SquareShelfSkeleton(palette = palette, modifier = Modifier.launchRise(order = 3)) }
            item {
                SectionHeaderSkeleton(
                    width = 156.dp,
                    palette = palette,
                    modifier = Modifier.launchRise(order = 4),
                )
            }
            item { VideoShelfSkeleton(palette = palette, modifier = Modifier.launchRise(order = 4)) }
        }
    }
}

/** Cabecera de Inicio: el logotipo de Liora y el saludo del momento. */
@Composable
private fun TopBarSkeleton(palette: HomeSkeletonPalette) {
    val greeting = remember {
        skeletonGreetingForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 68.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_notification_liora),
            contentDescription = null,
            tint = palette.primaryText,
            modifier = Modifier
                .size(26.dp)
                .launchMarkTarget(),
        )
        Text(
            text = greeting,
            color = palette.primaryText,
            fontSize = 27.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.launchRise(order = 0, distance = HomeTopBarRise),
        )
    }
}

/** El hueco del título de una sección. */
@Composable
private fun SectionHeaderSkeleton(
    width: Dp,
    palette: HomeSkeletonPalette,
    topPadding: Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    SkeletonBlock(
        modifier = modifier
            .padding(start = 20.dp, end = 20.dp, top = topPadding, bottom = 10.dp)
            .width(width)
            .height(20.dp),
        shape = RoundedCornerShape(6.dp),
        palette = palette,
    )
}

/** La fila de recomendaciones: tarjetas hero verticales (248 × 316 dp). */
@Composable
private fun RecommendationShelfSkeleton(palette: HomeSkeletonPalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(2) {
            SkeletonBlock(
                modifier = Modifier
                    .width(248.dp)
                    .height(316.dp),
                shape = RoundedCornerShape(14.dp),
                palette = palette,
                bordered = true,
            )
        }
    }
}

/** Las escuchas recientes, paginadas con asomo de la siguiente columna. */
@Composable
private fun RecentRowsSkeleton(palette: HomeSkeletonPalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RecentHistoryColumnSkeleton(
            palette = palette,
            modifier = Modifier.fillMaxWidth(0.86f),
        )
        RecentHistoryColumnSkeleton(
            palette = palette,
            modifier = Modifier.width(260.dp),
        )
    }
}

@Composable
private fun RecentHistoryColumnSkeleton(
    palette: HomeSkeletonPalette,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        repeat(4) { index ->
            val isVideoRow = index == 2
            val thumbWidth = if (isVideoRow) 92.dp else 52.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBlock(
                    modifier = Modifier
                        .width(thumbWidth)
                        .height(52.dp),
                    shape = RoundedCornerShape(8.dp),
                    palette = palette,
                    bordered = true,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 13.dp, end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SkeletonBlock(
                        modifier = Modifier
                            .fillMaxWidth(if (isVideoRow) 0.72f else 0.56f)
                            .height(12.dp),
                        shape = RoundedCornerShape(5.dp),
                        palette = palette,
                    )
                    SkeletonBlock(
                        modifier = Modifier
                            .fillMaxWidth(0.36f)
                            .height(10.dp),
                        shape = RoundedCornerShape(5.dp),
                        palette = palette,
                    )
                }
                SkeletonBlock(
                    modifier = Modifier.size(18.dp),
                    shape = CircleShape,
                    palette = palette,
                )
            }
            if (index < 3) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 4.dp + thumbWidth + 13.dp, end = 4.dp),
                    thickness = 0.5.dp,
                    color = palette.divider,
                )
            }
        }
    }
}

/** Una estantería de portadas cuadradas (160 × 160 dp), como "Álbumes y sencillos". */
@Composable
private fun SquareShelfSkeleton(palette: HomeSkeletonPalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(3) {
            Column(
                modifier = Modifier
                    .width(160.dp)
                    .padding(bottom = 4.dp),
            ) {
                SkeletonBlock(
                    modifier = Modifier.size(160.dp),
                    shape = RoundedCornerShape(11.dp),
                    palette = palette,
                    bordered = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                SkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .height(12.dp),
                    shape = RoundedCornerShape(5.dp),
                    palette = palette,
                )
                Spacer(modifier = Modifier.height(5.dp))
                SkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.52f)
                        .height(10.dp),
                    shape = RoundedCornerShape(5.dp),
                    palette = palette,
                )
            }
        }
    }
}

/** La estantería de vídeos musicales, con miniaturas panorámicas (256 × 144 dp). */
@Composable
private fun VideoShelfSkeleton(palette: HomeSkeletonPalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(2) {
            Column(
                modifier = Modifier
                    .width(256.dp)
                    .padding(bottom = 4.dp),
            ) {
                SkeletonBlock(
                    modifier = Modifier
                        .width(256.dp)
                        .height(144.dp),
                    shape = RoundedCornerShape(12.dp),
                    palette = palette,
                    bordered = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                SkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(12.dp),
                    shape = RoundedCornerShape(5.dp),
                    palette = palette,
                )
                Spacer(modifier = Modifier.height(5.dp))
                SkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.46f)
                        .height(10.dp),
                    shape = RoundedCornerShape(5.dp),
                    palette = palette,
                )
            }
        }
    }
}

/**
 * La fila que aparece al final del Inicio mientras se pide la página
 * siguiente del catálogo. Es más corta que [HomeSkeleton] para no tapar las
 * estanterías que ya están en pantalla.
 */
@Composable
fun HomeFeedMoreSkeleton(modifier: Modifier = Modifier) {
    val palette = rememberHomeSkeletonPalette()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp)
            .shimmerWhileWorking(durationMs = 1300, baseAlpha = 1f),
    ) {
        SkeletonBlock(
            modifier = Modifier
                .padding(top = 22.dp, bottom = 10.dp)
                .width(156.dp)
                .height(20.dp),
            shape = RoundedCornerShape(6.dp),
            palette = palette,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                Column(
                    modifier = Modifier
                        .width(160.dp)
                        .padding(bottom = 4.dp),
                ) {
                    SkeletonBlock(
                        modifier = Modifier.size(160.dp),
                        shape = RoundedCornerShape(11.dp),
                        palette = palette,
                        bordered = true,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SkeletonBlock(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .height(12.dp),
                        shape = RoundedCornerShape(5.dp),
                        palette = palette,
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    SkeletonBlock(
                        modifier = Modifier
                            .fillMaxWidth(0.50f)
                            .height(10.dp),
                        shape = RoundedCornerShape(5.dp),
                        palette = palette,
                    )
                }
            }
        }
    }
}

/** Un bloque de la plantilla. */
@Composable
private fun SkeletonBlock(
    modifier: Modifier,
    shape: Shape,
    palette: HomeSkeletonPalette,
    bordered: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.blockFill)
            .then(
                if (bordered) {
                    Modifier.border(0.5.dp, palette.hairlineBorder, shape)
                } else {
                    Modifier
                },
            ),
    )
}