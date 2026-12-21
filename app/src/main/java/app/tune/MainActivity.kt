package app.tune

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import app.tune.ui.MainViewModel
import app.tune.ui.TuneRoot
import app.tune.ui.theme.TuneTheme

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vm.player.connect()
        askForNotifications()
        if (savedInstanceState == null) {
            handleShare(intent)
            vm.updater.check()
            handleInstall(intent)
        }

        setContent {
            TuneTheme {
                TuneRoot(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.updater.resumeAfterPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
        handleInstall(intent)
    }

    /** "Tap to install" on the update notification. */
    private fun handleInstall(intent: Intent?) {
        if (intent?.action == ACTION_INSTALL_UPDATE) vm.updater.installFromNotification()
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        intent.getStringExtra(Intent.EXTRA_TEXT)?.let(vm::onSharedText)
    }

    companion object {
        const val ACTION_INSTALL_UPDATE = "app.tune.action.INSTALL_UPDATE"
    }

    /** The media notification with playback controls needs this on Android 13+. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
