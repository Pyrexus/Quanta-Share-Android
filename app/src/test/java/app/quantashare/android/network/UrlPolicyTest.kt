package app.quantashare.android.network

import org.junit.Assert.*
import org.junit.Test

class UrlPolicyTest {
    private val policy = UrlPolicy("https://files.example.test")
    private val token = "a".repeat(43)
    @Test fun acceptsOnlyCanonicalQuantaLinks() {
        assertEquals(token, policy.parseShare("  ${policy.shareUrl(token)}  "))
        assertEquals("https://files.example.test/s/$token/download", policy.downloadUrl(token).toString())
        for (value in listOf(
            "http://files.example.test/s/$token", "https://files.example.test.evil.test/s/$token",
            "https://files.example.test:8443/s/$token", "https://user@files.example.test/s/$token",
            "https://files.example.test/s/$token?redirect=1", "https://files.example.test/s/$token#secret",
            "https://files.example.test/s/$token/download", "https://files.example.test/s/%61${token.drop(1)}",
            "https://files.example.test/admin", "file:///s/$token", "javascript:alert(1)", token,
        )) assertNull(value, policy.parseShare(value))
    }
    @Test fun rejectsInvalidOriginsIdentifiersAndHeaderInjection() {
        assertThrows(IllegalArgumentException::class.java) { UrlPolicy("http://files.example.test") }
        assertThrows(IllegalArgumentException::class.java) { UrlPolicy("https://files.example.test/api") }
        assertThrows(IllegalArgumentException::class.java) { policy.uploadId("../../admin") }
        assertThrows(IllegalArgumentException::class.java) { policy.token("a\r\nAuthorization: bad") }
    }
    @Test fun recognizesShortAndCollectionLinksWithoutPermittingProfileKeyAliases() {
        val short = "q".repeat(22)
        assertEquals(short, policy.parseShare(policy.shareUrl(short)))
        assertEquals(short, policy.parseCollection(policy.collectionUrl(short)))
        assertEquals(policy.collectionUrl(token), policy.normalizeIncomingShare(policy.collectionUrl(token)))
        assertTrue(policy.isShareLink(policy.collectionUrl(short)))
        assertNull(policy.parseShare(policy.collectionUrl(token)))
        assertThrows(IllegalArgumentException::class.java) { policy.profileToken(short) }
        assertNull(policy.parseCollection("https://evil.test/c/$token"))
        val compact = "aB39Zx07"
        assertEquals(compact, policy.parseShare(policy.shareUrl(compact)))
        assertEquals(compact, policy.parseCollection(policy.collectionUrl(compact)))
        assertThrows(IllegalArgumentException::class.java) { policy.profileToken(compact) }
        assertThrows(IllegalArgumentException::class.java) { policy.token("aB39_x07") }
    }
    @Test fun directDownloadsNormalizeWithoutAcceptingOtherPathsOrOrigins() {
        assertEquals(policy.shareUrl(token), policy.normalizeIncomingShare(policy.downloadUrl(token).toString()))
        assertEquals(policy.shareUrl(token), policy.normalizeIncomingShare(policy.shareUrl(token)))
        assertNull(policy.parseShare(policy.downloadUrl(token).toString()))
        for (url in listOf(
            "https://evil.test/s/$token/download", "https://files.example.test/s/$token/download?redirect=1",
            "https://files.example.test/s/$token/download#private", "https://files.example.test/s/$token/download/more",
            "https://files.example.test/s/$token/%64ownload", "https://files.example.test/s/$token/preview",
            "https://user@files.example.test/s/$token/download", "http://files.example.test/s/$token/download",
        )) assertNull(url, policy.normalizeIncomingShare(url))
    }
}
