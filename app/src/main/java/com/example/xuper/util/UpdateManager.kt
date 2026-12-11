package com.example.xuper.util

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.xuper.data.NetworkClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File

data class AppUpdateInfo(
    val version: String,
    val downloadUrl: String,
    val releaseNotesUrl: String,
    val fileName: String = "",
    val releaseNotes: String = ""
)

data class UpdateDownloadProgress(
    val isDownloading: Boolean = false,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val statusText: String = ""
)

object UpdateManager {
    private const val GITHUB_API_URL = "https://api.github.com/repos/antonio-bravo/xuper/releases/latest"

    private val updateClient by lazy {
        NetworkClient.clientWithTimeout(connectSeconds = 10, readSeconds = 10)
    }

    private val _downloadProgress = MutableStateFlow(UpdateDownloadProgress())
    val downloadProgress: StateFlow<UpdateDownloadProgress> = _downloadProgress.asStateFlow()

    @Volatile
    private var pendingInstallFile: File? = null

    @Volatile
    private var activeDownloadReceiver: BroadcastReceiver? = null

    @Volatile
    private var progressPollingJob: Job? = null

    suspend fun checkForUpdates(context: Context): AppUpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(GITHUB_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Xuper-Android-App")
                .build()

            updateClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val jsonStr = response.body.string()
                    val isDebugBuild = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                    val currentVersion = getCurrentVersionName(context)
                    return@withContext parseReleaseJson(jsonStr, currentVersion, isDebugBuild)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext null
    }

    internal fun parseReleaseJson(
        jsonStr: String,
        currentVersion: String,
        isDebugBuild: Boolean
    ): AppUpdateInfo? {
        val json = JSONObject(jsonStr)
        val tagName = json.optString("tag_name", "").removePrefix("v").trim()
        val htmlUrl = json.optString("html_url", "https://github.com/antonio-bravo/xuper")
        val releaseNotes = json.optString("body", "").trim()

        val assets = json.optJSONArray("assets")
        var matchedDownloadUrl = ""
        var matchedFileName = ""

        if (assets != null) {
            if (isDebugBuild) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val assetName = asset.optString("name", "")
                    if (assetName.contains("_debug.apk", ignoreCase = true)) {
                        matchedDownloadUrl = asset.optString("browser_download_url", "")
                        matchedFileName = assetName
                        break
                    }
                }
            } else {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true) && !assetName.contains("_debug.apk", ignoreCase = true)) {
                        matchedDownloadUrl = asset.optString("browser_download_url", "")
                        matchedFileName = assetName
                        break
                    }
                }
            }

            if (matchedDownloadUrl.isEmpty()) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        matchedDownloadUrl = asset.optString("browser_download_url", "")
                        matchedFileName = assetName
                        break
                    }
                }
            }
        }

        if (tagName.isNotEmpty() && matchedDownloadUrl.isNotEmpty() && isNewerVersion(tagName, currentVersion)) {
            return AppUpdateInfo(
                version = tagName,
                downloadUrl = matchedDownloadUrl,
                releaseNotesUrl = htmlUrl,
                fileName = matchedFileName.ifEmpty { "xuper-v$tagName.apk" },
                releaseNotes = releaseNotes
            )
        }
        return null
    }

    fun getCurrentVersionName(context: Context): String {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        val cleanLatest = latest.removePrefix("v").removePrefix("V").trim()
        val cleanCurrent = current.removePrefix("v").removePrefix("V").trim()
        if (cleanLatest.isEmpty() || cleanLatest.equals(cleanCurrent, ignoreCase = true)) return false

        val latestParts = cleanLatest.split(".").mapNotNull { it.takeWhile { char -> char.isDigit() }.toLongOrNull() }
        val currentParts = cleanCurrent.split(".").mapNotNull { it.takeWhile { char -> char.isDigit() }.toLongOrNull() }

        if (latestParts.isNotEmpty() && currentParts.isNotEmpty()) {
            val length = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until length) {
                val l = latestParts.getOrElse(i) { 0L }
                val c = currentParts.getOrElse(i) { 0L }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }

        return false
    }

    fun downloadAndInstallApk(context: Context, updateInfo: AppUpdateInfo) {
        val downloadUrl = updateInfo.downloadUrl
        val fileName = updateInfo.fileName.ifEmpty { "xuper-v${updateInfo.version}.apk" }

        try {
            val downloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null && downloadDir.exists()) {
                downloadDir.listFiles()?.forEach { file ->
                    if (file.name.endsWith(".apk", ignoreCase = true)) {
                        file.delete()
                    }
                }
            }

            val request = DownloadManager.Request(downloadUrl.toUri()).apply {
                setTitle("Actualización Xuper (v${updateInfo.version})")
                setDescription("Descargando $fileName...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                setMimeType("application/vnd.android.package-archive")
            }

            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = manager.enqueue(request)
            _downloadProgress.value = UpdateDownloadProgress(
                isDownloading = true,
                progressPercent = 0,
                statusText = "Descargando v${updateInfo.version}..."
            )
            Toast.makeText(context, "Iniciando descarga de v${updateInfo.version}...", Toast.LENGTH_LONG).show()

            progressPollingJob?.cancel()
            progressPollingJob = CoroutineScope(Dispatchers.IO).launch {
                while (isActive) {
                    val query = DownloadManager.Query().setFilterById(downloadId)
                    var shouldContinue = false
                    manager.query(query)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            val status = if (statusIdx != -1) cursor.getInt(statusIdx) else DownloadManager.STATUS_FAILED
                            val bytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            val downloaded = if (bytesIdx != -1) cursor.getLong(bytesIdx) else 0L
                            val total = if (totalIdx != -1) cursor.getLong(totalIdx) else 0L
                            val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0

                            when (status) {
                                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED -> {
                                    shouldContinue = true
                                    _downloadProgress.value = UpdateDownloadProgress(
                                        isDownloading = true,
                                        progressPercent = percent,
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        statusText = "Descargando $percent%"
                                    )
                                }
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    _downloadProgress.value = UpdateDownloadProgress(
                                        isDownloading = false,
                                        progressPercent = 100,
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        statusText = "Descarga completada"
                                    )
                                }
                                else -> {
                                    _downloadProgress.value = UpdateDownloadProgress(
                                        isDownloading = false,
                                        progressPercent = 0,
                                        statusText = "Error en descarga"
                                    )
                                }
                            }
                        }
                    }
                    if (!shouldContinue) break
                    delay(400)
                }
            }

            activeDownloadReceiver?.let { prev ->
                try {
                    context.applicationContext.unregisterReceiver(prev)
                } catch (_: Exception) {}
                activeDownloadReceiver = null
            }

            val onComplete = object : BroadcastReceiver() {
                override fun onReceive(ctxt: Context?, intent: Intent?) {
                    val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) ?: -1
                    if (id == downloadId) {
                        progressPollingJob?.cancel()
                        val query = DownloadManager.Query().setFilterById(downloadId)
                        manager.query(query)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                                if (statusIdx != -1 && cursor.getInt(statusIdx) == DownloadManager.STATUS_SUCCESSFUL) {
                                    _downloadProgress.value = UpdateDownloadProgress(
                                        isDownloading = false,
                                        progressPercent = 100,
                                        statusText = "Instalando actualización..."
                                    )
                                    val downloadedFile = File(
                                        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                                        fileName
                                    )
                                    if (downloadedFile.exists()) {
                                        promptInstallApk(context, downloadedFile)
                                    } else {
                                        openInBrowser(context, downloadUrl)
                                    }
                                } else {
                                    _downloadProgress.value = UpdateDownloadProgress()
                                    Toast.makeText(context, "Error al descargar la actualización", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                _downloadProgress.value = UpdateDownloadProgress()
                                openInBrowser(context, downloadUrl)
                            }
                        } ?: run {
                            _downloadProgress.value = UpdateDownloadProgress()
                            openInBrowser(context, downloadUrl)
                        }

                        try {
                            context.applicationContext.unregisterReceiver(this)
                        } catch (_: Exception) {}
                        if (activeDownloadReceiver === this) {
                            activeDownloadReceiver = null
                        }
                    }
                }
            }
            activeDownloadReceiver = onComplete

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.applicationContext.registerReceiver(
                    onComplete,
                    IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                    Context.RECEIVER_EXPORTED
                )
            } else {
                @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
                context.applicationContext.registerReceiver(
                    onComplete,
                    IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
                )
            }

        } catch (e: Exception) {
            e.printStackTrace()
            _downloadProgress.value = UpdateDownloadProgress()
            openInBrowser(context, downloadUrl)
        }
    }

    fun checkPendingInstall(context: Context) {
        val file = pendingInstallFile
        if (file != null && file.exists()) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) {
                promptInstallApk(context, file)
            }
        }
    }

    fun promptInstallApk(context: Context, file: File) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    pendingInstallFile = file
                    Toast.makeText(context, "Por favor, autoriza la instalación de fuentes desconocidas para Xuper", Toast.LENGTH_LONG).show()
                    val permissionIntent = Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:${context.packageName}".toUri()
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(permissionIntent)
                    return
                }
            }

            pendingInstallFile = null
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
            openInBrowser(context, file.absolutePath)
        }
    }

    fun openInBrowser(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "No se pudo abrir el navegador", Toast.LENGTH_SHORT).show()
        }
    }
}
