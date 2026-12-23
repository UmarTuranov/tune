package app.tune.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import app.tune.TuneApp
import app.tune.analytics.Analytics
import app.tune.recommend.Mixes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Play or pause; with nothing queued (the service started afresh) it starts My wave. */
class PlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        onPlayer(context) { app -> if (app.player.queueSize() == 0) playWave(app) else app.player.togglePlay() }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        onPlayer(context) { it.player.next() }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        onPlayer(context) { it.player.previous() }
}

/** Glance calls back on a background thread; the media controller lives on the main one. */
private suspend fun onPlayer(context: Context, block: suspend (TuneApp) -> Unit) =
    withContext(Dispatchers.Main) { block(context.applicationContext as TuneApp) }

private suspend fun playWave(app: TuneApp) {
    val songs = app.database.dao().allSongs()
    if (songs.isEmpty()) return
    val queue = Mixes.station(songs, System.currentTimeMillis())
    Analytics.playSaved("widget", queue.size, shuffle = false)
    app.player.play(queue)
}
