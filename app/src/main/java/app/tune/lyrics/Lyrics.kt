package app.tune.lyrics

import androidx.compose.runtime.Immutable

/** One line of a song's text; [timeMs] is when it is sung, or -1 when the text has no timing. */
@Immutable
data class LyricLine(val timeMs: Long, val text: String)

@Immutable
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {

    /** The line being sung at [positionMs], or -1 before the first one. */
    fun lineAt(positionMs: Long): Int {
        if (!synced) return -1
        var low = 0
        var high = lines.lastIndex
        var found = -1
        while (low <= high) {
            val middle = (low + high) / 2
            if (lines[middle].timeMs <= positionMs) {
                found = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return found
    }

    companion object {
        private val timeTag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

        /** Reads LRC: "[01:23.45] words". A line with several tags is sung several times. */
        fun parseSynced(lrc: String): Lyrics? {
            val lines = lrc.lineSequence().flatMap { raw ->
                val tags = timeTag.findAll(raw).toList()
                val text = raw.substring(tags.lastOrNull()?.range?.last?.plus(1) ?: 0).trim()
                tags.map { LyricLine(it.toMillis(), text) }
            }.sortedBy { it.timeMs }.toList()
            return lines.takeIf { it.any { line -> line.text.isNotEmpty() } }?.let { Lyrics(it, synced = true) }
        }

        fun parsePlain(text: String): Lyrics? = text.lines()
            .map { LyricLine(-1, it.trim()) }
            .dropWhile { it.text.isEmpty() }
            .takeIf { it.isNotEmpty() }
            ?.let { Lyrics(it, synced = false) }

        private fun MatchResult.toMillis(): Long {
            val (minutes, seconds, fraction) = destructured
            val millis = when (fraction.length) {
                0 -> 0
                1 -> fraction.toInt() * 100
                2 -> fraction.toInt() * 10
                else -> fraction.toInt()
            }
            return (minutes.toLong() * 60 + seconds.toLong()) * 1000 + millis
        }
    }
}
