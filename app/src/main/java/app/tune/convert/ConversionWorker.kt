package app.tune.convert

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val KEY_TASK_ID = "task_id"
private const val KEY_URL = "url"
private const val KEY_FORMAT = "format"
private const val NOTIFICATION_THROTTLE_MS = 500L

/**
 * Runs one conversion as foreground work, so it finishes even when the user leaves
 * the app, and WorkManager restarts it if the system kills the process midway.
 */
class ConversionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app = context.applicationContext as TuneApp
    private val taskId = requireNotNull(inputData.getString(KEY_TASK_ID))
    private val url = requireNotNull(inputData.getString(KEY_URL))
    private val format = AudioFormat.entries.firstOrNull { it.name == inputData.getString(KEY_FORMAT) } ?: AudioFormat.M4A

    override suspend fun getForegroundInfo(): ForegroundInfo =
        app.conversionNotifications.progress(ConversionTask(taskId, url, format), id)

    override suspend fun doWork(): Result = coroutineScope {
        // Can be refused when started from the background on Android 12+; the work still runs.
        runCatching { setForeground(getForegroundInfo()) }
        val progress = launch {
            app.converter.tasks
                .map { tasks -> tasks.firstOrNull { it.id == taskId } }
                .filterNotNull()
                .distinctUntilChanged()
                .conflate()
                .collect { task ->
                    runCatching { setForeground(app.conversionNotifications.progress(task, id)) }
                    delay(NOTIFICATION_THROTTLE_MS)
                }
        }
        val finished = app.converter.perform(taskId, url, format)
        progress.cancel()
        finished?.let(app.conversionNotifications::result)
        // A failure is shown to the user; retrying a broken link would only repeat it.
        Result.success()
    }

    companion object {
        fun enqueue(context: Context, task: ConversionTask) {
            val request = OneTimeWorkRequestBuilder<ConversionWorker>()
                .setInputData(workDataOf(KEY_TASK_ID to task.id, KEY_URL to task.url, KEY_FORMAT to task.format.name))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(task.id, ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context, taskId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(taskId)
        }
    }
}
