package com.nexura.music.data

data class LyricLine(val timeMs: Long?, val text: String)

object LyricsParser {
    private val timestamp = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

    fun parse(raw: String): List<LyricLine> {
        val parsed = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { source ->
            val matches = timestamp.findAll(source).toList()
            val text = source.replace(timestamp, "").trim()
            if (matches.isEmpty()) {
                if (text.isNotBlank()) parsed += LyricLine(null, text)
            } else {
                matches.forEach { match ->
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fraction = match.groupValues[3]
                    val millis = when (fraction.length) {
                        1 -> (fraction.toLongOrNull() ?: 0L) * 100L
                        2 -> (fraction.toLongOrNull() ?: 0L) * 10L
                        3 -> fraction.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    if (text.isNotBlank()) parsed += LyricLine((minutes * 60L + seconds) * 1000L + millis, text)
                }
            }
        }
        return parsed.sortedWith(compareBy<LyricLine> { it.timeMs ?: Long.MAX_VALUE })
    }

    fun activeLine(lines: List<LyricLine>, positionMs: Long): Int {
        var active = -1
        lines.forEachIndexed { index, line ->
            val time = line.timeMs ?: return@forEachIndexed
            if (time <= positionMs) active = index
        }
        return active
    }
}
