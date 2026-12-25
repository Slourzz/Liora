package com.liora.android.ui.lyrics.lyrics.lyra.animation

/**
 * Parámetros visuales base de Lyra.
 *
 * Estos valores replican los defaults de am-lyrics.
 *
 * Las medidas llamadas *Px representan unidades visuales equivalentes
 * a CSS px. El renderer será responsable de convertirlas correctamente
 * a unidades Compose según densidad.
 */
internal object LyraAnimationSpec {

    // ─────────────────────────────────────────────
    // Tipografía y layout
    // ─────────────────────────────────────────────

    const val BASE_FONT_SIZE_PX = 34f
    const val LINE_HEIGHT = 1.2f
    const val LINE_SPACING_PX = 25f

    const val INLINE_PADDING_PX = 0f
    const val SCROLL_PADDING_TOP_FRACTION = 0.12f


    // ─────────────────────────────────────────────
    // Scroll / reproducción
    // ─────────────────────────────────────────────

    /*
     * Ventana usada por el engine para anticipar
     * el desplazamiento hacia la siguiente línea.
     */
    const val SCROLL_MIN_LOOKAHEAD_MS = 350.0
    const val SCROLL_MAX_LOOKAHEAD_MS = 500.0

    /*
     * Diferencia de tiempo a partir de la cual
     * Lyra considera que hubo un seek real.
     */
    const val SEEK_THRESHOLD_MS = 500.0


    // ─────────────────────────────────────────────
    // Línea principal
    // ─────────────────────────────────────────────

    /*
     * AMLL: group.setLineTransformations usa 97 para las líneas que no
     * están activas mientras se reproduce; en pausa vuelven a 100.
     */
    const val INACTIVE_LINE_SCALE = 0.94f
    const val ACTIVE_LINE_SCALE = 1.0f

    const val TOUCH_SCALE = 0.96f

    /*
     * Spring de escala de AMLL: mass=2, damping=25, stiffness=100.
     * ζ = 25 / (2·√(mass·stiffness)) ≈ 0.884 y ω = √(stiffness/mass) = √50.
     * Compose usa masa implícita 1, así que stiffness equivalente = 50.
     */
    const val AMLL_SCALE_DAMPING_RATIO = 0.884f
    const val AMLL_SCALE_STIFFNESS = 68f


    // ─────────────────────────────────────────────
    // Opacidad de líneas
    // ─────────────────────────────────────────────

    /*
     * AMLL deja las líneas no activas en ~0.2 (capa dim). Las que ya
     * pasaron conservan ese mismo valor; las siguientes se atenúan algo más.
     */
    const val BASE_LINE_OPACITY = 0.28f

    const val DISTANCE_2_OPACITY = 0.36f
    const val DISTANCE_3_OPACITY = 0.28f
    const val DISTANCE_4_OPACITY = 0.20f

    /*
     * Spicy clásico (Exagerado) no usa la atenuación por distancia de AMLL:
     * todas las líneas del viewport quedan en 0.51 (aún no cantadas) o 0.497
     * (ya cantadas) y la línea activa en 1. Además no difumina las líneas
     * inactivas (`--BlurAmount: 0px`).
     */
    const val SPICY_NOT_SUNG_OPACITY = 0.51f
    const val SPICY_SUNG_OPACITY = 0.497f

    /*
     * `--gradient-alpha` y `--gradient-alpha-end` de Mixed.css: el barrido de
     * cada palabra/letra va de blanco 0.85 (luz) a blanco 0.5 (sombra).
     */
    const val SPICY_GRADIENT_BRIGHT_ALPHA = 0.85f
    const val SPICY_GRADIENT_DIM_ALPHA = 0.5f


    // ─────────────────────────────────────────────
    // Animaciones de línea
    // ─────────────────────────────────────────────

    /* .lyricLineWrapper { transition: opacity .4s ease, filter .4s ease } */
    const val LINE_FADE_DURATION_MS = 400

    const val TOUCH_SCALE_DURATION_MS = 120


    // ─────────────────────────────────────────────
    // Blur de líneas inactivas
    // ─────────────────────────────────────────────

    /*
     * AMLL calcula `1 + distancia` px de blur (×0.8 si el viewport mide
     * 1024 px o menos) y lo limita a 5 px en lyric-group.ts.
     */
    const val AMLL_BLUR_MAX_PX = 5f
    const val AMLL_BLUR_NARROW_FACTOR = 0.8f
    const val AMLL_BLUR_NARROW_MAX_WIDTH_DP = 1024f


    // ─────────────────────────────────────────────
    // Highlight / karaoke
    // ─────────────────────────────────────────────

    const val HIGHLIGHT_RADIUS_PX = 16f
    const val PROGRESSION_FEATHER_PX = 30f
    const val GLOW_RADIUS_PX = 5f

    // Movimiento vertical máximo del carácter activo.
    const val CHARACTER_RISE_PEAK_PX = -1.25f


    // ─────────────────────────────────────────────
    // Preparación de la siguiente línea
    // ─────────────────────────────────────────────

    /*
     * La siguiente línea comienza desenfocada
     * y se limpia progresivamente antes de entrar.
     */
    const val NEXT_LINE_UNBLUR_DURATION_MS = 2000.0

    const val NEXT_LINE_BASE_BLUR_EM = 0.02f


    // ─────────────────────────────────────────────
    // Background vocals
    // ─────────────────────────────────────────────

    const val BACKGROUND_VOCAL_SCALE = 0.90f
    const val BACKGROUND_VOCAL_FONT_SIZE = 0.65f

    const val BACKGROUND_VOCAL_SPACING_PX = 15f
    const val BACKGROUND_VOCAL_STACK_SHIFT_PX = 7.5f
    const val BACKGROUND_VOCAL_MAX_HEIGHT_EM = 8f

    const val BACKGROUND_VOCAL_EXIT_DURATION_MS = 450


    // ─────────────────────────────────────────────
    // Instrumentales / pausas
    // ─────────────────────────────────────────────

    /*
     * Gap mínimo para mostrar el estado instrumental.
     */
    const val INSTRUMENTAL_THRESHOLD_MS = 7000.0

    const val INSTRUMENTAL_HEIGHT_PX = 40f
    const val INSTRUMENTAL_SPACING_PX = 16f

    const val INSTRUMENTAL_ENTER_DURATION_MS = 400
    const val INSTRUMENTAL_COLLAPSE_DURATION_MS = 500
    const val INSTRUMENTAL_EXIT_DURATION_MS = 350

    const val INSTRUMENTAL_EXIT_SCALE = 0f


    // ─────────────────────────────────────────────
    // Compact
    // viewport < 520
    // ─────────────────────────────────────────────

    const val COMPACT_BREAKPOINT_PX = 520f

    const val COMPACT_FONT_SIZE_PX = 34f
    const val COMPACT_BACKGROUND_VOCAL_FONT_SIZE = 0.857f
    const val COMPACT_LINE_SPACING_PX = 17f

    const val COMPACT_SELECTED_POSITION = 0.18f


    // ─────────────────────────────────────────────
    // Wide
    // viewport >= 900
    // ─────────────────────────────────────────────

    const val WIDE_BREAKPOINT_PX = 900f

    const val WIDE_FONT_SIZE_PX = 48f
    const val WIDE_BACKGROUND_VOCAL_FONT_SIZE = 0.667f
    const val WIDE_LINE_SPACING_PX = 32f

    const val WIDE_SELECTED_POSITION = 0.20f

    // ─────────────────────────────────────────────
    // Apple Music tune (solo modo Normal)
    // ─────────────────────────────────────────────
    const val NORMAL_INACTIVE_LINE_SCALE = 0.94f
    const val NORMAL_PRE_ACTIVE_OPACITY = 0.58f
    const val NORMAL_DISTANCE_1_OPACITY = 0.45f
    const val NORMAL_DISTANCE_2_OPACITY = 0.36f
    const val NORMAL_DISTANCE_3_OPACITY = 0.28f
    const val NORMAL_DISTANCE_4_OPACITY = 0.20f
    const val NORMAL_BASE_LINE_OPACITY = 0.28f

    const val NORMAL_SCALE_STIFFNESS = 68f
    const val NORMAL_SCROLL_STIFFNESS = 190f
    const val NORMAL_SCROLL_DAMPING = 0.88f
    const val NORMAL_STAGGER_STEP_MS = 24L
}