package com.example.data.remote

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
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

    fun configuredRepo(): String =
        BuildConfig.GITHUB_REPO.trim().ifBlank { "NTDarkzZ/SquadVault" }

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

        val releaseJson = fetchReleaseJson("https://api.github.com/repos/$cleanRepo/releases/latest")
            ?: fetchFirstReleaseFromList("https://api.github.com/repos/$cleanRepo/releases?per_page=1")

        when (releaseJson) {
            is FetchOutcome.NotFound -> UpdateCheckResult.UpToDate(currentVersion, null)
            is FetchOutcome.Failure -> UpdateCheckResult.Error(releaseJson.message)
            is FetchOutcome.Success -> parseReleaseResult(releaseJson.obj, currentVersion, cleanRepo)
        }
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
                    403 -> FetchOutcome.Failure("Limite temporário da API do GitHub atingido. Tente novamente em alguns minutos.")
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
