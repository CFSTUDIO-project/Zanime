package app.zanime.data

import android.content.Context
import java.io.IOException

/**
 * The short note about this build that ships inside the app. It is shown once for each build
 * that gets installed, so the first time the app opens after an update it says what changed.
 * The same file is published as the release notes, so the two never disagree.
 */
class WhatsNew(private val context: Context) {
    private val prefs = context.getSharedPreferences("whatsnew", Context.MODE_PRIVATE)

    /** The note, or null once this build's note has been shown, or when the app carries none. */
    fun pending(versionCode: Int): String? {
        if (prefs.getInt(SEEN, 0) >= versionCode) return null
        return note()
    }

    fun markSeen(versionCode: Int) {
        prefs.edit().putInt(SEEN, versionCode).apply()
    }

    private fun note(): String? = try {
        context.assets.open(FILE).bufferedReader().use { it.readText() }.trim().takeIf { it.isNotEmpty() }
    } catch (e: IOException) {
        null
    }

    private companion object {
        const val FILE = "whats-new.txt"
        const val SEEN = "seen"
    }
}
