package app.zanime.data

import android.content.Context
import java.io.IOException
import java.security.MessageDigest

/**
 * The short note about this build that ships inside the app. It is shown once for each wording:
 * the first time the app opens after an update that changed the note, and on a first install.
 * A build that only fixes something behind the scenes carries the same note and interrupts
 * nobody. The same file is published as the release notes, so the two never disagree.
 */
class WhatsNew(private val context: Context) {
    private val prefs = context.getSharedPreferences("whatsnew", Context.MODE_PRIVATE)

    /** The note, or null once this exact note has been shown, or when the app carries none. */
    fun pending(): String? {
        val note = note() ?: return null
        return if (prefs.getString(SEEN, null) == fingerprint(note)) null else note
    }

    fun markSeen() {
        val note = note() ?: return
        prefs.edit().putString(SEEN, fingerprint(note)).apply()
    }

    private fun fingerprint(note: String) = MessageDigest.getInstance("SHA-256").digest(note.toByteArray()).hex()

    private fun note(): String? = try {
        context.assets.open(FILE).bufferedReader().use { it.readText() }.trim().takeIf { it.isNotEmpty() }
    } catch (e: IOException) {
        null
    }

    private companion object {
        const val FILE = "whats-new.txt"
        const val SEEN = "seenNote"
    }
}
