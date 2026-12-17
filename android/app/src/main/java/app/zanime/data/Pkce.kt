package app.zanime.data

import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** OAuth 2.0 PKCE (RFC 7636), so an intercepted sign-in code is useless on its own. */
object Pkce {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    fun verifier(random: SecureRandom = SecureRandom()): String =
        buildString { repeat(64) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    fun challenge(verifier: String): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
}

sealed interface AuthCallback {
    data class Code(val code: String) : AuthCallback
    data class Failed(val reason: String) : AuthCallback
}

/** Reads the redirect back from the sign-in page; parameters may be in the query or fragment. */
fun parseAuthCallback(url: String): AuthCallback {
    val parts = url.substringAfter('?', "").substringBefore('#') + "&" + url.substringAfter('#', "")
    val params = parts.split('&')
        .filter { it.contains('=') }
        .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    val code = params["code"]
    if (!code.isNullOrBlank()) return AuthCallback.Code(code)
    return AuthCallback.Failed(params["error_description"] ?: params["error"] ?: "No code returned")
}
