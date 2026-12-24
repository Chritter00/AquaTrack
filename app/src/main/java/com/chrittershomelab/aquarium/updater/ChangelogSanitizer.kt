package com.chrittershomelab.aquarium.updater

/**
 * Converts raw GitHub Releases markdown into clean, end-user-friendly blocks
 * with developer-only sections, file names, code identifiers, and markdown syntax removed.
 */
object ChangelogSanitizer {

    const val DEFAULT_FALLBACK_MESSAGE = "Bug fixes and performance improvements."

    private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val BULLET_REGEX = Regex("""^[-*+•]\s+(.+)$""")
    private val NUMBERED_LIST_REGEX = Regex("""^\d+\.\s+(.+)$""")
    private val CODE_FENCE_REGEX = Regex("""^```""")
    private val HORIZONTAL_RULE_REGEX = Regex("""^[-*_]{3,}\s*$""")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^]]+)]\([^)]*\)""")
    private val INLINE_CODE_REGEX = Regex("""`[^`]*`""")
    private val SHA256_LINE_REGEX = Regex(
        pattern = """sha[-_\s]?256|\b[a-f0-9]{64}\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val EXCLUDED_HEADING_KEYWORDS = listOf(
        "sha-256",
        "sha256",
        "checksum",
        "database",
        "testing",
        "unit test",
        "release maintenance",
        "maintenance",
        "technical details",
        "developer",
        "internal",
        "signing",
        "build"
    )

    private val ALLOWED_HEADING_KEYWORDS = listOf(
        "what's new",
        "whats new",
        "new features",
        "features",
        "improvements",
        "enhancements",
        "bug fixes",
        "fixes",
        "changes",
        "updates",
        "highlights",
        "known issues"
    )

    private val EMPTY_OR_JUNK_PARENS_REGEX = Regex(
        pattern = """\(\s*(?:(?:e\.g\.?|i\.e\.?|via|with|using|and|or|such as|like|from|for|in|by|see|including)\s*[,;:\s]*)*\)""",
        option = RegexOption.IGNORE_CASE
    )
    private val PAREN_LEADING_PUNCT_REGEX = Regex("""\(\s*[,;:]\s*""")
    private val PAREN_TRAILING_PUNCT_REGEX = Regex("""\s*[,;:]\s*\)""")
    private val PAREN_SPACE_AFTER_OPEN_REGEX = Regex("""\(\s+""")
    private val PAREN_SPACE_BEFORE_CLOSE_REGEX = Regex("""\s+\)""")
    private val DUPLICATE_COMMA_REGEX = Regex(""",\s*,+""")
    private val SPACE_BEFORE_PUNCT_REGEX = Regex("""\s+([,.;:!?])""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val EMPHASIS_REGEX = Regex("""\*{1,3}|_{2,3}|`""")
    private val DANGLING_CONJUNCTION_BEFORE_PUNCT_REGEX = Regex(
        pattern = """\b(?:and|or|with|using|via|from|for)\s+([,.;:])""",
        option = RegexOption.IGNORE_CASE
    )
    private val DANGLING_TRAILING_PUNCT_REGEX = Regex("""[,;:\s]+$""")
    private val MULTI_DOT_BEFORE_END_REGEX = Regex("""\.\s*\.""")

    /**
     * Parses and sanitizes [rawMarkdown] into structured [ChangelogBlock] items.
     * Always returns at least one block, falling back to [DEFAULT_FALLBACK_MESSAGE]
     * when filtering leaves no user-facing content.
     */
    fun sanitizeToBlocks(rawMarkdown: String?): List<ChangelogBlock> {
        if (rawMarkdown.isNullOrBlank()) {
            return fallbackBlocks()
        }

        val hasAnySectionHeading = rawMarkdown.lineSequence().any { line ->
            val match = HEADING_REGEX.matchEntire(line.trim()) ?: return@any false
            val title = stripMarkdownFormatting(match.groupValues[2])
            isUserFacingHeading(title) || isDeveloperHeading(title)
        }

        val blocks = mutableListOf<ChangelogBlock>()
        var inCodeFence = false
        var includeCurrentSection = !hasAnySectionHeading
        var pendingHeading: String? = null

        fun flushPendingHeading() {
            val heading = pendingHeading
            if (!heading.isNullOrBlank()) {
                blocks.add(ChangelogBlock.Heading(heading))
                pendingHeading = null
            }
        }

        for (rawLine in rawMarkdown.lineSequence()) {
            val trimmed = rawLine.trim()
            if (CODE_FENCE_REGEX.containsMatchIn(trimmed)) {
                inCodeFence = !inCodeFence
                continue
            }
            if (inCodeFence) continue
            if (trimmed.isEmpty() || HORIZONTAL_RULE_REGEX.matches(trimmed)) continue

            // Check headings
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val cleanHeading = sanitizeInlineText(headingMatch.groupValues[2])
                when {
                    isDeveloperHeading(cleanHeading) -> {
                        includeCurrentSection = false
                        pendingHeading = null
                    }
                    isUserFacingHeading(cleanHeading) -> {
                        includeCurrentSection = true
                        pendingHeading = cleanHeading
                    }
                    else -> {
                        // Unrecognized heading (e.g. "## v0.6-alpha (2026-12-23)" release title):
                        // Skip it without discarding subsequent allowed subsections.
                        if (hasAnySectionHeading) {
                            includeCurrentSection = false
                            pendingHeading = null
                        }
                    }
                }
                continue
            }

            if (!includeCurrentSection) continue

            // Skip markdown tables (commonly used for checksums) and raw SHA-256 lines
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) continue
            if (SHA256_LINE_REGEX.containsMatchIn(trimmed)) continue

            val bulletMatch = BULLET_REGEX.matchEntire(trimmed)
                ?: NUMBERED_LIST_REGEX.matchEntire(trimmed)
            if (bulletMatch != null) {
                val cleaned = sanitizeInlineText(bulletMatch.groupValues[1])
                if (cleaned.isNotEmpty() && !isEmptyLabelOnly(cleaned)) {
                    flushPendingHeading()
                    blocks.add(ChangelogBlock.Bullet(cleaned))
                }
            } else {
                val cleaned = sanitizeInlineText(trimmed)
                if (cleaned.isNotEmpty() && !isEmptyLabelOnly(cleaned)) {
                    flushPendingHeading()
                    blocks.add(ChangelogBlock.Paragraph(cleaned))
                }
            }
        }

        return if (blocks.isEmpty()) fallbackBlocks() else blocks
    }

    /**
     * Convenience helper that renders sanitized blocks as plain readable text.
     */
    fun sanitizeToPlainText(rawMarkdown: String?): String {
        return sanitizeToBlocks(rawMarkdown).joinToString("\n") { block ->
            when (block) {
                is ChangelogBlock.Heading -> block.text
                is ChangelogBlock.Bullet -> "• ${block.text}"
                is ChangelogBlock.Paragraph -> block.text
            }
        }
    }

    private fun fallbackBlocks(): List<ChangelogBlock> =
        listOf(ChangelogBlock.Paragraph(DEFAULT_FALLBACK_MESSAGE))

    private fun isDeveloperHeading(title: String): Boolean {
        val lower = title.lowercase()
        return EXCLUDED_HEADING_KEYWORDS.any { lower.contains(it) }
    }

    private fun isUserFacingHeading(title: String): Boolean {
        if (isDeveloperHeading(title)) return false
        val lower = title.lowercase()
        return ALLOWED_HEADING_KEYWORDS.any { lower.contains(it) }
    }

    private fun stripMarkdownFormatting(input: String): String {
        return input
            .replace(MARKDOWN_LINK_REGEX, "$1")
            .replace(EMPHASIS_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    internal fun sanitizeInlineText(input: String): String {
        var text = input
            // Replace markdown links with display label
            .replace(MARKDOWN_LINK_REGEX, "$1")
            // Strip backticked file names, code identifiers, and paths
            .replace(INLINE_CODE_REGEX, "")
            // Strip bold/italic/stray backtick markdown tokens
            .replace(EMPHASIS_REGEX, "")

        // Clean up parentheses that became empty or contained only filler words
        text = text
            .replace(PAREN_LEADING_PUNCT_REGEX, "(")
            .replace(PAREN_TRAILING_PUNCT_REGEX, ")")
            .replace(EMPTY_OR_JUNK_PARENS_REGEX, "")
            .replace(PAREN_SPACE_AFTER_OPEN_REGEX, "(")
            .replace(PAREN_SPACE_BEFORE_CLOSE_REGEX, ")")

        // Fix spacing and punctuation left behind by stripped inline code
        text = text
            .replace(DUPLICATE_COMMA_REGEX, ",")
            .replace(DANGLING_CONJUNCTION_BEFORE_PUNCT_REGEX, "$1")
            .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
            .replace(Regex(""",\s*\."""), ".")
            .replace(Regex(""":\s*\."""), ".")
            .replace(Regex(""":\s*,"""), ":")
            .replace(Regex("""\(\s*\)"""), "")
            .replace(MULTI_DOT_BEFORE_END_REGEX, ".")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        // Remove dangling connector words at the very end of a phrase
        text = text
            .replace(DANGLING_TRAILING_PUNCT_REGEX, "")
            .replace(Regex("""\s+(?:and|or|with|using|via|from|for|by)$""", RegexOption.IGNORE_CASE), "")
            .replace(DANGLING_TRAILING_PUNCT_REGEX, "")
            .trim()

        return text
    }

    private fun isEmptyLabelOnly(text: String): Boolean {
        val withoutColon = text.removeSuffix(":").trim()
        return withoutColon.isEmpty() || !withoutColon.any { it.isLetterOrDigit() }
    }
}
