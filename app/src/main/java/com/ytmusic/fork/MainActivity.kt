package com.ytmusic.fork

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.ytmusic.fork.data.model.Track
import com.ytmusic.fork.ui.YtmApp
import com.ytmusic.fork.ui.theme.YtmTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Media3 playback notifications work once granted. */ }

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* AccountInfo StateFlow updates automatically via AuthManager. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#121212"))
        )

        val app = application as YtmApplication
        app.playerController.connect()
        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent, app)

        setContent {
            val selectedTheme by app.themeManager.selectedTheme.collectAsState()
            YtmTheme(themeId = selectedTheme) {
                YtmApp(
                    app = app,
                    onLaunchGoogleSignIn = { forceChooser, pickSystemAccount ->
                        googleSignInLauncher.launch(
                            GoogleLoginActivity.createIntent(
                                context = this,
                                forceChooser = forceChooser,
                                pickSystemAccount = pickSystemAccount
                            )
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent, application as YtmApplication)
    }

    private fun handleIncomingIntent(intent: Intent?, app: YtmApplication) {
        val data = intent?.data ?: return
        val videoId = data.getQueryParameter("v")
        if (!videoId.isNullOrBlank()) {
            val playlistId = data.getQueryParameter("list")
            val placeholderTrack = Track(
                videoId = videoId,
                title = "Загрузка трека...",
                artist = "YouTube Music",
                thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            )
            app.playerController.playTrack(placeholderTrack, listOf(placeholderTrack), playlistId)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
