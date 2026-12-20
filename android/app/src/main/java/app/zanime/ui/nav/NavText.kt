package app.zanime.ui.nav

import java.util.Base64

/**
 * Screen arguments travel as URL-safe text, so an address or a title with %, & or spaces can
 * never break a route or be decoded twice.
 */
object NavText {
    fun pack(text: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray(Charsets.UTF_8))

    fun unpack(token: String?): String? =
        token?.let { runCatching { String(Base64.getUrlDecoder().decode(it), Charsets.UTF_8) }.getOrNull() }
}
