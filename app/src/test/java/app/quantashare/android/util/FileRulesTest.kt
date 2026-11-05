package app.quantashare.android.util

import org.junit.Assert.*
import org.junit.Test

class FileRulesTest {
    @Test fun preservesFormatsWhileRemovingPathAndInvisibleControls() {
        assertEquals("photo.png", FileRules.name("../../photo.png"))
        assertEquals("file.exe", FileRules.name("folder\\file.exe"))
        assertEquals("ab.pdf", FileRules.name("a\u202Eb\u0000.pdf"))
        assertEquals("Shared file", FileRules.name(".."))
        assertEquals("application/octet-stream", FileRules.mime("bad\r\nheader"))
        assertEquals("application/x-custom", FileRules.mime("application/x-custom"))
    }
    @Test fun largeFilesDoNotHaveAnIntOrPartCountCeiling() {
        assertEquals(3001L, FileRules.parts(3000L * 8 * 1024 * 1024 + 1, 8 * 1024 * 1024))
        assertEquals(0L, FileRules.parts(0, 8 * 1024 * 1024))
        assertThrows(IllegalArgumentException::class.java) { FileRules.parts(-1, 1) }
    }
}
