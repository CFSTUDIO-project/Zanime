package app.zanime.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class VideoSite(val code: String, val label: String) {
    YOUTUBE("yt", "YouTube"),
    DAILYMOTION("dm", "Dailymotion");

    companion object {
        fun fromCode(code: String?) = entries.firstOrNull { it.code == code }
    }
}

/**
 * A video that its own host lets other apps embed. Only identifiers are kept and each one is
 * checked against the host's format, so nothing taken from a link can reach the player page.
 */
class VideoRef private constructor(val site: VideoSite, val videoId: String?, val playlistId: String?) {

    /** Where the same video lives on the host's own site. Used for "open on YouTube". */
    val watchUrl: String
        get() = when (site) {
            VideoSite.YOUTUBE -> when {
                videoId != null && playlistId != null -> "https://www.youtube.com/watch?v=$videoId&list=$playlistId"
                videoId != null -> "https://www.youtube.com/watch?v=$videoId"
                else -> "https://www.youtube.com/playlist?list=$playlistId"
            }
            VideoSite.DAILYMOTION -> "https://www.dailymotion.com/video/$videoId"
        }

    val thumbnail: String?
        get() = when {
            videoId == null -> null
            site == VideoSite.YOUTUBE -> "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            else -> "https://www.dailymotion.com/thumbnail/video/$videoId"
        }

    override fun equals(other: Any?) =
        other is VideoRef && site == other.site && videoId == other.videoId && playlistId == other.playlistId

    override fun hashCode() = listOf(site, videoId, playlistId).hashCode()

    override fun toString() = "VideoRef(${site.code}, $videoId, $playlistId)"

    companion object {
        private val youtubeVideo = Regex("^[A-Za-z0-9_-]{11}$")
        private val youtubeList = Regex("^[A-Za-z0-9_-]{10,80}$")
        private val dailymotionVideo = Regex("^[A-Za-z0-9]{4,16}$")

        private val youtubeHosts = setOf(
            "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
            "youtube-nocookie.com", "www.youtube-nocookie.com",
        )
        private val dailymotionHosts = setOf("dailymotion.com", "www.dailymotion.com")

        fun youtube(videoId: String?, playlistId: String? = null): VideoRef? {
            val video = videoId?.takeIf { youtubeVideo.matches(it) }
            // "RD..." lists are auto-made mixes, which the embedded player refuses.
            val list = playlistId?.takeIf { youtubeList.matches(it) && !it.startsWith("RD") }
            return if (video == null && list == null) null else VideoRef(VideoSite.YOUTUBE, video, list)
        }

        fun dailymotion(videoId: String?): VideoRef? =
            videoId?.takeIf { dailymotionVideo.matches(it) }?.let { VideoRef(VideoSite.DAILYMOTION, it, null) }

        /** Rebuilds a reference from screen arguments, where nothing can be trusted. */
        fun of(site: String?, videoId: String?, playlistId: String?): VideoRef? = when (VideoSite.fromCode(site)) {
            VideoSite.YOUTUBE -> youtube(videoId, playlistId)
            VideoSite.DAILYMOTION -> dailymotion(videoId)
            null -> null
        }

        /** AniList's `trailer { site id }`. */
        fun trailer(site: String?, id: String?): VideoRef? = when (site?.lowercase()) {
            "youtube" -> youtube(id)
            "dailymotion" -> dailymotion(id)
            else -> null
        }

        /** Recognises the links people and catalogs use for a YouTube or Dailymotion video. */
        fun parse(url: String): VideoRef? {
            val link = url.trim().toHttpUrlOrNull() ?: return null
            if (!link.isHttps) return null
            val host = link.host
            val path = link.pathSegments.filter { it.isNotEmpty() }
            return when {
                host == "youtu.be" -> youtube(path.firstOrNull(), link.queryParameter("list"))
                host in youtubeHosts -> when (path.firstOrNull()) {
                    "watch" -> youtube(link.queryParameter("v"), link.queryParameter("list"))
                    "playlist" -> youtube(null, link.queryParameter("list"))
                    "embed" ->
                        if (path.getOrNull(1) == "videoseries") youtube(null, link.queryParameter("list"))
                        else youtube(path.getOrNull(1), link.queryParameter("list"))
                    "shorts", "live", "v" -> youtube(path.getOrNull(1))
                    else -> null
                }
                host == "dai.ly" -> dailymotion(path.firstOrNull())
                host in dailymotionHosts -> when (path.firstOrNull()) {
                    // Older addresses look like /video/x2abcd_some-title_news.
                    "video" -> dailymotion(path.getOrNull(1)?.substringBefore('_'))
                    "embed" -> if (path.getOrNull(1) == "video") dailymotion(path.getOrNull(2)) else null
                    else -> null
                }
                else -> null
            }
        }
    }
}
