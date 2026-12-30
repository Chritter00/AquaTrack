package com.chrittershomelab.aquarium.updater

import kotlinx.serialization.Serializable

/**
 * Parsed version supporting standard semver and pre-release tags such as
 * "v0.4-alpha", "0.4.1", "v1.0.0-beta.2", "v0.5-rc1".
 */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null
) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int {
        val majorCmp = major.compareTo(other.major)
        if (majorCmp != 0) return majorCmp

        val minorCmp = minor.compareTo(other.minor)
        if (minorCmp != 0) return minorCmp

        val patchCmp = patch.compareTo(other.patch)
        if (patchCmp != 0) return patchCmp

        // Stable release > any pre-release with the same major.minor.patch
        if (preRelease == null && other.preRelease == null) return 0
        if (preRelease == null) return 1
        if (other.preRelease == null) return -1

        val thisParts = preRelease.lowercase().split('.', '-', '_')
        val otherParts = other.preRelease.lowercase().split('.', '-', '_')
        val maxLen = maxOf(thisParts.size, otherParts.size)
        for (i in 0 until maxLen) {
            val a = thisParts.getOrNull(i) ?: return -1
            val b = otherParts.getOrNull(i) ?: return 1
            val aNum = a.toIntOrNull()
            val bNum = b.toIntOrNull()
            val cmp = when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1
                bNum != null -> 1
                else -> a.compareTo(b)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val body: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val isDraft: Boolean,
    val apkAssetName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val sha256Digest: String?,
    val assetSelectionError: String? = null,
    val publishedAt: String? = null
)

/**
 * Serializable summary of a published GitHub release cached locally for
 * instant, offline-capable changelog rendering across the full release history.
 */
@Serializable
data class ReleaseHistoryEntry(
    val tagName: String,
    val title: String,
    val publishedAt: String? = null,
    val body: String = "",
    val isPrerelease: Boolean = false
)

sealed interface UpdateDownloadPhase {
    data object Idle : UpdateDownloadPhase

    data class Downloading(
        val progress: Float?,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : UpdateDownloadPhase

    data object Verifying : UpdateDownloadPhase

    data class ReadyToInstall(
        val apkPath: String,
        val tagName: String
    ) : UpdateDownloadPhase

    data class NeedsInstallPermission(
        val apkPath: String,
        val tagName: String
    ) : UpdateDownloadPhase

    data class Error(
        val message: String
    ) : UpdateDownloadPhase
}

data class AppUpdateUiState(
    val currentVersionName: String,
    val currentVersionCode: Int,
    val autoCheckEnabled: Boolean = true,
    val includePrereleases: Boolean = true,
    val lastCheckedMillis: Long = 0L,
    val latestRelease: GitHubReleaseInfo? = null,
    val isUpdateAvailable: Boolean = false,
    val dismissedTag: String? = null,
    val isChecking: Boolean = false,
    val downloadPhase: UpdateDownloadPhase = UpdateDownloadPhase.Idle,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val shouldShowBanner: Boolean
        get() {
            val activeDownload = downloadPhase is UpdateDownloadPhase.Downloading ||
                downloadPhase is UpdateDownloadPhase.Verifying ||
                downloadPhase is UpdateDownloadPhase.NeedsInstallPermission
            if (activeDownload) return true
            val release = latestRelease ?: return false
            return isUpdateAvailable && release.tagName != dismissedTag
        }

    val isDownloadingOrVerifying: Boolean
        get() = downloadPhase is UpdateDownloadPhase.Downloading ||
            downloadPhase is UpdateDownloadPhase.Verifying
}

data class ChangelogTextSegment(
    val text: String,
    val isBold: Boolean
)

sealed interface ChangelogBlock {
    data class Heading(val text: String) : ChangelogBlock
    data class Bullet(
        val text: String,
        val segments: List<ChangelogTextSegment> = emptyList()
    ) : ChangelogBlock
    data class Paragraph(val text: String) : ChangelogBlock
}

enum class ChangelogDialogMode {
    POST_UPDATE,
    SETTINGS
}

data class ChangelogReleaseItem(
    val tagName: String,
    val title: String,
    val publishedAt: String? = null,
    val blocks: List<ChangelogBlock>,
    val isNew: Boolean = false,
    val isPrerelease: Boolean = false,
    val defaultExpanded: Boolean = false
)

data class WhatsNewDialogState(
    val mode: ChangelogDialogMode = ChangelogDialogMode.POST_UPDATE,
    val currentVersionName: String,
    val previousVersionName: String? = null,
    val newReleases: List<ChangelogReleaseItem> = emptyList(),
    val previousReleases: List<ChangelogReleaseItem> = emptyList(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
) {
    /**
     * Convenience property for callers that inspect whether any releases are present.
     */
    val hasReleases: Boolean
        get() = newReleases.isNotEmpty() || previousReleases.isNotEmpty()
}
