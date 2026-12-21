package app.tune.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.tune.TuneApp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val WORK_NAME = "update-download"
private const val KEY_VERSION = "version"
private const val KEY_NOTES = "notes"
private const val KEY_URL = "url"
private const val KEY_SIZE = "size"
private const val NOTIFICATION_THROTTLE_MS = 500L

/**
 * Downloads an update as foreground work: it goes on when the user leaves the app, and
 * WorkManager restarts it (the download resumes where it stopped) if the process dies.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app = context.applicationContext as TuneApp
    private val release = Release(
        version = requireNotNull(inputData.getString(KEY_VERSION)),
        notes = inputData.getString(KEY_NOTES).orEmpty(),
        apkUrl = requireNotNull(inputData.getString(KEY_URL)),
        apkSize = inputData.getLong(KEY_SIZE, 0)
    )

    override suspend fun getForegroundInfo(): ForegroundInfo =
        app.updateNotifications.progress(release, progress = null, workId = id)

    override suspend fun doWork(): Result = coroutineScope {
        // Can be refused when started from the background on Android 12+; the work still runs.
        runCatching { setForeground(getForegroundInfo()) }
        val progress = launch {
            app.updater.state
                .filterIsInstance<UpdateState.Downloading>()
                .map { (it.progress * 100).toInt() }
                .distinctUntilChanged()
                .conflate()
                .collect { percent ->
                    runCatching { setForeground(app.updateNotifications.progress(release, percent / 100f, id)) }
                    delay(NOTIFICATION_THROTTLE_MS)
                }
        }
        val apk = app.updater.perform(release)
        progress.cancel()
        if (apk != null) app.updateNotifications.ready(release) else app.updateNotifications.failed(release)
        // The user retries from the sheet; a silent retry here would hide a lasting failure.
        Result.success()
    }

    companion object {
        fun enqueue(context: Context, release: Release) {
            val request = OneTimeWorkRequestBuilder<UpdateWorker>()
                .setInputData(
                    workDataOf(
                        KEY_VERSION to release.version,
                        KEY_NOTES to release.notes,
                        KEY_URL to release.apkUrl,
                        KEY_SIZE to release.apkSize
                    )
                )
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
