package app.zanime.safety

import app.zanime.model.Media

/**
 * The single place that decides what may be shown.
 *
 * The catalog source only publishes an adult yes/no flag, not 7+/13+/16+ ratings, so the
 * policy is conservative instead of pretending to know an age:
 *  - adult titles are never shown, whatever the setting says;
 *  - with "Anti 18+" on (the default) titles with no classification, ecchi content or
 *    explicit tags are hidden as well.
 */
object AgeFilter {
    private val blockedGenres = setOf("Ecchi", "Hentai")
    private const val NUDITY_RANK = 50

    fun isHidden(media: Media, anti18: Boolean): Boolean {
        if (media.isAdult == true) return true
        if (media.genres.any { it == "Hentai" }) return true
        if (!anti18) return false
        if (media.isAdult == null) return true
        if (media.genres.any { it in blockedGenres }) return true
        return media.tags.any { it.isAdult || (it.name == "Nudity" && it.rank >= NUDITY_RANK) }
    }

    fun visible(items: List<Media>, anti18: Boolean): List<Media> = items.filterNot { isHidden(it, anti18) }
}
