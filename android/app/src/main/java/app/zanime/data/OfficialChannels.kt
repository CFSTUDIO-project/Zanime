package app.zanime.data

import java.time.OffsetDateTime

/**
 * A YouTube channel run by the company that holds the rights to the shows on it. Zanime lists
 * what these channels publish and plays it in YouTube's own embedded player. Nothing is copied.
 *
 * The ids were read from YouTube itself by tools/probe_sources.py on 2026-12-18, together with
 * each channel's name and handle. They are not typed from memory. Run that probe again to check.
 */
data class OfficialChannel(val id: String, val name: String, val handle: String, val language: String) {
    val pageUrl: String get() = "https://www.youtube.com/channel/$id"
}

object OfficialChannels {
    val all: List<OfficialChannel> = listOf(
        OfficialChannel("UCxxnxya_32jcKj4yN1_kD7A", "Muse Indonesia", "@MuseIndonesia", "id"),
        OfficialChannel("UCUn0hEbVJc273anl_0ozDMQ", "Ani-One Indonesia", "@AniOneID", "id"),
        OfficialChannel("UCGbshtvS9t-8CW11W7TooQg", "Muse Asia", "@MuseAsia", "en"),
        OfficialChannel("UC67pLBZ_z4Gd46t6mW7uHjA", "Ani-One India", "@AniOneIN", "en"),
        OfficialChannel("UCZGEjiTMwMv-Mf-t3VLBlJQ", "Ani-One Philippines", "@AniOnePhilippines", "en"),
        OfficialChannel("UCejtUitnpnf8Be-v5NuDSLw", "GUNDAM CHANNEL INTL", "@GundamInfo", "en"),
    )

    /** The channels in the person's language first, so the first one is the most useful to them. */
    fun orderedFor(language: String?): List<OfficialChannel> {
        // Java still reports Indonesian as "in" on some phones.
        val wanted = if (language == "in") "id" else language
        return all.sortedBy { if (it.language == wanted) 0 else 1 }
    }
}

/** One upload of an official channel. [id] has already been checked against YouTube's id format. */
data class OfficialVideo(val id: String, val title: String, val publishedAt: Long?, val channel: String) {
    val ref: VideoRef? get() = VideoRef.youtube(id)
    val thumbnail: String? get() = ref?.thumbnail
}

/**
 * Reads the public Atom feed that YouTube publishes for every channel. Only the video id, title
 * and date are kept; the title is shown as plain text and the id is checked before it is used.
 */
object YouTubeFeed {
    const val MAX = 15
    private const val TITLE_LIMIT = 160

    fun feedUrl(channelId: String) = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"

    private val entry = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
    private val videoId = Regex("<yt:videoId>([A-Za-z0-9_-]{11})</yt:videoId>")
    private val title = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
    private val published = Regex("<published>([^<]+)</published>")
    private val entities = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos);")
    private val spaces = Regex("\\s+")

    fun parse(xml: String, channel: OfficialChannel): List<OfficialVideo> =
        entry.findAll(xml).mapNotNull { match ->
            val block = match.groupValues[1]
            val id = videoId.find(block)?.groupValues?.get(1) ?: return@mapNotNull null
            val text = clean(title.find(block)?.groupValues?.get(1) ?: return@mapNotNull null)
            // These channels start the titles of their Shorts and highlight clips with a hashtag.
            if (text.isEmpty() || text.startsWith("#")) return@mapNotNull null
            OfficialVideo(id, text, published.find(block)?.groupValues?.get(1)?.let { time(it) }, channel.name)
        }.distinctBy { it.id }.take(MAX).toList()

    internal fun clean(raw: String): String {
        val plain = entities.replace(raw) { decode(it.groupValues[1]) }
        val line = plain.filterNot { it.isISOControl() && it != '\n' && it != '\t' }.replace(spaces, " ").trim()
        val cut = line.take(TITLE_LIMIT)
        return if (cut.isNotEmpty() && cut.last().isHighSurrogate()) cut.dropLast(1) else cut
    }

    private fun decode(name: String): String = when {
        name == "amp" -> "&"
        name == "lt" -> "<"
        name == "gt" -> ">"
        name == "quot" -> "\""
        name == "apos" -> "'"
        name.startsWith("#x") -> codePoint(name.drop(2).toIntOrNull(16))
        else -> codePoint(name.drop(1).toIntOrNull())
    }

    private fun codePoint(value: Int?): String =
        if (value != null && value >= 32 && Character.isValidCodePoint(value)) String(Character.toChars(value)) else ""

    private fun time(text: String): Long? =
        try {
            OffsetDateTime.parse(text.trim()).toInstant().toEpochMilli()
        } catch (e: Exception) {
            null
        }
}
