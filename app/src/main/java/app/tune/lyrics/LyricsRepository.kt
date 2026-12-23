package app.tune.lyrics

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "LyricsRepository"
private const val API = "https://lrclib.net/api/search"
private const val TIMEOUT_MS = 10_000
private const val MAX_DURATION_GAP_S = 8
private const val RETRY_MISSING_AFTER_MS = 7L * 24 * 60 * 60 * 1000

/**
 * Song texts from LRCLIB, a free open catalog that needs no key. Each answer is kept on the
 * phone, so a text is fetched once; a song without one is asked about again after a week.
 */
class LyricsRepository(context: Context) {

    private val dir = File(context.filesDir, "lyrics")

    /** Null when there is no text; throws when the catalog could not be reached. */
    suspend fun load(key: String, title: String, artist: String, durationMs: Long): Lyrics? =
        withContext(Dispatchers.IO) {
            val cached = cacheFile(key)
            if (cached.exists()) {
                val text = cached.readText()
                val missingIsRecent = System.currentTimeMillis() - cached.lastModified() < RETRY_MISSING_AFTER_MS
                if (text.isNotEmpty() || missingIsRecent) return@withContext decode(text)
            }
            // An empty file remembers that there was nothing.
            val found = search(title, artist, durationMs)?.toString().orEmpty()
            dir.mkdirs()
            cached.writeText(found)
            decode(found)
        }

    private fun search(title: String, artist: String, durationMs: Long): JSONObject? {
        val byFields = query("track_name" to title, "artist_name" to artist)
        val results = byFields.takeIf { it.length() > 0 } ?: query("q" to "$artist $title")
        val candidates = List(results.length()) { results.getJSONObject(it) }
            .filterNot { it.optBoolean("instrumental") }
            .filter { durationMs <= 0 || abs(it.optDouble("duration", 0.0) - durationMs / 1000.0) <= MAX_DURATION_GAP_S }
        return candidates.firstOrNull { !it.isNull("syncedLyrics") }
            ?: candidates.firstOrNull { !it.isNull("plainLyrics") }
    }

    private fun query(vararg params: Pair<String, String>): JSONArray {
        val query = params.joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8")}" }
        val connection = (URL("$API?$query").openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            // LRCLIB asks apps to name themselves.
            setRequestProperty("User-Agent", "Tune-Android (https://github.com/UmarTuranov/tune)")
        }
        return try {
            connection.inputStream.bufferedReader().use { JSONArray(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }

    private fun decode(text: String): Lyrics? {
        if (text.isEmpty()) return null
        return runCatching {
            val json = JSONObject(text)
            json.optString("syncedLyrics").takeIf { !json.isNull("syncedLyrics") }?.let(Lyrics::parseSynced)
                ?: json.optString("plainLyrics").takeIf { !json.isNull("plainLyrics") }?.let(Lyrics::parsePlain)
        }.onFailure { Log.w(TAG, "Bad cached lyrics", it) }.getOrNull()
    }

    private fun cacheFile(key: String) = File(dir, key.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")
}
