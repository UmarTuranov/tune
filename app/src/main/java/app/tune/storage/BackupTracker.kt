package app.tune.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.core.net.toUri
import app.tune.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A library this big without any copy is worth a word. */
private const val FIRST_COPY_MIN_SONGS = 10

/** New songs it takes before a copy counts as behind. */
private const val OUTDATED_MIN_SONGS = 3

/** After "not now" the card waits for this many more new songs. */
private const val SNOOZE_SONGS = 5

private const val KEY_URI = "uri"
private const val KEY_PLACE = "place"
private const val KEY_SAVED_AT = "saved_at"
private const val KEY_IDS = "ids"
private const val KEY_PENDING_IDS = "pending_ids"
private const val KEY_SNOOZED = "snoozed_at"

private val DRIVE_AUTHORITIES = setOf("com.google.android.apps.docs.storage", "com.google.android.apps.docs.storage.legacy")
private val PHONE_AUTHORITIES = setOf(
    "com.android.externalstorage.documents",
    "com.android.providers.downloads.documents",
    "com.android.providers.media.documents"
)

/** Why the library asks for a backup; [missing] is how many songs it would add. */
sealed interface BackupNudge {
    val missing: Int

    data class FirstCopy(override val missing: Int) : BackupNudge
    data class Outdated(override val missing: Int, val place: String) : BackupNudge
}

/**
 * What the last backup holds and where it went: a file Tune can rewrite ([uri] set), or a
 * copy sent to an app such as Telegram, which is sent again to update it.
 */
data class BackupRecord(
    val uri: Uri?,
    val place: String?,
    val savedAt: Long,
    val sourceIds: Set<String>,
    val snoozedAt: Int
) {
    val exists get() = place != null
    val isFile get() = uri != null
}

/**
 * Remembers the last backup and the songs in it, so the library can say when new songs
 * are not in it yet and update it in one tap.
 */
class BackupTracker(private val context: Context) {

    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val _record = MutableStateFlow(read())
    val record: StateFlow<BackupRecord> = _record.asStateFlow()

    /** A copy was written to [uri], or read from it; either way it holds [sourceIds]. */
    fun rememberFile(uri: Uri, sourceIds: Set<String>) {
        keepAccess(uri)
        save(uri, placeOf(uri), sourceIds)
    }

    /** The share sheet is open with a copy of [sourceIds]; it counts once an app is picked. */
    fun shareStarted(sourceIds: Set<String>) = prefs.edit { putStringSet(KEY_PENDING_IDS, sourceIds) }

    /** The person sent the copy to [app], e.g. "Telegram". */
    fun shareFinished(app: String) {
        val ids = prefs.getStringSet(KEY_PENDING_IDS, null) ?: return
        prefs.edit { remove(KEY_PENDING_IDS) }
        save(uri = null, place = app, sourceIds = ids)
    }

    fun snooze(nudge: BackupNudge) {
        prefs.edit { putInt(KEY_SNOOZED, nudge.missing) }
        _record.value = read()
    }

    /** The last backup file, if Tune may still write to it. */
    fun writableUri(): Uri? {
        val uri = _record.value.uri ?: return null
        return uri.takeIf {
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        }
    }

    /** [includeSnoozed]: also when the card was hidden, for the badge that stays meanwhile. */
    fun nudge(songs: List<Song>, record: BackupRecord, includeSnoozed: Boolean = false): BackupNudge? {
        val missing = songs.count { it.sourceId !in record.sourceIds }
        val nudge = when {
            record.place == null -> if (songs.size >= FIRST_COPY_MIN_SONGS) BackupNudge.FirstCopy(missing) else null
            missing >= OUTDATED_MIN_SONGS -> BackupNudge.Outdated(missing, record.place)
            else -> null
        }
        val snoozed = !includeSnoozed && record.snoozedAt > 0 && missing < record.snoozedAt + SNOOZE_SONGS
        return nudge.takeUnless { snoozed }
    }

    private fun save(uri: Uri?, place: String, sourceIds: Set<String>) {
        prefs.edit {
            if (uri != null) putString(KEY_URI, uri.toString()) else remove(KEY_URI)
            putString(KEY_PLACE, place)
            putLong(KEY_SAVED_AT, System.currentTimeMillis())
            putStringSet(KEY_IDS, sourceIds)
            remove(KEY_SNOOZED)
        }
        _record.value = read()
    }

    /** "Google Диск · tune-backup.json", "Телефон · …", or the app that holds the file. */
    private fun placeOf(uri: Uri): String {
        val authority = uri.authority.orEmpty()
        val where = when (authority) {
            in DRIVE_AUTHORITIES -> "Google Диск"
            in PHONE_AUTHORITIES -> "Телефон"
            else -> context.packageManager.resolveContentProvider(authority, 0)
                ?.loadLabel(context.packageManager)?.toString() ?: "Файл"
        }
        return listOfNotNull(where, displayName(uri)).joinToString(" · ")
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    /** Lets "Update" write to the same file after a restart, without the picker. */
    private fun keepAccess(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            .recoverCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
    }

    private fun read() = BackupRecord(
        uri = prefs.getString(KEY_URI, null)?.toUri(),
        place = prefs.getString(KEY_PLACE, null),
        savedAt = prefs.getLong(KEY_SAVED_AT, 0),
        sourceIds = prefs.getStringSet(KEY_IDS, null).orEmpty(),
        snoozedAt = prefs.getInt(KEY_SNOOZED, 0)
    )
}
