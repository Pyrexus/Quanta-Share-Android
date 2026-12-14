package app.quantashare.android.ui

import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.CloudFile
import app.quantashare.android.network.CloudFolder
import app.quantashare.android.network.CloudListing
import app.quantashare.android.network.RemoteShare
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FederatedSearchTest {
    private val today = LocalDate.of(2026, 1, 2)
    private val midnight = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    private val received = TransferRecord(
        id = "in", name = "notes.pdf", mime = "application/pdf", size = 1024 * 1024,
        kind = TransferKind.DOWNLOAD, status = TransferStatus.COMPLETE, createdAt = midnight,
        destinationUri = "content://example/notes", shareToken = "fixture", senderName = "Jo",
    )
    private fun file(id: String) = CloudFile(
        id, "$id.png", 40, "image/png", "images", created_at = 123,
        share = RemoteShare("file", "link", "download"),
    )

    @Test fun followsEachPageAndFolderOnlyOnceAndDeduplicatesFiles() = runTest {
        val first = CloudFolder("a", "First", created_at = 1)
        val second = CloudFolder("b", "Second", "a", 2)
        val calls = mutableListOf<Pair<String?, String?>>()
        val result = searchCloudFolders { folder, cursor ->
            calls.add(folder to cursor)
            when (folder) {
                null -> if (cursor == null) CloudListing(listOf(file("root")), next_cursor = "next")
                    else CloudListing(listOf(file("page2")), listOf(first))
                "a" -> CloudListing(listOf(file("root")), listOf(first, second))
                else -> CloudListing(listOf(file("deep")), listOf(first))
            }
        }
        assertEquals(listOf(null to null, null to "next", "a" to null, "b" to null), calls)
        assertEquals(listOf("root", "page2", "deep"), result.files.map { it.id })
        assertFalse(result.partial)
    }

    @Test fun repeatsAndUnavailableFoldersLeaveOtherResultsUsable() = runTest {
        val result = searchCloudFolders { folder, _ ->
            when (folder) {
                null -> CloudListing(folders = listOf("a", "b").map { CloudFolder(it, it, created_at = 1) })
                "a" -> throw IOException()
                else -> CloudListing(listOf(file("remaining")), next_cursor = "same")
            }
        }
        assertTrue(result.partial)
        assertEquals("remaining", result.files.single().id)
    }

    @Test fun cancellationIsNotTurnedIntoPartialResults() {
        assertThrows(CancellationException::class.java) {
            kotlinx.coroutines.runBlocking { searchCloudFolders { _, _ -> throw CancellationException() } }
        }
    }

    @Test fun receivedLinksBelongToSharedAndDeviceScopesExactlyOnce() {
        val row = requireNotNull(received.searchItem())
        val own = requireNotNull(received.copy(id = "own", privateCloudFileId = "private").searchItem())
        val rows = listOf(row, row, own)
        assertNull(received.copy(status = TransferStatus.DOWNLOADING).searchItem())
        assertEquals(2, rows.matching("NOTES", SearchScope.ALL, SearchFilters()).size)
        assertEquals(2, rows.matching("", SearchScope.DEVICE, SearchFilters()).size)
        assertEquals(row, rows.matching("", SearchScope.SHARED, SearchFilters()).single())
        assertTrue(rows.matching("", SearchScope.CLOUD, SearchFilters()).isEmpty())
    }

    @Test fun filtersCombineAndRespectLocalDayAndSizeBoundaries() {
        val records = listOf(received, received.copy(id = "old", createdAt = midnight - 1),
            received.copy(id = "small", size = received.size - 1), received.copy(id = "other", senderName = "Jay"),
            received.copy(id = "photo", name = "notes.jpg", mime = "image/jpeg"),
            received.copy(id = "out", kind = TransferKind.UPLOAD))
        val filters = SearchFilters(SearchType.DOCUMENT, SearchDate.TODAY, SearchSize.SMALL, SearchOwner.RECEIVED, "JO")
        val result = records.mapNotNull { it.searchItem() }
            .matching("", SearchScope.ALL, filters, today = today, zone = ZoneOffset.UTC)
        assertEquals("in", result.single().id)
    }

    @Test fun searchFindsMediaAcrossDeviceCollectionsBeyondTheFirstHundred() {
        val rows = (0..150).map {
            val collection = if (it == 150) "video" else "images"
            val uri = "content://media/external/$collection/media/$it"
            SearchItem(uri, "clip_$it", if (it == 150) "video/mp4" else "image/jpeg", 10L,
                it.toLong(), "This device", document = uri, device = true)
        }
        assertEquals(151, rows.matching("clip_", SearchScope.DEVICE, SearchFilters()).size)
        val video = rows.matching("CLIP_15", SearchScope.ALL, SearchFilters(type = SearchType.VIDEO)).single()
        assertEquals("content://media/external/video/media/150", video.document)
        assertTrue(rows.matching("clip_", SearchScope.SHARED, SearchFilters()).isEmpty())
    }
}
