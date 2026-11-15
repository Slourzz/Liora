package com.liora.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import com.liora.android.R
import androidx.compose.ui.unit.dp
import com.liora.android.extensions.session.GoogleAccountSession
import com.liora.android.extensions.session.YoutubeSession

@Composable
fun YoutubeAccountsSettings(
    accounts: List<GoogleAccountSession>,
    activeSession: YoutubeSession?,
    busy: Boolean,
    onAddAccount: () -> Unit,
    onSelectProfile: (accountId: String, profileId: String) -> Unit,
    onRefreshProfiles: (accountId: String) -> Unit,
    onManageChannels: (accountId: String) -> Unit,
    onRemoveAccount: (accountId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<GoogleAccountSession?>(null) }
    val activeAccount = accounts.firstOrNull { it.accountId == activeSession?.accountId }
    val activeProfile = activeAccount?.profiles?.firstOrNull { it.profileId == activeAccount.activeProfileId }
    val activeLabel = listOfNotNull(
        activeSession?.name?.takeIf(String::isNotBlank),
        activeSession?.email?.takeIf(String::isNotBlank),
        activeProfile?.name?.takeIf(String::isNotBlank),
    ).distinct().joinToString(" · ").ifBlank { "Sin cuenta conectada" }

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(
            "YouTube Music",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                ListItem(
                    headlineContent = {
                        Text(
                            activeAccount?.name?.ifBlank { "Cuenta de YouTube Music" } ?: "Conectar cuenta",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        Text(activeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.solar_user_circle_bold),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    trailingContent = {
                        TextButton(onClick = { showPicker = true }, enabled = !busy && accounts.isNotEmpty()) {
                            Text("Cambiar")
                            Icon(Icons.Rounded.ExpandMore, contentDescription = null)
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onAddAccount, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("Añadir cuenta", modifier = Modifier.padding(start = 5.dp))
                    }
                    OutlinedButton(
                        onClick = { activeAccount?.let { removeTarget = it } },
                        enabled = !busy && activeAccount != null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null)
                        Text("Cerrar sesión", modifier = Modifier.padding(start = 5.dp))
                    }
                }
                if (activeAccount != null) {
                    TextButton(
                        onClick = { onManageChannels(activeAccount.accountId) },
                        enabled = !busy,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text("Cambiar canal") }
                }
            }
        }
        Text(
            "Las cuentas se guardan en este dispositivo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 6.dp),
        )
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Cambiar cuenta") },
            text = {
                Column {
                    accounts.forEachIndexed { index, account ->
                        val profile = account.profiles.firstOrNull { it.profileId == account.activeProfileId }
                            ?: account.profiles.firstOrNull()
                        val selected = account.accountId == activeSession?.accountId
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    showPicker = false
                                    if (profile != null) onSelectProfile(account.accountId, profile.profileId)
                                    else onManageChannels(account.accountId)
                                }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = {
                                    showPicker = false
                                    if (profile != null) onSelectProfile(account.accountId, profile.profileId)
                                    else onManageChannels(account.accountId)
                                },
                                enabled = !busy,
                            )
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(account.name.ifBlank { "Cuenta de Google" },
                                    style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(account.email.takeIf(String::isNotBlank), profile?.name)
                                        .joinToString(" · ").ifBlank { "Elegir canal al abrir" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (index < accounts.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPicker = false; onAddAccount() }, enabled = !busy) { Text("Añadir") } },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancelar") } },
        )
    }

    removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("Cerrar sesión") },
            text = {
                Text("Se quitará ${target.name.ifBlank { target.email.ifBlank { "esta cuenta" } }} de Liora. Las demás cuentas guardadas no se modificarán.")
            },
            confirmButton = {
                TextButton(onClick = { onRemoveAccount(target.accountId); removeTarget = null }, enabled = !busy) {
                    Text("Cerrar sesión")
                }
            },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Cancelar") } },
        )
    }
}
