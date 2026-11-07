package app.quantashare.android.update

import org.junit.Assert.*
import org.junit.Test

class ReleasePolicyTest {
    private val asset = ReleaseAsset("Quanta-Share.apk", "https://github.com/Pyrexus/Quanta-Share-Releases/releases/download/v1.4.0/Quanta-Share.apk", 123456, "sha256:" + "b".repeat(64))
    private val release = GitHubRelease("v1.4.0", assets = listOf(asset))
    @Test fun comparesNumericVersionsAndNeverOffersDowngrades() {
        assertTrue(ReleasePolicy.newer("v1.10.0", "1.9.9"))
        assertTrue(ReleasePolicy.newer("2.0.0", "1.99.99"))
        assertFalse(ReleasePolicy.newer("v1.4.0", "1.4.0"))
        assertFalse(ReleasePolicy.newer("1.3.9", "1.4.0"))
    }
    @Test fun ignoresDraftsPrereleasesAndInvalidVersions() {
        assertNull(ReleasePolicy.select(release.copy(draft = true), "1.3.1"))
        assertNull(ReleasePolicy.select(release.copy(prerelease = true), "1.3.1"))
        for (version in listOf("v1.4.0-beta", "01.4.0", "1.4", "999999999999999.0.0", "../1.4.0")) {
            assertNull(ReleasePolicy.version(version))
            assertNull(ReleasePolicy.select(release.copy(tag_name = version), "1.3.1"))
        }
    }
    @Test fun selectsOnlyTheStableApkFromThePinnedRelease() {
        val selected = checkNotNull(ReleasePolicy.select(release, "1.3.1"))
        assertEquals("1.4.0", selected.version)
        assertEquals("b".repeat(64), selected.sha256)
        assertEquals(123456L, selected.bytes)
        assertNull(ReleasePolicy.select(release.copy(assets = listOf(asset, asset)), "1.3.1"))
        assertNull(ReleasePolicy.select(release.copy(assets = listOf(asset.copy(name = "app-debug.apk"))), "1.3.1"))
    }
    @Test fun rejectsForeignUrlsCredentialsQueriesAndRedirectEntries() {
        for (url in listOf(asset.browser_download_url.replace("https:", "http:"), asset.browser_download_url.replace("github.com", "github.com.evil.example"),
            asset.browser_download_url.replace("github.com/", "user:password@github.com/"), asset.browser_download_url + "?redirect=evil", asset.browser_download_url + "#fragment",
            asset.browser_download_url.replace("v1.4.0", "v1.5.0"), asset.browser_download_url.replace("Pyrexus", "AnotherOwner"))) {
            assertNull(url, ReleasePolicy.select(release.copy(assets = listOf(asset.copy(browser_download_url = url))), "1.3.1"))
        }
    }
    @Test fun rejectsUnboundedAssetsAndMalformedDigests() {
        for (size in listOf(0L, -1L, 250_000_001L)) assertNull(ReleasePolicy.select(release.copy(assets = listOf(asset.copy(size = size))), "1.3.1"))
        assertNull(ReleasePolicy.select(release.copy(assets = listOf(asset.copy(digest = "sha256:bad"))), "1.3.1"))
        assertNotNull(ReleasePolicy.select(release.copy(assets = listOf(asset.copy(digest = null))), "1.3.1"))
    }
}
