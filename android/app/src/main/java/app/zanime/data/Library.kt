package app.zanime.data

import app.zanime.core.bool
import app.zanime.core.int
import app.zanime.core.long
import app.zanime.core.objects
import app.zanime.core.parseJson
import app.zanime.core.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What the user keeps: favorites, their list with progress, and viewing history. */
enum class Bucket(val wire: String) { FAVORITE("favorite"), TRACKING("tracking"), HISTORY("history") }

enum class ListStatus { CURRENT, PLANNED, COMPLETED, ON_HOLD }

enum class Shelf { ANIME, COMIC }

data class LibraryItem(
    val bucket: Bucket,
    /** "al:21" for catalog titles, "pc:..." for open comics, "wm:..." for public domain films. */
    val key: String,
    val title: String,
    val cover: String?,
    val shelf: Shelf,
    val status: ListStatus? = null,
    val progress: Int = 0,
    val total: Int? = null,
    val updatedAt: Long,
    /** Removals are kept as tombstones so they sync instead of coming back. */
    val deleted: Boolean = false,
) {
    val id: String get() = "${bucket.wire}|$key"

    val catalogId: Int? get() = key.removePrefix("al:").takeIf { key.startsWith("al:") }?.toIntOrNull()

    fun data(): JsonObject = buildJsonObject {
        put("title", title)
        cover?.let { put("cover", it) }
        put("shelf", shelf.name)
        status?.let { put("status", it.name) }
        put("progress", progress)
        total?.let { put("total", it) }
    }

    companion object {
        fun fromData(bucket: Bucket, key: String, data: JsonObject, updatedAt: Long, deleted: Boolean): LibraryItem? {
            val title = data.str("title") ?: return null
            return LibraryItem(
                bucket = bucket,
                key = key,
                title = title,
                cover = data.str("cover"),
                shelf = Shelf.entries.firstOrNull { it.name == data.str("shelf") } ?: Shelf.ANIME,
                status = ListStatus.entries.firstOrNull { it.name == data.str("status") },
                progress = data.int("progress") ?: 0,
                total = data.int("total"),
                updatedAt = updatedAt,
                deleted = deleted,
            )
        }
    }
}

object LibraryCodec {
    fun encode(items: Collection<LibraryItem>): String = JsonArray(
        items.map { item ->
            buildJsonObject {
                put("bucket", item.bucket.wire)
                put("key", item.key)
                put("data", item.data())
                put("updatedAt", item.updatedAt)
                put("deleted", item.deleted)
            }
        },
    ).toString()

    fun decode(text: String): List<LibraryItem> {
        val array = parseJson(text) as? JsonArray ?: return emptyList()
        return array.filterIsInstance<JsonObject>().mapNotNull { json ->
            val bucket = Bucket.entries.firstOrNull { it.wire == json.str("bucket") } ?: return@mapNotNull null
            val key = json.str("key") ?: return@mapNotNull null
            val data = json["data"] as? JsonObject ?: return@mapNotNull null
            LibraryItem.fromData(bucket, key, data, json.long("updatedAt") ?: 0L, json.bool("deleted") == true)
        }
    }
}

object LibraryMerge {
    private const val HISTORY_LIMIT = 200
    private const val TOMBSTONE_LIFETIME = 90L * 24 * 60 * 60 * 1000

    /** Last write wins per item. On an exact tie the second (usually server) copy is kept. */
    fun merge(local: Collection<LibraryItem>, remote: Collection<LibraryItem>): List<LibraryItem> {
        val result = LinkedHashMap<String, LibraryItem>()
        for (item in local) result[item.id] = item
        for (item in remote) {
            val current = result[item.id]
            if (current == null || item.updatedAt >= current.updatedAt) result[item.id] = item
        }
        return result.values.toList()
    }

    /** Items the server does not have yet, or has an older copy of. */
    fun needsUpload(local: Collection<LibraryItem>, remote: Collection<LibraryItem>): List<LibraryItem> {
        val server = remote.associateBy { it.id }
        return local.filter { item -> server[item.id]?.let { item.updatedAt > it.updatedAt } ?: true }
    }

    /** Drops very old tombstones and keeps history to a sensible size. */
    fun compact(items: Collection<LibraryItem>, now: Long): List<LibraryItem> {
        val alive = items.filterNot { it.deleted && now - it.updatedAt > TOMBSTONE_LIFETIME }
        val (history, other) = alive.partition { it.bucket == Bucket.HISTORY }
        return other + history.sortedByDescending { it.updatedAt }.take(HISTORY_LIMIT)
    }
}
