package app.tune

import android.app.Application
import app.tune.audio.SoundSettings
import app.tune.convert.ConversionNotifications
import app.tune.convert.Converter
import app.tune.data.TitleCleanup
import app.tune.data.TuneDatabase
import app.tune.player.PlayerController
import app.tune.recommend.Recommender
import app.tune.update.Updater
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
    val recommender by lazy { Recommender(this, database.dao(), converter, appScope) }
    val updater by lazy { Updater(this, appScope) }

    override fun onCreate() {
        super.onCreate()
        converter.warmUp()
        appScope.launch(Dispatchers.IO) { TitleCleanup.runOnce(this@TuneApp, database.dao()) }
    }
}
