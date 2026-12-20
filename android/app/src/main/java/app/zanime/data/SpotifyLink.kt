package app.zanime.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class SpotifyType(val path: String) {
    TRACK("track"),
    ALBUM("album"),
    PLAYLIST("playlist"),
    ARTIST("artist"),
    SHOW("show"),
    EPISODE("episode");

    companion object {
        fun fromPath(path: String?) = entries.firstOrNull { it.path == path }
    }
}

/** Something on Spotify that its official embedded player can show. */
class SpotifyLink private constructor(val type: SpotifyType, val id: String) {
    val url: String get() = "https://open.spotify.com/${type.path}/$id"

    /** Spotify's own player page. The theme number 0 is its dark look. */
    val embedUrl: String get() = "https://open.spotify.com/embed/${type.path}/$id?utm_source=generator&theme=0"

    /** Spotify's documented heights: a compact bar for a single item, a tall list for collections. */
    val embedHeightDp: Int get() = if (type == SpotifyType.TRACK || type == SpotifyType.EPISODE) 152 else 352

    /** Stable text form for saving. */
    val key: String get() = "${type.path}:$id"

    override fun equals(other: Any?) = other is SpotifyLink && type == other.type && id == other.id
    override fun hashCode() = key.hashCode()
    override fun toString() = "SpotifyLink($key)"

    companion object {
        private val idPattern = Regex("^[A-Za-z0-9]{22}$")
        private val region = Regex("^intl-[A-Za-z]{2,4}(-[A-Za-z]{2,4})?$")
        private val embeddedLink = Regex("""https?://open\.spotify\.com/[^\s<>"']+|spotify:[a-z]+:[A-Za-z0-9]{22}""")

        private fun of(type: SpotifyType?, id: String?): SpotifyLink? =
            if (type != null && id != null && idPattern.matches(id)) SpotifyLink(type, id) else null

        fun fromKey(key: String?): SpotifyLink? {
            val parts = key?.split(':') ?: return null
            return if (parts.size == 2) of(SpotifyType.fromPath(parts[0]), parts[1]) else null
        }

        /** Reads one link: an address from the Spotify app or website, or a spotify: URI. */
        fun parse(text: String): SpotifyLink? {
            val value = text.trim()
            if (value.startsWith("spotify:")) {
                val parts = value.split(':')
                return if (parts.size == 3) of(SpotifyType.fromPath(parts[1]), parts[2]) else null
            }
            val link = value.toHttpUrlOrNull() ?: return null
            if (!link.isHttps || link.host != "open.spotify.com") return null
            val path = link.pathSegments.filter { it.isNotEmpty() }.toMutableList()
            if (path.firstOrNull()?.let { region.matches(it) } == true) path.removeAt(0)
            if (path.firstOrNull() == "embed") path.removeAt(0)
            return of(SpotifyType.fromPath(path.getOrNull(0)), path.getOrNull(1))
        }

        /** Finds the first Spotify link inside text that was shared from another app. */
        fun find(text: String): SpotifyLink? = embeddedLink.findAll(text).firstNotNullOfOrNull { parse(it.value) }

        /** Spotify's short links hide the real address behind a redirect that Zanime does not follow. */
        fun isShortLink(text: String): Boolean = text.trim().toHttpUrlOrNull()?.host == "spotify.link"
    }
}
