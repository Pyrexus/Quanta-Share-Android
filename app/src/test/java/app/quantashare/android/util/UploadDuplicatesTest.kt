package app.quantashare.android.util

import app.quantashare.android.data.SelectedFile
import org.junit.Assert.*
import org.junit.Test

class UploadDuplicatesTest {
    private fun file(name: String, size: Long = 123, uri: String = name) = SelectedFile("content://files/$uri", name, size, "application/octet-stream")

    @Test fun duplicateChoiceKeepsOriginalsAndReservesDistinctCopyNames() {
        val original = file("report.pdf")
        val plan = UploadDuplicates.plan(listOf(original, file("new.pdf"), file("report.pdf", uri = "second")),
            listOf(ExistingUpload("report.pdf", 123, "https://files.example/s/existing"), ExistingUpload("report (1).pdf", 123)))
        assertEquals(listOf("new.pdf"), plan.originals.map { it.name })
        assertEquals(listOf("report (2).pdf", "new.pdf", "report (3).pdf"), plan.copies.map { it.name })
        assertEquals(original.uri, plan.copies.first().uri)
        assertEquals(2, plan.conflicts.size)
        assertEquals("https://files.example/s/existing", plan.existing.first().shareUrl)
    }

    @Test fun multipleSelectedCopiesAreDetectedBeforeAnyUploadStarts() {
        val plan = UploadDuplicates.plan(listOf(file("photo.jpg"), file("photo (1).jpg"), file("PHOTO.JPG", uri = "copy")), emptyList())
        assertEquals(listOf("photo.jpg", "photo (1).jpg"), plan.originals.map { it.name })
        assertEquals("PHOTO (2).JPG", plan.copies.last().name)
        assertTrue(plan.conflicts.single().inSelection)
    }

    @Test fun differentSizeNameConflictsNeverClaimContentEquality() {
        val plan = UploadDuplicates.plan(listOf(file("budget.csv", 800)), listOf(ExistingUpload("budget.csv", 400)))
        assertEquals(800L, plan.conflicts.single().selectedSize)
        assertEquals(400L, plan.conflicts.single().existingSize)
        assertEquals("budget (1).csv", plan.copies.single().name)
        assertTrue(plan.originals.isEmpty())
    }

    @Test fun numberedNamesAndUnicodeNormalizationDoNotCreateAmbiguousCopies() {
        val plan = UploadDuplicates.plan(listOf(file("cafe\u0301 (1).png")), listOf(ExistingUpload("caf\u00e9 (1).png", 123)))
        assertEquals("caf\u00e9 (2).png", plan.copies.single().name)
        val longName = "\uD83D\uDE00".repeat(107) + ".jpeg"
        val copy = FileRules.copyName(longName, setOf(FileRules.nameKey(longName)))
        assertTrue(copy.length <= 220)
        assertTrue(copy.endsWith(" (1).jpeg"))
        assertFalse(copy.substringBefore(" (1)").last().isHighSurrogate())
    }
}
