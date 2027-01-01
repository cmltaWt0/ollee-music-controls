package dev.olle.musicbridge

/** Short ASCII messages shared with watch/music.js. */
object Protocol {
    // Watch -> phone
    const val OPEN = "?"
    const val TOGGLE = "P"
    const val NEXT = "N"
    const val PREVIOUS = "B"
    const val SWITCH = "W"
    const val CLOSE = "X"

    // Phone -> watch
    const val HELLO = "H"
    const val ACK = "K"

    private const val MAX_WRITE = 20 // the Forge service's limit
    private const val TITLE_WRITES = 2

    fun state(now: NowPlaying?) = when {
        now == null -> "S-"
        else -> "S" + (if (now.playing) "1" else "0") + (if (now.laptop) "L" else "P")
    }

    /** "T" starts a title and "U" continues it. [title] must be ASCII already. */
    fun title(title: String): List<String> = title
        .filter { it in ' '..'~' }
        .trim()
        .chunked(MAX_WRITE - 1)
        .take(TITLE_WRITES)
        .mapIndexed { i, part -> (if (i == 0) "T" else "U") + part }
}

data class NowPlaying(val playing: Boolean, val laptop: Boolean, val title: String)

/**
 * Which player a press controls: the one switched to by hand, else one that is
 * playing (the last-used one first), else the last-used one so play resumes
 * what was paused, else the system's first.
 */
fun <T> pickPlayer(players: List<T>, pinned: T?, last: T?, isPlaying: (T) -> Boolean): T? {
    players.firstOrNull { it == pinned }?.let { return it }
    val known = players.firstOrNull { it == last }
    if (known != null && isPlaying(known)) return known
    return players.firstOrNull(isPlaying) ?: known ?: players.firstOrNull()
}

/** The player after [current], wrapping around. */
fun <T> nextPlayer(players: List<T>, current: T?): T? =
    if (players.isEmpty()) null else players[(players.indexOf(current) + 1) % players.size]
