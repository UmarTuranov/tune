package app.tune

import android.app.Application
import app.tune.analytics.Analytics
import app.tune.audio.SoundSettings
import app.tune.convert.ConversionNotifications
import app.tune.convert.Converter
import app.tune.data.TitleCleanup
import app.tune.data.TuneDatabase
import app.tune.lyrics.LyricsRepository
import app.tune.player.PlayerController
import app.tune.player.SleepTimer
import app.tune.recommend.Recommender
import app.tune.search.SongSearch
import app.tune.storage.BackupTracker
import app.tune.storage.LibraryRestorer
import app.tune.storage.MusicExporter
import app.tune.update.UpdateNotifications
import app.tune.update.Updater
import app.tune.youtube.YouTubeCatalog
import app.tune.youtube.YouTubePreview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds the app-wide singletons; conversions live here so they survive screen changes. */
class TuneApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database by lazy { TuneDatabase.create(this) }
    val converter by lazy { Converter(this, database.dao(), appScope) }
    val conversionNotifications by lazy { ConversionNotifications(this) }
    val player by lazy { PlayerController(this, appScope) }
    val sound by lazy { SoundSettings(this) }
    val sleepTimer = SleepTimer()
    val youTube by lazy { YouTubeCatalog(converter) }
    val recommender by lazy { Recommender(this, database.dao(), youTube, appScope) }
    val search by lazy { SongSearch(youTube, appScope) }
    val preview by lazy { YouTubePreview(youTube, player, appScope) }
    val updateNotifications by lazy { UpdateNotifications(this) }
    val updater by lazy { Updater(this, updateNotifications, appScope) }
    val lyrics by lazy { LyricsRepository(this) }
    val exporter by lazy { MusicExporter(this, converter, appScope) }
    val restorer by lazy { LibraryRestorer(this, database.dao(), converter, appScope) }
    val backups by lazy { BackupTracker(this) }

    override fun onCreate() {
        super.onCreate()
        Analytics.init(this)
        AppVisibility.register(this)
        converter.warmUp()
        appScope.launch(Dispatchers.IO) { TitleCleanup.runOnce(this@TuneApp, database.dao()) }
        restorer.watch()
    }
}
