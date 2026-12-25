package com.liora.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.liora.android.data.cache.PlaybackCache
import com.liora.android.debug.LioraJankDiagnostics
import com.liora.android.data.identification.SongIdentificationRepository
import com.liora.android.data.lyrics.AppleMusicLyricsRepository
import com.liora.android.data.lyrics.LioraLyricsRepository
import com.liora.android.data.lyrics.LyricsRepository
import com.liora.android.data.lyrics.LyricsStore
import com.liora.android.data.lyrics.LyricsTranslationRepository
import com.liora.android.data.lyrics.SpicyLyricsRepository
import com.liora.android.data.repository.MediaRepository
import com.liora.android.ui.LioraApp
import com.liora.android.ui.viewmodel.MusicViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MusicViewModel

    /** Se mantiene como estado de Compose para que la UI reaccione al conceder el permiso. */
    private val audioPermissionState = mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        audioPermissionState.value = checkAudioPermission()
        if (permissions.values.any { it }) {
            viewModel.loadSongs()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = MediaRepository(applicationContext)
        val app = application as LioraApplication
        val prefs = app.prefs
        // El sistema de extensiones es único para toda la app: la actividad, el
        // reproductor y el servicio de descargas comparten los mismos
        // proveedores ya cargados.
        val extensions = app.extensions
        viewModel = MusicViewModel(
            repository = repository,
            prefs = prefs,
            cache = PlaybackCache(applicationContext),
            lyricsRepository = LioraLyricsRepository(
                spicyLyrics = SpicyLyricsRepository(applicationContext),
                appleMusicLyrics = AppleMusicLyricsRepository(applicationContext),
                chainLyrics = LyricsRepository(apple = AppleMusicLyricsRepository(applicationContext)),
                songIdentification = SongIdentificationRepository(
                    context = applicationContext,
                    spotifyToken = { extensions.spotifyCanvas.sessionAccessToken() },
                    spotifySearch = { title, artist, album ->
                        extensions.spotifyCanvas.searchTrackId(title, artist, album)
                    },
                ),
                store = LyricsStore(applicationContext),
            ),
            translationRepository = LyricsTranslationRepository(applicationContext),
            extensions = extensions,
            appContext = applicationContext,
        )
        viewModel.initializeMediaController(applicationContext)
        lifecycleScope.launch {
            app.awaitExtensionsLoaded()
            // El Inicio se carga durante la intro para que el contenido y sus
            // portadas estén listos justo cuando la nota aterrice.
            viewModel.onExtensionsLoaded()
        }

        audioPermissionState.value = checkAudioPermission()
        viewModel.loadSongs()

        setContent {
            val hasPermission by audioPermissionState
            LioraApp(
                viewModel = viewModel,
                extensions = extensions,
                hasPermission = hasPermission,
                onRequestPermissions = { requestPermissions() },
            )
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        // JankStats necesita que la Window ya esté activa y tenga DecorView.
        LioraJankDiagnostics.start(window)
    }

    override fun onPause() {
        LioraJankDiagnostics.stop()
        super.onPause()
    }

    override fun onDestroy() {
        LioraJankDiagnostics.stop()
        super.onDestroy()
    }

    private fun checkAudioPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_MEDIA_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }
}
