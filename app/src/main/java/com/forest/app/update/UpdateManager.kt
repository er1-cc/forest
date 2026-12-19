package com.forest.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import com.forest.app.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val versionName: String,
    val notes: String,
    val downloadUrl: String,
    val pageUrl: String
)

sealed interface UpdateUiState {
    object Idle : UpdateUiState
    object Checking : UpdateUiState
    object UpToDate : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(val progress: Int) : UpdateUiState
    data class ReadyToInstall(val info: UpdateInfo) : UpdateUiState
    data class Error(@StringRes val messageRes: Int) : UpdateUiState
}

class UpdateVerificationException : Exception()

/**
 * Checks the public GitHub Releases page for a newer Forest version, downloads the APK
 * and verifies it is signed with the same key as the installed app before installing.
 */
object UpdateManager {
    private const val RELEASES_LATEST_URL = "https://api.github.com/repos/er1-cc/forest/releases/latest"
    private const val TIMEOUT_CONNECT_MS = 15_000
    private const val TIMEOUT_READ_MS = 30_000
    private const val USER_AGENT = "Forest-Android"
    private const val PREFS_NAME = "forest_update"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_SKIPPED_VERSION = "skipped_version"
    private const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    enum class InstallResult { STARTED, NEED_PERMISSION, FAILED }

    /** True when the app has not checked for updates in the last 24 hours. */
    fun shouldAutoCheck(context: Context): Boolean {
        val last = prefs(context).getLong(KEY_LAST_CHECK, 0L)
        return last <= 0L || System.currentTimeMillis() - last >= CHECK_INTERVAL_MS
    }

    fun markChecked(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    fun skippedVersion(context: Context): String? =
        prefs(context).getString(KEY_SKIPPED_VERSION, null)

    fun skipVersion(context: Context, version: String) {
        prefs(context).edit().putString(KEY_SKIPPED_VERSION, version).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns the newer release, or null when this app is already up to date. */
    fun checkForUpdate(): UpdateInfo? {
        val connection = openConnection(RELEASES_LATEST_URL)
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = org.json.JSONObject(body)
            val tag = json.optString("tag_name").removePrefix("v").trim()
            if (tag.isEmpty()) return null
            if (!isNewerVersion(tag, BuildConfig.VERSION_NAME)) return null

            val assets = json.optJSONArray("assets") ?: return null
            var downloadUrl: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name")
                if (name.startsWith("Forest-") && name.endsWith(".apk")) {
                    val url = asset.optString("browser_download_url")
                    if (url.startsWith("https://")) {
                        downloadUrl = url
                        break
                    }
                }
            }
            if (downloadUrl == null) return null
            return UpdateInfo(
                versionName = tag,
                notes = json.optString("body").trim(),
                downloadUrl = downloadUrl,
                pageUrl = json.optString("html_url")
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Downloads the APK to the cache folder and verifies package name, version and signing key. */
    fun downloadAndVerify(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "forest-${info.versionName}.apk")
        val temp = File(dir, "forest-${info.versionName}.apk.part")
        onProgress(0)

        val connection = openConnection(info.downloadUrl)
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            val percent = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        } catch (error: Exception) {
            temp.delete()
            throw error
        } finally {
            connection.disconnect()
        }

        if (!verifyApk(context, temp)) {
            temp.delete()
            throw UpdateVerificationException()
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.delete()
            throw IOException("Could not move the update file")
        }
        onProgress(100)
        return target
    }

    /** Opens the Android installer. Returns NEED_PERMISSION when the user must allow installs first. */
    fun startInstall(context: Context, file: File): InstallResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return InstallResult.NEED_PERMISSION
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            InstallResult.STARTED
        } catch (_: Exception) {
            InstallResult.FAILED
        }
    }

    fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = parseVersion(remote)
        val currentParts = parseVersion(current)
        val size = maxOf(remoteParts.size, currentParts.size)
        for (index in 0 until size) {
            val remotePart = remoteParts.getOrElse(index) { 0 }
            val currentPart = currentParts.getOrElse(index) { 0 }
            if (remotePart != currentPart) return remotePart > currentPart
        }
        return false
    }

    private fun parseVersion(value: String): List<Int> {
        val clean = value.trim().removePrefix("v").takeWhile { it.isDigit() || it == '.' }
        return clean.split('.').mapNotNull { it.toIntOrNull() }
    }

    private fun openConnection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_CONNECT_MS
            readTimeout = TIMEOUT_READ_MS
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }

    private fun verifyApk(context: Context, file: File): Boolean {
        val pm = context.packageManager
        val archive = archivePackageInfo(pm, file.absolutePath) ?: return false
        if (archive.packageName != context.packageName) return false
        val installed = installedPackageInfo(pm, context.packageName) ?: return false
        val archiveVersion = versionCodeOf(archive)
        val installedVersion = versionCodeOf(installed)
        if (archiveVersion <= installedVersion) return false
        val installedCerts = certDigests(installed)
        if (installedCerts.isEmpty()) return false
        return certDigests(archive).any { it in installedCerts }
    }

    private fun archivePackageInfo(pm: PackageManager, path: String): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
        }

    private fun installedPackageInfo(pm: PackageManager, packageName: String): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    private fun certDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return emptySet()
            if (signing.hasMultipleSigners()) signing.apkContentsSigners
            else signing.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: return emptySet()
        }
        return signatures.mapNotNull { signature ->
            runCatching { sha256Hex(signature.toByteArray()) }.getOrNull()
        }.toSet()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
