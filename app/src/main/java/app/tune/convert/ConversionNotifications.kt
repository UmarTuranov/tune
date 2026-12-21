package app.tune.convert

import android.app.ActivityManager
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
import java.util.UUID

private const val PROGRESS_CHANNEL = "conversion_progress"
private const val RESULT_CHANNEL = "conversion_result"

/** Progress while a song converts in the background, and a note when it is ready. */
class ConversionNotifications(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createNotificationChannel(
            NotificationChannel(PROGRESS_CHANNEL, "Конвертация", NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(
            NotificationChannel(RESULT_CHANNEL, "Готовые песни", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun progress(task: ConversionTask, workId: UUID): ForegroundInfo {
        val stage = task.stage
        val builder = NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title ?: "Конвертация")
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, "Отменить", WorkManager.getInstance(context).createCancelPendingIntent(workId))
        when (stage) {
            is ConversionStage.Downloading -> builder
                .setContentText("Скачивание · ${(stage.progress * 100).toInt()}%")
                .setProgress(100, (stage.progress * 100).toInt(), false)
            ConversionStage.Converting -> builder.setContentText("Конвертация…").setProgress(0, 0, true)
            else -> builder.setContentText("Подготовка…").setProgress(0, 0, true)
        }
        val id = task.id.hashCode()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, builder.build())
        }
    }

    /** Only when the app is out of sight: inside it the converter screen already shows the result. */
    fun result(task: ConversionTask) {
        if (isAppVisible() || !manager.areNotificationsEnabled()) return
        val (title, text) = when (val stage = task.stage) {
            is ConversionStage.Done -> task.title.orEmpty() to
                if (stage.alreadyExisted) "Уже есть в медиатеке" else "Добавлено в медиатеку"
            is ConversionStage.Failed -> "Не удалось: ${task.title ?: task.url}" to stage.message
            else -> return
        }
        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(task.id.hashCode() + 1, notification)
        } catch (_: SecurityException) {
            // The permission was revoked between the check and the call.
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun isAppVisible(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }
}
