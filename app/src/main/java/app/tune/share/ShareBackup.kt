package app.tune.share

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import app.tune.TuneApp
import java.io.File
import java.time.LocalDate

private const val BACKUP_DIR = "backup"

/** The file name both ways of keeping a backup use. */
fun backupFileName() = "tune-backup-${LocalDate.now()}.json"

/**
 * Hands the backup to another app, such as Telegram's Saved Messages or mail, so it lives
 * off the phone. The copy counts as made only once an app is picked: [BackupSentReceiver].
 */
fun shareBackup(context: Context, json: String) {
    val dir = File(context.cacheDir, BACKUP_DIR).apply {
        deleteRecursively()
        mkdirs()
    }
    val file = File(dir, backupFileName()).apply { writeText(json) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/json")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val picked = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, BackupSentReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag()
    )
    val chooser = Intent.createChooser(send, "Отправить резервную копию", picked.intentSender)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(chooser)
}

/** The system fills in the picked app, so the intent has to stay mutable. */
private fun mutableFlag() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

/** Hears which app the backup went to, and records it as the latest copy. */
class BackupSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val component = IntentCompat.getParcelableExtra(
            intent, Intent.EXTRA_CHOSEN_COMPONENT, ComponentName::class.java
        ) ?: return
        val pm = context.packageManager
        val app = runCatching {
            pm.getApplicationInfo(component.packageName, 0).loadLabel(pm).toString()
        }.getOrDefault(component.packageName)
        (context.applicationContext as TuneApp).backups.shareFinished(app)
    }
}
