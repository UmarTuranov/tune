package app.tune.recommend

import androidx.compose.runtime.Immutable
import app.tune.data.Song
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

/** A ready-to-play selection from the library, also offered as a playlist to save. */
@Immutable
data class Mix(
    val key: String,
    val title: String,
    val subtitle: String,
    val songs: List<Song>
) {
    val covers: List<String> get() = songs.mapNotNull { it.artworkPath }.distinct().take(4)
}

/** Builds mixes from what the user already has: plays, hearts, dates and artists. Works offline. */
object Mixes {

    private const val MIN_SONGS = 3
    private const val MAX_SONGS = 30
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val TOP_ARTISTS = 3
    private const val MIN_NAME_LENGTH = 2
    private val artistSeparators = Regex(
        """\s*(?:,|&|\s(?:feat\.?|ft\.?|x|vs\.?|и)\s)\s*""",
        RegexOption.IGNORE_CASE
    )
    private const val KEY_FAVORITES = "favorites"
    private val MOODS = listOf("В дорогу", "Для тренировки", "Вечер", "Фокус", "Под настроение")

    /**--------------------------------------------------------------------------------------------
     * Station
     *-------------------------------------------------------------------------------------------*/

    /**
     * The whole library in a shuffled order that leans to hearted, often played and new songs
     * and keeps what was just heard for later.
     */
    fun station(songs: List<Song>, now: Long, random: Random = Random.Default): List<Song> {
        val ordered = songs.sortedByDescending { song ->
            // Weighted random order: a bigger weight pushes the key towards 1.
            random.nextDouble().pow(1.0 / weight(song, now))
        }
        return spreadArtists(ordered)
    }

    private fun weight(song: Song, now: Long): Double {
        var weight = 1.0 + ln(1.0 + song.playCount)
        if (song.isFavorite) weight += 2.0
        if (now - song.addedAt < 7 * DAY_MS) weight += 1.0
        val lastPlayed = song.lastPlayedAt
        if (lastPlayed != null && now - lastPlayed < 3 * 60 * 60 * 1000L) weight *= 0.2
        return weight
    }

    /** Moves a song down when it would follow a song by the same artist. */
    private fun spreadArtists(songs: List<Song>): List<Song> {
        val left = songs.toMutableList()
        val result = ArrayList<Song>(songs.size)
        while (left.isNotEmpty()) {
            val previous = result.lastOrNull()?.artist
            val index = left.indexOfFirst { !it.artist.equals(previous, ignoreCase = true) }.takeIf { it >= 0 } ?: 0
            result += left.removeAt(index)
        }
        return result
    }

    /**--------------------------------------------------------------------------------------------
     * Mixes
     *-------------------------------------------------------------------------------------------*/

    /** Mixes worth showing now, best first; each has at least [MIN_SONGS] songs. */
    fun build(songs: List<Song>, now: Long): List<Mix> = listOfNotNull(
        onRepeat(songs),
        favorites(songs),
        fresh(songs, now),
        forgotten(songs, now)
    ) + artists(songs)

    /** Mixes to save as playlists, without the names the user already has. */
    fun playlistIdeas(songs: List<Song>, existingNames: Collection<String>, now: Long): List<Mix> {
        val taken = existingNames.map { it.trim().lowercase() }.toSet()
        return build(songs, now).filter { it.key != KEY_FAVORITES && it.title.lowercase() !in taken }
    }

    /** Names to offer when the user creates a playlist by hand. */
    fun nameIdeas(songs: List<Song>, existingNames: Collection<String>, now: Long): List<String> {
        val taken = existingNames.map { it.trim().lowercase() }.toSet()
        return (playlistIdeas(songs, existingNames, now).map { it.title } + MOODS)
            .filter { it.lowercase() !in taken }
            .distinct()
            .take(6)
    }

    private fun onRepeat(songs: List<Song>) = mix(
        key = "repeat",
        title = "На повторе",
        subtitle = "Что вы слушаете чаще всего",
        songs = songs.filter { it.playCount > 1 }.sortedByDescending { it.playCount }
    )

    private fun favorites(songs: List<Song>) = mix(
        key = KEY_FAVORITES,
        title = "Любимое",
        subtitle = "Песни с сердечком",
        songs = songs.filter { it.isFavorite }.shuffled()
    )

    private fun fresh(songs: List<Song>, now: Long) = mix(
        key = "fresh",
        title = "Свежие находки",
        subtitle = "Добавлены недавно",
        songs = songs.filter { now - it.addedAt < 14 * DAY_MS }.sortedByDescending { it.addedAt }
    )

    private fun forgotten(songs: List<Song>, now: Long) = mix(
        key = "forgotten",
        title = "Давно не звучало",
        subtitle = "Не играли три недели",
        songs = songs
            .filter { now - (it.lastPlayedAt ?: it.addedAt) > 21 * DAY_MS }
            .sortedBy { it.lastPlayedAt ?: it.addedAt }
    )

    /**
     * One mix per artist with enough songs. A song counts for an artist named in its artist
     * field, in a duet or feat., or in its title: "Under Pressure (feat. Queen)" and a song
     * saved with artist and title swapped still land in the right mix.
     */
    private fun artists(songs: List<Song>): List<Mix> {
        // Display name for each normalized artist, as most songs spell it.
        val names = songs
            .flatMap { artistNames(it.artist) }
            .groupBy { it.lowercase() }
            .mapValues { (_, spellings) -> spellings.groupingBy { it }.eachCount().maxBy { it.value }.key }
        return names.values
            .map { artist -> artist to songs.filter(mentions(artist)) }
            .filter { (_, artistSongs) -> artistSongs.size >= MIN_SONGS }
            // "Simon & Garfunkel" and "Simon" may cover the same songs: keep the full name.
            .sortedByDescending { (artist, _) -> artist.length }
            .distinctBy { (_, artistSongs) -> artistSongs.map { it.id }.toSet() }
            .sortedByDescending { (_, artistSongs) -> artistSongs.sumOf { it.playCount } + artistSongs.size }
            .take(TOP_ARTISTS)
            .mapNotNull { (artist, artistSongs) ->
                mix(
                    key = "artist:${artist.lowercase()}",
                    title = "Всё от $artist",
                    subtitle = "Артист",
                    songs = artistSongs.sortedByDescending { it.playCount }
                )
            }
    }

    /** The whole field and each name in it: "Queen & David Bowie", "Artist feat. Guest". */
    internal fun artistNames(field: String): List<String> =
        (listOf(field) + field.split(artistSeparators))
            .map { it.trim() }
            .filter { it.length >= MIN_NAME_LENGTH }
            .distinct()

    private fun mentions(artist: String): (Song) -> Boolean {
        // Whole words only, so "Queen" does not match "Queensryche".
        val word = Regex(
            "(?<![\\p{L}\\p{N}])${Regex.escape(artist)}(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )
        return { song ->
            artistNames(song.artist).any { it.equals(artist, ignoreCase = true) } || word.containsMatchIn(song.title)
        }
    }

    private fun mix(key: String, title: String, subtitle: String, songs: List<Song>): Mix? =
        if (songs.size < MIN_SONGS) null else Mix(key, title, subtitle, songs.take(MAX_SONGS))
}
