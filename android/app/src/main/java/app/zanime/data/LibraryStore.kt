package app.zanime.data

import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The user's library on this device, one file per owner so that two accounts sharing a phone
 * never see or upload each other's items. Signing out keeps the account file untouched.
 * Mutate from the main thread.
 */
class LibraryStore(
    private val directory: File,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val writeLock = Mutex()
    private var owner = GUEST
    private val all = MutableStateFlow<List<LibraryItem>>(emptyList())

    /** Everything including tombstones; screens should use [visible]. */
    val items: StateFlow<List<LibraryItem>> = all.asStateFlow()

    /** Increases on every local change, so a sync can be scheduled. */
    private val edits = MutableStateFlow(0L)
    val changes: StateFlow<Long> = edits.asStateFlow()

    init {
        directory.mkdirs()
        all.value = read(owner)
    }

    fun switchOwner(userId: String?) {
        val next = userId?.let(::safeName) ?: GUEST
        if (next == owner) return
        owner = next
        all.value = read(next)
    }

    fun visible(bucket: Bucket): List<LibraryItem> =
        all.value.filter { it.bucket == bucket && !it.deleted }.sortedByDescending { it.updatedAt }

    fun find(bucket: Bucket, key: String): LibraryItem? =
        all.value.firstOrNull { it.bucket == bucket && it.key == key && !it.deleted }

    fun put(item: LibraryItem) {
        val stamped = item.copy(updatedAt = now(), deleted = false)
        update(all.value.filterNot { it.id == stamped.id } + stamped)
    }

    fun remove(bucket: Bucket, key: String) {
        val item = find(bucket, key) ?: return
        update(all.value.filterNot { it.id == item.id } + item.copy(updatedAt = now(), deleted = true))
    }

    fun toggleFavorite(item: LibraryItem): Boolean {
        val exists = find(Bucket.FAVORITE, item.key) != null
        if (exists) remove(Bucket.FAVORITE, item.key) else put(item.copy(bucket = Bucket.FAVORITE))
        return !exists
    }

    fun clear(bucket: Bucket) {
        val time = now()
        update(all.value.map { if (it.bucket == bucket && !it.deleted) it.copy(deleted = true, updatedAt = time) else it })
    }

    /** Applies server items without marking anything as a new local edit. */
    fun mergeRemote(remote: List<LibraryItem>) {
        all.value = LibraryMerge.compact(LibraryMerge.merge(all.value, remote), now())
        persist()
    }

    /** Items saved while signed out, offered to an account the first time it signs in. */
    fun guestItems(): List<LibraryItem> = read(GUEST).filterNot { it.deleted }

    fun adoptGuestItems() {
        if (owner == GUEST) return
        val guest = guestItems()
        update(LibraryMerge.merge(all.value, guest))
        AtomicFile(file(GUEST)).delete()
    }

    private fun update(next: List<LibraryItem>) {
        all.value = LibraryMerge.compact(next, now())
        edits.value += 1
        persist()
    }

    private fun persist() {
        val target = owner
        scope.launch(Dispatchers.IO) {
            writeLock.withLock {
                // Skip if the account changed before this write started.
                if (target == owner) write(target, all.value)
            }
        }
    }

    private fun file(name: String) = File(directory, "$name.json")

    private fun read(name: String): List<LibraryItem> {
        val atomic = AtomicFile(file(name))
        return runCatching { LibraryCodec.decode(atomic.readFully().decodeToString()) }.getOrDefault(emptyList())
    }

    private fun write(name: String, items: List<LibraryItem>) {
        val atomic = AtomicFile(file(name))
        val stream = runCatching { atomic.startWrite() }.getOrNull() ?: return
        try {
            stream.write(LibraryCodec.encode(items).encodeToByteArray())
            atomic.finishWrite(stream)
        } catch (e: java.io.IOException) {
            atomic.failWrite(stream)
        }
    }

    private fun safeName(userId: String) = "user-" + userId.filter { it.isLetterOrDigit() || it == '-' }.take(64)

    private companion object {
        const val GUEST = "guest"
    }
}
