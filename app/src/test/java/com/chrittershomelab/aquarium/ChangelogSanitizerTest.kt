package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.updater.AppUpdateParser
import com.chrittershomelab.aquarium.updater.ChangelogBlock
import com.chrittershomelab.aquarium.updater.ChangelogSanitizer
import com.chrittershomelab.aquarium.updater.ChangelogTextSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogSanitizerTest {

    @Test
    fun sanitize_v05AlphaNotes_removesDeveloperSectionsAndInlineCode() {
        val rawV05 = """
            ## v0.5-alpha (2026-12-23)

            ### New Features & Improvements
            - **In-App GitHub Release Updater**: Added built-in update checking against GitHub Releases with an optional background periodic check (via WorkManager), update notification channel, dismissible top update banner, release download & install flow using `FileProvider`, and update preferences (auto-check and pre-release toggle) in Backup & Settings.
            - **Custom Tank Photos & Banner Display**: You can now attach a custom photo to each tank, adjust its crop framing with pan, zoom, and rotation controls, display it as a banner header on the Dashboard (with the latest temperature shown alongside), and automatically clean up stored photos when a tank is deleted.
            - **Daily Lighting / Photoperiod Tracking**: Added a configurable daily lighting duration (`lightHoursPerDay`, defaulting to 8 hours) to tank profiles in the tank editor and included it in backups.
            - **Backup & Restore Support**: Extended backup/restore serialization to preserve tank photo metadata, framing settings, and daily lighting hours.

            ### Database & Testing
            - **Room Database v13 Migration**: Added `MIGRATION_12_13` to extend the `tanks` table with tank photo metadata/framing columns and `lightHoursPerDay`, along with the exported Room schema snapshot (`13.json`).
            - **Update Parser Unit Tests**: Added unit tests verifying GitHub Release update parsing and version comparison logic.

            ### Release Maintenance
            - Bumped app version to `0.5-alpha` (`versionCode = 4`).
            - Configured release signing in `app/build.gradle.kts` to read credentials from an untracked `keystore.properties` file or environment variables.
            - Added `REQUEST_INSTALL_PACKAGES` permission and `FileProvider` configuration for user-initiated APK updates, and enabled `buildConfig` generation.

            ### SHA-256 Checksums
            | File | SHA-256 |
            |---|---|
            | AquaTrack-v0.5-alpha-release.apk | `a1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef0` |
        """.trimIndent()

        val blocks = ChangelogSanitizer.sanitizeToBlocks(rawV05)
        val plain = ChangelogSanitizer.sanitizeToPlainText(rawV05)

        // Keeps user-facing heading and bullets
        assertTrue(blocks.any { it is ChangelogBlock.Heading && it.text == "New Features & Improvements" })
        assertTrue(plain.contains("In-App GitHub Release Updater"))
        assertTrue(plain.contains("Custom Tank Photos & Banner Display"))
        assertTrue(plain.contains("Daily Lighting / Photoperiod Tracking"))
        assertTrue(plain.contains("(defaulting to 8 hours)"))
        assertTrue(plain.contains("Backup & Restore Support"))

        // Removes developer-only sections entirely
        assertFalse(plain.contains("Database & Testing", ignoreCase = true))
        assertFalse(plain.contains("Release Maintenance", ignoreCase = true))
        assertFalse(plain.contains("SHA-256", ignoreCase = true))
        assertFalse(plain.contains("Checksum", ignoreCase = true))
        assertFalse(plain.contains("keystore.properties", ignoreCase = true))
        assertFalse(plain.contains("a1b2c3d4e5f6", ignoreCase = true))

        // Removes backticked identifiers and file names
        assertFalse(plain.contains("FileProvider"))
        assertFalse(plain.contains("lightHoursPerDay"))
        assertFalse(plain.contains("MIGRATION_12_13"))
        assertFalse(plain.contains("13.json"))
        assertFalse(plain.contains("app/build.gradle.kts"))
        assertFalse(plain.contains("REQUEST_INSTALL_PACKAGES"))

        // Removes raw markdown syntax and empty parens
        assertFalse(plain.contains("##"))
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("`"))
        assertFalse(plain.contains("()"))
        assertFalse(plain.contains("(,"))
        assertFalse(plain.contains("  "))
    }

    @Test
    fun sanitize_v06AlphaNotes_keepsBugFixesAndStripsChecksums() {
        val rawV06 = """
            ## v0.6-alpha (2026-12-23)

            ### Bug Fixes
            - Fixed immediate crash on launch in signed release builds by disabling R8 code shrinking/minification.

            ### Technical Details
            - Updated `app/build.gradle.kts` release block.

            ### SHA-256 Checksums
            | File | SHA-256 |
            |---|---|
            | AquaTrack-v0.6-alpha-release.apk | `2222222222222222222222222222222222222222222222222222222222222222` |
        """.trimIndent()

        val blocks = ChangelogSanitizer.sanitizeToBlocks(rawV06)
        assertEquals(2, blocks.size)
        assertEquals(ChangelogBlock.Heading("Bug Fixes"), blocks[0])
        assertEquals(
            ChangelogBlock.Bullet(
                "Fixed immediate crash on launch in signed release builds by disabling R8 code shrinking/minification."
            ),
            blocks[1]
        )
    }

    @Test
    fun sanitize_cleansLeftoverEmptyParensFromMultipleBacktickedIdentifiers() {
        val raw = """
            ### Bug Fixes
            - Keys are now uniquely namespaced (`reminder_<id>` and `log_<id>`) to prevent crashes.
        """.trimIndent()

        val blocks = ChangelogSanitizer.sanitizeToBlocks(raw)
        assertEquals(
            ChangelogBlock.Bullet("Keys are now uniquely namespaced to prevent crashes."),
            blocks.last()
        )
    }

    @Test
    fun sanitize_onlyDeveloperSections_returnsFriendlyFallback() {
        val raw = """
            ### Build
            - Tweaked `app/build.gradle.kts`.

            ### SHA-256 Checksums
            SHA-256: `aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa`
        """.trimIndent()

        val blocks = ChangelogSanitizer.sanitizeToBlocks(raw)
        assertEquals(
            listOf(ChangelogBlock.Paragraph(ChangelogSanitizer.DEFAULT_FALLBACK_MESSAGE)),
            blocks
        )
    }

    @Test
    fun sanitize_blankOrNull_returnsFriendlyFallback() {
        assertEquals(
            listOf(ChangelogBlock.Paragraph(ChangelogSanitizer.DEFAULT_FALLBACK_MESSAGE)),
            ChangelogSanitizer.sanitizeToBlocks("")
        )
        assertEquals(
            listOf(ChangelogBlock.Paragraph(ChangelogSanitizer.DEFAULT_FALLBACK_MESSAGE)),
            ChangelogSanitizer.sanitizeToBlocks(null)
        )
    }

    @Test
    fun parseReleaseForVersionJson_prefersExactTagAndFallsBackToContains() {
        val listJson = """
            [
              { "tag_name": "v0.6-alpha", "draft": true, "prerelease": true, "body": "Draft notes", "assets": [] },
              { "tag_name": "v0.6-alpha", "draft": false, "prerelease": true, "body": "Real 0.6 notes", "assets": [] },
              { "tag_name": "release-0.5-alpha-hotfix", "draft": false, "prerelease": true, "body": "Fallback 0.5 notes", "assets": [] }
            ]
        """.trimIndent()

        val exact = AppUpdateParser.parseReleaseForVersionJson(listJson, "0.6-alpha").getOrThrow()
        assertNotNull(exact)
        assertEquals("Real 0.6 notes", exact!!.body)

        val fallback = AppUpdateParser.parseReleaseForVersionJson(listJson, "0.5-alpha").getOrThrow()
        assertNotNull(fallback)
        assertEquals("Fallback 0.5 notes", fallback!!.body)

        val missing = AppUpdateParser.parseReleaseForVersionJson(listJson, "0.9-alpha").getOrThrow()
        assertNull(missing)
    }

    @Test
    fun sanitize_stripsMultilineDetailsSummaryAndHtmlComments() {
        val raw = """
            <!-- Auto-generated release header -->
            ### New Features
            - **Faster Sync:** Syncing tanks is now noticeably quicker.


            <details>
            <summary>Technical Details</summary>
            - Disabled R8 shrinking to avoid release startup crash.
            - Docker image tag: `aquatrack:v1.2.3`
            - SHA-256: `0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef`
            </details>



            <SUMMARY>Leftover summary</SUMMARY>
            <!-- trailing comment -->
        """.trimIndent()

        val stripped = ChangelogSanitizer.stripTechnicalHtml(raw)
        assertFalse(stripped.contains("<details>", ignoreCase = true))
        assertFalse(stripped.contains("</details>", ignoreCase = true))
        assertFalse(stripped.contains("<summary>", ignoreCase = true))
        assertFalse(stripped.contains("<!--"))
        assertFalse(stripped.contains("\n\n\n"))

        val blocks = ChangelogSanitizer.sanitizeToBlocks(raw)
        assertEquals(2, blocks.size)
        assertEquals(ChangelogBlock.Heading("New Features"), blocks[0])
        val bullet = blocks[1] as ChangelogBlock.Bullet
        assertEquals("Faster Sync: Syncing tanks is now noticeably quicker.", bullet.text)
        assertFalse(bullet.text.contains("**"))
    }

    @Test
    fun sanitize_stylesBoldTitleBulletWithoutRawAsterisks() {
        val raw = """
            ### New Features
            - **Short Title:** Description with **extra** emphasis and stray ** marker.
        """.trimIndent()

        val blocks = ChangelogSanitizer.sanitizeToBlocks(raw)
        val bullet = blocks.last() as ChangelogBlock.Bullet

        assertFalse(bullet.text.contains("**"))
        assertEquals(
            listOf(
                ChangelogTextSegment("Short Title:", isBold = true),
                ChangelogTextSegment(" Description with ", isBold = false),
                ChangelogTextSegment("extra", isBold = true),
                ChangelogTextSegment(" emphasis and stray  marker.", isBold = false)
            ),
            bullet.segments
        )
    }

    @Test
    fun sanitize_fallbackStylesPlainColonTitleWithinLimit() {
        val raw = """
            ### Improvements
            - Quick Add: Added one-tap logging from the dashboard.
            - This bullet has a very long introductory phrase that goes well beyond fifty-five characters before the colon: keep it regular weight.
        """.trimIndent()

        val blocks = ChangelogSanitizer.sanitizeToBlocks(raw)
        val shortTitleBullet = blocks[1] as ChangelogBlock.Bullet
        assertEquals(
            listOf(
                ChangelogTextSegment("Quick Add:", isBold = true),
                ChangelogTextSegment(" Added one-tap logging from the dashboard.", isBold = false)
            ),
            shortTitleBullet.segments
        )

        val longPrefixBullet = blocks[2] as ChangelogBlock.Bullet
        assertTrue(longPrefixBullet.segments.isEmpty())
    }
}
