package dev.touchgrass

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import dev.touchgrass.ui.AppUi

class MainActivity : ComponentActivity() {
    /** Bumped on every return to the app, so permission states are read again. */
    private val resumes = mutableIntStateOf(0)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        resumes.intValue++
        if (granted) WatchService.startIfEnabled(this) else Permissions.openNotifications(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) // the app is always dark
        enableEdgeToEdge(bars, bars)
        WatchService.createChannel(this)
        setContent {
            AppUi(resumes.intValue) {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                    Permissions.openNotifications(this)
                else askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes.intValue++
        WatchService.startIfEnabled(this)
    }

    override fun onPause() {
        Overlay.stopPreview(this) // previews belong to this screen only
        super.onPause()
    }
}
