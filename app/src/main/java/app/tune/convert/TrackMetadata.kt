package app.tune.convert

private const val UNKNOWN_ARTIST = "Неизвестный артист"

private const val NOISE_WORDS =
    "official|offiziell|oficial|music|lyrics?|audio|video|videoclip|visuali[sz]er|hd|hq|4k|mv|clip|" +
        "remaster(?:ed)?|премьера|клип|текст|официальн[а-яё]*"

/**
 * (Official Video), [4K Remaster], 【MV】: a bracket that opens with a noise word.
 * The word ends at a non-letter rather than \b, which ignores Cyrillic on the JVM.
 */
private val bracketNoise = Regex(
    """\s*[(\[【](?:$NOISE_WORDS)(?![\p{L}\p{N}])[^)\]】]*[)\]】]""",
    RegexOption.IGNORE_CASE
)

/** "~ Official Video", "- Official HD Music Video", "Премьера клипа" at the end, without brackets. */
private val trailingNoise = Regex(
    """\s*[~|•\-–—]?\s*(?:official(?:\s+(?:hd|4k))?(?:\s+(?:music|lyric))?\s+(?:video|audio|clip|visuali[sz]er)""" +
        """|(?:music|lyric)\s+video|премьера(?:\s+клипа)?|клип)\s*$""",
    RegexOption.IGNORE_CASE
)

private val hashtags = Regex("""\s*#\S+""")

/** "Song - Artist | Album 2024 | Label": everything after a pipe is promo. */
private val pipeTail = Regex("""\s+[|｜].*$""")

/** Artist «Song» and Artist "Song", common on Russian-language channels. */
private val quotedTitle = Regex("""^(.+?)\s*[«"“](.+?)[»"”]\s*(.*)$""")

private val separators = listOf(" - ", " – ", " — ", " ~ ")
private val wideGap = Regex("""\s{2,}""")
private val channelNoise = Regex(
    """\s*(?:[(\[]\s*(?:official|offiziell|oficial)\s*[)\]]|\b(?:official|offiziell|oficial)\b|VEVO$|\s-\sTopic$)""",
    RegexOption.IGNORE_CASE
)

/** A clean song title and artist out of a video title and its channel name. */
data class TrackMetadata(val title: String, val artist: String) {

    companion object {

        /** "Artist - Title (Official Video)" from yt-dlp; the channel stands in when no artist is named. */
        fun parse(rawTitle: String, uploader: String?): TrackMetadata {
            val text = stripNoise(rawTitle)
            val channel = cleanArtist(uploader.orEmpty())
            return splitArtist(text)?.orderedBy(channel) ?: TrackMetadata(
                title = text.collapseSpaces().ifBlank { rawTitle.trim() },
                artist = channel.ifBlank { UNKNOWN_ARTIST }
            )
        }

        /**
         * For songs saved by an older, weaker parser. The artist is only taken from the
         * title when it matches the one stored, so a name the user typed is never lost.
         */
        fun tidy(title: String, artist: String): TrackMetadata {
            val text = stripNoise(title)
            val cleanArtist = cleanArtist(artist).ifBlank { artist }
            val split = splitArtist(text)
            return if (split != null && sameArtist(split.artist, cleanArtist)) {
                TrackMetadata(split.title, cleanArtist)
            } else {
                TrackMetadata(text.collapseSpaces().ifBlank { title }, cleanArtist)
            }
        }

        private fun stripNoise(raw: String): String {
            var text = raw.replace(hashtags, "").replace(pipeTail, "")
            // Titles stack noise: "Song (Official Video) [4K Remaster]".
            repeat(3) {
                text = text.replace(bracketNoise, "").replace(trailingNoise, "")
            }
            return text.trim().trimEnd('-', '–', '—', '~', '|', ' ')
        }

        private fun splitArtist(text: String): TrackMetadata? {
            separators.firstOrNull { it in text }?.let { separator ->
                val (artist, title) = text.split(separator, limit = 2)
                return pair(artist, title)
            }
            quotedTitle.matchEntire(text)?.let { match ->
                val (artist, title, rest) = match.destructured
                return pair(artist, "$title $rest")
            }
            // "Alphaville   Forever Young": a run of spaces where a dash once stood.
            wideGap.find(text)?.let { gap ->
                return pair(text.substring(0, gap.range.first), text.substring(gap.range.last + 1))
            }
            return null
        }

        /** "Numb - Linkin Park" on the Linkin Park channel: the channel tells which half is the artist. */
        private fun TrackMetadata.orderedBy(channel: String): TrackMetadata =
            if (sameArtist(title, channel) && !sameArtist(artist, channel)) {
                TrackMetadata(title = artist, artist = title)
            } else {
                this
            }

        private fun pair(artist: String, title: String): TrackMetadata? {
            val cleanArtist = artist.collapseSpaces()
            val cleanTitle = title.collapseSpaces().trim('"', '«', '»', '“', '”')
            if (cleanArtist.isBlank() || cleanTitle.isBlank()) return null
            return TrackMetadata(title = cleanTitle, artist = cleanArtist)
        }

        private fun cleanArtist(name: String): String = name.replace(channelNoise, "").collapseSpaces()

        private fun sameArtist(a: String, b: String): Boolean {
            val left = a.normalized()
            val right = b.normalized()
            return left.isNotEmpty() && right.isNotEmpty() && (left in right || right in left)
        }

        private fun String.normalized(): String = lowercase().filter { it.isLetterOrDigit() }

        private fun String.collapseSpaces(): String = trim().replace(wideGap, " ")
    }
}
