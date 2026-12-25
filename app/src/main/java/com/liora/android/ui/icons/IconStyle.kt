package com.liora.android.ui.icons

import android.content.ComponentName
import android.content.Context
import androidx.annotation.DrawableRes
import com.liora.android.ui.components.LioraIcons

/**
 * Estilos de icono disponibles para el launcher.
 *
 * Cada entrada se corresponde con un `<activity-alias>` declarado en el
 * AndroidManifest: el alias habilitado es el que el launcher muestra como
 * icono de la aplicación, así que cambiar de estilo es simplemente habilitar
 * un alias y deshabilitar el resto (ver [LauncherIconManager]).
 */
enum class IconStyle(
    val alias: String,
    val label: String,
    val description: String,
    @param:DrawableRes val preview: Int,
) {
    Monochromatic(
        alias = "Monochromatic",
        label = "Monocromático",
        description = "Mantén presionado para alternar estilo",
        preview = LioraIcons.Res.StyleMonochromatic,
    ),
    Glass(
        alias = "Glass",
        label = "Frosted",
        description = "El degradado de cristal congelado",
        preview = LioraIcons.Res.StyleGlass,
    ),
    Outline(
        alias = "Outline",
        label = "Contorneado",
        description = "Trazo grueso minimalista",
        preview = LioraIcons.Res.StyleOutline,
    ),
    White(
        alias = "White",
        label = "Glaciar",
        description = "Nota azul noche sobre hielo",
        preview = LioraIcons.Res.StyleWhite,
    ),
    Softblue(
        alias = "Softblue",
        label = "SoftBlue",
        description = "Nota plana sobre azul suave",
        preview = LioraIcons.Res.StyleSoftblue,
    ),
    Predeterminado(
        alias = "Predeterminado",
        label = "Predeterminado",
        description = "Icono oficial de Liora (estándar)",
        preview = LioraIcons.Res.StylePredeterminado,
    );

    /** Componente del alias tal y como aparece en el manifiesto. */
    fun componentName(context: Context): ComponentName =
        ComponentName(context.packageName, "${context.packageName}.icon.$alias")
}
