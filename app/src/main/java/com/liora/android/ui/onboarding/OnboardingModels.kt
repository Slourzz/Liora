package com.liora.android.ui.onboarding

/** Versión actual del flujo de configuración inicial. */
const val CURRENT_ONBOARDING_VERSION = 1

/** Snapshot de las preferencias del onboarding inicial. */
data class OnboardingPrefsSnapshot(
    val onboardingVersion: Int,
    val onboardingCompleted: Boolean,
    val welcomeSeen: Boolean,
    val termsAcceptedVersion: Int,
    val ytMusicChoice: YtMusicChoice,
    val localPermissionGranted: Boolean,
    val localSkipped: Boolean,
    val localFoldersConfigured: Boolean,
    val importStepSeen: Boolean,
)

/** Elección del paso de inicio de sesión con YouTube Music. */
enum class YtMusicChoice {
    Pending,
    Connected,
    Skipped,
}
