package app.zanime.safety

import app.zanime.model.Kind
import app.zanime.model.Media
import app.zanime.model.Tag
import app.zanime.model.Title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgeFilterTest {
    private fun media(
        id: Int = 1,
        isAdult: Boolean? = false,
        genres: List<String> = listOf("Action"),
        tags: List<Tag> = emptyList(),
    ) = Media(
        id, Kind.ANIME, Title("Title", null, null), null, null, null, "TV", "FINISHED",
        12, null, 80, genres, isAdult, "JP", 2020, null, tags,
    )

    @Test
    fun adultTitlesAreHiddenEvenWithTheFilterOff() {
        assertTrue(AgeFilter.isHidden(media(isAdult = true), anti18 = false))
        assertTrue(AgeFilter.isHidden(media(genres = listOf("Hentai")), anti18 = false))
    }

    @Test
    fun unratedTitlesAreHiddenOnlyWithTheFilterOn() {
        assertTrue(AgeFilter.isHidden(media(isAdult = null), anti18 = true))
        assertFalse(AgeFilter.isHidden(media(isAdult = null), anti18 = false))
    }

    @Test
    fun ecchiAndExplicitTagsAreHiddenWithTheFilterOn() {
        assertTrue(AgeFilter.isHidden(media(genres = listOf("Ecchi")), anti18 = true))
        assertTrue(AgeFilter.isHidden(media(tags = listOf(Tag("Something", isAdult = true, rank = 10))), anti18 = true))
        assertTrue(AgeFilter.isHidden(media(tags = listOf(Tag("Nudity", isAdult = false, rank = 60))), anti18 = true))
        assertFalse(AgeFilter.isHidden(media(tags = listOf(Tag("Nudity", isAdult = false, rank = 20))), anti18 = true))
    }

    @Test
    fun ordinaryTitlesStayVisible() {
        val list = listOf(media(id = 1), media(id = 2, isAdult = true), media(id = 3, genres = listOf("Ecchi")))
        assertEquals(listOf(1), AgeFilter.visible(list, anti18 = true).map { it.id })
        assertEquals(listOf(1, 3), AgeFilter.visible(list, anti18 = false).map { it.id })
    }
}
