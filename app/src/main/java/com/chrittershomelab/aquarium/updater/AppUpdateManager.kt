package com.chrittershomelab.aquarium.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.chrittershomelab.aquarium.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class AppUpdateManager(
    context: Context,
    baseOkHttpClient: OkHttpClient,
    val preferences: AppUpdatePreferences
) {
    private val appContext: Context = context.applicationContext
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val apiClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val downloadClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private var downloadJob: Job? = null
    private var activeCall: okhttp3.Call? = null

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val _whatsNewDialog = MutableStateFlow<WhatsNewDialogState?>(null)
    val whatsNewDialog: StateFlow<WhatsNewDialogState?> = _whatsNewDialog.asStateFlow()

    private val isCheckInFlight = AtomicBoolean(false)

    @Volatile
    private var isCheckingWhatsNew = false

    init {
        cleanupStalePartFiles()
    }

    private fun buildInitialState(): AppUpdateUiState {
        preferences.clearPendingUpdateIfInstalled(BuildConfig.VERSION_NAME)
        val latest = preferences.getLatestRelease()
        val isAvailable = preferences.isUpdateAvailable() &&
            latest != null &&
            AppUpdateParser.isNewerVersion(latest.tagName, BuildConfig.VERSION_NAME)
        return AppUpdateUiState(
            currentVersionName = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE,
            autoCheckEnabled = preferences.isAutoCheckEnabled(),
            includePrereleases = preferences.isIncludePrereleases(),
            lastCheckedMillis = preferences.getLastCheckedMillis(),
            latestRelease = latest,
            isUpdateAvailable = isAvailable,
            dismissedTag = preferences.getDismissedTag(),
            errorMessage = if (isAvailable && latest.apkDownloadUrl.isNullOrBlank()) {
                latest.assetSelectionError
            } else {
                null
            }
        )
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        preferences.setAutoCheckEnabled(enabled)
        _uiState.update { it.copy(autoCheckEnabled = enabled) }
    }

    fun setIncludePrereleases(enabled: Boolean) {
        preferences.setIncludePrereleases(enabled)
        _uiState.update { it.copy(includePrereleases = enabled) }
    }

    fun dismissBannerForCurrentVersion() {
        val tag = _uiState.value.latestRelease?.tagName ?: return
        preferences.setDismissedTag(tag)
        _uiState.update { it.copy(dismissedTag = tag) }
    }

    fun clearTransientMessages() {
        _uiState.update { state ->
            val nextPhase = if (state.downloadPhase is UpdateDownloadPhase.Error) {
                UpdateDownloadPhase.Idle
            } else {
                state.downloadPhase
            }
            state.copy(
                statusMessage = null,
                errorMessage = null,
                downloadPhase = nextPhase
            )
        }
    }

    suspend fun checkForUpdates(userInitiated: Boolean): Result<GitHubReleaseInfo?> {
        if (!isCheckInFlight.compareAndSet(false, true)) {
            return Result.success(_uiState.value.latestRelease)
        }

        if (userInitiated) {
            _uiState.update {
                it.copy(
                    isChecking = true,
                    statusMessage = null,
                    errorMessage = null
                )
            }
        }

        return withContext(Dispatchers.IO) {
            try {
                val includePrereleases = preferences.isIncludePrereleases()
                val release = fetchNewestRelease(includePrereleases)
                    ?: throw IOException("No published GitHub release was found yet.")

                val now = System.currentTimeMillis()
                val updateAvailable = AppUpdateParser.isNewerVersion(
                    candidateTag = release.tagName,
                    currentVersionName = BuildConfig.VERSION_NAME
                )

                preferences.saveCheckResult(
                    checkedAtMillis = now,
                    release = release,
                    updateAvailable = updateAvailable
                )

                // Clear dismissed tag only if a strictly newer release was published
                val existingDismissed = preferences.getDismissedTag()
                val dismissedTag = if (existingDismissed != null && existingDismissed != release.tagName) {
                    preferences.setDismissedTag(null)
                    null
                } else {
                    existingDismissed
                }

                val assetError = if (updateAvailable && release.apkDownloadUrl.isNullOrBlank()) {
                    release.assetSelectionError
                        ?: "Release ${release.tagName} does not include a signed release APK."
                } else {
                    null
                }

                val message = when {
                    !updateAvailable -> "You're up to date (v${BuildConfig.VERSION_NAME})."
                    assetError != null -> "Update ${release.tagName} found, but cannot install automatically."
                    release.isPrerelease -> "Pre-release available: ${release.tagName}"
                    else -> "Update available: ${release.tagName}"
                }

                _uiState.update {
                    it.copy(
                        isChecking = false,
                        lastCheckedMillis = now,
                        latestRelease = release,
                        isUpdateAvailable = updateAvailable,
                        dismissedTag = dismissedTag,
                        statusMessage = if (userInitiated) message else it.statusMessage,
                        errorMessage = if (userInitiated) assetError else it.errorMessage
                    )
                }

                Result.success(if (updateAvailable) release else null)
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isChecking = false) }
                throw ce
            } catch (e: Exception) {
                if (userInitiated) {
                    val err = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Failed to check for updates. Check your internet connection."
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            errorMessage = err
                        )
                    }
                } else {
                    _uiState.update { it.copy(isChecking = false) }
                }
                Result.failure(e)
            } finally {
                isCheckInFlight.set(false)
            }
        }
    }

    private fun fetchNewestRelease(includePrereleases: Boolean): GitHubReleaseInfo? {
        // 1. Primary: /releases?per_page=100 (supports pre-releases and populates full history cache)
        val listResult = runCatching {
            val response = executeGitHubGetWithLink(AppUpdateParser.RELEASES_LIST_API_URL)
            // Cache the parsed history from the first page (or fetch remaining pages if paginated)
            val firstPageHistory = AppUpdateParser.parseAllReleasesJson(response.body).getOrNull()
            if (!firstPageHistory.isNullOrEmpty()) {
                val nextUrl = AppUpdateParser.parseNextPageUrl(response.linkHeader)
                if (nextUrl == null) {
                    preferences.saveCachedReleaseHistory(firstPageHistory)
                } else {
                    val combined = fetchRemainingHistoryPages(firstPageHistory, nextUrl)
                    preferences.saveCachedReleaseHistory(combined)
                }
            }
            AppUpdateParser.parseReleasesListJson(response.body, includePrereleases).getOrThrow()
        }
        val fromList = listResult.getOrNull()
        if (fromList != null) return fromList

        // If /releases failed with rate-limit, propagate immediately rather than making a second call
        val listError = listResult.exceptionOrNull()
        if (listError is GitHubHttpException && (listError.statusCode == 403 || listError.statusCode == 429)) {
            throw listError
        }

        // 2. Fallback: /releases/latest
        val latestBody = executeGitHubGet(AppUpdateParser.LATEST_RELEASE_API_URL)
        val latest = AppUpdateParser.parseLatestReleaseJson(latestBody).getOrThrow()
        return if (latest.isDraft) null else latest
    }

    private data class GitHubGetResponse(
        val body: String,
        val linkHeader: String?
    )

    private fun executeGitHubGet(url: String): String =
        executeGitHubGetWithLink(url).body

    private fun executeGitHubGetWithLink(url: String): GitHubGetResponse {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AquaTrack-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        var linkHeader: String? = null
        val bodyText = apiClient.newCall(request).execute().use { response ->
            linkHeader = response.header("Link")
            when {
                response.code == 403 || response.code == 429 -> {
                    throw GitHubHttpException(
                        response.code,
                        "GitHub rate limit reached (HTTP ${response.code}). Please try again later."
                    )
                }
                response.code == 404 -> {
                    throw GitHubHttpException(
                        response.code,
                        "No published GitHub release was found yet."
                    )
                }
                !response.isSuccessful -> {
                    throw GitHubHttpException(
                        response.code,
                        "Unable to check for updates (HTTP ${response.code})."
                    )
                }
                else -> response.body?.string().orEmpty()
            }
        }
        if (bodyText.isBlank()) {
            throw IOException("Empty response from GitHub Releases.")
        }
        return GitHubGetResponse(body = bodyText, linkHeader = linkHeader)
    }

    private fun fetchRemainingHistoryPages(
        initialEntries: List<ReleaseHistoryEntry>,
        firstNextUrl: String
    ): List<ReleaseHistoryEntry> {
        val accumulated = initialEntries.toMutableList()
        var nextUrl: String? = firstNextUrl
        var pageCount = 1
        while (nextUrl != null && pageCount < MAX_RELEASE_HISTORY_PAGES) {
            val response = runCatching { executeGitHubGetWithLink(nextUrl) }.getOrNull()
                ?: break
            val pageEntries = AppUpdateParser.parseAllReleasesJson(response.body).getOrNull()
                .orEmpty()
            if (pageEntries.isEmpty()) break
            accumulated.addAll(pageEntries)
            nextUrl = AppUpdateParser.parseNextPageUrl(response.linkHeader)
            pageCount++
        }
        return AppUpdateParser.sortAndDeduplicateHistory(accumulated)
    }

    /**
     * Fetches the full published release history from GitHub Releases (paginating if
     * more than 100 releases exist), sorts newest-to-oldest, and caches the result locally.
     */
    private fun fetchAllReleasesHistory(): List<ReleaseHistoryEntry> {
        val firstResponse = executeGitHubGetWithLink(AppUpdateParser.RELEASES_LIST_API_URL)
        val firstPage = AppUpdateParser.parseAllReleasesJson(firstResponse.body).getOrThrow()
        val nextUrl = AppUpdateParser.parseNextPageUrl(firstResponse.linkHeader)
        val fullHistory = if (nextUrl != null) {
            fetchRemainingHistoryPages(firstPage, nextUrl)
        } else {
            firstPage
        }
        if (fullHistory.isNotEmpty()) {
            preferences.saveCachedReleaseHistory(fullHistory)
        }
        return fullHistory
    }

    private class GitHubHttpException(val statusCode: Int, message: String) : IOException(message)

    fun startCheckForUpdates(userInitiated: Boolean) {
        managerScope.launch {
            checkForUpdates(userInitiated)
        }
    }

    /**
     * Checks GitHub Releases once on the first launch after an app update and populates
     * [whatsNewDialog] with the full release history, highlighting every release newer
     * than the user's previously seen version.
     *
     * Never runs in debug builds and makes no network request once the installed
     * version code has already been acknowledged.
     */
    suspend fun checkForWhatsNewAfterUpdate() {
        if (BuildConfig.DEBUG) return

        val currentVersionCode = BuildConfig.VERSION_CODE
        val lastSeenVersionCode = preferences.getLastSeenVersionCode()
        if (currentVersionCode <= lastSeenVersionCode) return
        if (isCheckingWhatsNew || _whatsNewDialog.value != null) return

        isCheckingWhatsNew = true
        try {
            val releases = withContext(Dispatchers.IO) {
                fetchAllReleasesHistory()
            }
            if (releases.isEmpty()) return

            val previousVersionName = preferences.getLastSeenVersionName()
            _whatsNewDialog.value = buildChangelogDialogState(
                mode = ChangelogDialogMode.POST_UPDATE,
                releases = releases,
                previousVersionName = previousVersionName,
                isRefreshing = false,
                errorMessage = null
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Stay silent offline or on API errors; leave lastSeenVersion unchanged
            // so the notes can be fetched on a later launch when connectivity returns.
        } finally {
            isCheckingWhatsNew = false
        }
    }

    fun dismissWhatsNew() {
        val current = _whatsNewDialog.value
        if (current?.mode == ChangelogDialogMode.POST_UPDATE) {
            preferences.saveLastSeenVersion(
                versionCode = BuildConfig.VERSION_CODE,
                versionName = BuildConfig.VERSION_NAME
            )
        }
        _whatsNewDialog.value = null
    }

    /**
     * Opens the full release history changelog dialog on demand from Settings.
     * Shows cached history immediately for instant offline access, then refreshes
     * from GitHub Releases in the background.
     */
    fun openChangelog() {
        if (_whatsNewDialog.value != null) return
        val cached = preferences.getCachedReleaseHistory()
        _whatsNewDialog.value = buildChangelogDialogState(
            mode = ChangelogDialogMode.SETTINGS,
            releases = cached,
            previousVersionName = null,
            isRefreshing = true,
            errorMessage = null
        )
        refreshChangelog()
    }

    /**
     * Manually refreshes the full release history from GitHub Releases and updates
     * both the local cache and the currently visible changelog dialog.
     */
    fun refreshChangelog() {
        if (isCheckingWhatsNew) return
        if (_whatsNewDialog.value == null) return
        _whatsNewDialog.update { state ->
            state?.copy(isRefreshing = true, errorMessage = null)
        }
        managerScope.launch {
            isCheckingWhatsNew = true
            try {
                val releases = fetchAllReleasesHistory()
                _whatsNewDialog.update { existing ->
                    if (existing == null) return@update null
                    if (releases.isNotEmpty()) {
                        buildChangelogDialogState(
                            mode = existing.mode,
                            releases = releases,
                            previousVersionName = existing.previousVersionName,
                            isRefreshing = false,
                            errorMessage = null
                        )
                    } else {
                        existing.copy(
                            isRefreshing = false,
                            errorMessage = if (existing.hasReleases) {
                                "No newer releases found."
                            } else {
                                "No published release notes were found."
                            }
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _whatsNewDialog.update { existing ->
                    if (existing == null) return@update null
                    val message = if (existing.hasReleases) {
                        "Couldn't refresh right now. Showing cached release history."
                    } else {
                        e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Unable to load release notes. Check your internet connection and try again."
                    }
                    existing.copy(
                        isRefreshing = false,
                        errorMessage = message
                    )
                }
            } finally {
                isCheckingWhatsNew = false
            }
        }
    }

    private fun buildChangelogDialogState(
        mode: ChangelogDialogMode,
        releases: List<ReleaseHistoryEntry>,
        previousVersionName: String?,
        isRefreshing: Boolean,
        errorMessage: String?
    ): WhatsNewDialogState {
        val sorted = AppUpdateParser.sortAndDeduplicateHistory(releases)
        if (sorted.isEmpty()) {
            return WhatsNewDialogState(
                mode = mode,
                currentVersionName = BuildConfig.VERSION_NAME,
                previousVersionName = previousVersionName,
                newReleases = emptyList(),
                previousReleases = emptyList(),
                isRefreshing = isRefreshing,
                errorMessage = errorMessage
            )
        }

        return when (mode) {
            ChangelogDialogMode.POST_UPDATE -> {
                val newEntries: List<ReleaseHistoryEntry>
                val olderEntries: List<ReleaseHistoryEntry>

                if (!previousVersionName.isNullOrBlank()) {
                    val split = sorted.partition { entry ->
                        AppUpdateParser.compareVersions(entry.tagName, previousVersionName) > 0
                    }
                    if (split.first.isNotEmpty()) {
                        newEntries = split.first
                        olderEntries = split.second
                    } else {
                        val currentIdx = sorted.indexOfFirst {
                            AppUpdateParser.compareVersions(it.tagName, BuildConfig.VERSION_NAME) == 0
                        }.takeIf { it >= 0 } ?: 0
                        newEntries = listOf(sorted[currentIdx])
                        olderEntries = sorted.filterIndexed { index, _ -> index != currentIdx }
                    }
                } else {
                    // Fresh install or upgrade from a version before versionName tracking:
                    // highlight only the current (or newest) release.
                    val currentIdx = sorted.indexOfFirst {
                        AppUpdateParser.compareVersions(it.tagName, BuildConfig.VERSION_NAME) == 0
                    }.takeIf { it >= 0 } ?: 0
                    newEntries = listOf(sorted[currentIdx])
                    olderEntries = sorted.filterIndexed { index, _ -> index != currentIdx }
                }

                WhatsNewDialogState(
                    mode = mode,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    previousVersionName = previousVersionName,
                    newReleases = newEntries.map { entry ->
                        ChangelogReleaseItem(
                            tagName = entry.tagName,
                            title = entry.title,
                            publishedAt = entry.publishedAt,
                            blocks = ChangelogSanitizer.sanitizeToBlocks(entry.body),
                            isNew = true,
                            isPrerelease = entry.isPrerelease,
                            defaultExpanded = true
                        )
                    },
                    previousReleases = olderEntries.map { entry ->
                        ChangelogReleaseItem(
                            tagName = entry.tagName,
                            title = entry.title,
                            publishedAt = entry.publishedAt,
                            blocks = ChangelogSanitizer.sanitizeToBlocks(entry.body),
                            isNew = false,
                            isPrerelease = entry.isPrerelease,
                            defaultExpanded = false
                        )
                    },
                    isRefreshing = isRefreshing,
                    errorMessage = errorMessage
                )
            }

            ChangelogDialogMode.SETTINGS -> {
                WhatsNewDialogState(
                    mode = mode,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    previousVersionName = null,
                    newReleases = emptyList(),
                    previousReleases = sorted.mapIndexed { index, entry ->
                        ChangelogReleaseItem(
                            tagName = entry.tagName,
                            title = entry.title,
                            publishedAt = entry.publishedAt,
                            blocks = ChangelogSanitizer.sanitizeToBlocks(entry.body),
                            isNew = false,
                            isPrerelease = entry.isPrerelease,
                            defaultExpanded = index == 0
                        )
                    },
                    isRefreshing = isRefreshing,
                    errorMessage = errorMessage
                )
            }
        }
    }

    fun startDownloadAndInstall(release: GitHubReleaseInfo? = _uiState.value.latestRelease) {
        val target = release ?: return
        val downloadUrl = target.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            val msg = target.assetSelectionError
                ?: "Release ${target.tagName} does not contain a signed release APK asset."
            _uiState.update {
                it.copy(
                    errorMessage = msg,
                    downloadPhase = UpdateDownloadPhase.Error(msg)
                )
            }
            return
        }

        val currentPhase = _uiState.value.downloadPhase
        if (currentPhase is UpdateDownloadPhase.Downloading || currentPhase is UpdateDownloadPhase.Verifying) {
            return
        }

        // If already downloaded & waiting for install permission, resume directly
        if (currentPhase is UpdateDownloadPhase.NeedsInstallPermission) {
            val existing = File(currentPhase.apkPath)
            if (existing.exists() && existing.length() > 0L) {
                proceedToInstall(existing, target.tagName)
                return
            }
        }

        downloadJob?.cancel()
        downloadJob = managerScope.launch {
            val updatesDir = getUpdatesDir()
            val safeName = sanitizeFileName(target.apkAssetName ?: "AquaTrack-${target.tagName}.apk")
            val finalFile = File(updatesDir, safeName)
            val partFile = File(updatesDir, "$safeName.part")

            _uiState.update {
                it.copy(
                    errorMessage = null,
                    statusMessage = "Downloading ${target.tagName}…",
                    downloadPhase = UpdateDownloadPhase.Downloading(
                        progress = if (target.apkSizeBytes > 0L) 0f else null,
                        bytesDownloaded = 0L,
                        totalBytes = target.apkSizeBytes
                    )
                )
            }

            try {
                if (partFile.exists()) partFile.delete()

                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "AquaTrack-Android/${BuildConfig.VERSION_NAME}")
                    .get()
                    .build()

                val call = downloadClient.newCall(request)
                activeCall = call

                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Download failed (HTTP ${response.code}).")
                    }
                    val body = response.body ?: throw IOException("Download response body was empty.")
                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: target.apkSizeBytes

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var bytesReadTotal = 0L
                            var lastEmitMillis = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                bytesReadTotal += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitMillis >= 80L || (totalBytes > 0L && bytesReadTotal >= totalBytes)) {
                                    lastEmitMillis = now
                                    val progress = if (totalBytes > 0L) {
                                        (bytesReadTotal.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        null
                                    }
                                    _uiState.update {
                                        it.copy(
                                            downloadPhase = UpdateDownloadPhase.Downloading(
                                                progress = progress,
                                                bytesDownloaded = bytesReadTotal,
                                                totalBytes = totalBytes
                                            )
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                }

                activeCall = null

                // Verify SHA-256 digest when available
                val expectedSha = target.sha256Digest?.lowercase()
                if (!expectedSha.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            statusMessage = "Verifying APK checksum…",
                            downloadPhase = UpdateDownloadPhase.Verifying
                        )
                    }
                    val actualSha = computeSha256(partFile)
                    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                        partFile.delete()
                        throw IOException("SHA-256 checksum verification failed. The downloaded file was discarded.")
                    }
                }

                // Clean older APKs in updates dir before renaming
                updatesDir.listFiles()?.forEach { file ->
                    if (file.absolutePath != partFile.absolutePath && file.extension.equals("apk", ignoreCase = true)) {
                        file.delete()
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                withContext(Dispatchers.Main) {
                    proceedToInstall(finalFile, target.tagName)
                }
            } catch (_: CancellationException) {
                activeCall = null
                partFile.delete()
                _uiState.update {
                    it.copy(
                        statusMessage = "Download cancelled.",
                        downloadPhase = UpdateDownloadPhase.Idle
                    )
                }
            } catch (e: Exception) {
                activeCall = null
                partFile.delete()
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Failed to download update APK."
                _uiState.update {
                    it.copy(
                        statusMessage = null,
                        errorMessage = msg,
                        downloadPhase = UpdateDownloadPhase.Error(msg)
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        activeCall?.cancel()
        activeCall = null
        downloadJob?.cancel()
        downloadJob = null
        _uiState.update {
            it.copy(
                statusMessage = "Download cancelled.",
                downloadPhase = UpdateDownloadPhase.Idle
            )
        }
    }

    private fun proceedToInstall(apkFile: File, tagName: String) {
        if (!apkFile.exists()) {
            val msg = "Downloaded APK file is no longer available."
            _uiState.update {
                it.copy(errorMessage = msg, downloadPhase = UpdateDownloadPhase.Error(msg))
            }
            return
        }

        // Check signing certificate match before invoking PackageInstaller so users switching
        // from a debug build to a signed release get clear backup + uninstall guidance.
        if (isSigningCertificateMismatch(apkFile)) {
            val msg = "Signing mismatch detected (e.g., switching from a debug build to a signed release). " +
                "Back up your tanks in Settings first, then uninstall AquaTrack once and install $tagName " +
                "manually. Future in-place release updates will work automatically."
            _uiState.update {
                it.copy(
                    statusMessage = null,
                    errorMessage = msg,
                    downloadPhase = UpdateDownloadPhase.Error(msg)
                )
            }
            return
        }

        if (!appContext.packageManager.canRequestPackageInstalls()) {
            _uiState.update {
                it.copy(
                    statusMessage = "Allow \"Install unknown apps\" for AquaTrack to install $tagName.",
                    errorMessage = null,
                    downloadPhase = UpdateDownloadPhase.NeedsInstallPermission(
                        apkPath = apkFile.absolutePath,
                        tagName = tagName
                    )
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                statusMessage = "Opening installer for $tagName…",
                errorMessage = null,
                downloadPhase = UpdateDownloadPhase.ReadyToInstall(
                    apkPath = apkFile.absolutePath,
                    tagName = tagName
                )
            )
        }

        launchSystemInstaller(apkFile)
    }

    private fun isSigningCertificateMismatch(apkFile: File): Boolean {
        return runCatching {
            val pm = appContext.packageManager
            val archiveInfo = pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES
            ) ?: return false

            // Only compare signatures if the downloaded APK targets the same package name
            if (archiveInfo.packageName != appContext.packageName) return false

            val installedInfo = pm.getPackageInfo(
                appContext.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )

            val apkSigners: Set<String> = extractSignerDigests(archiveInfo.signingInfo?.apkContentsSigners)
            val installedSigners: Set<String> = extractSignerDigests(installedInfo.signingInfo?.apkContentsSigners)

            apkSigners.isNotEmpty() && installedSigners.isNotEmpty() && apkSigners != installedSigners
        }.getOrDefault(false)
    }

    private fun extractSignerDigests(signatures: Array<out Signature>?): Set<String> {
        if (signatures.isNullOrEmpty()) return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun resumePendingInstallIfAllowed() {
        val phase = _uiState.value.downloadPhase
        val apkPath: String
        val tagName: String
        when (phase) {
            is UpdateDownloadPhase.NeedsInstallPermission -> {
                apkPath = phase.apkPath
                tagName = phase.tagName
            }
            is UpdateDownloadPhase.ReadyToInstall -> return
            else -> return
        }

        if (appContext.packageManager.canRequestPackageInstalls()) {
            val file = File(apkPath)
            if (file.exists()) {
                proceedToInstall(file, tagName)
            } else {
                _uiState.update {
                    it.copy(downloadPhase = UpdateDownloadPhase.Idle)
                }
            }
        }
    }

    fun buildManageUnknownSourcesIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${appContext.packageName}")
        }
    }

    fun launchSystemInstaller(apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure { error ->
            val raw = error.localizedMessage.orEmpty()
            val msg = if (
                raw.contains("signature", ignoreCase = true) ||
                raw.contains("INCOMPATIBLE", ignoreCase = true)
            ) {
                "Signing mismatch detected. Back up your tanks first, uninstall AquaTrack once, and install the release APK manually so future in-place updates work."
            } else {
                raw.takeIf { it.isNotBlank() } ?: "Could not launch the Android package installer."
            }
            _uiState.update {
                it.copy(errorMessage = msg, downloadPhase = UpdateDownloadPhase.Error(msg))
            }
        }.isSuccess
    }

    fun openReleasesPage() {
        val url = _uiState.value.latestRelease?.htmlUrl ?: AppUpdateParser.RELEASES_PAGE_URL
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    private fun getUpdatesDir(): File {
        return File(appContext.cacheDir, UPDATES_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    private fun cleanupStalePartFiles() {
        managerScope.launch {
            val dir = File(appContext.cacheDir, UPDATES_DIR_NAME)
            if (!dir.exists()) return@launch
            dir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".part", ignoreCase = true)) {
                    file.delete()
                }
            }
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val UPDATES_DIR_NAME = "updates"
        private const val MAX_RELEASE_HISTORY_PAGES = 20
    }
}
