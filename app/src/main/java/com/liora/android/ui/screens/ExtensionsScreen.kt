
package com.liora.android.ui.screens

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.extensions.ExtensionsService
import com.liora.android.extensions.model.ExtensionManifest
import com.liora.android.extensions.model.ProviderType
import com.liora.android.extensions.model.RegistryExtension
import com.liora.android.extensions.repository.CatalogEntry
import com.liora.android.ui.components.GlassSwitch
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import com.liora.android.ui.components.LioraIcons

private val ModernCardShape = RoundedCornerShape(20.dp)

private fun pixelExtCardShape(isFirst: Boolean, isLast: Boolean): Shape = when {
    isFirst && isLast -> RoundedCornerShape(24.dp)
    isFirst -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    isLast -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}

/**
 * Pantalla de extensiones:
 * - Si [themesEnabled] está activo, usa el diseño Material You / Pixel Expressive.
 * - Si está apagado, usa el diseño oscuro refinado compatible con Liquid Glass y Haze.
 */
@Composable
fun ExtensionsScreen(
    service: ExtensionsService,
    onBack: () -> Unit,
    hazeState: HazeState,
    bottomPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    themesEnabled: Boolean = false,
    liquidGlass: Boolean = false,
    backdrop: PrismalGlassLayer? = null,
) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var repositories by remember { mutableStateOf(service.repositories()) }
    var catalog by remember { mutableStateOf<List<CatalogEntry>>(emptyList()) }
    var installed by remember { mutableStateOf(service.installedEntries()) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var configuring by remember { mutableStateOf<ExtensionManifest?>(null) }
    var settingsDialog by remember { mutableStateOf(false) }

    // Capa pasiva para GlassSwitch (evita recursión sobre el backdrop principal).
    val controlSurfaceColor = scheme.surfaceContainerHigh
    val controlBackdrop = rememberPrismalGlassLayer(
        captureScale = 0.10f,
        onDraw = remember(controlSurfaceColor) {
            { drawRect(controlSurfaceColor) }
        },
    )

    suspend fun refresh() {
        working = true
        runCatching {
            catalog = service.catalog()
            repositories = service.repositories()
            installed = service.installedEntries()
        }.onFailure { failure ->
            error = failure.message ?: "No se pudo consultar el catálogo"
        }
        working = false
    }

    val columnScrollState = rememberScrollState()
    LaunchedEffect(Unit) { refresh() }

    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (themesEnabled) {
                    Modifier.background(scheme.surfaceContainerLow)
                } else {
                    Modifier
                },
            ),
    ) {
        if (!themesEnabled && liquidGlass) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .prismalGlassLayer(controlBackdrop),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!themesEnabled && backdrop != null) {
                        Modifier.glassSource(
                            liquidGlass = liquidGlass,
                            backdrop = backdrop,
                            hazeState = hazeState,
                            scrollableState = columnScrollState,
                        )
                    } else {
                        Modifier
                    },
                )
                .verticalScroll(columnScrollState)
                .padding(
                    top = if (themesEnabled) 76.dp else 88.dp,
                    bottom = bottomPadding + 28.dp,
                ),
        ) {
            if (!themesEnabled) {
                ModernExtensionsHeader(
                    installedCount = installed.size,
                    working = working,
                    onBack = onBack,
                    onRefresh = { scope.launch { refresh() } },
                )
            }

            if (error != null) {
                ExtensionsErrorBanner(
                    message = error.orEmpty(),
                    themesEnabled = themesEnabled,
                    onDismiss = { error = null },
                )
            }

            // ------------------------------------------------------------------ Repositorios
            ExtensionsSection(
                title = "Repositorios",
                badgeText = if (repositories.isNotEmpty()) "${repositories.size}" else null,
                themesEnabled = themesEnabled,
            ) {
                repositories.forEachIndexed { index, url ->
                    RepositoryRow(
                        url = url,
                        themesEnabled = themesEnabled,
                        isFirst = index == 0,
                        isLast = false,
                        onRemove = {
                            scope.launch {
                                runCatching { service.removeRepository(url) }
                                refresh()
                            }
                        },
                    )
                    if (!themesEnabled) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = scheme.outlineVariant.copy(alpha = 0.45f),
                        )
                    }
                }

                AddRepositoryRow(
                    themesEnabled = themesEnabled,
                    isFirst = repositories.isEmpty(),
                    isLast = true,
                    onClick = { showAdd = true },
                )
            }

            // ------------------------------------------------------------------ Instaladas
            ExtensionsSection(
                title = "Instaladas",
                badgeText = if (installed.isNotEmpty()) "${installed.size}" else null,
                themesEnabled = themesEnabled,
            ) {
                if (installed.isEmpty()) {
                    EmptySectionCard(
                        icon = LioraIcons.Rounded.Extension,
                        title = "Sin extensiones instaladas",
                        subtitle = "Añade un repositorio e instala proveedores desde el catálogo.",
                        themesEnabled = themesEnabled,
                    )
                } else {
                    installed.forEachIndexed { index, entry ->
                        val manifest = remember(entry.extensionId, entry.version) {
                            service.manifestOf(entry.extensionId)
                        }
                        val hasSettings = !manifest?.settings.isNullOrEmpty()

                        InstalledRow(
                            name = entry.displayName,
                            version = entry.version,
                            types = entry.types,
                            enabled = entry.enabled,
                            error = entry.error,
                            hasSettings = hasSettings,
                            themesEnabled = themesEnabled,
                            liquidGlass = liquidGlass,
                            backdrop = controlBackdrop,
                            isFirst = index == 0,
                            isLast = index == installed.lastIndex,
                            onConfigure = {
                                val current = service.manifestOf(entry.extensionId)
                                if (current != null && current.settings.isNotEmpty()) {
                                    configuring = current
                                    settingsDialog = true
                                }
                            },
                            onToggle = { enabled ->
                                service.setEnabled(entry.extensionId, enabled)
                                installed = service.installedEntries()
                            },
                            onUninstall = {
                                scope.launch {
                                    runCatching { service.uninstall(entry.extensionId) }
                                    refresh()
                                }
                            },
                        )

                        if (!themesEnabled && index != installed.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp),
                                color = scheme.outlineVariant.copy(alpha = 0.45f),
                            )
                        }
                    }
                }
            }

            // ------------------------------------------------------------------ Disponibles
            ExtensionsSection(
                title = "Disponibles",
                badgeText = if (catalog.isNotEmpty()) "${catalog.size}" else null,
                themesEnabled = themesEnabled,
            ) {
                when {
                    working && catalog.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(if (themesEnabled) RoundedCornerShape(24.dp) else ModernCardShape)
                                .background(scheme.surfaceContainerHigh)
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp,
                            )
                        }
                    }
                    catalog.isEmpty() -> {
                        EmptySectionCard(
                            icon = LioraIcons.Rounded.Language,
                            title = "Catálogo vacío",
                            subtitle = "No hay extensiones disponibles en los repositorios añadidos.",
                            themesEnabled = themesEnabled,
                        )
                    }
                    else -> {
                        catalog.forEachIndexed { index, entry ->
                            CatalogCard(
                                entry = entry,
                                themesEnabled = themesEnabled,
                                working = working,
                                isFirst = index == 0,
                                isLast = index == catalog.lastIndex,
                                onInstall = {
                                    scope.launch {
                                        working = true
                                        error = null
                                        runCatching { service.install(entry.extension) }
                                            .onFailure { failure ->
                                                error = failure.message ?: "No se pudo instalar"
                                            }
                                        refresh()
                                    }
                                },
                                onUninstall = {
                                    scope.launch {
                                        runCatching { service.uninstall(entry.id) }
                                        refresh()
                                    }
                                },
                            )
                            if (!themesEnabled && index != catalog.lastIndex) {
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }

        if (themesEnabled) {
            PixelExtensionsTopBar(
                installedCount = installed.size,
                working = working,
                onBack = onBack,
                onRefresh = { scope.launch { refresh() } },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        } else {
            TopFadeBlur(
                hazeState = hazeState,
                pageColor = scheme.background,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }

    if (settingsDialog && configuring != null) {
        ExtensionSettingsDialog(
            manifest = configuring!!,
            values = service.settingsOf(configuring!!.id),
            onDismiss = { settingsDialog = false },
            onSave = { values ->
                settingsDialog = false
                scope.launch {
                    runCatching { service.setExtensionSettings(configuring!!.id, values) }
                        .onFailure { error = it.message }
                    refresh()
                }
            },
        )
    }

    if (showAdd) {
        AddRepositoryDialog(
            onDismiss = { showAdd = false },
            onConfirm = { url ->
                showAdd = false
                scope.launch {
                    working = true
                    runCatching { service.addRepository(url) }
                        .onFailure { failure ->
                            Log.w("LioraExt", "No se pudo añadir el repositorio: ${failure.message}")
                            error = failure.message ?: "No se pudo añadir el repositorio"
                        }
                    refresh()
                }
            },
        )
    }
}

// ------------------------------------------------------------------ Cabeceras

@Composable
private fun PixelExtensionsTopBar(
    installedCount: Int,
    working: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(scheme.surfaceContainerLow.copy(alpha = 0.96f))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = scheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Extensiones",
                color = scheme.onSurface,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (installedCount == 1) "1 extensión instalada" else "$installedCount extensiones instaladas",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .clickable(enabled = !working, onClick = onRefresh),
            contentAlignment = Alignment.Center,
        ) {
            if (working) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = LioraIcons.Rounded.Refresh,
                    contentDescription = "Actualizar catálogo",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ModernExtensionsHeader(
    installedCount: Int,
    working: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .border(0.5.dp, scheme.outlineVariant.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = scheme.onSurface,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Extensiones",
                color = scheme.onBackground,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = "Proveedores externos de música y letras",
                color = scheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        if (installedCount > 0) {
            ExtChip(
                text = "$installedCount activas",
                highlighted = true,
            )
            Spacer(Modifier.width(8.dp))
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .border(0.5.dp, scheme.outlineVariant.copy(alpha = 0.35f), CircleShape)
                .clickable(enabled = !working, onClick = onRefresh),
            contentAlignment = Alignment.Center,
        ) {
            if (working) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = LioraIcons.Rounded.Refresh,
                    contentDescription = "Actualizar catálogo",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Componentes de sección y filas

@Composable
private fun ExtensionsErrorBanner(
    message: String,
    themesEnabled: Boolean,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (themesEnabled) 16.dp else 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(if (themesEnabled) 22.dp else 18.dp))
            .background(scheme.errorContainer)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = LioraIcons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = scheme.onErrorContainer,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = LioraIcons.Rounded.Close,
                contentDescription = "Cerrar aviso",
                tint = scheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ExtensionsSection(
    title: String,
    badgeText: String? = null,
    themesEnabled: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (themesEnabled) 16.dp else 14.dp,
                vertical = if (themesEnabled) 8.dp else 7.dp,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (themesEnabled) 16.dp else 10.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = if (themesEnabled) {
                    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                } else {
                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                },
                color = scheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (badgeText != null) {
                ExtChip(text = badgeText, highlighted = themesEnabled)
            }
        }

        if (themesEnabled) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content,
            )
        } else if (title == "Disponibles") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
        } else {
            Surface(
                shape = ModernCardShape,
                color = scheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, scheme.outlineVariant.copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(content = content)
            }
        }
    }
}

@Composable
private fun ExtIconBadge(
    icon: ImageVector,
    themesEnabled: Boolean,
    highlighted: Boolean = false,
    isError: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = if (themesEnabled) CircleShape else RoundedCornerShape(12.dp)
    val bgColor = when {
        isError -> scheme.errorContainer
        themesEnabled && highlighted -> scheme.primaryContainer
        themesEnabled -> scheme.secondaryContainer
        highlighted -> scheme.primary.copy(alpha = 0.16f)
        else -> scheme.surfaceContainerHighest
    }
    val tintColor = when {
        isError -> scheme.onErrorContainer
        themesEnabled && highlighted -> scheme.onPrimaryContainer
        themesEnabled -> scheme.onSecondaryContainer
        highlighted -> scheme.primary
        else -> scheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .size(if (themesEnabled) 40.dp else 38.dp)
            .clip(shape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ExtChip(
    text: String,
    highlighted: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = text,
        color = if (highlighted) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (highlighted) scheme.secondaryContainer else scheme.surfaceContainerHighest,
            )
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun EmptySectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    themesEnabled: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (themesEnabled) {
                    Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(scheme.surfaceContainerHigh)
                } else {
                    Modifier
                        .clip(ModernCardShape)
                        .background(scheme.surfaceContainerHigh)
                },
            )
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtIconBadge(icon = icon, themesEnabled = themesEnabled, highlighted = false)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RepositoryRow(
    url: String,
    themesEnabled: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val repoTitle = remember(url) { prettyRepoTitle(url) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (themesEnabled) {
                    Modifier
                        .clip(pixelExtCardShape(isFirst, isLast))
                        .background(scheme.surfaceContainerHigh)
                } else {
                    Modifier
                },
            )
            .defaultMinSize(minHeight = 64.dp)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtIconBadge(
            icon = LioraIcons.Rounded.Language,
            themesEnabled = themesEnabled,
            highlighted = true,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = repoTitle,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = LioraIcons.Rounded.Delete,
                contentDescription = "Quitar el repositorio",
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AddRepositoryRow(
    themesEnabled: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (themesEnabled) {
                    Modifier
                        .clip(pixelExtCardShape(isFirst, isLast))
                        .background(scheme.surfaceContainerHigh)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 66.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtIconBadge(
            icon = LioraIcons.Rounded.Add,
            themesEnabled = themesEnabled,
            highlighted = true,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Añadir repositorio",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
            )
            Text(
                text = "Dirección JSON o github.com/usuario/repo",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InstalledRow(
    name: String,
    version: String,
    types: Set<ProviderType>,
    enabled: Boolean,
    error: String?,
    hasSettings: Boolean,
    themesEnabled: Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    isFirst: Boolean,
    isLast: Boolean,
    onConfigure: () -> Unit = {},
    onToggle: (Boolean) -> Unit,
    onUninstall: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (themesEnabled) {
                    Modifier
                        .clip(pixelExtCardShape(isFirst, isLast))
                        .background(scheme.surfaceContainerHigh)
                } else {
                    Modifier
                },
            )
            .defaultMinSize(minHeight = 72.dp)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtIconBadge(
            icon = LioraIcons.Rounded.Extension,
            themesEnabled = themesEnabled,
            highlighted = enabled && error == null,
            isError = error != null,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                ExtChip(text = "v$version", highlighted = enabled)
            }
            if (types.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = types.joinToString(" · ") { it.wire },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (error != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }
        }

        Spacer(Modifier.width(6.dp))

        when {
            themesEnabled -> {
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    thumbContent = {
                        Icon(
                            imageVector = if (enabled) LioraIcons.Rounded.Check else LioraIcons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
            liquidGlass -> {
                GlassSwitch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    backdrop = backdrop,
                )
            }
            else -> {
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
        }

        if (hasSettings) {
            IconButton(onClick = onConfigure) {
                Icon(
                    imageVector = LioraIcons.Rounded.Tune,
                    contentDescription = "Configurar la extensión",
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onUninstall) {
            Icon(
                imageVector = LioraIcons.Rounded.Delete,
                contentDescription = "Desinstalar",
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CatalogCard(
    entry: CatalogEntry,
    themesEnabled: Boolean,
    working: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val extension = entry.extension
    val cardShape = if (themesEnabled) pixelExtCardShape(isFirst, isLast) else ModernCardShape

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(scheme.surfaceContainerHigh)
            .then(
                if (!themesEnabled) {
                    Modifier.border(0.5.dp, scheme.outlineVariant.copy(alpha = 0.32f), cardShape)
                } else {
                    Modifier
                },
            )
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExtIconBadge(
                icon = LioraIcons.Rounded.Extension,
                themesEnabled = themesEnabled,
                highlighted = entry.isInstalled,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = extension.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExtChip(text = "v${extension.version}")
                    ExtChip(text = permissionsLabel(extension))
                }
            }
        }

        if (extension.description.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = extension.description,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(14.dp))

        if (entry.isInstalled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.Check,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Instalada · v${entry.installedVersion}",
                        color = scheme.onSecondaryContainer,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(Modifier.weight(1f))

                if (entry.hasUpdate) {
                    FilledTonalButton(
                        onClick = onInstall,
                        enabled = !working,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = LioraIcons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Actualizar", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onUninstall,
                        enabled = !working,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, scheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text("Desinstalar", fontWeight = FontWeight.Medium)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onInstall,
                    enabled = !working,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Instalar", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun prettyRepoTitle(url: String): String {
    val clean = url
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("raw.githubusercontent.com/")
        .removePrefix("github.com/")
        .trim('/')
    val parts = clean.split('/').filter { it.isNotBlank() }
    return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else clean.ifBlank { url }
}

private fun permissionsLabel(extension: RegistryExtension): String {
    val parts = mutableListOf<String>()
    if (extension.sha256.isNotBlank()) parts += "SHA-256"
    parts += if (extension.minLioraVersion.isNotBlank()) {
        "Liora ${extension.minLioraVersion}+"
    } else {
        "Universal"
    }
    return parts.joinToString(" · ")
}

@Composable
private fun ExtensionSettingsDialog(
    manifest: ExtensionManifest,
    values: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var current by remember(manifest.id) {
        mutableStateOf(
            manifest.settings.associate { setting ->
                setting.key to (values[setting.key] ?: setting.default)
            },
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = scheme.surfaceContainerHigh,
        title = { Text("Ajustes de ${manifest.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                manifest.settings.forEach { setting ->
                    OutlinedTextField(
                        value = current[setting.key].orEmpty(),
                        onValueChange = { value ->
                            current = current + (setting.key to value)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        label = { Text(setting.label) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(current) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
private fun AddRepositoryDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = scheme.surfaceContainerHigh,
        title = { Text("Añadir repositorio") },
        text = {
            Column {
                Text(
                    text = "Dirección del registro JSON del repositorio de extensiones. " +
                            "También puedes escribir github.com/usuario/repositorio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Dirección del repositorio") },
                    placeholder = { Text("github.com/usuario/repo") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(url.trim()) },
                enabled = url.isNotBlank(),
            ) {
                Text("Añadir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}