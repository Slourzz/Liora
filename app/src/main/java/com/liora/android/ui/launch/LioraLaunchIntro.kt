package com.liora.android.ui.launch

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.pow

/**
 * La intro de arranque de Liora.
 *
 * Al abrir la app en frío, la nota negra de Liora aparece en el centro (en el
 * mismo sitio y tamaño que el icono del splash del sistema), espera a que
 * Inicio tenga su esqueleto listo y vuela hasta el logo del saludo, donde el
 * logo real toma el relevo en el mismo fotograma.
 *
 * Todo el movimiento se lee en la fase de dibujo (`graphicsLayer` y `Canvas`)
 * para no recomponer durante el vuelo. La silueta es exactamente la misma que
 * la de [com.liora.android.ui.components.LioraLogoIcon].
 */

/** Una sola intro por proceso: al girar la pantalla no se repite. */
object LioraLaunchGate {
    private var claimed = false
    private val introDone = MutableStateFlow(false)

    /** Devuelve `true` la primera vez que se llama en este proceso. */
    fun claim(): Boolean {
        if (claimed) {
            // Otra actividad (por ejemplo tras girar): no hay intro nueva y
            // nada debe seguir esperando a la anterior.
            introDone.value = true
            return false
        }
        claimed = true
        return true
    }

    /** Esta apertura no reproduce la intro: el trabajo pesado puede seguir. */
    fun skip() {
        introDone.value = true
    }

    /** La intro terminó (o nunca se reprodujo). */
    fun finish() {
        introDone.value = true
    }

    /**
     * Suspende el trabajo pesado de arranque (extensiones, token de
     * YouTube...) hasta que la nota aterriza, para que la animación tenga el
     * hilo principal para ella sola.
     */
    suspend fun awaitIntro(timeoutMillis: Long = 10_000L) {
        withTimeoutOrNull(timeoutMillis) { introDone.first { it } }
    }
}

private const val CanonicalSize = 100f
private const val FlightMillis = 900

// El esqueleto: cada pieza sube un poco después de la de arriba.
private const val RiseDelayMillis = 80
private const val RiseMillis = 620
private const val RiseStaggerMillis = 55
private const val RiseOrders = 5
private const val RiseTotalMillis = RiseMillis + (RiseOrders - 1) * RiseStaggerMillis
private val RiseEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val RiseDistance = 56.dp

// El contenido real de Inicio aparece fila a fila, de arriba hacia abajo, al
// aterrizar.
private const val FeedRevealMillis = 520
private const val FeedRevealStaggerMillis = 60
private const val FeedRevealMaxSteps = 12
private const val FeedRevealTotalMillis = FeedRevealMillis + FeedRevealMaxSteps * FeedRevealStaggerMillis
private val FeedRevealEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val FeedRevealDistance = 20.dp

// El esqueleto se queda debajo mientras el contenido entra y se desvanece
// cuando las primeras filas ya están visibles, para que no haya un destello
// a página vacía en el relevo.
private const val SkeletonFadeDelayMillis = 40
private const val SkeletonFadeMillis = 380

// La intro espera hasta que Inicio tiene datos y portadas listas (o hasta este
// tope) para que el contenido aparezca justo al aterrizar.
private const val EssentialsTimeoutMillis = 8_000L
private const val SettleLimitMillis = 1_000L

private val MoveEasing = CubicBezierEasing(0.55f, 0f, 0.1f, 1f)
private val ScaleEasing = CubicBezierEasing(0.45f, 0f, 0.1f, 1f)

// El icono adaptativo del splash se dibuja sobre un lienzo de ~108-116 dp;
// empezar con el mismo tamaño evita un salto al desaparecer el splash.
private val StartSize = 116.dp

@Stable
class LioraLaunchIntroState internal constructor(
    val plays: Boolean,
    private val scope: CoroutineScope,
) {
    internal val flight = Animatable(if (plays) 0f else 1f)
    internal val exit = Animatable(0f)
    internal val rise = Animatable(if (plays) 0f else 1f)
    internal val feedReveal = Animatable(0f)
    internal val skeletonFade = Animatable(if (plays) 0f else 1f)

    /** Posición del logo real de Inicio en coordenadas de la raíz. */
    internal var markBounds by mutableStateOf<Rect?>(null)

    /** El Inicio real (no su esqueleto) se compuso al menos una vez. */
    internal var homeComposed by mutableStateOf(false)

    /** El logo volador ya llegó: el logo real puede mostrarse. */
    internal var landed by mutableStateOf(!plays)

    /** Inicio ya tiene sus datos y portadas listas para mostrarse. */
    internal var homeReady by mutableStateOf(!plays)

    /** La intro terminó y el overlay puede retirarse. */
    var done by mutableStateOf(!plays)
        internal set

    internal var feedRevealStarted = false
    internal var feedRevealDone by mutableStateOf(!plays)
        internal set
    internal var skeletonGone by mutableStateOf(!plays)
        internal set

    internal fun riseAt(order: Int): Float {
        val millis = rise.value * RiseTotalMillis - order * RiseStaggerMillis
        return RiseEasing.transform((millis / RiseMillis).coerceIn(0f, 1f))
    }

    internal fun feedRevealAt(order: Int): Float {
        val step = order.coerceIn(0, FeedRevealMaxSteps)
        val millis = feedReveal.value * FeedRevealTotalMillis - step * FeedRevealStaggerMillis
        return FeedRevealEasing.transform((millis / FeedRevealMillis).coerceIn(0f, 1f))
    }

    /** Inicio avisa de que su contenido ya está listo; la nota puede aterrizar. */
    internal fun markHomeReady() {
        if (plays) homeReady = true
    }

    /**
     * Revela las filas del Inicio después de aterrizar. Vive en el scope de la
     * raíz para sobrevivir a cambios de pestaña o de estado de carga.
     */
    fun playFeedReveal() {
        if (!plays || feedRevealStarted) return
        feedRevealStarted = true
        scope.launch {
            coroutineScope {
                launch {
                    skeletonFade.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = SkeletonFadeMillis,
                            delayMillis = SkeletonFadeDelayMillis,
                            easing = FeedRevealEasing,
                        ),
                    )
                    skeletonGone = true
                }
                launch {
                    feedReveal.animateTo(1f, tween(FeedRevealTotalMillis, easing = LinearEasing))
                    feedRevealDone = true
                }
            }
        }
    }
}

val LocalLaunchIntro = staticCompositionLocalOf<LioraLaunchIntroState?> { null }

@Composable
fun rememberLioraLaunchIntroState(plays: Boolean): LioraLaunchIntroState {
    val scope = rememberCoroutineScope()
    return remember { LioraLaunchIntroState(plays, scope) }
}

/**
 * Marca el logo de Inicio como destino del vuelo.
 *
 * Mientras la intro está activa, el logo real queda invisible y solo reporta
 * su posición. Al aterrizar, aparece en el mismo fotograma en que el logo
 * volador se retira.
 */
@Composable
fun Modifier.launchMarkTarget(): Modifier {
    val state = LocalLaunchIntro.current
    if (state == null || !state.plays || state.done) return this
    return this
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInRoot()
            if (state.markBounds != bounds) state.markBounds = bounds
        }
        .graphicsLayer { alpha = if (state.landed) 1f else 0f }
}

/**
 * Una pieza del esqueleto que sube y aparece escalonada durante la intro.
 * Se lee solo en la fase de dibujo para no recomponer durante el vuelo.
 */
@Composable
fun Modifier.launchRise(order: Int, distance: Dp = RiseDistance): Modifier {
    val state = LocalLaunchIntro.current
    if (state == null || !state.plays || state.done) return this
    return graphicsLayer {
        val e = state.riseAt(order)
        alpha = e
        translationY = (1f - e) * distance.toPx()
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/**
 * Una fila del Inicio que aparece y sube escalonada justo después de
 * aterrizar. El overlay del logo ya se retiró; aquí solo queda el contenido.
 */
@Composable
fun Modifier.feedReveal(order: Int): Modifier {
    val state = LocalLaunchIntro.current
    if (state == null || !state.plays || state.feedRevealDone) return this
    return graphicsLayer {
        val e = state.feedRevealAt(order)
        alpha = e
        translationY = (1f - e) * FeedRevealDistance.toPx()
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/**
 * Desvanece el esqueleto cuando el contenido real ya está entrando. Se lee en
 * la fase de dibujo para no recomponer durante el relevo.
 */
@Composable
fun Modifier.launchSkeletonFade(): Modifier {
    val state = LocalLaunchIntro.current
    if (state == null || !state.plays) return this
    return graphicsLayer {
        alpha = 1f - state.skeletonFade.value
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/** El Inicio real avisa una vez que se compuso; el logo no despega antes. */
@Composable
fun ReportLaunchHomeComposed() {
    val state = LocalLaunchIntro.current ?: return
    if (state.done || state.homeComposed) return
    LaunchedEffect(state) { state.homeComposed = true }
}

@Composable
fun LioraLaunchIntroOverlay(
    state: LioraLaunchIntroState,
    essentialsReady: Boolean,
) {
    if (state.done) return

    val ready by rememberUpdatedState(essentialsReady)
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val scrim = if (dark) Color.Black else scheme.background

    LaunchedEffect(state) {
        // El logo espera quieto a que el Inicio esté compuesto, su contenido
        // cargado, el logo medido y el reproductor conectado; el tope evita que
        // la intro se cuelgue.
        withTimeoutOrNull(EssentialsTimeoutMillis) {
            snapshotFlow {
                ready && state.homeComposed && state.markBounds != null && state.homeReady
            }.first { it }
        }

        // Dos fotogramas para que el primer frame pesado de Inicio se pinte
        // con la nota todavía quieta.
        withFrameNanos { }
        withFrameNanos { }

        // Espera a que el hilo principal entregue fotogramas fluidos; si el
        // vuelo arranca en mitad de un tirón, se salta medio recorrido y
        // parece que la nota desaparece.
        val settleLimit = SystemClock.uptimeMillis() + SettleLimitMillis
        var lastFrame = withFrameNanos { it }
        var frames = 0
        var fastFrames = 0
        while (SystemClock.uptimeMillis() < settleLimit) {
            val now = withFrameNanos { it }
            val deltaMs = (now - lastFrame) / 1_000_000f
            lastFrame = now
            frames++
            if (frames >= 2 && deltaMs < 24f) fastFrames++ else fastFrames = 0
            if (fastFrames >= 2) break
        }
        val target = state.markBounds

        if (target != null) {
            coroutineScope {
                launch {
                    state.rise.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(RiseTotalMillis, RiseDelayMillis, LinearEasing),
                    )
                }
                state.flight.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(FlightMillis, easing = LinearEasing),
                )
                state.landed = true
            }
        } else {
            // Sin destino (por ejemplo, Inicio aún sin permiso): se desvanece.
            state.exit.animateTo(1f, tween(220, easing = LinearEasing))
        }
        state.done = true
        if (state.homeReady) state.playFeedReveal()
        LioraLaunchGate.finish()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // Mientras dura la intro no se puede tocar nada debajo.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        val density = LocalDensity.current
        val screenWidth = with(density) { maxWidth.toPx() }
        val screenHeight = with(density) { maxHeight.toPx() }
        val startPx = with(density) { StartSize.toPx() }
        val startUnit = startPx / CanonicalSize

        // Fondo que imita la superficie de Inicio y se disuelve durante el vuelo.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val backdrop =
                        (1f - smoothstep(0.12f, 0.72f, state.flight.value)) *
                            (1f - state.exit.value)
                    if (backdrop > 0.001f) {
                        drawRect(scrim.copy(alpha = backdrop))
                    }
                },
        )

        // Capa de tamaño fijo (no pantalla completa) para que el escalado use
        // un único búfer pequeño durante todo el vuelo.
        Box(
            modifier = Modifier
                .size(StartSize)
                .graphicsLayer {
                    val t = state.flight.value
                    val target = state.markBounds
                    val endUnit = if (target != null) {
                        minOf(target.width, target.height) / CanonicalSize
                    } else {
                        startUnit * 0.6f
                    }
                    val unit = startUnit * (endUnit / startUnit).pow(ScaleEasing.transform(t))
                    val startCenter = Offset(screenWidth / 2f, screenHeight / 2f)
                    val endCenter = target?.center ?: startCenter
                    val pivot = lerp(startCenter, endCenter, MoveEasing.transform(t))
                    val origin = pivot - Offset(CanonicalSize * unit / 2f, CanonicalSize * unit / 2f)

                    translationX = origin.x
                    translationY = origin.y
                    transformOrigin = TransformOrigin(0f, 0f)
                    val ratio = unit / startUnit
                    scaleX = ratio
                    scaleY = ratio
                    alpha = 1f - state.exit.value
                },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_notification_liora),
                contentDescription = null,
                tint = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color.White else Color.Black,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
