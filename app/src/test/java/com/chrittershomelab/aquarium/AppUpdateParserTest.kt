package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.updater.AppUpdateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateParserTest {

    @Test
    fun parseVersion_handlesStandardAndAlphaTags() {
        val alpha = AppUpdateParser.parseVersion("v0.4-alpha")
        assertNotNull(alpha)
        assertEquals(0, alpha!!.major)
        assertEquals(4, alpha.minor)
        assertEquals(0, alpha.patch)
        assertEquals("alpha", alpha.preRelease)

        val stable = AppUpdateParser.parseVersion("1.2.3")
        assertNotNull(stable)
        assertEquals(1, stable!!.major)
        assertEquals(2, stable.minor)
        assertEquals(3, stable.patch)
        assertNull(stable.preRelease)
    }

    @Test
    fun isNewerVersion_comparesCorrectly() {
        assertTrue(AppUpdateParser.isNewerVersion("v0.5-alpha", "0.4-alpha"))
        assertTrue(AppUpdateParser.isNewerVersion("v0.4", "0.4-alpha"))
        assertTrue(AppUpdateParser.isNewerVersion("v0.4.1-alpha", "0.4-alpha"))
        assertTrue(AppUpdateParser.isNewerVersion("v0.4-beta", "0.4-alpha"))
        assertTrue(AppUpdateParser.isNewerVersion("v0.4-alpha.2", "0.4-alpha.1"))

        assertFalse(AppUpdateParser.isNewerVersion("v0.4-alpha", "0.4-alpha"))
        assertFalse(AppUpdateParser.isNewerVersion("0.3-alpha", "0.4-alpha"))
        assertFalse(AppUpdateParser.isNewerVersion("v0.3.9", "0.4-alpha"))
    }

    @Test
    fun parseLatestReleaseJson_prefersSignedReleaseApkAndReadsAssetDigest() {
        val sampleDigest = "a1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef0"
        val json = """
            {
              "tag_name": "v0.5-alpha",
              "name": "AquaTrack v0.5-alpha",
              "body": "Added auto-updater and chart polish.\n- Improved backup audit",
              "html_url": "https://github.com/Chritter00/AquaTrack/releases/tag/v0.5-alpha",
              "prerelease": true,
              "draft": false,
              "assets": [
                {
                  "name": "AquaTrack-v0.5-alpha-debug.apk",
                  "browser_download_url": "https://github.com/Chritter00/AquaTrack/releases/download/v0.5-alpha/AquaTrack-v0.5-alpha-debug.apk",
                  "size": 12345678
                },
                {
                  "name": "AquaTrack-v0.5-alpha-release-unsigned.apk",
                  "browser_download_url": "https://github.com/Chritter00/AquaTrack/releases/download/v0.5-alpha/AquaTrack-v0.5-alpha-release-unsigned.apk",
                  "size": 9999999
                },
                {
                  "name": "AquaTrack-v0.5-alpha-release.apk",
                  "browser_download_url": "https://github.com/Chritter00/AquaTrack/releases/download/v0.5-alpha/AquaTrack-v0.5-alpha-release.apk",
                  "size": 9876543,
                  "digest": "sha256:$sampleDigest"
                }
              ]
            }
        """.trimIndent()

        val result = AppUpdateParser.parseLatestReleaseJson(json)
        assertTrue(result.isSuccess)
        val release = result.getOrThrow()
        assertEquals("v0.5-alpha", release.tagName)
        assertEquals("AquaTrack-v0.5-alpha-release.apk", release.apkAssetName)
        assertEquals(9876543L, release.apkSizeBytes)
        assertEquals(sampleDigest, release.sha256Digest)
        assertNull(release.assetSelectionError)
        assertTrue(release.isPrerelease)
        assertFalse(release.isDraft)
    }

    @Test
    fun parseLatestReleaseJson_neverSelectsDebugOnlyApk() {
        val json = """
            {
              "tag_name": "v0.5-alpha",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "browser_download_url": "https://example.com/app-debug.apk",
                  "size": 1000
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateParser.parseLatestReleaseJson(json).getOrThrow()
        assertNull(release.apkAssetName)
        assertNull(release.apkDownloadUrl)
        assertNotNull(release.assetSelectionError)
        assertTrue(release.assetSelectionError!!.contains("debug", ignoreCase = true))
    }

    @Test
    fun parseLatestReleaseJson_neverSelectsUnsignedReleaseApk() {
        val json = """
            {
              "tag_name": "v0.5-alpha",
              "assets": [
                {
                  "name": "AquaTrack-v0.5-alpha-release-unsigned.apk",
                  "browser_download_url": "https://example.com/unsigned.apk",
                  "size": 1000
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateParser.parseLatestReleaseJson(json).getOrThrow()
        assertNull(release.apkAssetName)
        assertNull(release.apkDownloadUrl)
        assertNotNull(release.assetSelectionError)
        assertTrue(release.assetSelectionError!!.contains("unsigned", ignoreCase = true))
    }

    @Test
    fun parseLatestReleaseJson_matchesReleaseRowInMarkdownChecksumTable() {
        val debugDigest = "1111111111111111111111111111111111111111111111111111111111111111"
        val releaseDigest = "2222222222222222222222222222222222222222222222222222222222222222"
        val json = """
            {
              "tag_name": "v0.6-alpha",
              "body": "| File | SHA-256 |\n|---|---|\n| AquaTrack-v0.6-alpha-debug.apk | `$debugDigest` |\n| AquaTrack-v0.6-alpha-release.apk | `$releaseDigest` |",
              "assets": [
                {
                  "name": "AquaTrack-v0.6-alpha-debug.apk",
                  "browser_download_url": "https://example.com/debug.apk",
                  "size": 1024
                },
                {
                  "name": "AquaTrack-v0.6-alpha-release.apk",
                  "browser_download_url": "https://example.com/release.apk",
                  "size": 2048
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateParser.parseLatestReleaseJson(json).getOrThrow()
        assertEquals("AquaTrack-v0.6-alpha-release.apk", release.apkAssetName)
        assertEquals(releaseDigest, release.sha256Digest)
    }

    @Test
    fun parseReleasesListJson_picksNewestNonDraftAndRespectsPrereleaseFlag() {
        val listJson = """
            [
              { "tag_name": "v0.5-alpha", "draft": true, "prerelease": true, "assets": [] },
              { "tag_name": "v0.4-alpha", "draft": false, "prerelease": true, "assets": [
                { "name": "app-release.apk", "browser_download_url": "https://example.com/0.4.apk", "size": 100 }
              ]},
              { "tag_name": "v0.3", "draft": false, "prerelease": false, "assets": [
                { "name": "app-release.apk", "browser_download_url": "https://example.com/0.3.apk", "size": 100 }
              ]}
            ]
        """.trimIndent()

        val withPre = AppUpdateParser.parseReleasesListJson(listJson, includePrereleases = true).getOrThrow()
        assertNotNull(withPre)
        assertEquals("v0.4-alpha", withPre!!.tagName)

        val stableOnly = AppUpdateParser.parseReleasesListJson(listJson, includePrereleases = false).getOrThrow()
        assertNotNull(stableOnly)
        assertEquals("v0.3", stableOnly!!.tagName)
    }

    @Test
    fun parseLatestReleaseJson_handlesMissingApkAssetGracefully() {
        val json = """
            {
              "tag_name": "v0.7-alpha",
              "body": "Source only",
              "assets": [
                {
                  "name": "notes.txt",
                  "browser_download_url": "https://example.com/notes.txt",
                  "size": 50
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateParser.parseLatestReleaseJson(json).getOrThrow()
        assertEquals("v0.7-alpha", release.tagName)
        assertNull(release.apkAssetName)
        assertNull(release.apkDownloadUrl)
        assertNotNull(release.assetSelectionError)
    }

    @Test
    fun parseLatestReleaseJson_failsWhenTagNameMissing() {
        val result = AppUpdateParser.parseLatestReleaseJson("""{"body": "invalid"}""")
        assertTrue(result.isFailure)
    }
}
