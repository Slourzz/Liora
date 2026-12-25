package com.liora.android.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lleva la cuenta de las portadas que el Inicio está cargando.
 *
 * Cada tarjeta registra su portada al empezar y la marca al terminar, tanto
 * si la imagen llegó como si falló. Así la plantilla de carga puede quedarse
 * hasta que no quede ninguna portada pendiente en pantalla.
 *
 * Solo cuenta las tarjetas que Compose ha creado: las estanterías lejanas se
 * cargan cuando el usuario se acerca a ellas.
 */
@Stable
class HomeArtworkTracker {

    /** Cada portada pendiente, con `true` cuando ya terminó. */
    private val pending = mutableStateMapOf<String, Boolean>()

    /** Si alguna tarjeta ha llegado a registrar su portada. */
    private var started by mutableStateOf(false)

    val hasStarted: Boolean get() = started

    fun register(key: String) {
        if (!started) started = true
        if (!pending.containsKey(key)) pending[key] = false
    }

    fun complete(key: String) {
        if (pending[key] == false) pending[key] = true
    }

    /** Verdadero cuando ninguna portada registrada sigue esperando. */
    val settled: Boolean
        get() = pending.values.all { it }
}

/**
 * El contador de portadas del Inicio. Fuera de él vale `null` y las tarjetas
 * no avisan a nadie: solo el Inicio espera a que se pinten sus carátulas.
 */
val LocalHomeArtworkTracker = staticCompositionLocalOf<HomeArtworkTracker?> { null }
