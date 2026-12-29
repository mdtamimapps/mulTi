package com.example.multiaichat

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class GitHubReleaseUpdater(
    private val owner: String,
    private val repo: String,
    private val userAgent: String = "$repo-Android-Updater"
) {
    data class UpdateInfo(
        val hasUpdate: Boolean,
        val latestVersion: String,
        val downloadUrl: String,
        val releaseNotes: String = "",
        val htmlUrl: String = "",
        val apkSizeBytes: Long = -1L
    )

    private val apiUrl get() = "https://api.github.com/repos/$owner/$repo/releases/latest"

    suspend fun checkForUpdate(currentVersion: String): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", userAgent)
                connectTimeout = 10000
                readTimeout = 10000
            }
            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                val tagName = stripVersionPrefix(json.optString("tag_name", ""))
                val body = json.optString("body", "")
                val htmlUrl = json.optString("html_url", "")
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var apkSize = -1L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "")
                            apkSize = asset.optLong("size", -1L)
                            break
                        }
                    }
                }
                val hasUpdate = isNewerVersion(tagName, currentVersion)
                Result.success(UpdateInfo(hasUpdate, tagName, apkUrl, body, htmlUrl, apkSize))
            } else {
                Result.failure(Exception("Server returned HTTP $responseCode"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        fileName: String = "update.apk",
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val file = File(dir, fileName)
            connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", userAgent)
                connectTimeout = 15000
                readTimeout = 15000
            }
            val totalSize = connection.contentLengthLong
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var downloaded = 0L
                    var bytes: Int
                    while (input.read(buffer).also { bytes = it } != -1) {
                        output.write(buffer, 0, bytes)
                        downloaded += bytes
                        if (totalSize > 0) {
                            onProgress(downloaded.toFloat() / totalSize)
                        }
                    }
                }
            }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    fun installApk(context: Context, apkFile: File, fileProviderAuthority: String): Result<Unit> {
        return try {
            val uri = FileProvider.getUriForFile(context, fileProviderAuthority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun stripVersionPrefix(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V")
    }

    fun isNewerVersion(latest: String, current: String): Boolean {
        val cleanLatest = stripVersionPrefix(latest)
        if (cleanLatest.isEmpty()) return false
        val lParts = cleanLatest.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = stripVersionPrefix(current).split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}
