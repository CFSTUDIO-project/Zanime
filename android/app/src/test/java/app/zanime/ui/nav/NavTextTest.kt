package app.zanime.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class NavTextTest {
    @Test
    fun textSurvivesTheTripThroughARoute() {
        val original = "https://example.org/a b?x=1&y=%20#frag — ünï 日本語"
        val token = NavText.pack(original)
        assertEquals(original, NavText.unpack(token))
    }

    @Test
    fun aTokenNeverContainsRouteBreakingCharacters() {
        val token = NavText.pack("???>>>~~~///+++ ===")
        listOf('/', '+', '=', '?', '&', '%', ' ').forEach { assertFalse("'$it' in $token", token.contains(it)) }
    }

    @Test
    fun garbageIsNotAnAddress() {
        assertNull(NavText.unpack(null))
        assertNull(NavText.unpack("***"))
    }
}
