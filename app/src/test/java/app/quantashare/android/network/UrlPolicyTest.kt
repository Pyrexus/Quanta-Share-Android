package app.quantashare.android.network

import org.junit.Assert.*
import org.junit.Test

class UrlPolicyTest {
    private val policy = UrlPolicy("https://files.example.test")
    private val token = "a".repeat(43)
    @Test fun separatesTrustedTransportFromCanonicalShareOrigins() {
        val split = UrlPolicy("https://api.example.test", "https://web.example.test")
        assertEquals("https://api.example.test/v1/public/config", split.endpoint("v1", "public", "config").toString())
        assertEquals("https://web.example.test/s/$token", split.shareUrl(token))
        assertEquals("https://web.example.test/c/$token", split.collectionUrl(token))
        assertEquals("https://web.example.test/s/$token/download", split.downloadUrl(token).toString())
        assertEquals("https://api.example.test/s/$token/download", split.apiDownloadUrl(token).toString())
        assertTrue(split.owns(split.apiDownloadUrl(token)))
        assertFalse(split.owns(split.downloadUrl(token)))
        assertEquals(token, split.parseShare("https://api.example.test/s/$token"))
        assertEquals(token, split.parseShare(split.shareUrl(token)))
        assertEquals(split.shareUrl(token), split.normalizeIncomingShare("https://api.example.test/s/$token/download"))
        val fileId = "12345678-1234-4234-8234-123456789012"
        assertEquals("https://api.example.test/v1/public/cloud/files/$fileId/preview", split.cloudContentUrl(fileId, true).toString())
        assertFalse(split.owns(split.webEndpoint("v1", "public", "cloud", "files", fileId, "preview")))
        for (value in listOf("https://evil.test/s/$token", "https://api.example.test:8443/s/$token", "https://web.example.test.evil.test/s/$token", "https://user:secret@web.example.test/s/$token")) {
            assertNull(value, split.normalizeIncomingShare(value))
        }
        assertThrows(IllegalArgumentException::class.java) { UrlPolicy("https://api.example.test", "http://web.example.test") }
        assertThrows(IllegalArgumentException::class.java) { UrlPolicy("https://api.example.test", "https://web.example.test/path") }
    }
    @Test fun canonicalizesLegacyLinksAndKeepsTheWebGatewayFallbackUsable() {
        val web = "https://quanta-share.100coldice.workers.dev"
        val api = "https://tgstore.100coldice.workers.dev"
        for (split in listOf(UrlPolicy(api, web), UrlPolicy(web, web))) {
            assertEquals("$web/s/$token", split.normalizeIncomingShare("$api/s/$token"))
            assertEquals("$web/s/$token", split.normalizeIncomingShare("$api/s/$token/download"))
            assertEquals("$web/c/$token", split.normalizeIncomingShare("$api/c/$token"))
            assertNull(split.normalizeIncomingShare("https://tgstore.100coldice.workers.dev:8443/s/$token"))
        }
        val fallback = UrlPolicy(web, web)
        assertTrue(fallback.owns(fallback.downloadUrl(token)))
        assertEquals(fallback.apiDownloadUrl(token), fallback.downloadUrl(token))
    }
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
    @Test fun scopesNativeMediaAuthorizationAndDisablesCrossDomainRedirects() {
        val split = UrlPolicy("https://api.example.test", "https://web.example.test")
        val source = split.apiPreviewUrl(token).toString()
        assertEquals("0", split.mediaHeaders(source)["android-allow-cross-domain-redirect"])
        assertNull(split.mediaHeaders(source)["Authorization"])
        assertEquals("Bearer $token", split.mediaHeaders(source, token)["Authorization"])
        for (untrusted in listOf(split.previewUrl(token).toString(), "https://evil.test/video", "http://api.example.test/video", "https://api.example.test:8443/video")) {
            assertThrows(IllegalArgumentException::class.java) { split.mediaHeaders(untrusted, token) }
        }
        assertThrows(IllegalArgumentException::class.java) { split.mediaHeaders(source, "owner\r\nX-Injected: value") }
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
