package app.tune.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import app.tune.MainActivity
import app.tune.R
import app.tune.isAppVisible
import java.util.UUID

private const val PROGRESS_CHANNEL = "update_progress"
private const val RESULT_CHANNEL = "update_result"
private const val PROGRESS_ID = 41_001
private const val RESULT_ID = 41_002

/** Progress while an update downloads in the background, then a tap to install it. */
class UpdateNotifications(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createNotificationChannel(
            NotificationChannel(PROGRESS_CHANNEL, "Загрузка обновления", NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(
            NotificationChannel(RESULT_CHANNEL, "Обновления", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    /** [progress] null while the download is still connecting. */
    fun progress(release: Release, progress: Float?, workId: UUID): ForegroundInfo {
        val percent = progress?.let { (it * 100).toInt() }
        val notification = NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Обновление Tune ${release.version}")
            .setContentText(percent?.let { "Загрузка · $it%" } ?: "Подготовка…")
            .setProgress(100, percent ?: 0, percent == null)
            .setContentIntent(openApp(action = null))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, "Отменить", WorkManager.getInstance(context).createCancelPendingIntent(workId))
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PROGRESS_ID, notification)
        }
    }

    /** Inside the app the update sheet says it all, so these show only when Tune is out of sight. */
    fun ready(release: Release) = notify(
        title = "Обновление ${release.version} скачано",
        text = "Нажмите, чтобы установить",
        action = MainActivity.ACTION_INSTALL_UPDATE
    )

    fun failed(release: Release) = notify(
        title = "Не удалось скачать Tune ${release.version}",
        text = "Откройте Tune, чтобы повторить",
        action = null
    )

    fun dismiss() = manager.cancel(RESULT_ID)

    private fun notify(title: String, text: String, action: String?) {
        if (isAppVisible() || !manager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp(action))
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(RESULT_ID, notification)
        } catch (_: SecurityException) {
            // The permission was revoked between the check and the call.
        }
    }

    private fun openApp(action: String?): PendingIntent = PendingIntent.getActivity(
        context,
        if (action == null) 0 else 1,
        Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}
