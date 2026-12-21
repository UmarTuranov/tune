package app.tune

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Whether a Tune screen is on display. The process importance can't tell: a foreground
 * service (downloads, playback) ranks the process as visible while the user is elsewhere.
 */
object AppVisibility : Application.ActivityLifecycleCallbacks {

    @Volatile
    private var startedActivities = 0

    val isVisible: Boolean get() = startedActivities > 0

    fun register(app: Application) = app.registerActivityLifecycleCallbacks(this)

    override fun onActivityStarted(activity: Activity) {
        startedActivities++
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

/** True while a Tune screen is on display; background notifications stay quiet then. */
fun isAppVisible(): Boolean = AppVisibility.isVisible
