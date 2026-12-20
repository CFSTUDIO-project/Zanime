package app.zanime.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val sha = "a".repeat(64)

    private fun release(
        code: String = "7",
        name: String = "0.1.7",
        apk: String = "zanime.apk",
        digest: String = sha,
        extra: String = "",
    ) = """{"versionCode":$code,"versionName":"$name","apk":"$apk","sha256":"$digest"$extra}"""

    @Test
    fun readsTheReleaseFile() {
        val policy = UpdatePolicy.parse(
            release(
                extra = ""","minSupportedVersionCode":3,"size":25000000,"signerSha256":"${"B".repeat(64)}",
                    "notes":"  • Satu\n• Dua  ","publishedAt":"2026-12-19T10:00:00Z"""",
            ),
        )!!
        assertEquals(7, policy.latestVersionCode)
        assertEquals("0.1.7", policy.latestVersionName)
        assertEquals(3, policy.minVersionCode)
        assertEquals(25_000_000L, policy.sizeBytes)
        assertEquals("b".repeat(64), policy.signerSha256)
        assertEquals("• Satu\n• Dua", policy.notes)
        assertEquals("https://github.com/CFSTUDIO-project/Zanime/releases/download/v0.1.7/zanime.apk", policy.downloadUrl)
    }

    @Test
    fun theOptionalPartsHaveSafeDefaults() {
        val policy = UpdatePolicy.parse(release())!!
        assertEquals(1, policy.minVersionCode)
        assertNull(policy.sizeBytes)
        assertNull(policy.signerSha256)
        assertEquals("", policy.notes)
        assertEquals(sha, UpdatePolicy.parse(release(digest = "A".repeat(64)))!!.sha256)
    }

    @Test
    fun saysWhenAnUpdateIsOfferedOrRequired() {
        val policy = UpdatePolicy.parse(release(extra = ""","minSupportedVersionCode":3"""))!!
        assertTrue(policy.requiresUpdate(2))
        assertFalse(policy.requiresUpdate(3))
        assertTrue(policy.offersUpdate(6))
        assertFalse(policy.offersUpdate(7))
        assertFalse(policy.offersUpdate(8))
    }

    @Test
    fun theDownloadAddressCannotBeSmuggledIn() {
        listOf("../zanime.apk", "https://evil.example/zanime.apk", "zanime.exe", "a/b.apk", ".apk", "").forEach {
            assertNull(it, UpdatePolicy.parse(release(apk = it)))
        }
        listOf("0.1", "../1.2.3", "0.1.7-rc", "1.2.3/../../x", "").forEach {
            assertNull(it, UpdatePolicy.parse(release(name = it)))
        }
        // A file that names another host changes nothing: the address is always rebuilt from checked parts.
        val policy = UpdatePolicy.parse(release(extra = ""","downloadUrl":"https://evil.example/zanime.apk""""))!!
        assertTrue(policy.downloadUrl.startsWith("https://github.com/CFSTUDIO-project/Zanime/releases/download/"))
    }

    @Test
    fun aDamagedFileIsNotAnUpdate() {
        assertNull(UpdatePolicy.parse(release(digest = "a".repeat(63))))
        assertNull(UpdatePolicy.parse(release(digest = "z".repeat(64))))
        assertNull(UpdatePolicy.parse(release(code = "0")))
        assertNull(UpdatePolicy.parse(release(code = "-1")))
        assertNull(UpdatePolicy.parse("{}"))
        assertNull(UpdatePolicy.parse("[]"))
        assertNull(UpdatePolicy.parse("not json"))
        assertNull(UpdatePolicy.parse(""))
    }

    @Test
    fun longNotesAreCut() {
        val policy = UpdatePolicy.parse(release(extra = ""","notes":"${"x".repeat(5000)}""""))!!
        assertEquals(2000, policy.notes.length)
    }
}
