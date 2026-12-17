package app.zanime.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryMergeTest {
    private val day = 24L * 60 * 60 * 1000

    private fun item(key: String, updatedAt: Long, progress: Int = 0, bucket: Bucket = Bucket.TRACKING, deleted: Boolean = false) =
        LibraryItem(bucket, key, "Title $key", null, Shelf.ANIME, ListStatus.CURRENT, progress, 12, updatedAt, deleted)

    @Test
    fun theNewerCopyWins() {
        val merged = LibraryMerge.merge(listOf(item("al:1", 200, progress = 5)), listOf(item("al:1", 100, progress = 2)))
        assertEquals(5, merged.single().progress)
    }

    @Test
    fun aRemovalOnAnotherPhoneStaysRemoved() {
        val merged = LibraryMerge.merge(listOf(item("al:1", 100)), listOf(item("al:1", 200, deleted = true)))
        assertTrue(merged.single().deleted)
    }

    @Test
    fun onlyNewOrNewerItemsAreUploaded() {
        val local = listOf(item("al:1", 100), item("al:2", 300), item("al:3", 100))
        val remote = listOf(item("al:1", 100), item("al:2", 200))
        assertEquals(listOf("al:2", "al:3"), LibraryMerge.needsUpload(local, remote).map { it.key })
    }

    @Test
    fun theSameTitleCanBeFavoriteAndTracked() {
        val merged = LibraryMerge.merge(listOf(item("al:1", 1, bucket = Bucket.FAVORITE)), listOf(item("al:1", 1)))
        assertEquals(2, merged.size)
    }

    @Test
    fun oldRemovalsAreDroppedAndHistoryIsCapped() {
        val now = 400 * day
        val old = item("al:1", now - 100 * day, deleted = true)
        val recent = item("al:2", now - day, deleted = true)
        val history = (1..250).map { item("al:${it + 10}", it.toLong(), bucket = Bucket.HISTORY) }
        val kept = LibraryMerge.compact(listOf(old, recent) + history, now)
        assertEquals(listOf("al:2"), kept.filter { it.bucket == Bucket.TRACKING }.map { it.key })
        assertEquals(200, kept.count { it.bucket == Bucket.HISTORY })
        assertTrue(kept.any { it.key == "al:260" })
    }

    @Test
    fun itemsSurviveBeingWrittenToDisk() {
        val items = listOf(item("al:21", 5, progress = 3), item("pc:ep01", 6, bucket = Bucket.HISTORY))
        assertEquals(items, LibraryCodec.decode(LibraryCodec.encode(items)))
    }
}
