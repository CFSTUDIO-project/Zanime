package app.zanime.ui.nav

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.zanime.R
import app.zanime.data.SpotifyLink
import app.zanime.data.VideoRef
import app.zanime.model.Kind
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalNavScope
import app.zanime.ui.LocalSettings
import app.zanime.ui.LocalSharedScope
import app.zanime.ui.classics.ClassicsScreen
import app.zanime.ui.classics.PlayerScreen
import app.zanime.ui.comics.ComicsScreen
import app.zanime.ui.comics.ReaderScreen
import app.zanime.ui.detail.DetailScreen
import app.zanime.ui.history.HistoryScreen
import app.zanime.ui.home.HomeScreen
import app.zanime.ui.official.OfficialScreen
import app.zanime.ui.music.MusicScreen
import app.zanime.ui.profile.EditProfileScreen
import app.zanime.ui.profile.ProfileScreen
import app.zanime.ui.search.SearchScreen
import app.zanime.ui.settings.SettingsScreen
import app.zanime.ui.theme.ZColors
import app.zanime.ui.web.VideoScreen
import app.zanime.ui.web.WebPolicy
import app.zanime.ui.web.WebViewerScreen

object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val MUSIC = "music"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val SEARCH = "search?genre={genre}&tag={tag}&type={type}"
    const val DETAIL = "detail/{id}?from={from}"
    const val COMICS = "comics"
    const val READER = "reader/{episode}"
    const val CLASSICS = "classics"
    const val OFFICIAL = "official"
    const val PLAYER = "player/{key}"
    const val EDIT_PROFILE = "edit-profile"
    const val WEB = "web/{url}?title={title}"
    const val VIDEO = "video/{site}?v={v}&list={list}&title={title}"
}

/** Screen changes, so screens do not need to know about route strings. */
class ZNav(private val controller: NavHostController) {
    fun back() {
        controller.popBackStack()
    }

    fun tab(route: String) {
        controller.navigate(route) {
            popUpTo(controller.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun detail(id: Int, from: String) = controller.navigate("detail/$id?from=${Uri.encode(from)}")

    fun search(genre: String? = null, tag: String? = null, kind: Kind? = null) {
        val query = listOfNotNull(
            genre?.let { "genre=${Uri.encode(it)}" },
            tag?.let { "tag=${Uri.encode(it)}" },
            kind?.let { "type=${it.name}" },
        ).joinToString("&")
        controller.navigate(if (query.isEmpty()) "search" else "search?$query")
    }

    fun comics() = controller.navigate(Routes.COMICS)
    fun reader(episode: Int) = controller.navigate("reader/$episode")

    /** Moves to another episode without stacking readers on top of each other. */
    fun nextEpisode(episode: Int) = controller.navigate("reader/$episode") {
        popUpTo(Routes.READER) { inclusive = true }
    }
    fun classics() = controller.navigate(Routes.CLASSICS)
    fun official() = controller.navigate(Routes.OFFICIAL)
    fun player(key: String) = controller.navigate("player/${Uri.encode(key)}")
    fun editProfile() = controller.navigate(Routes.EDIT_PROFILE)

    /** Opens an official page in Zanime's own browser window. Anything that is not https is ignored. */
    fun web(url: String, title: String? = null) {
        if (!WebPolicy.isOpenable(url)) return
        val suffix = title?.let { "?title=${NavText.pack(it)}" }.orEmpty()
        controller.navigate("web/${NavText.pack(url)}$suffix")
    }

    /** Plays a video from its official host in the in-app player. */
    fun video(ref: VideoRef, title: String? = null) {
        val query = listOfNotNull(
            ref.videoId?.let { "v=$it" },
            ref.playlistId?.let { "list=$it" },
            title?.let { "title=${NavText.pack(it)}" },
        ).joinToString("&")
        controller.navigate("video/${ref.site.code}" + if (query.isEmpty()) "" else "?$query")
    }

    /** A YouTube or Dailymotion link plays in the player; any other page opens in the browser window. */
    fun open(url: String, title: String? = null) {
        val ref = VideoRef.parse(url)
        if (ref != null) video(ref, title) else web(url, title)
    }
}

private data class Tab(val route: String, val icon: Int, val label: Int)

private val tabs = listOf(
    Tab(Routes.HOME, R.drawable.ic_home, R.string.nav_home),
    Tab(Routes.HISTORY, R.drawable.ic_history, R.string.nav_history),
    Tab(Routes.MUSIC, R.drawable.ic_music, R.string.nav_music),
    Tab(Routes.PROFILE, R.drawable.ic_profile, R.string.nav_profile),
    Tab(Routes.SETTINGS, R.drawable.ic_settings, R.string.nav_settings),
)

private fun optionalText(name: String) = navArgument(name) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

private fun number(name: String) = navArgument(name) { type = NavType.IntType }

private fun NavGraphBuilder.screen(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(route, arguments) { entry ->
        CompositionLocalProvider(LocalNavScope provides this) { content(entry) }
    }
}

@Composable
fun MainApp(linkedTitle: Int?, onLinkConsumed: () -> Unit, sharedMusic: SpotifyLink?, onMusicConsumed: () -> Unit) {
    val controller = rememberNavController()
    val nav = remember(controller) { ZNav(controller) }
    val graph = LocalGraph.current
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val still = LocalSettings.current.reduceMotion
    val onTab = route == null || tabs.any { it.route == route }

    LaunchedEffect(linkedTitle) {
        if (linkedTitle != null) {
            nav.detail(linkedTitle, "link")
            onLinkConsumed()
        }
    }
    // A Spotify link shared from the Spotify app starts playing in the Music tab.
    LaunchedEffect(sharedMusic) {
        if (sharedMusic != null) {
            graph.music.play(sharedMusic)
            nav.tab(Routes.MUSIC)
            onMusicConsumed()
        }
    }

    Scaffold(
        containerColor = ZColors.Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = onTab,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                BottomBar(route, nav::tab)
            }
        },
    ) { padding ->
        SharedTransitionLayout(Modifier.padding(padding)) {
            CompositionLocalProvider(LocalSharedScope provides this) {
                NavHost(
                    navController = controller,
                    startDestination = Routes.HOME,
                    enterTransition = {
                        if (still) EnterTransition.None else fadeIn(tween(240)) + slideInHorizontally(tween(280)) { it / 14 }
                    },
                    exitTransition = { if (still) ExitTransition.None else fadeOut(tween(140)) },
                    popEnterTransition = { if (still) EnterTransition.None else fadeIn(tween(220)) },
                    popExitTransition = {
                        if (still) ExitTransition.None else fadeOut(tween(160)) + slideOutHorizontally(tween(240)) { it / 14 }
                    },
                ) {
                    screen(Routes.HOME) { HomeScreen(nav) }
                    screen(Routes.HISTORY) { HistoryScreen(nav) }
                    screen(Routes.MUSIC) { MusicScreen() }
                    screen(Routes.PROFILE) { ProfileScreen(nav) }
                    screen(Routes.SETTINGS) { SettingsScreen(nav) }
                    screen(Routes.SEARCH, listOf(optionalText("genre"), optionalText("tag"), optionalText("type"))) {
                        val args = it.arguments
                        SearchScreen(
                            nav = nav,
                            genre = args?.getString("genre"),
                            tag = args?.getString("tag"),
                            kind = Kind.entries.firstOrNull { kind -> kind.name == args?.getString("type") },
                        )
                    }
                    screen(Routes.DETAIL, listOf(number("id"), optionalText("from"))) {
                        DetailScreen(nav, it.arguments?.getInt("id") ?: 0, it.arguments?.getString("from") ?: "link")
                    }
                    screen(Routes.COMICS) { ComicsScreen(nav) }
                    screen(Routes.READER, listOf(number("episode"))) {
                        ReaderScreen(nav, it.arguments?.getInt("episode") ?: 1)
                    }
                    screen(Routes.CLASSICS) { ClassicsScreen(nav) }
                    screen(Routes.OFFICIAL) { OfficialScreen(nav) }
                    screen(Routes.PLAYER, listOf(navArgument("key") { type = NavType.StringType })) {
                        PlayerScreen(nav, it.arguments?.getString("key").orEmpty())
                    }
                    screen(Routes.EDIT_PROFILE) { EditProfileScreen(nav) }
                    screen(Routes.WEB, listOf(navArgument("url") { type = NavType.StringType }, optionalText("title"))) {
                        val url = NavText.unpack(it.arguments?.getString("url"))
                        if (url != null && WebPolicy.isOpenable(url)) {
                            WebViewerScreen(nav, url, NavText.unpack(it.arguments?.getString("title")))
                        } else {
                            LaunchedEffect(Unit) { nav.back() }
                        }
                    }
                    screen(
                        Routes.VIDEO,
                        listOf(
                            navArgument("site") { type = NavType.StringType },
                            optionalText("v"),
                            optionalText("list"),
                            optionalText("title"),
                        ),
                    ) {
                        val args = it.arguments
                        val ref = VideoRef.of(args?.getString("site"), args?.getString("v"), args?.getString("list"))
                        if (ref != null) {
                            VideoScreen(nav, ref, NavText.unpack(args?.getString("title")))
                        } else {
                            LaunchedEffect(Unit) { nav.back() }
                        }
                    }
                }
            }
        }
    }
}

/** Five destinations; the selected one gets a slanted violet tile cut like the Z diagonal. */
@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    Column(Modifier.background(ZColors.Panel).navigationBarsPadding()) {
        HorizontalDivider(color = ZColors.Line)
        Row(Modifier.fillMaxWidth().height(66.dp)) {
            tabs.forEach { tab ->
                val selected = current == tab.route
                val tile by animateFloatAsState(
                    if (selected) 1f else 0f,
                    spring(dampingRatio = 0.62f, stiffness = 520f),
                    label = "tile",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = selected, onClick = { onSelect(tab.route) }, role = Role.Tab),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(50.dp, 30.dp)) {
                            if (tile <= 0.01f) return@Canvas
                            val width = size.width * tile
                            val left = (size.width - width) / 2
                            val slant = 9.dp.toPx() * tile
                            val path = Path().apply {
                                moveTo(left + slant, 0f)
                                lineTo(left + width, 0f)
                                lineTo(left + width - slant, size.height)
                                lineTo(left, size.height)
                                close()
                            }
                            drawPath(path, ZColors.Violet)
                        }
                        Icon(
                            painterResource(tab.icon),
                            contentDescription = null,
                            tint = if (selected) ZColors.Ink else ZColors.Muted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Text(
                        stringResource(tab.label),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) ZColors.Text else ZColors.Muted,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}
