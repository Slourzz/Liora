package com.liora.android.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistCoverStore
import java.util.UUID
import kotlinx.coroutines.launch

/**
 * Editor de una playlist: nombre y portada.
 *
 * La foto elegida se copia a la carpeta privada en cuanto se selecciona. Si se
 * cancela el editor se borra esa copia temporal; si se guarda, el ViewModel se
 * encarga de retirar la portada anterior.
 */
@Composable
fun PlaylistEditorDialog(
    playlist: LioraPlaylist?,
    onDismiss: () -> Unit,
    onSave: (id: String, title: String, coverPath: String?, description: String, privacyStatus: String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlistId = remember(playlist?.id) { playlist?.id ?: UUID.randomUUID().toString() }
    val originalCover = remember(playlist?.id, playlist?.coverPath) { playlist?.coverPath }
    var title by remember(playlist?.id) { mutableStateOf(playlist?.title.orEmpty()) }
    var coverPath by remember(playlist?.id, playlist?.coverPath) {
        mutableStateOf(playlist?.coverPath)
    }
    var description by remember(playlist?.id, playlist?.description) {
        mutableStateOf(playlist?.description.orEmpty())
    }
    var privacyStatus by remember(playlist?.id, playlist?.privacyStatus) {
        mutableStateOf(playlist?.privacyStatus ?: "PRIVATE")
    }
    var importing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            val imported = PlaylistCoverStore.import(context, uri, playlistId)
            if (imported != null) {
                if (coverPath != null && coverPath != originalCover) {
                    PlaylistCoverStore.delete(coverPath)
                }
                coverPath = imported
            }
            importing = false
        }
    }

    fun cancel() {
        if (coverPath != null && coverPath != originalCover) {
            PlaylistCoverStore.delete(coverPath)
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = ::cancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (playlist == null) "Nueva playlist" else "Editar playlist",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .size(142.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { if (!importing) picker.launch("image/*") },
                    contentAlignment = Alignment.Center,
                ) {
                    SmartArtwork(
                        source = coverPath,
                        maxSizePx = 512,
                        iconSize = 40.dp,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(20.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(34.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (importing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Elegir portada",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = { picker.launch("image/*") },
                        enabled = !importing,
                    ) {
                        Text(if (coverPath == null) "Elegir portada" else "Cambiar portada")
                    }
                    if (coverPath != null) {
                        TextButton(onClick = { coverPath = null }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Quitar")
                        }
                    }
                }

                Text(
                    "La portada personalizada se guarda en Liora; YouTube Music conserva su propia portada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text("Nombre") },
                    placeholder = { Text("Mi playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(500) },
                    label = { Text("Descripción (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 3,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Visibilidad en YouTube Music",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf("PRIVATE" to "Privada", "UNLISTED" to "Oculta", "PUBLIC" to "Pública").forEach { (value, label) ->
                        FilterChip(
                            selected = privacyStatus == value,
                            onClick = { privacyStatus = value },
                            label = { Text(label) },
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onDelete != null) {
                        TextButton(
                            onClick = {
                                if (coverPath != null && coverPath != originalCover) {
                                    PlaylistCoverStore.delete(coverPath)
                                }
                                onDelete()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Eliminar")
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = ::cancel) { Text("Cancelar") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(playlistId, title.trim(), coverPath, description.trim(), privacyStatus) },
                        enabled = title.isNotBlank() && !importing,
                    ) {
                        Text("Guardar")
                    }
                }
            }
        }
    }
}
