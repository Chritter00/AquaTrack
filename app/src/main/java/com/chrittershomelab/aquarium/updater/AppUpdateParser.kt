package com.chrittershomelab.aquarium.updater

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object AppUpdateParser {

    const val REPO_OWNER = "Chritter00"
    const val REPO_NAME = "AquaTrack"
    const val RELEASES_LIST_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=100"
    const val RELEASES_PAGE_SIZE = 100
    const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_PAGE_URL =
        "https://github.com/$REPO_OWNER/$REPO_NAME/releases"

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val VERSION_REGEX = Regex(
        pattern = """^v?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:[-+]([0-9A-Za-z._-]+))?$""",
        option = RegexOption.IGNORE_CASE
    )

    private val SHA256_HEX_REGEX = Regex("""\b([a-fA-F0-9]{64})\b""")

    private val SHA256_LABELED_REGEX = Regex(
        pattern = """sha[-_\s]?256\s*[:=]\s*`?([a-fA-F0-9]{64})`?""",
        option = RegexOption.IGNORE_CASE
    )

    private data class ParsedApkAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val digest: String?
    )

    fun parseVersion(raw: String): AppVersion? {
        val trimmed = raw.trim()
        val match = VERSION_REGEX.matchEntire(trimmed) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        val preRelease = match.groupValues[4].takeIf { it.isNotBlank() }
        return AppVersion(
            major = major,
            minor = minor,
            patch = patch,
            preRelease = preRelease
        )
    }

    /**
     * Compares [candidateTag] against [currentVersionName].
     * Returns > 0 if candidate is newer, 0 if equal, < 0 if older.
     * Falls back to case-insensitive inequality only if both cannot be parsed as semver.
     */
    fun compareVersions(candidateTag: String, currentVersionName: String): Int {
        val candidate = parseVersion(candidateTag)
        val current = parseVersion(currentVersionName)
        if (candidate != null && current != null) {
            return candidate.compareTo(current)
        }
        val normCandidate = candidateTag.trim().removePrefix("v").removePrefix("V")
        val normCurrent = currentVersionName.trim().removePrefix("v").removePrefix("V")
        return normCandidate.compareTo(normCurrent, ignoreCase = true)
    }

    fun isNewerVersion(candidateTag: String, currentVersionName: String): Boolean {
        return compareVersions(candidateTag, currentVersionName) > 0
    }

    /**
     * Returns true if the asset filename looks like a signed release APK
     * (contains "release", and does NOT contain "unsigned" or "debug").
     */
    fun isSignedReleaseApk(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".apk") &&
            lower.contains("release") &&
            !lower.contains("unsigned") &&
            !lower.contains("debug")
    }

    /**
     * Extracts a lowercase 64-char SHA-256 hex digest from either:
     * 1. GitHub asset `digest` field (e.g. "sha256:<hex>"),
     * 2. A release notes line / markdown table row containing [apkFileName], or
     * 3. A labeled `SHA-256: <hex>` line (only when it does not appear to belong to another `.apk`).
     */
    fun extractSha256Digest(
        assetDigest: String?,
        releaseBody: String?,
        apkFileName: String? = null
    ): String? {
        if (!assetDigest.isNullOrBlank()) {
            val cleaned = assetDigest.trim().removePrefix("sha256:").removePrefix("SHA256:")
            if (SHA256_HEX_REGEX.matches(cleaned)) {
                return cleaned.lowercase()
            }
        }

        if (releaseBody.isNullOrBlank()) return null

        val lines = releaseBody.lines()
        if (!apkFileName.isNullOrBlank()) {
            for (line in lines) {
                if (line.contains(apkFileName, ignoreCase = true)) {
                    val match = SHA256_HEX_REGEX.find(line)
                    if (match != null) return match.groupValues[1].lowercase()
                }
            }
            // If the body mentions a specific release/debug APK table with another filename,
            // don't accidentally grab a debug APK's digest.
            val linesWithApkAndDigest = lines.filter { line ->
                line.contains(".apk", ignoreCase = true) && SHA256_HEX_REGEX.containsMatchIn(line)
            }
            if (linesWithApkAndDigest.isNotEmpty()) {
                return null
            }
        }

        val labeled = SHA256_LABELED_REGEX.find(releaseBody)
        if (labeled != null) return labeled.groupValues[1].lowercase()

        return null
    }

    /**
     * Parses the JSON array returned by GitHub's `/releases` endpoint and selects the
     * newest non-draft release (including pre-releases when [includePrereleases] is true).
     */
    fun parseReleasesListJson(
        jsonText: String,
        includePrereleases: Boolean = true
    ): Result<GitHubReleaseInfo?> {
        return runCatching {
            val array = json.parseToJsonElement(jsonText).jsonArray
            val candidates = array.mapNotNull { element ->
                val obj = element.jsonObject
                val parsed = parseReleaseObject(obj).getOrNull() ?: return@mapNotNull null
                if (parsed.isDraft) return@mapNotNull null
                if (!includePrereleases && parsed.isPrerelease) return@mapNotNull null
                parsed
            }
            candidates.maxWithOrNull { a, b -> compareVersions(a.tagName, b.tagName) }
        }
    }

    /**
     * Parses the JSON array returned by GitHub's `/releases` endpoint and returns the
     * non-draft release matching [versionName].
     * Prefers an exact tag match for `v<versionName>` (or `<versionName>`), falling back
     * to checking if `tag_name` contains [versionName].
     */
    fun parseReleaseForVersionJson(
        jsonText: String,
        versionName: String
    ): Result<GitHubReleaseInfo?> {
        return runCatching {
            val normalizedVersion = versionName.trim().removePrefix("v").removePrefix("V")
            if (normalizedVersion.isEmpty()) return@runCatching null
            val expectedTag = "v$normalizedVersion"

            val array = json.parseToJsonElement(jsonText).jsonArray
            val nonDraftReleases = array.mapNotNull { element ->
                val obj = element.jsonObject
                val parsed = parseReleaseObject(obj).getOrNull() ?: return@mapNotNull null
                if (parsed.isDraft) return@mapNotNull null
                parsed
            }

            nonDraftReleases.firstOrNull {
                it.tagName.equals(expectedTag, ignoreCase = true) ||
                    it.tagName.equals(normalizedVersion, ignoreCase = true)
            } ?: nonDraftReleases.firstOrNull {
                it.tagName.contains(normalizedVersion, ignoreCase = true)
            }
        }
    }

    /**
     * Parses a JSON array returned by GitHub's `/releases` endpoint into a list of
     * non-draft [ReleaseHistoryEntry] items ordered newest-to-oldest using semantic
     * version comparison (handling `-alpha`, `-beta`, `-rc` suffixes accurately).
     * Duplicate tags are removed while preserving the first occurrence.
     */
    fun parseAllReleasesJson(jsonText: String): Result<List<ReleaseHistoryEntry>> {
        return runCatching {
            val array = json.parseToJsonElement(jsonText).jsonArray
            val parsed = array.mapNotNull { element ->
                val obj = element.jsonObject
                val release = parseReleaseObject(obj).getOrNull() ?: return@mapNotNull null
                if (release.isDraft) return@mapNotNull null
                ReleaseHistoryEntry(
                    tagName = release.tagName,
                    title = release.releaseName,
                    publishedAt = release.publishedAt,
                    body = release.body,
                    isPrerelease = release.isPrerelease
                )
            }
            sortAndDeduplicateHistory(parsed)
        }
    }

    /**
     * Sorts [entries] newest-to-oldest by semantic version (falling back to published date
     * when versions compare equal) and deduplicates case-insensitively by `tagName`.
     */
    fun sortAndDeduplicateHistory(entries: List<ReleaseHistoryEntry>): List<ReleaseHistoryEntry> {
        val seen = LinkedHashSet<String>()
        val unique = entries.filter { entry ->
            val key = entry.tagName.trim().lowercase()
            if (key.isEmpty()) false else seen.add(key)
        }
        return unique.sortedWith { a, b ->
            val versionCmp = compareVersions(b.tagName, a.tagName)
            if (versionCmp != 0) versionCmp
            else (b.publishedAt.orEmpty()).compareTo(a.publishedAt.orEmpty())
        }
    }

    /**
     * Extracts the `rel="next"` pagination URL from a GitHub HTTP `Link` response header.
     */
    fun parseNextPageUrl(linkHeader: String?): String? {
        if (linkHeader.isNullOrBlank()) return null
        val nextRegex = Regex("""<([^>]+)>\s*;\s*rel\s*=\s*"?next"?""", RegexOption.IGNORE_CASE)
        return nextRegex.find(linkHeader)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    fun encodeReleaseHistoryJson(entries: List<ReleaseHistoryEntry>): String {
        return runCatching {
            json.encodeToString(entries)
        }.getOrDefault("[]")
    }

    fun decodeReleaseHistoryJson(jsonText: String): List<ReleaseHistoryEntry> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching {
            val decoded = json.decodeFromString<List<ReleaseHistoryEntry>>(jsonText)
            sortAndDeduplicateHistory(decoded)
        }.getOrDefault(emptyList())
    }

    /**
     * Parses the JSON payload returned by GitHub's `/releases/latest` endpoint.
     */
    fun parseLatestReleaseJson(jsonText: String): Result<GitHubReleaseInfo> {
        return runCatching {
            val root = json.parseToJsonElement(jsonText).jsonObject
            parseReleaseObject(root).getOrThrow()
        }
    }

    private fun parseReleaseObject(root: JsonObject): Result<GitHubReleaseInfo> {
        return runCatching {
            val tagName = root["tag_name"]?.jsonPrimitive?.content?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: error("GitHub release response is missing tag_name.")

            val releaseName = root["name"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() } ?: tagName
            val body = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() } ?: RELEASES_PAGE_URL
            val isPrerelease = root["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false
            val isDraft = root["draft"]?.jsonPrimitive?.booleanOrNull ?: false
            val publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }

            val assets = root["assets"]?.jsonArray.orEmpty()
            val apkAssets = assets.mapNotNull { element ->
                val obj = element.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                val downloadUrl = obj["browser_download_url"]?.jsonPrimitive?.content?.trim().orEmpty()
                val size = obj["size"]?.jsonPrimitive?.longOrNull ?: -1L
                val digest = obj["digest"]?.jsonPrimitive?.content?.trim()
                if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotEmpty()) {
                    ParsedApkAsset(
                        name = name,
                        downloadUrl = downloadUrl,
                        sizeBytes = size,
                        digest = digest
                    )
                } else {
                    null
                }
            }

            // Strictly select only signed release APKs (contains "release", excludes "unsigned" and "debug").
            val selectedApk = apkAssets.firstOrNull { isSignedReleaseApk(it.name) }

            val assetSelectionError = if (selectedApk == null) {
                val hasUnsigned = apkAssets.any { it.name.contains("unsigned", ignoreCase = true) }
                val hasDebug = apkAssets.any { it.name.contains("debug", ignoreCase = true) }
                when {
                    hasUnsigned ->
                        "Release $tagName only includes an unsigned APK. A signed release APK is required for safe in-place updates."
                    hasDebug ->
                        "Release $tagName only includes a debug APK. Skipping auto-install — a signed release APK is required."
                    apkAssets.isNotEmpty() ->
                        "Release $tagName does not contain a signed release APK asset (expected *release*.apk)."
                    else ->
                        "Release $tagName has no APK asset attached yet."
                }
            } else {
                null
            }

            val sha256 = if (selectedApk != null) {
                extractSha256Digest(selectedApk.digest, body, selectedApk.name)
            } else {
                null
            }

            GitHubReleaseInfo(
                tagName = tagName,
                releaseName = releaseName,
                body = body,
                htmlUrl = htmlUrl,
                isPrerelease = isPrerelease,
                isDraft = isDraft,
                apkAssetName = selectedApk?.name,
                apkDownloadUrl = selectedApk?.downloadUrl,
                apkSizeBytes = selectedApk?.sizeBytes ?: -1L,
                sha256Digest = sha256,
                assetSelectionError = assetSelectionError,
                publishedAt = publishedAt
            )
        }
    }

    /**
     * Returns a compact single-paragraph summary of release notes suitable for UI cards.
     */
    fun summarizeReleaseNotes(body: String, maxChars: Int = 280): String {
        val cleaned = body
            .lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("sha256:", ignoreCase = true) &&
                    !SHA256_LABELED_REGEX.containsMatchIn(line)
            }
            .joinToString("\n")
            .trim()
        if (cleaned.isEmpty()) return ""
        return if (cleaned.length <= maxChars) cleaned else cleaned.take(maxChars - 1).trimEnd() + "…"
    }
}
