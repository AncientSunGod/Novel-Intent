package com.lagradost.quicknovel.util

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.preference.PreferenceManager
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.module.kotlin.KotlinFeature
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.quicknovel.BuildConfig
import com.lagradost.quicknovel.CommonActivity.showToast
import com.lagradost.quicknovel.DownloadProgressState
import com.lagradost.quicknovel.DownloadState
import com.lagradost.quicknovel.MainActivity.Companion.app
import com.lagradost.quicknovel.NotificationHelper
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.mvvm.logError
import kotlinx.coroutines.runBlocking
import java.io.*
import java.net.URL
import java.net.URLConnection
import kotlin.concurrent.thread

const val UPDATE_TIME = 1000

class InAppUpdater {
    companion object {
        // === IN APP UPDATER ===
        @Volatile
        private var isDownloadingUpdate: Boolean = false

        private const val UPDATE_NOTIFICATION_ID = -1
        private const val RELEASES_API_URL = "https://api.github.com/repos/AncientSunGod/Novel-Intent/releases/latest"
        private const val APP_UPDATE_TITLE = "Novel Intent Update"

        data class GithubAsset(
            @JsonProperty("name") val name: String = "",
            @JsonProperty("size") val size: Long = 0L, // Size bytes
            @JsonProperty("browser_download_url") val browser_download_url: String = "", // download link
            @JsonProperty("content_type") val content_type: String = "", // application/vnd.android.package-archive
        )

        data class GithubRelease(
            @JsonProperty("tag_name") val tag_name: String = "", // Version tag
            @JsonProperty("body") val body: String? = null, // Desc
            @JsonProperty("assets") val assets: List<GithubAsset> = emptyList(),
            @JsonProperty("target_commitish") val target_commitish: String? = null, // branch
            @JsonProperty("prerelease") val prerelease: Boolean = false,
            @JsonProperty("draft") val draft: Boolean = false,
        )

        data class Update(
            @JsonProperty("shouldUpdate") val shouldUpdate: Boolean,
            @JsonProperty("updateURL") val updateURL: String?,
            @JsonProperty("updateVersion") val updateVersion: String?,
            @JsonProperty("changelog") val changelog: String?,
        )

        internal fun normalizeVersionString(raw: String): String {
            return raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .substringBefore("+")
                .trim()
        }

        internal fun compareSemanticVersions(current: String, candidate: String): Int {
            val leftParts = normalizeVersionString(current).split('.').map { it.toIntOrNull() ?: 0 }
            val rightParts = normalizeVersionString(candidate).split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(leftParts.size, rightParts.size)
            for (i in 0 until maxLen) {
                val l = leftParts.getOrElse(i) { 0 }
                val r = rightParts.getOrElse(i) { 0 }
                if (l != r) return l.compareTo(r)
            }
            return 0
        }

        private val mapper = JsonMapper.builder().addModule(
            KotlinModule.Builder()
                .withReflectionCacheSize(512)
                .configure(KotlinFeature.NullToEmptyCollection, false)
                .configure(KotlinFeature.NullToEmptyMap, false)
                .configure(KotlinFeature.NullIsSameAsDefault, false)
                .configure(KotlinFeature.SingletonSupport, false)
                .configure(KotlinFeature.StrictNullChecks, false)
                .build()
        )
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false).build()

        @Volatile
        var cachedUpdateCheck: Update? = null
            private set

        @Volatile
        private var lastUpdateCheckMs: Long = 0L

        suspend fun Activity.checkUpdateStatus(force: Boolean = false): Update {
            val now = System.currentTimeMillis()
            val cached = cachedUpdateCheck
            if (!force && cached != null && (now - lastUpdateCheckMs) < 15 * 60 * 1000L) {
                return cached
            }
            return getAppUpdate().also { result ->
                cachedUpdateCheck = result
                lastUpdateCheckMs = System.currentTimeMillis()
            }
        }

        private suspend fun Activity.getAppUpdate(): Update {
            try {
                val headers = mapOf(
                    "Accept" to "application/vnd.github+json",
                    "User-Agent" to "Novel-Intent-Android",
                )
                val httpResp = app.get(RELEASES_API_URL, headers = headers)
                if (httpResp.code != 200 || httpResp.text.isBlank()) {
                    return Update(false, null, null, null)
                }
                val response = mapper.readValue(httpResp.text, GithubRelease::class.java)
                if (response.draft) {
                    return Update(false, null, null, null)
                }

                val foundAsset = response.assets.firstOrNull { asset ->
                    asset.browser_download_url.isNotBlank() && (
                        asset.name.endsWith(".apk", ignoreCase = true) ||
                            asset.content_type.equals("application/vnd.android.package-archive", ignoreCase = true)
                        )
                } ?: return Update(false, null, null, null)

                val versionRegex = Regex("""(\d+\.\d+(?:\.\d+)?)""")
                val candidateVersion = normalizeVersionString(response.tag_name)
                    .takeIf { versionRegex.matches(it) }
                    ?: versionRegex.find(response.tag_name)?.groupValues?.get(1)
                    ?: versionRegex.find(foundAsset.name)?.groupValues?.get(1)
                    ?: return Update(false, null, null, null)

                val currentVersionName = packageName?.let {
                    packageManager.getPackageInfo(it, 0)?.versionName
                } ?: BuildConfig.VERSION_NAME

                val shouldUpdate = compareSemanticVersions(currentVersionName, candidateVersion) < 0
                return Update(
                    shouldUpdate = shouldUpdate,
                    updateURL = foundAsset.browser_download_url,
                    updateVersion = candidateVersion,
                    changelog = response.body.orEmpty(),
                )
            } catch (e: Exception) {
                logError(e)
                return Update(false, null, null, null)
            }
        }

        private fun Activity.downloadUpdate(url: String): Boolean {
            if(isDownloadingUpdate) return false
            isDownloadingUpdate = true
            var fullResume = false // IF FULL RESUME
            try {
                // =================== DOWNLOAD POSTERS AND SETUP PATH ===================
                val path = filesDir.toString() +
                        "/Download/apk/update.apk"

                // =================== MAKE DIRS ===================
                val rFile = File(path)
                try {
                    rFile.parentFile?.mkdirs()
                } catch (t: Throwable){
                    logError(t)
                }

                val _url = URL(url.replace(" ", "%20"))

                val connection: URLConnection = _url.openConnection()

                var bytesRead = 0L

                // =================== STORAGE ===================
                try {
                    if (!rFile.exists()) {
                        rFile.createNewFile()
                    } else {
                        rFile.delete()
                        rFile.createNewFile()
                    }
                } catch (e: Exception) {
                    println(e)

                    showToast(R.string.permission_error, Toast.LENGTH_SHORT)
                    return false
                }

                // =================== CONNECTION ===================
                connection.setRequestProperty("Accept-Encoding", "identity")
                connection.connectTimeout = 10000
                var clen = 0
                try {
                    connection.connect()
                    clen = connection.contentLength
                } catch (t: Throwable) {
                    logError(t)
                }

                // =================== VALIDATE ===================
                if (clen < 5000000) { // min of 5 MB
                    clen = 0
                }
                if (clen <= 0) { // TO SMALL OR INVALID
                    //showNot(0, 0, 0, DownloadType.IsFailed, info)
                    isDownloadingUpdate = false
                    return false
                }

                // =================== SETUP VARIABLES ===================
                //val bytesTotal: Long = (clen + bytesRead.toInt()).toLong()
                val input: InputStream = BufferedInputStream(connection.inputStream, 32 * 1024)
                val output: OutputStream = FileOutputStream(rFile, false)
                var bytesPerSec = 0L
                val buffer = ByteArray(32 * 1024)
                var count: Int
                //var lastUpdate = System.currentTimeMillis()
                var lastUpdateTime = System.currentTimeMillis()

                try {

                while (true) {
                    try {
                        count = input.read(buffer)
                        if (count < 0) break

                        bytesRead += count
                        bytesPerSec += count
                        output.write(buffer, 0, count)

                        val currentTime = System.currentTimeMillis()
                        val timeElapsed = currentTime - lastUpdateTime
                        if (timeElapsed > 1000) {
                            val progress = bytesRead
                            val total = clen.toLong()

                            val bps = (bytesPerSec * 1000) / timeElapsed.coerceAtLeast(1)
                            val eta = if(bps > 0) (total - progress) / bps * 1000 else 0L
                            bytesPerSec = 0
                            lastUpdateTime = currentTime
                            println("bps: $bps | eta: ${eta/1000}s | progress: $progress/$total")

                            runBlocking {
                                NotificationHelper.createNotification(
                                    context = this@downloadUpdate,
                                    source = null,
                                    id = UPDATE_NOTIFICATION_ID,
                                    name = APP_UPDATE_TITLE,
                                    stateProgressState = DownloadProgressState(
                                        state = DownloadState.IsDownloading,
                                        downloaded = progress,
                                        progress = progress,
                                        total = total,
                                        lastUpdatedMs = lastUpdateTime,
                                        etaMs = eta
                                    ),
                                    progressInBytes = true,
                                    isActionable = false,
                                    isStreamNovel = false,
                                )
                            }
                            lastUpdateTime = currentTime
                        }

                    } catch (t: Throwable) {
                        logError(t)
                        fullResume = true
                        break
                    }
                }

                } finally {
                    runCatching { output.flush() }
                    runCatching { output.close() }
                    runCatching { input.close() }
                }

                if (fullResume) { // IF FULL RESUME DELETE CURRENT AND DONT SHOW DONE
                    runCatching { rFile.delete() }
                    with(NotificationManagerCompat.from(this)) {
                        cancel(-1)
                    }
                    isDownloadingUpdate = false
                    return false
                }
                runBlocking {
                    NotificationHelper.createNotification(
                        context = this@downloadUpdate,
                        source = url,
                        id = UPDATE_NOTIFICATION_ID,
                        name = APP_UPDATE_TITLE,
                        posterUrl = null,
                        stateProgressState = DownloadProgressState(
                            DownloadState.IsDone,
                            clen.toLong(),
                            clen.toLong(),
                            clen.toLong(),
                            lastUpdateTime,
                            null)
                    )
                }

                isDownloadingUpdate = false

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val contentUri = FileProvider.getUriForFile(
                        this,
                        BuildConfig.APPLICATION_ID + ".provider",
                        rFile
                    )
                    val install = Intent(Intent.ACTION_VIEW)
                    install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    install.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    install.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                    install.data = contentUri
                    startActivity(install)
                    return true
                } else {
                    val apkUri = Uri.fromFile(rFile)
                    val install = Intent(Intent.ACTION_VIEW)
                    install.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
                    install.setDataAndType(
                        apkUri,
                        "application/vnd.android.package-archive"
                    )
                    startActivity(install)
                    return true
                }

            } catch (t: Throwable) {
                logError(t)
                isDownloadingUpdate = false
                return false
            }
        }

        suspend fun Activity.runAutoUpdate(checkAutoUpdate: Boolean = true): Boolean {
            val settingsManager = PreferenceManager.getDefaultSharedPreferences(this)
            val dontDisturbUpdates = settingsManager.getBoolean("dont_disturb_updates", false)
            val autoUpdateEnabled = settingsManager.getBoolean(
                getString(R.string.auto_update_key),
                true
            )

            if (!checkAutoUpdate || (!dontDisturbUpdates && autoUpdateEnabled)) {
                val update = getAppUpdate()
                if (update.shouldUpdate && update.updateURL != null) {
                    runOnUiThread {
                        val currentVersion = packageName?.let {
                            packageManager.getPackageInfo(
                                it,
                                0
                            )
                        }

                        val builder: AlertDialog.Builder = AlertDialog.Builder(this)
                        builder.setTitle(
                            getString(R.string.new_update_found_format).format(
                                currentVersion?.versionName,
                                update.updateVersion
                            )
                        )
                        builder.setMessage(update.changelog)

                        val context = this
                        builder.apply {
                            setPositiveButton(R.string.update) { _, _ ->
                                showToast(context, R.string.download_started, Toast.LENGTH_LONG)
                                thread {
                                    val downloadStatus = context.downloadUpdate(update.updateURL)
                                    if (!downloadStatus) {
                                        showToast(
                                            R.string.download_failed,
                                            Toast.LENGTH_LONG
                                        )

                                    } /*else {
                                        activity.runOnUiThread {
                                            Toast.makeText(localContext,
                                                "Downloaded APK",
                                                Toast.LENGTH_LONG).show()
                                        }
                                    }*/
                                }
                            }

                            setNegativeButton(R.string.cancel) { _, _ -> }

                            if (checkAutoUpdate) {
                                setNeutralButton(R.string.dont_disturb_updates) { _, _ ->
                                    settingsManager.edit().putBoolean("dont_disturb_updates", true).apply()
                                }
                            }
                        }
                        builder.show()
                    }
                    return true
                }
                return false
            }
            return false
        }
    }
}