package com.femi.gallery

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.femi.gallery.core.perf.FrameMonitor
import com.femi.gallery.presentation.GalleryApp
import com.femi.gallery.presentation.common.ProvideExpressiveHaptics
import com.femi.gallery.presentation.launch.LaunchRequest
import com.femi.gallery.ui.theme.GalleryTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
// AppCompatActivity (subclass of FragmentActivity) because BiometricPrompt needs one and per-app language needs AppCompatDelegate.
class MainActivity : AppCompatActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    /** Logs (tag "Frames") which screen drops frames and why; silent while the app is smooth. */
    private val frameMonitor by lazy { FrameMonitor(window) }

    /** Intercepts volume up key when viewing a muted video to unmute automatically. */
    var viewerVolumeHandler: (() -> Unit)? = null

    private var currentLaunchRequest by mutableStateOf<LaunchRequest>(LaunchRequest.Normal)

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP && event.action == android.view.KeyEvent.ACTION_DOWN) {
            viewerVolumeHandler?.invoke()
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Opened from the launcher, or by another app to view or pick photos.
        currentLaunchRequest = LaunchRequest.from(intent, this)
        // Only ask for notifications when the person opened the app themselves: another app that is waiting for a
        // photo (a website's file chooser, say) must not get a permission dialog on top of the picker.
        if (currentLaunchRequest is LaunchRequest.Normal &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setContent {
            GalleryTheme {
                // Every haptic in the app follows the "Expressive haptics" setting.
                ProvideExpressiveHaptics {
                    GalleryApp(
                        launch = currentLaunchRequest,
                        onPick = ::finishWithPicked,
                        onFinish = ::finish,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        currentLaunchRequest = LaunchRequest.from(intent, this)
    }

    override fun onStart() {
        super.onStart()
        frameMonitor.start()
    }

    override fun onStop() {
        frameMonitor.stop()
        super.onStop()
    }

    /** Hands the chosen photos or videos back to the app that asked for them. */
    private fun finishWithPicked(uris: List<String>) {
        if (uris.isEmpty()) {
            setResult(RESULT_CANCELED)
        } else {
            val parsed = uris.map(Uri::parse)
            val clip = ClipData.newRawUri(null, parsed.first()).also { data ->
                parsed.drop(1).forEach { data.addItem(ClipData.Item(it)) }
            }
            val result = Intent().apply {
                data = parsed.first()
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            setResult(RESULT_OK, result)
        }
        finish()
    }
}
