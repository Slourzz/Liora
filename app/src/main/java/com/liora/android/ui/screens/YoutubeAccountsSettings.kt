package com.liora.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.extensions.session.GoogleAccountSession
import com.liora.android.extensions.session.YoutubeSession
import com.liora.android.ui.components.LioraIcons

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
    themesEnabled: Boolean = false,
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

    val scheme = MaterialTheme.colorScheme

    if (themesEnabled) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = "YouTube Music",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.primary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Tarjeta 1: Cuenta activa + selector rápido
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                topStart = 24.dp,
                                topEnd = 24.dp,
                                bottomStart = 6.dp,
                                bottomEnd = 6.dp,
                            ),
                        )
                        .background(scheme.surfaceContainerHigh)
                        .clickable(enabled = !busy && accounts.isNotEmpty()) { showPicker = true }
                        .defaultMinSize(minHeight = 72.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (activeAccount != null) scheme.primaryContainer else scheme.secondaryContainer,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LioraIcons.Default.AccountCircle,
                            contentDescription = null,
                            tint = if (activeAccount != null) {
                                scheme.onPrimaryContainer
                            } else {
                                scheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = activeAccount?.name?.ifBlank { "Cuenta de YouTube Music" } ?: "Conectar cuenta",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = activeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (accounts.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(scheme.secondaryContainer)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Cambiar",
                                color = scheme.onSecondaryContainer,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = LioraIcons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = scheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // Tarjeta 2 (opcional): Cambiar canal / perfil de marca
                if (activeAccount != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(scheme.surfaceContainerHigh)
                            .clickable(enabled = !busy) { onManageChannels(activeAccount.accountId) }
                            .defaultMinSize(minHeight = 66.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(scheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.SwitchAccount,
                                contentDescription = null,
                                tint = scheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "Cambiar canal",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = scheme.onSurface,
                            )
                            Text(
                                text = "Elige el canal o perfil activo de esta cuenta",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Icon(
                            imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }

                // Tarjeta 3: Acciones tipo píldora (Añadir cuenta / Cerrar sesión)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                topStart = 6.dp,
                                topEnd = 6.dp,
                                bottomStart = 24.dp,
                                bottomEnd = 24.dp,
                            ),
                        )
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = onAddAccount,
                        enabled = !busy,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = LioraIcons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Añadir cuenta",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = { activeAccount?.let { removeTarget = it } },
                        enabled = !busy && activeAccount != null,
                        shape = CircleShape,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (activeAccount != null && !busy) {
                                scheme.outlineVariant
                            } else {
                                scheme.outlineVariant.copy(alpha = 0.45f)
                            },
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = LioraIcons.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Cerrar sesión",
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Text(
                text = "Las cuentas se guardan en este dispositivo.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp),
            )
        }
    } else {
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
                                imageVector = LioraIcons.Default.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        trailingContent = {
                            TextButton(onClick = { showPicker = true }, enabled = !busy && accounts.isNotEmpty()) {
                                Text("Cambiar")
                                Icon(LioraIcons.Rounded.ExpandMore, contentDescription = null)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = onAddAccount, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Icon(LioraIcons.Rounded.Add, contentDescription = null)
                            Text("Añadir cuenta", modifier = Modifier.padding(start = 5.dp))
                        }
                        OutlinedButton(
                            onClick = { activeAccount?.let { removeTarget = it } },
                            enabled = !busy && activeAccount != null,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(LioraIcons.Rounded.Logout, contentDescription = null)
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
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = scheme.surfaceContainerHigh,
            title = { Text("Cambiar cuenta") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(if (themesEnabled) 4.dp else 0.dp)) {
                    accounts.forEachIndexed { index, account ->
                        val profile = account.profiles.firstOrNull { it.profileId == account.activeProfileId }
                            ?: account.profiles.firstOrNull()
                        val selected = account.accountId == activeSession?.accountId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .then(
                                    if (themesEnabled && selected) {
                                        Modifier.background(scheme.secondaryContainer)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(enabled = !busy) {
                                    showPicker = false
                                    if (profile != null) onSelectProfile(account.accountId, profile.profileId)
                                    else onManageChannels(account.accountId)
                                }
                                .padding(horizontal = if (themesEnabled) 8.dp else 0.dp, vertical = 5.dp),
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
                                Text(
                                    account.name.ifBlank { "Cuenta de Google" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (themesEnabled && selected) {
                                        scheme.onSecondaryContainer
                                    } else {
                                        scheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    listOfNotNull(account.email.takeIf(String::isNotBlank), profile?.name)
                                        .joinToString(" · ").ifBlank { "Elegir canal al abrir" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (themesEnabled && selected) {
                                        scheme.onSecondaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        scheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (!themesEnabled && index < accounts.lastIndex) {
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPicker = false; onAddAccount() },
                    enabled = !busy,
                ) { Text("Añadir") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancelar") } },
        )
    }

    removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = scheme.surfaceContainerHigh,
            title = { Text("Cerrar sesión") },
            text = {
                Text(
                    "Se quitará ${target.name.ifBlank { target.email.ifBlank { "esta cuenta" } }} de Liora. Las demás cuentas guardadas no se modificarán.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onRemoveAccount(target.accountId); removeTarget = null },
                    enabled = !busy,
                ) {
                    Text(
                        text = "Cerrar sesión",
                        color = if (themesEnabled) scheme.error else scheme.primary,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Cancelar") } },
        )
    }
}