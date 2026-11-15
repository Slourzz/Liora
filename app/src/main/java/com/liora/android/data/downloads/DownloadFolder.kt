package com.liora.android.data.downloads

import android.net.Uri
import android.provider.DocumentsContract

/**
 * Lo que Liora sabe de la carpeta elegida para las descargas.
 *
 * En almacenamiento principal se guarda la ruta relativa (por ejemplo
 * `Music/Artista/Álbum`) para poder publicar las canciones con MediaStore, que
 * es lo que hace que la biblioteca del teléfono las encuentre. En una tarjeta
 * SD o en otro proveedor de documentos se conserva el árbol SAF y se escribe
 * directamente allí.
 */
data class DownloadFolder(
    val uri: String? = null,
    val relativePath: String? = null,
    val label: String = "Elegir carpeta",
) {
    val isConfigured: Boolean get() = !uri.isNullOrBlank()

    companion object {
        fun fromUri(uri: Uri): DownloadFolder {
            val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
            val parts = docId?.split(':', limit = 2)
            val primary = parts?.firstOrNull().equals("primary", ignoreCase = true)
            val relative = if (primary) {
                parts?.getOrNull(1)?.trim('/')?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            return DownloadFolder(
                uri = uri.toString(),
                relativePath = relative,
                label = if (relative != null) {
                    "Android > " + relative.split('/').joinToString(" > ")
                } else {
                    "Carpeta elegida"
                },
            )
        }

        /** Texto de una carpeta ya guardada, sin volver a pedir el árbol SAF. */
        fun label(relativePath: String?, fallback: String?): String = when {
            !relativePath.isNullOrBlank() ->
                "Android > " + relativePath.split('/').joinToString(" > ")

            !fallback.isNullOrBlank() -> fallback
            else -> "Elegir carpeta"
        }
    }
}
