package app.quantashare.android.update

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Serializable data class ReleaseAsset(val name: String, val browser_download_url: String, val size: Long, val digest: String? = null)
@Serializable data class GitHubRelease(val tag_name: String, val draft: Boolean = false, val prerelease: Boolean = false, val body: String? = null, val assets: List<ReleaseAsset> = emptyList())
@Serializable data class AppRelease(val version: String, val url: String, val bytes: Long, val sha256: String? = null, val notes: String = "")

object ReleasePolicy {
    const val REPOSITORY = "Pyrexus/Quanta-Share-Releases"
    const val API_URL = "https://api.github.com/repos/$REPOSITORY/releases/latest"
    private val versionPattern = Regex("v?(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})")
    fun version(value: String): List<Int>? = versionPattern.matchEntire(value)?.groupValues?.drop(1)?.map { it.toInt() }
    fun newer(candidate: String, installed: String): Boolean {
        val next = version(candidate) ?: return false
        val current = version(installed) ?: return false
        for (index in next.indices) if (next[index] != current[index]) return next[index] > current[index]
        return false
    }
    fun select(release: GitHubRelease, installed: String): AppRelease? {
        if (release.draft || release.prerelease || !newer(release.tag_name, installed)) return null
        val asset = release.assets.singleOrNull { it.name == "Quanta-Share.apk" } ?: return null
        val url = asset.browser_download_url.toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.host != "github.com" || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty() || url.query != null || url.fragment != null ||
            url.encodedPath != "/$REPOSITORY/releases/download/${release.tag_name}/Quanta-Share.apk" || asset.size !in 1..250_000_000) return null
        val digest = asset.digest?.let { Regex("sha256:([a-fA-F0-9]{64})").matchEntire(it)?.groupValues?.get(1)?.lowercase() ?: return null }
        return AppRelease(release.tag_name.removePrefix("v"), url.toString(), asset.size, digest, release.body.orEmpty().take(6000))
    }
}
