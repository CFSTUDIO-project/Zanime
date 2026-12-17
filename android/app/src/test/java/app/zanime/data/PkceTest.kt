package app.zanime.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PkceTest {
    @Test
    fun challengeMatchesTheRfc7636Example() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun verifiersAreLongRandomAndAllowed() {
        val first = Pkce.verifier()
        assertEquals(64, first.length)
        assertTrue(first.all { it.isLetterOrDigit() || it in "-._~" })
        assertTrue(first != Pkce.verifier())
    }

    @Test
    fun theCodeIsReadFromTheRedirect() {
        assertEquals(AuthCallback.Code("abc123"), parseAuthCallback("zanime://auth-callback?code=abc123"))
    }

    @Test
    fun errorsAreReportedInWords() {
        assertEquals(
            AuthCallback.Failed("User denied access"),
            parseAuthCallback("zanime://auth-callback?error=access_denied&error_description=User+denied+access"),
        )
        assertEquals(AuthCallback.Failed("server_error"), parseAuthCallback("zanime://auth-callback#error=server_error"))
        assertEquals(AuthCallback.Failed("No code returned"), parseAuthCallback("zanime://auth-callback"))
    }
}
