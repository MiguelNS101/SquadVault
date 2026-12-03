package com.example.data.remote

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class GitHubReleaseUpdate(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val publishedAt: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
    val apkSizeBytes: Long?
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val update: GitHubReleaseUpdate) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val latestTag: String?) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object GitHubUpdateChecker {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val noRedirectClient: OkHttpClient by lazy {
        client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    fun configuredRepo(): String =
        BuildConfig.GITHUB_REPO.trim().ifBlank { "MiguelNS101/SquadVault" }

    fun releasesPageUrl(repoSlug: String = configuredRepo()): String =
        "https://github.com/$repoSlug/releases"

    suspend fun checkForUpdate(
        repoSlug: String = configuredRepo(),
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanRepo = repoSlug.trim().removePrefix("https://github.com/").trim('/')
        if (!cleanRepo.contains('/')) {
            return@withContext UpdateCheckResult.Error("Repositório GitHub inválido.")
        }

        // 1. Zero-API-quota check via github.com/releases/latest 302 redirect.
        // Avoids GitHub's 60 req/hr per-IP unauthenticated REST API limit (common on CGNAT ISPs).
        val webTag = resolveLatestTagViaWebRedirect(cleanRepo)
        if (webTag != null) {
            val latestVersion = normalizeVersion(webTag)
            if (compareVersions(latestVersion, currentVersion) <= 0) {
                return@withContext UpdateCheckResult.UpToDate(normalizeVersion(currentVersion), webTag)
            }

            // Update is available: try rich API metadata first, falling back to github.com web endpoints on 403/429/error.
            val encodedTag = URLEncoder.encode(webTag, "UTF-8").replace("+", "%20")
            val apiOutcome = fetchReleaseJson("https://api.github.com/repos/$cleanRepo/releases/tags/$encodedTag")
            if (apiOutcome is FetchOutcome.Success) {
                return@withContext parseReleaseResult(apiOutcome.obj, currentVersion, cleanRepo)
            }
            return@withContext resolveUpdateViaWebFallback(cleanRepo, webTag, latestVersion, currentVersion)
        }

        val releaseJson = fetchReleaseJson("https://api.github.com/repos/$cleanRepo/releases/latest")
            ?: fetchFirstReleaseFromList("https://api.github.com/repos/$cleanRepo/releases?per_page=1")

        when (releaseJson) {
            is FetchOutcome.NotFound -> UpdateCheckResult.UpToDate(currentVersion, null)
            is FetchOutcome.Failure -> UpdateCheckResult.Error(releaseJson.message)
            is FetchOutcome.Success -> parseReleaseResult(releaseJson.obj, currentVersion, cleanRepo)
        }
    }

    internal fun extractTagFromReleaseUrl(raw: String): String? {
        val marker = "/releases/tag/"
        val idx = raw.indexOf(marker)
        if (idx < 0) return null
        val tail = raw.substring(idx + marker.length)
        val tagPart = tail.substringBefore('?').substringBefore('#').trim('/')
        if (tagPart.isBlank()) return null
        val decoded = runCatching { URLDecoder.decode(tagPart, "UTF-8") }.getOrDefault(tagPart).trim()
        return decoded.ifBlank { null }
    }

    internal fun parseExpandedAssetsApkUrl(html: String, repoSlug: String): String? {
        val cleanRepo = repoSlug.trim().removePrefix("https://github.com/").trim('/')
        val expectedPrefix = "/${cleanRepo.lowercase()}/releases/download/"
        val expectedFull = "https://github.com$expectedPrefix"
        val regex = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        for (match in regex.findAll(html)) {
            val href = match.groupValues[1].trim()
            val hrefLower = href.lowercase()
            val fullUrl = when {
                hrefLower.startsWith(expectedPrefix) -> "https://github.com$href"
                hrefLower.startsWith(expectedFull) -> href
                else -> continue
            }
            val cleanUrl = fullUrl.substringBefore('?').substringBefore('#')
            if (cleanUrl.endsWith(".apk", ignoreCase = true)) {
                return cleanUrl
            }
        }
        return null
    }

    private fun resolveLatestTagViaWebRedirect(cleanRepo: String): String? {
        val url = "https://github.com/$cleanRepo/releases/latest"
        val userAgent = "SquadVault-Android/${BuildConfig.VERSION_NAME}"
        val headReq = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", userAgent)
            .build()

        return runCatching {
            noRedirectClient.newCall(headReq).execute().use { resp ->
                if (resp.code == 405) {
                    val getReq = Request.Builder().url(url).header("User-Agent", userAgent).build()
                    noRedirectClient.newCall(getReq).execute().use { getResp ->
                        val loc = getResp.header("Location") ?: return@use null
                        extractTagFromReleaseUrl(loc)
                    }
                } else if (resp.code in 300..399) {
                    val loc = resp.header("Location") ?: return@use null
                    extractTagFromReleaseUrl(loc)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun probeAssetHead(url: String): Pair<Boolean, Long?> {
        val req = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "SquadVault-Android/${BuildConfig.VERSION_NAME}")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false to null
                val len = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                true to len
            }
        }.getOrDefault(false to null)
    }

    private fun resolveUpdateViaWebFallback(
        cleanRepo: String,
        tagName: String,
        latestVersion: String,
        currentVersion: String
    ): UpdateCheckResult {
        val encodedTag = URLEncoder.encode(tagName, "UTF-8").replace("+", "%20")
        val expandedUrl = "https://github.com/$cleanRepo/releases/expanded_assets/$encodedTag"
        var apkUrl: String? = runCatching {
            val req = Request.Builder()
                .url(expandedUrl)
                .header("Accept", "text/html")
                .header("User-Agent", "SquadVault-Android/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    parseExpandedAssetsApkUrl(resp.body?.string().orEmpty(), cleanRepo)
                } else null
            }
        }.getOrNull()

        var apkSize: Long? = null
        if (apkUrl != null) {
            apkSize = probeAssetHead(apkUrl).second
        } else {
            val candidateUrl = "https://github.com/$cleanRepo/releases/download/$encodedTag/SquadVault-v$latestVersion.apk"
            val (exists, len) = probeAssetHead(candidateUrl)
            if (exists) {
                apkUrl = candidateUrl
                apkSize = len
            }
        }

        return UpdateCheckResult.UpdateAvailable(
            GitHubReleaseUpdate(
                currentVersion = normalizeVersion(currentVersion),
                latestVersion = latestVersion,
                tagName = tagName,
                title = "SquadVault $tagName",
                releaseNotes = "Nova versão disponível no GitHub com melhorias e correções. (Notas completas disponíveis na página da Release.)",
                publishedAt = "",
                apkDownloadUrl = apkUrl,
                releasePageUrl = "https://github.com/$cleanRepo/releases/tag/$encodedTag",
                apkSizeBytes = apkSize
            )
        )
    }

    internal fun parseReleaseResult(
        obj: JSONObject,
        currentVersion: String,
        repoSlug: String
    ): UpdateCheckResult {
        val tagName = obj.optString("tag_name", "").trim()
        if (tagName.isBlank()) {
            return UpdateCheckResult.UpToDate(currentVersion, null)
        }
        val latestVersion = normalizeVersion(tagName)
        val htmlUrl = obj.optString("html_url", "").ifBlank { releasesPageUrl(repoSlug) }
        val title = obj.optString("name", "").ifBlank { "SquadVault $tagName" }
        val body = obj.optString("body", "").trim()
        val publishedAt = obj.optString("published_at", "").take(10)

        var apkUrl: String? = null
        var apkSize: Long? = null
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val dlUrl = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && dlUrl.startsWith("https://")) {
                    apkUrl = dlUrl
                    apkSize = asset.optLong("size", -1L).takeIf { it > 0L }
                    break
                }
            }
        }

        return if (compareVersions(latestVersion, currentVersion) > 0) {
            UpdateCheckResult.UpdateAvailable(
                GitHubReleaseUpdate(
                    currentVersion = normalizeVersion(currentVersion),
                    latestVersion = latestVersion,
                    tagName = tagName,
                    title = title,
                    releaseNotes = body.ifBlank { "Nova versão disponível no GitHub com melhorias e correções." },
                    publishedAt = publishedAt,
                    apkDownloadUrl = apkUrl,
                    releasePageUrl = htmlUrl,
                    apkSizeBytes = apkSize
                )
            )
        } else {
            UpdateCheckResult.UpToDate(normalizeVersion(currentVersion), tagName)
        }
    }

    fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
    }

    /**
     * Returns > 0 if remote > local, 0 if equal, < 0 if remote < local.
     */
    fun compareVersions(remote: String, local: String): Int {
        val rParts = normalizeVersion(remote).split('.').map { it.toIntOrNull() ?: 0 }
        val lParts = normalizeVersion(local).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private sealed class FetchOutcome {
        data class Success(val obj: JSONObject) : FetchOutcome()
        data object NotFound : FetchOutcome()
        data class Failure(val message: String) : FetchOutcome()
    }

    private fun fetchReleaseJson(url: String): FetchOutcome? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SquadVault-Android/${BuildConfig.VERSION_NAME}")
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> {
                        val raw = resp.body?.string().orEmpty()
                        FetchOutcome.Success(JSONObject(raw))
                    }
                    404 -> null // Try fallback to /releases list
                    403, 429 -> FetchOutcome.Failure("Limite temporário da API do GitHub atingido. Abra a página de Releases abaixo ou tente novamente em alguns minutos.")
                    else -> FetchOutcome.Failure("Não foi possível consultar o GitHub (HTTP ${resp.code}).")
                }
            }
        }.getOrElse { err ->
            FetchOutcome.Failure("Sem conexão com o GitHub: ${err.localizedMessage ?: "verifique sua internet"}")
        }
    }

    private fun fetchFirstReleaseFromList(url: String): FetchOutcome {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SquadVault-Android/${BuildConfig.VERSION_NAME}")
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return FetchOutcome.NotFound
                if (resp.code == 403 || resp.code == 429) {
                    return FetchOutcome.Failure("Limite temporário da API do GitHub atingido. Abra a página de Releases abaixo ou tente novamente em alguns minutos.")
                }
                if (!resp.isSuccessful) return FetchOutcome.Failure("Erro ao consultar releases (HTTP ${resp.code}).")
                val arr = JSONArray(resp.body?.string().orEmpty())
                if (arr.length() == 0) FetchOutcome.NotFound
                else FetchOutcome.Success(arr.getJSONObject(0))
            }
        }.getOrElse { err ->
            FetchOutcome.Failure("Sem conexão com o GitHub: ${err.localizedMessage ?: "erro de rede"}")
        }
    }
}
