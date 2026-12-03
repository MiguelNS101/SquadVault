package com.example

import com.example.data.remote.GitHubUpdateChecker
import com.example.data.remote.UpdateCheckResult
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubUpdateCheckerTest {

    @Test
    fun compareVersions_handlesSemverAndPrefix() {
        assertTrue(GitHubUpdateChecker.compareVersions("v1.0.1", "1.0.0") > 0)
        assertTrue(GitHubUpdateChecker.compareVersions("v1.0.10", "v1.0.2") > 0)
        assertTrue(GitHubUpdateChecker.compareVersions("2.0.0", "1.9.9") > 0)
        assertEquals(0, GitHubUpdateChecker.compareVersions("v1.0", "1.0.0"))
        assertTrue(GitHubUpdateChecker.compareVersions("1.0.0", "1.0.1") < 0)
    }

    @Test
    fun parseReleaseResult_detectsNewerApkRelease() {
        val json = JSONObject().apply {
            put("tag_name", "v1.2.0")
            put("name", "SquadVault v1.2.0")
            put("body", "- Widgets 4x4\n- Correções")
            put("html_url", "https://github.com/NTDarkzZ/SquadVault/releases/tag/v1.2.0")
            put("published_at", "2026-11-30T15:00:00Z")
            put(
                "assets",
                JSONArray().put(
                    JSONObject().apply {
                        put("name", "SquadVault-v1.2.0.apk")
                        put("browser_download_url", "https://github.com/NTDarkzZ/SquadVault/releases/download/v1.2.0/SquadVault-v1.2.0.apk")
                        put("size", 18_500_000L)
                    }
                )
            )
        }

        val res = GitHubUpdateChecker.parseReleaseResult(json, "1.0.0", "NTDarkzZ/SquadVault")
        assertTrue(res is UpdateCheckResult.UpdateAvailable)
        val update = (res as UpdateCheckResult.UpdateAvailable).update
        assertEquals("1.2.0", update.latestVersion)
        assertEquals("https://github.com/NTDarkzZ/SquadVault/releases/download/v1.2.0/SquadVault-v1.2.0.apk", update.apkDownloadUrl)
        assertEquals(18_500_000L, update.apkSizeBytes)
    }

    @Test
    fun parseReleaseResult_reportsUpToDateWhenSameVersion() {
        val json = JSONObject().apply {
            put("tag_name", "v1.0.0")
            put("html_url", "https://github.com/NTDarkzZ/SquadVault/releases/tag/v1.0.0")
        }

        val res = GitHubUpdateChecker.parseReleaseResult(json, "1.0.0", "NTDarkzZ/SquadVault")
        assertTrue(res is UpdateCheckResult.UpToDate)
    }

    @Test
    fun extractTagFromReleaseUrl_parsesWebRedirectLocation() {
        assertEquals(
            "v0.1.5",
            GitHubUpdateChecker.extractTagFromReleaseUrl("https://github.com/MiguelNS101/SquadVault/releases/tag/v0.1.5")
        )
        assertEquals(
            "v0.2.0",
            GitHubUpdateChecker.extractTagFromReleaseUrl("/MiguelNS101/SquadVault/releases/tag/v0.2.0?utm=1#top")
        )
        assertEquals(
            null,
            GitHubUpdateChecker.extractTagFromReleaseUrl("https://github.com/MiguelNS101/SquadVault/releases")
        )
    }

    @Test
    fun parseExpandedAssetsApkUrl_findsRepoApkAndIgnoresOtherRepos() {
        val html = """
            <a href="/other/repo/releases/download/v9.9.9/evil.apk">
            <a href="/MiguelNS101/SquadVault/releases/download/v0.1.5/SquadVault-Windows-Portable-v0.1.5.exe">
            <a href="/MiguelNS101/SquadVault/releases/download/v0.1.5/SquadVault-v0.1.5.apk" rel="nofollow">
        """.trimIndent()
        assertEquals(
            "https://github.com/MiguelNS101/SquadVault/releases/download/v0.1.5/SquadVault-v0.1.5.apk",
            GitHubUpdateChecker.parseExpandedAssetsApkUrl(html, "miguelns101/squadvault")
        )
    }
}
