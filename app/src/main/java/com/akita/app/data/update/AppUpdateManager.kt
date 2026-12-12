package com.akita.app.data.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.akita.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

internal data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, AppVersion::major, AppVersion::minor, AppVersion::patch)

    companion object {
        fun parse(raw: String): AppVersion? {
            val match = VERSION_PATTERN.matchEntire(raw.trim()) ?: return null
            return AppVersion(
                major = match.groupValues[1].toIntOrNull() ?: return null,
                minor = match.groupValues[2].toIntOrNull() ?: return null,
                patch = match.groupValues[3].takeIf(String::isNotEmpty)?.toIntOrNull() ?: 0,
            )
        }

        private val VERSION_PATTERN = Regex("""v?(\d+)\.(\d+)(?:\.(\d+))?(?:[-+].*)?""")
    }
}

internal fun releaseVersionLabel(name: String, tag: String): String =
    RELEASE_VERSION_PATTERN.find(name)?.value?.removePrefix("v") ?: tag.removePrefix("v")

private val RELEASE_VERSION_PATTERN =
    Regex("""v?\d+\.\d+(?:\.\d+)?(?:[-+][A-Za-z0-9.-]+)?""")

data class AppUpdateInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String,
)

data class AppUpdateState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val available: AppUpdateInfo? = null,
    val downloadedApk: File? = null,
    val message: String? = null,
    val error: String? = null,
)

@Singleton
class AppUpdateManager @Inject constructor(
    private val client: OkHttpClient,
    @ApplicationContext
    private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val checkMutex = Mutex()
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(AppUpdateState())
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()
    private var awaitingInstallPermission = false

    suspend fun checkForUpdate(force: Boolean = false) = checkMutex.withLock {
        val now = System.currentTimeMillis()
        val lastCheck = preferences.getLong(KEY_LAST_CHECK, 0L)
        if (!force && now - lastCheck < CHECK_INTERVAL_MS) return@withLock

        _state.update {
            it.copy(
                isChecking = true,
                available = null,
                downloadedApk = null,
                error = null,
                message = null,
            )
        }
        try {
            val release = withContext(Dispatchers.IO) { fetchLatestRelease() }
            preferences.edit().putLong(KEY_LAST_CHECK, now).apply()

            val versionLabel = releaseVersionLabel(release.name, release.tagName)
            val latestVersion = AppVersion.parse(versionLabel)
                ?: throw IOException("The latest release has an invalid version tag.")
            val currentVersion = AppVersion.parse(BuildConfig.VERSION_NAME)
                ?: throw IOException("This app has an invalid version.")
            if (latestVersion <= currentVersion) {
                _state.update {
                    it.copy(
                        isChecking = false,
                        available = null,
                        downloadedApk = null,
                        message = "Akitafy is up to date.",
                    )
                }
                return@withLock
            }

            val apk = release.assets.firstOrNull { it.name == PRIMARY_APK_ASSET_NAME }
                ?: release.assets.firstOrNull { it.name == LEGACY_APK_ASSET_NAME }
                ?: throw IOException("The latest release does not contain an installable APK.")
            _state.update {
                it.copy(
                    isChecking = false,
                    available = AppUpdateInfo(versionLabel, release.tagName, release.body, apk.downloadUrl),
                    downloadedApk = null,
                    message = "Update $versionLabel is available.",
                )
            }
        } catch (cancelled: CancellationException) {
            _state.update { it.copy(isChecking = false) }
            throw cancelled
        } catch (error: Exception) {
            _state.update {
                it.copy(
                    isChecking = false,
                    error = error.message ?: "Could not check for updates.",
                )
            }
        }
    }

    suspend fun checkAndInstallLatest(activity: Activity, force: Boolean = false) {
        checkForUpdate(force)
        if (_state.value.available != null && !_state.value.isDownloading) {
            downloadAndInstall(activity)
        }
    }

    suspend fun downloadAndInstall(activity: Activity) {
        val info = _state.value.available ?: return
        if (_state.value.isDownloading) return
        _state.update { it.copy(isDownloading = true, error = null, message = null) }
        try {
            val apk = _state.value.downloadedApk?.takeIf(File::isFile) ?: withContext(Dispatchers.IO) {
                downloadApk(info)
            }
            withContext(Dispatchers.IO) { validateApk(apk) }
            _state.update { it.copy(isDownloading = false, downloadedApk = apk) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !activity.packageManager.canRequestPackageInstalls()
            ) {
                _state.update {
                    it.copy(message = "Allow Akitafy to install updates, then return to Akitafy.")
                }
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}"),
                    ),
                )
                awaitingInstallPermission = true
                return
            }

            launchInstaller(activity, apk)
        } catch (cancelled: CancellationException) {
            _state.update { it.copy(isDownloading = false) }
            throw cancelled
        } catch (error: Exception) {
            _state.update {
                it.copy(
                    isDownloading = false,
                    error = error.message ?: "Could not prepare the update.",
                )
            }
        }
    }

    fun resumeInstallIfPermitted(activity: Activity) {
        if (!awaitingInstallPermission) return
        awaitingInstallPermission = false
        val apk = _state.value.downloadedApk?.takeIf(File::isFile) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) {
            _state.update {
                it.copy(message = "Install permission wasn't enabled. Tap Install update to try again.")
            }
            return
        }
        try {
            launchInstaller(activity, apk)
        } catch (error: Exception) {
            _state.update {
                it.copy(error = error.message ?: "Could not open the package installer.")
            }
        }
    }

    private fun launchInstaller(activity: Activity, apk: File) {
        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apk,
        )
        val installerIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(installerIntent)
    }

    fun dismissUpdate() {
        _state.update { it.copy(available = null, downloadedApk = null, error = null, message = null) }
    }

    private fun fetchLatestRelease(): GitHubRelease {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Akitafy-Android")
            .get()
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub update check failed (${response.code}).")
            val body = response.body?.string() ?: throw IOException("GitHub returned an empty update response.")
            json.decodeFromString<GitHubRelease>(body)
        }
    }

    private fun downloadApk(info: AppUpdateInfo): File {
        val url = Uri.parse(info.apkUrl)
        if (url.scheme != "https" || url.host != "github.com") {
            throw IOException("The update URL is not a trusted GitHub release URL.")
        }

        val request = Request.Builder()
            .url(info.apkUrl)
            .header("User-Agent", "Akitafy-Android")
            .get()
            .build()
        val directory = File(context.cacheDir, UPDATE_DIRECTORY)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the update cache directory.")
        }
        val safeTag = info.tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destination = File(directory, "akita-$safeTag.apk")

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("APK download failed (${response.code}).")
            val body = response.body ?: throw IOException("GitHub returned an empty APK.")
            if (body.contentLength() > MAX_APK_BYTES) throw IOException("The update APK is unexpectedly large.")
            body.byteStream().use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var totalBytes = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > MAX_APK_BYTES) throw IOException("The update APK is unexpectedly large.")
                        output.write(buffer, 0, read)
                    }
                }
            }
        }
        return destination
    }

    private fun validateApk(apk: File) {
        val packageManager = context.packageManager
        val signatureFlags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive = packageManager.getPackageArchiveInfo(apk.absolutePath, signatureFlags)
            ?: throw IOException("The downloaded file is not a valid APK.")
        if (archive.packageName != context.packageName) {
            throw IOException("The update APK belongs to a different Akitafy package.")
        }

        val installed = packageManager.getPackageInfoCompat(context.packageName, signatureFlags)
        if (archive.longVersionCodeCompat() <= installed.longVersionCodeCompat()) {
            throw IOException("The downloaded APK is not newer than the installed app.")
        }
        if (archive.signerNames() != installed.signerNames()) {
            throw IOException("The update was signed with a different key and cannot replace this app.")
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageManager.getPackageInfoCompat(packageName: String, flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) {
            getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            getPackageInfo(packageName, flags)
        }

    @Suppress("DEPRECATION")
    private fun PackageInfo.longVersionCodeCompat(): Long =
        if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun PackageInfo.signerNames(): Set<String> =
        if (Build.VERSION.SDK_INT >= 28) {
            signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()
        } else {
            signatures.orEmpty().map { it.toCharsString() }.toSet()
        }

    @Serializable
    private data class GitHubRelease(
        @SerialName("tag_name") val tagName: String,
        val name: String = "",
        val body: String = "",
        val assets: List<GitHubAsset> = emptyList(),
    )

    @Serializable
    private data class GitHubAsset(
        val name: String,
        @SerialName("browser_download_url") val downloadUrl: String,
    )

    private companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/partogii/akitafy/releases/latest"
        const val PRIMARY_APK_ASSET_NAME = "akitafy.apk"
        const val LEGACY_APK_ASSET_NAME = "app-debug.apk"
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        const val UPDATE_DIRECTORY = "updates"
        const val PREFERENCES_NAME = "akita_update_check"
        const val KEY_LAST_CHECK = "last_check_at"
        const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
        const val MAX_APK_BYTES = 100L * 1024L * 1024L
    }
}
