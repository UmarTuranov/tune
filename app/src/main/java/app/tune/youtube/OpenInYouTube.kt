package app.tune.youtube

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Songs saved from other sites keep their own ids, which YouTube would not find. */
fun isYouTubeVideoId(id: String): Boolean = id.length == 11 && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }

private const val YOUTUBE_APP = "com.google.android.youtube"

/**
 * Opens the video in the YouTube app, or in the browser without it. The app is asked for
 * by name: a plain link may land in the browser when YouTube has not claimed its domain.
 * Returns false when nothing can open it.
 */
fun openInYouTube(context: Context, videoId: String): Boolean {
    val link = Intent(Intent.ACTION_VIEW, Uri.parse(YouTubeTrack.urlOf(videoId)))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return start(context, Intent(link).setPackage(YOUTUBE_APP)) || start(context, link)
}

private fun start(context: Context, intent: Intent): Boolean =
    try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
