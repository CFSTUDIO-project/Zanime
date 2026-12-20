package app.zanime.data

/**
 * The small pages that host the official players. Each one only ever contains identifiers that
 * were checked by [VideoRef] or [SpotifyLink], so no text from a link is run as script.
 *
 * Pages report back through `console.log("zanime:...")`. The app reads those lines and nothing
 * else, so there is no script bridge into the app.
 */
object EmbedHtml {
    /**
     * The address the page claims to be served from. YouTube asks apps that embed its player to
     * identify themselves with their app id, and rejects players that send no referrer (error 153).
     */
    const val BASE_URL = "https://app.zanime/"

    const val READY = "zanime:ready"
    const val TIMEOUT = "zanime:timeout"
    const val SCRIPT_FAILED = "zanime:script"
    const val ERROR_PREFIX = "zanime:error:"

    private const val HEAD = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">"""

    fun youtube(ref: VideoRef): String {
        require(ref.site == VideoSite.YOUTUBE) { "Not a YouTube reference" }
        val video = ref.videoId?.let { "videoId:'$it'," }.orEmpty()
        val list = ref.playlistId?.let { "listType:'playlist',list:'$it'," }.orEmpty()
        return """$HEAD
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:absolute;left:0;top:0;width:100%;height:100%;border:0}</style>
</head><body><div id="p"></div>
<script>
var wait=setTimeout(function(){console.log('$TIMEOUT')},15000);
function onYouTubeIframeAPIReady(){
  window.zp=new YT.Player('p',{width:'100%',height:'100%',host:'https://www.youtube-nocookie.com',${video}
    playerVars:{${list}playsinline:1,rel:0,autoplay:1,fs:1},
    events:{
      onReady:function(){clearTimeout(wait);console.log('$READY')},
      onError:function(e){clearTimeout(wait);console.log('$ERROR_PREFIX'+e.data)}
    }});
}
</script>
<script src="https://www.youtube.com/iframe_api" onerror="console.log('$SCRIPT_FAILED')"></script>
</body></html>"""
    }

    fun dailymotion(ref: VideoRef): String {
        require(ref.site == VideoSite.DAILYMOTION && ref.videoId != null) { "Not a Dailymotion reference" }
        return """$HEAD
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{position:absolute;left:0;top:0;width:100%;height:100%;border:0}</style>
</head><body>
<iframe src="https://www.dailymotion.com/embed/video/${ref.videoId}?autoplay=1&sharing-enable=false" allow="autoplay; fullscreen; picture-in-picture" allowfullscreen onload="console.log('$READY')"></iframe>
</body></html>"""
    }

    fun spotify(link: SpotifyLink): String = """$HEAD
<style>html,body{margin:0;height:100%;background:#0E0C13;overflow:hidden}iframe{display:block;border:0;width:100%;height:100%}</style>
</head><body>
<iframe src="${link.embedUrl}" allow="autoplay; clipboard-write; encrypted-media; fullscreen; picture-in-picture" onload="console.log('$READY')"></iframe>
</body></html>"""
}
