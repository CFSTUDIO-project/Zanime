package app.zanime.data

import android.content.Context
import android.content.SharedPreferences
import app.zanime.core.parseJson
import app.zanime.model.TitlePref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

data class Settings(
    val anti18: Boolean = true,
    val reduceMotion: Boolean = false,
    val showIntro: Boolean = true,
    val introSeen: Boolean = false,
    val titlePref: TitlePref = TitlePref.ROMAJI,
    val comicLanguage: String = "en",
    val autoScrollSpeed: Float = 50f,
    val recentSearches: List<String> = emptyList(),
)

data class LocalProfile(val name: String = "", val handle: String = "", val bio: String = "")

/** Device preferences. Everything here has a visible effect in the app. */
class SettingsStore(context: Context, defaultLanguage: String) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val defaults = Settings(comicLanguage = defaultLanguage)
    private val state = MutableStateFlow(load())
    val settings: StateFlow<Settings> = state.asStateFlow()

    /** Whose profile is shown: kept apart per account so a shared phone never leaks one. */
    private var owner = GUEST
    private val profileState = MutableStateFlow(readProfile(owner))
    val profile: StateFlow<LocalProfile> = profileState.asStateFlow()

    fun switchOwner(userId: String?) {
        owner = userId?.let { "user-$it" } ?: GUEST
        profileState.value = readProfile(owner)
    }

    private fun readProfile(of: String) = LocalProfile(
        prefs.getString("profile.$of.name", "").orEmpty(),
        prefs.getString("profile.$of.handle", "").orEmpty(),
        prefs.getString("profile.$of.bio", "").orEmpty(),
    )

    private fun load() = Settings(
        anti18 = prefs.getBoolean("anti18", defaults.anti18),
        reduceMotion = prefs.getBoolean("reduceMotion", defaults.reduceMotion),
        showIntro = prefs.getBoolean("showIntro", defaults.showIntro),
        introSeen = prefs.getBoolean("introSeen", defaults.introSeen),
        titlePref = TitlePref.entries.firstOrNull { it.name == prefs.getString("titlePref", null) } ?: defaults.titlePref,
        comicLanguage = prefs.getString("comicLanguage", null) ?: defaults.comicLanguage,
        autoScrollSpeed = prefs.getFloat("autoScrollSpeed", defaults.autoScrollSpeed),
        recentSearches = runCatching {
            (parseJson(prefs.getString("recentSearches", "[]")!!) as JsonArray).map { (it as JsonPrimitive).content }
        }.getOrDefault(emptyList()),
    )

    fun update(change: (Settings) -> Settings) {
        val next = change(state.value)
        state.value = next
        prefs.edit()
            .putBoolean("anti18", next.anti18)
            .putBoolean("reduceMotion", next.reduceMotion)
            .putBoolean("showIntro", next.showIntro)
            .putBoolean("introSeen", next.introSeen)
            .putString("titlePref", next.titlePref.name)
            .putString("comicLanguage", next.comicLanguage)
            .putFloat("autoScrollSpeed", next.autoScrollSpeed)
            .putString("recentSearches", JsonArray(next.recentSearches.map(::JsonPrimitive)).toString())
            .apply()
    }

    fun addRecentSearch(text: String) {
        val term = text.trim()
        if (term.length < 2) return
        update { it.copy(recentSearches = (listOf(term) + it.recentSearches.filterNot { s -> s.equals(term, true) }).take(10)) }
    }

    fun saveProfile(profile: LocalProfile) {
        profileState.value = profile
        prefs.edit()
            .putString("profile.$owner.name", profile.name)
            .putString("profile.$owner.handle", profile.handle)
            .putString("profile.$owner.bio", profile.bio)
            .apply()
    }

    private companion object {
        const val GUEST = "guest"
    }
}
