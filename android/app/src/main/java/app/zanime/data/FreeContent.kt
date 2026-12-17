package app.zanime.data

import app.zanime.core.double
import app.zanime.core.int
import app.zanime.core.objects
import app.zanime.core.obj
import app.zanime.core.parseJson
import app.zanime.core.str
import app.zanime.core.strings
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder

/*
 * The only works Zanime plays or shows page by page are ones it is allowed to:
 *  - Pepper&Carrot, a webcomic by David Revoy published under CC BY 4.0;
 *  - early Japanese animation that is in the public domain, served by Wikimedia Commons.
 * See docs/CONTENT_PROVIDER_POLICY.md.
 */

data class ComicEpisode(val id: String, val number: Int, val title: String, val pages: Int, val languages: List<String>) {
    val key: String get() = "pc:$id"

    fun language(preferred: String): String = when {
        preferred in languages -> preferred
        "en" in languages -> "en"
        else -> languages.firstOrNull() ?: "en"
    }

    /** Page 0 is the title strip; 1 to [pages] are the comic itself. */
    fun pageUrl(language: String, page: Int): String = "%s/%s/low-res/%s_Pepper-and-Carrot_by-David-Revoy_E%02dP%02d.jpg"
        .format(java.util.Locale.ROOT, PepperCarrot.SOURCES, id, language(language), number, page)

    val pageCount: Int get() = pages + 1
}

object PepperCarrot {
    const val SOURCES = "https://www.peppercarrot.com/0_sources"
    const val LICENSE = "CC BY 4.0"
    const val LICENSE_URL = "https://creativecommons.org/licenses/by/4.0/"
    const val HOME = "https://www.peppercarrot.com"
    private val name = Regex("^ep(\\d+)[_-](.+)$")

    fun parse(text: String): List<ComicEpisode> {
        val array = parseJson(text) as? JsonArray ?: return emptyList()
        return array.filterIsInstance<JsonObject>().mapNotNull { item ->
            val id = item.str("name") ?: return@mapNotNull null
            val match = name.find(id) ?: return@mapNotNull null
            val pages = item.int("total_pages") ?: item.str("total_pages")?.toIntOrNull() ?: return@mapNotNull null
            if (pages !in 1..200) return@mapNotNull null
            ComicEpisode(
                id = id,
                number = match.groupValues[1].toInt(),
                title = match.groupValues[2].replace('-', ' ').replace('_', ' ').trim(),
                pages = pages,
                languages = item.strings("translated_languages"),
            )
        }.sortedBy { it.number }
    }
}

data class VideoVariant(val url: String, val height: Int, val mime: String)

data class Classic(
    val file: String,
    val title: String,
    val originalTitle: String,
    val year: Int,
    val director: String,
    val thumbnail: String?,
    val durationSeconds: Int?,
    /** Real encodes offered by Wikimedia, best first. */
    val variants: List<VideoVariant>,
    val pageUrl: String,
) {
    val key: String get() = "wm:$year:$title"

    /** The best encode at or below [maxHeight], or the smallest one there is. */
    fun preferredVariant(maxHeight: Int = 720): VideoVariant? =
        variants.firstOrNull { it.height <= maxHeight } ?: variants.lastOrNull()
}

object Classics {
    private data class Seed(val file: String, val title: String, val original: String, val year: Int, val director: String)

    /** Hand-picked, all-ages, public domain. */
    private val seeds = listOf(
        Seed(
            "File:Kouichi Jun'ichi - Namakura Gatana (1917) - 4-minute restored version.webm",
            "The Dull Sword", "Namakura Gatana", 1917, "Jun'ichi Kouchi",
        ),
        Seed("File:A Ship of Oranges (1927).webm", "A Ship of Oranges", "Mikan-bune", 1927, "Noburo Ofuji"),
        Seed("File:The Animal Olympics (1928).webm", "The Animal Olympics", "Dobutsu Orimupikku Taikai", 1928, "Yasuji Murata"),
        Seed("File:At The Circus (1931).webm", "At the Circus", "", 1931, "Yasuji Murata"),
    )

    val files: List<String> get() = seeds.map { it.file }

    fun apiUrl(): String = "https://commons.wikimedia.org/w/api.php" +
        "?action=query&format=json&formatversion=2&prop=videoinfo&viprop=" +
        URLEncoder.encode("url|size|derivatives", "UTF-8") +
        "&viurlwidth=500&titles=" + URLEncoder.encode(files.joinToString("|"), "UTF-8")

    fun parse(text: String): List<Classic> {
        val root = parseJson(text) as? JsonObject ?: return emptyList()
        val pages = root.obj("query")?.objects("pages").orEmpty().associateBy { it.str("title") }
        return seeds.mapNotNull { seed ->
            val info = pages[seed.file]?.objects("videoinfo")?.firstOrNull() ?: return@mapNotNull null
            val variants = info.objects("derivatives").mapNotNull { derivative ->
                val url = derivative.str("src") ?: return@mapNotNull null
                val mime = derivative.str("type")?.substringBefore(';')?.trim() ?: return@mapNotNull null
                val height = derivative.int("height") ?: return@mapNotNull null
                if (mime != "video/webm" && mime != "video/mp4") return@mapNotNull null
                if (!url.startsWith("https://upload.wikimedia.org/") || height <= 0) return@mapNotNull null
                VideoVariant(url, height, mime)
            }
                .sortedWith(compareByDescending<VideoVariant> { it.height }.thenBy { !it.url.contains("vp9") })
                .distinctBy { it.height }
            if (variants.isEmpty()) return@mapNotNull null
            Classic(
                file = seed.file,
                title = seed.title,
                originalTitle = seed.original,
                year = seed.year,
                director = seed.director,
                thumbnail = info.str("thumburl"),
                durationSeconds = info.double("duration")?.toInt(),
                variants = variants,
                pageUrl = info.str("descriptionurl") ?: "https://commons.wikimedia.org",
            )
        }
    }
}
