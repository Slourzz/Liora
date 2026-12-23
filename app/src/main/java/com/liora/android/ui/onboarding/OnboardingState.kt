package com.liora.android.ui.onboarding

/** Versión actual de los términos aceptados por el usuario. */
const val CURRENT_TERMS_VERSION = 1

/** Pasos lineales del onboarding; los condicionales se resuelven en [OnboardingUiState]. */
enum class OnboardingStep {
    Welcome,
    Terms,
    YtMusic,
    LocalMusic,
    Folders,
    Import,
    Done,
}

/** Una carpeta detectada en el escaneo local, con su conteo real de pistas. */
data class OnboardingFolderItem(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val excluded: Boolean,
    val suggestedExclusion: Boolean = isSuggestedExclusionPath(path),
)

private fun isSuggestedExclusionPath(path: String): Boolean {
    val lower = path.lowercase()
    return listOf(
        "whatsapp audio",
        "recordings",
        "grabaciones",
        "ringtones",
        "tonos",
        "notifications",
        "alarms",
    ).any { lower.contains(it) }
}

/** Estado en memoria del flujo de configuración inicial. */
data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.Welcome,
    val includeDonePage: Boolean = true,
    val onboardingVersion: Int = 0,
    val onboardingCompleted: Boolean = false,
    val termsAcceptedVersion: Int = 0,
    val ytMusicChoice: YtMusicChoice = YtMusicChoice.Pending,
    val ytMusicAccountLabel: String? = null,
    val localPermissionGranted: Boolean = false,
    val localPermissionPermanentlyDenied: Boolean = false,
    val localSkipped: Boolean = false,
    val localFoldersConfigured: Boolean = false,
    val isScanningLocal: Boolean = false,
    val detectedFolders: List<OnboardingFolderItem> = emptyList(),
    val importStepSeen: Boolean = false,
    val completedImports: Set<String> = emptySet(),
    val activeImportLabel: String? = null,
) {
    val shouldShowFoldersStep: Boolean
        get() = localPermissionGranted && !localSkipped && detectedFolders.isNotEmpty()

    val summaryLine: String?
        get() {
            val parts = buildList {
                when (ytMusicChoice) {
                    YtMusicChoice.Connected -> add("YT Music conectado")
                    YtMusicChoice.Skipped -> add("YT Music omitido")
                    YtMusicChoice.Pending -> Unit
                }
                when {
                    localPermissionGranted && detectedFolders.isNotEmpty() -> {
                        val count = detectedFolders.count { !it.excluded }
                        add("$count pistas locales listas")
                    }
                    localSkipped -> add("Música local omitida")
                    localPermissionGranted && localFoldersConfigured -> add("Música local configurada")
                }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }

    fun withWelcomeAccepted(): OnboardingUiState =
        copy(step = OnboardingStep.Terms)

    fun withTermsAccepted(version: Int = CURRENT_TERMS_VERSION): OnboardingUiState =
        copy(termsAcceptedVersion = version, step = OnboardingStep.YtMusic)

    fun withYtMusicResult(choice: YtMusicChoice): OnboardingUiState =
        copy(ytMusicChoice = choice, step = OnboardingStep.LocalMusic)

    /** Conectar YT Music desde el paso de importar mantiene el paso actual. */
    fun withYtMusicConnectedFromImport(): OnboardingUiState =
        copy(
            ytMusicChoice = YtMusicChoice.Connected,
            completedImports = completedImports + "ytmusic",
        )

    fun withLocalPermissionGranted(): OnboardingUiState =
        copy(
            localPermissionGranted = true,
            localPermissionPermanentlyDenied = false,
            localSkipped = false,
            isScanningLocal = true,
            step = OnboardingStep.LocalMusic,
        )

    fun withLocalScanFinished(folders: List<OnboardingFolderItem>): OnboardingUiState =
        copy(
            isScanningLocal = false,
            detectedFolders = folders,
            localFoldersConfigured = localFoldersConfigured || folders.isEmpty(),
            step = if (folders.isEmpty()) OnboardingStep.Import else OnboardingStep.Folders,
        )

    fun withLocalPermissionDenied(permanentlyDenied: Boolean): OnboardingUiState =
        copy(
            localPermissionGranted = false,
            localPermissionPermanentlyDenied = permanentlyDenied,
            localSkipped = true,
            isScanningLocal = false,
            step = OnboardingStep.LocalMusic,
        )

    fun withLocalSkipped(): OnboardingUiState =
        copy(
            localSkipped = true,
            localPermissionGranted = false,
            localPermissionPermanentlyDenied = false,
            isScanningLocal = false,
            step = OnboardingStep.Import,
        )

    fun withFoldersConfirmed(): OnboardingUiState =
        copy(localFoldersConfigured = true, step = OnboardingStep.Import)

    fun withImportStarted(key: String): OnboardingUiState =
        copy(activeImportLabel = key)

    fun withImportCancelled(): OnboardingUiState =
        copy(activeImportLabel = null)

    fun withImportCompleted(key: String): OnboardingUiState =
        copy(
            completedImports = completedImports + key,
            activeImportLabel = activeImportLabel.takeUnless { it == key },
        )

    fun withImportFinished(): OnboardingUiState =
        copy(importStepSeen = true, step = OnboardingStep.Done)

    fun withCompleted(): OnboardingUiState =
        copy(onboardingCompleted = true, step = OnboardingStep.Done)

    fun previousStep(): OnboardingStep? = when (step) {        OnboardingStep.Welcome -> null
        OnboardingStep.Terms -> OnboardingStep.Welcome
        OnboardingStep.YtMusic -> OnboardingStep.Terms
        OnboardingStep.LocalMusic -> OnboardingStep.YtMusic
        OnboardingStep.Folders -> OnboardingStep.LocalMusic
        OnboardingStep.Import ->
            if (shouldShowFoldersStep) OnboardingStep.Folders else OnboardingStep.LocalMusic
        OnboardingStep.Done ->
            if (includeDonePage && importStepSeen) OnboardingStep.Import else null
    }

    companion object {
        fun shouldShowOnboarding(snapshot: OnboardingPrefsSnapshot): Boolean =
            !snapshot.onboardingCompleted

        fun resolveResumeStep(
            snapshot: OnboardingPrefsSnapshot,
            includeDonePage: Boolean = true,
        ): OnboardingStep = when {
            !snapshot.welcomeSeen -> OnboardingStep.Welcome
            snapshot.termsAcceptedVersion < CURRENT_TERMS_VERSION -> OnboardingStep.Terms
            snapshot.ytMusicChoice == YtMusicChoice.Pending -> OnboardingStep.YtMusic
            snapshot.localSkipped -> OnboardingStep.Import
            !snapshot.localPermissionGranted -> OnboardingStep.LocalMusic
            !snapshot.localFoldersConfigured -> OnboardingStep.LocalMusic
            !snapshot.importStepSeen -> OnboardingStep.Import
            includeDonePage -> OnboardingStep.Done
            else -> OnboardingStep.Import
        }

        fun fromSnapshot(
            snapshot: OnboardingPrefsSnapshot,
            includeDonePage: Boolean = true,
        ): OnboardingUiState {
            val step = resolveResumeStep(snapshot, includeDonePage)
            return OnboardingUiState(
                step = step,
                includeDonePage = includeDonePage,
                onboardingVersion = snapshot.onboardingVersion,
                onboardingCompleted = snapshot.onboardingCompleted,
                termsAcceptedVersion = snapshot.termsAcceptedVersion,
                ytMusicChoice = snapshot.ytMusicChoice,
                localPermissionGranted = snapshot.localPermissionGranted,
                localSkipped = snapshot.localSkipped,
                localFoldersConfigured = snapshot.localFoldersConfigured,
                importStepSeen = snapshot.importStepSeen,
            )
        }
    }
}
