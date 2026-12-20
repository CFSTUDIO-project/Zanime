package app.zanime.data

import android.content.Context
import app.zanime.core.fetch
import app.zanime.core.objects
import app.zanime.core.parseJson
import app.zanime.core.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** What Spotify's public oEmbed answer tells about a link: a name and a picture. No account needed. */
data class SpotifyMeta(val title: String, val thumbnail: String?) {
    companion object {
        fun parse(text: String): SpotifyMeta? {
            val json = runCatching { parseJson(text) as? JsonObject }.getOrNull() ?: return null
            val title = json.str("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val picture = json.str("thumbnail_url")?.takeIf { it.startsWith("https://") }
            return SpotifyMeta(title.take(120), picture)
        }
    }
}

data class SavedSong(val link: SpotifyLink, val title: String, val thumbnail: String?)

/**
 * What is playing in the Music tab and the links the person saved. Everything stays on this phone.
 * Zanime plays nothing itself: the audio comes from Spotify's own embedded player.
 */
class SpotifyStore(context: Context, private val http: OkHttpClient) {
    private val prefs = context.getSharedPreferences("spotify", Context.MODE_PRIVATE)
    private val saved = MutableStateFlow(read())
    private val current = MutableStateFlow<SpotifyLink?>(null)
    private val names = MutableStateFlow<Map<String, SpotifyMeta>>(emptyMap())

    val songs: StateFlow<List<SavedSong>> = saved.asStateFlow()
    val nowPlaying: StateFlow<SpotifyLink?> = current.asStateFlow()

    /** Names fetched this session, by link key. */
    val described: StateFlow<Map<String, SpotifyMeta>> = names.asStateFlow()

    fun play(link: SpotifyLink) {
        current.value = link
    }

    fun stop() {
        current.value = null
    }

    fun isSaved(link: SpotifyLink) = saved.value.any { it.link == link }

    fun save(link: SpotifyLink, meta: SpotifyMeta?, fallbackTitle: String) {
        if (isSaved(link)) return
        val song = SavedSong(link, meta?.title ?: fallbackTitle, meta?.thumbnail)
        write((listOf(song) + saved.value).take(MAX_SAVED))
    }

    fun remove(link: SpotifyLink) {
        write(saved.value.filterNot { it.link == link })
    }

    /** Asks Spotify for the name and picture. Null when it can't be reached or doesn't know the link. */
    suspend fun describe(link: SpotifyLink): SpotifyMeta? {
        names.value[link.key]?.let { return it }
        val request = Request.Builder()
            .url(
                HttpUrl.Builder()
                    .scheme("https")
                    .host("open.spotify.com")
                    .addPathSegment("oembed")
                    .addQueryParameter("url", link.url)
                    .build(),
            )
            .build()
        val meta = try {
            val result = http.fetch(request)
            if (result.ok) SpotifyMeta.parse(result.body) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null
        names.update { it + (link.key to meta) }
        return meta
    }

    private fun write(next: List<SavedSong>) {
        saved.value = next
        val json = JsonArray(
            next.map {
                JsonObject(
                    buildMap {
                        put("k", JsonPrimitive(it.link.key))
                        put("t", JsonPrimitive(it.title))
                        it.thumbnail?.let { picture -> put("i", JsonPrimitive(picture)) }
                    },
                )
            },
        )
        prefs.edit().putString("saved", json.toString()).apply()
    }

    private fun read(): List<SavedSong> = runCatching {
        val root = parseJson(prefs.getString("saved", "[]") ?: "[]") as JsonArray
        root.filterIsInstance<JsonObject>().mapNotNull { item ->
            val link = SpotifyLink.fromKey(item.str("k")) ?: return@mapNotNull null
            SavedSong(link, item.str("t") ?: return@mapNotNull null, item.str("i"))
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val MAX_SAVED = 100
    }
}
