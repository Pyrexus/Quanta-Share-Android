package app.quantashare.android.ui

import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.CloudFile
import app.quantashare.android.network.CloudFolder
import app.quantashare.android.network.CloudListing
import app.quantashare.android.util.FileRules
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Search metadata is held only while this screen is open. */
data class CloudSearchResult(
    val files: List<CloudFile>,
    val folders: List<CloudFolder>,
    val partial: Boolean = false,
)

/** Pages may repeat the full folder list or return just the current folder's children. */
internal suspend fun searchCloudFolders(
    page: suspend (String?, String?) -> CloudListing,
): CloudSearchResult {
    val folders = linkedMapOf<String, CloudFolder>()
    val files = linkedMapOf<String, CloudFile>()
    val pending = ArrayDeque<String?>().apply { add(null) }
    var partial = false
    while (pending.isNotEmpty()) {
        val folder = pending.removeFirst()
        val cursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            currentCoroutineContext().ensureActive()
            val listing = try {
                page(folder, cursor)
            } catch (_: IOException) {
                partial = true
                break
            }
            listing.files.forEach { files[it.id] = it }
            listing.folders.forEach {
                if (folders.putIfAbsent(it.id, it) == null) pending.add(it.id)
            }
            cursor = listing.next_cursor
            if (cursor != null && !cursors.add(cursor)) {
                partial = true
                break
            }
        } while (cursor != null)
    }
    return CloudSearchResult(files.values.toList(), folders.values.toList(), partial)
}

internal enum class SearchScope(val title: String) {
    ALL("All"), CLOUD("Cloud"), SHARED("Shared"), DEVICE("This device"),
}

internal enum class SearchType(val title: String, val kind: String? = null) {
    ANY("Any"), IMAGE("Images", "Image"), VIDEO("Videos", "Video"),
    AUDIO("Audio", "Audio"), DOCUMENT("Documents", "Document"), OTHER("Other", "File"),
}

internal enum class SearchDate(val title: String, val days: Long = 0) {
    ANY("Any time"), TODAY("Today", 1), WEEK("Last 7 days", 7), MONTH("Last 30 days", 30), YEAR("Last 365 days", 365),
}

private const val MB = 1024L * 1024L
internal enum class SearchSize(val title: String, val range: LongRange) {
    ANY("Any size", Long.MIN_VALUE..Long.MAX_VALUE),
    TINY("Under 1 MB", 0L until MB), SMALL("1–10 MB", MB until 10 * MB),
    MEDIUM("10–100 MB", 10 * MB until 100 * MB), LARGE("100 MB or more", 100 * MB..Long.MAX_VALUE),
}

internal enum class SearchOwner(val title: String) {
    ANY("Anyone"), ME("Me"), RECEIVED("Shared with me"), UNKNOWN("Unknown"),
}

internal data class SearchFilters(
    val type: SearchType = SearchType.ANY,
    val date: SearchDate = SearchDate.ANY,
    val size: SearchSize = SearchSize.ANY,
    val owner: SearchOwner = SearchOwner.ANY,
    val person: String = "",
) {
    val count: Int get() = listOf(type != SearchType.ANY, date != SearchDate.ANY,
        size != SearchSize.ANY, owner != SearchOwner.ANY, person.isNotBlank()).count { it }
}

internal data class SearchItem(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val time: Long,
    val source: String,
    val owner: SearchOwner = SearchOwner.UNKNOWN,
    val person: String? = null,
    val cloud: CloudFile? = null,
    val shared: Boolean = false,
    val device: Boolean = false,
    val document: String? = null,
    val tree: String? = null,
) {
    val key: String get() = when {
        cloud != null -> "cloud:$id"
        document != null -> "document:$id"
        else -> "record:$id"
    }
}

internal fun CloudSearchResult.items(profile: String?): List<SearchItem> {
    val labels = folders.associate { it.id to it.name }
    return files.map { file ->
        SearchItem(file.id, file.name, file.mime, file.size, file.created_at,
            labels[file.folder_id]?.let { "Cloud · $it" } ?: "Quanta Cloud",
            SearchOwner.ME, profile, cloud = file)
    }
}

internal fun TransferRecord.searchItem(): SearchItem? {
    if (status != TransferStatus.COMPLETE) return null
    val sent = kind == TransferKind.UPLOAD
    val device = destinationUri != null || localUri != null
    val shared = privateCloudFileId == null && (shareUrl != null || collectionUrl != null || shareToken != null)
    if (!shared && !device) return null
    val owner = when {
        sent || privateCloudFileId != null -> SearchOwner.ME
        shared -> SearchOwner.RECEIVED
        else -> SearchOwner.UNKNOWN
    }
    val origin = when {
        !shared -> "This device"
        sent -> "Shared by you"
        else -> "Received"
    }
    return SearchItem(id, name, mime, size, createdAt, origin, owner, senderName,
        shared = shared, device = device)
}

internal fun List<SearchItem>.matching(
    query: String,
    source: SearchScope,
    filters: SearchFilters,
    tree: String? = null,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<SearchItem> {
    val from = if (filters.date == SearchDate.ANY) Long.MIN_VALUE
        else today.minusDays(filters.date.days - 1).atStartOfDay(zone).toInstant().toEpochMilli()
    val until = if (filters.date == SearchDate.ANY) Long.MAX_VALUE
        else today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val type = filters.type.kind
    val name = query.trim()
    val owner = filters.person.trim()
    return asSequence().filter { row ->
        when (source) {
            SearchScope.ALL -> true
            SearchScope.CLOUD -> row.cloud != null
            SearchScope.SHARED -> row.shared
            SearchScope.DEVICE -> row.device
        } && (tree == null || tree == row.tree) &&
            row.name.contains(name, ignoreCase = true) && row.size in filters.size.range &&
            row.time >= from && row.time < until &&
            (filters.owner == SearchOwner.ANY || row.owner == filters.owner) &&
            (owner.isEmpty() || row.person?.contains(owner, ignoreCase = true) == true) &&
            (type == null || type == FileRules.kind(row.name, row.mime))
    }.distinctBy { it.key }.sortedByDescending { it.time }.toList()
}
