package com.chrittershomelab.aquarium.domain

import java.util.Locale

/**
 * Pure Kotlin normalizer for species common names (Title Case) and scientific names
 * (proper binomial "Genus species" casing), plus targeted spelling typo fixes.
 */
object SpeciesNameNormalizer {

    private val WHITESPACE_REGEX = Regex("\\s+")

    private val MINOR_WORDS = setOf(
        "a", "an", "and", "at", "by", "for", "in", "of", "on", "or", "the", "to", "vs", "vs.", "with"
    )

    private val COMMON_NAME_TYPOS = mapOf(
        "khuli" to "kuhli"
    )

    private val SCIENTIFIC_TYPOS = mapOf(
        "cacatouides" to "cacatuoides"
    )

    private val SEARCH_ALIASES: Map<Pair<String, String>, List<String>> = mapOf(
        ("albino cory" to "corydoras aeneus") to listOf("Albino Bronze Cory", "Osteogaster aenea")
    )

    fun searchAliasesFor(commonName: String, scientificName: String): List<String> {
        val key = commonName.trim().lowercase(Locale.ROOT) to scientificName.trim().lowercase(Locale.ROOT)
        return SEARCH_ALIASES[key].orEmpty()
    }

    private val HYBRID_MARKERS = setOf("x", "×")

    fun normalizeCommonName(raw: String): String {
        val collapsed = raw.trim().replace(WHITESPACE_REGEX, " ")
        if (collapsed.isEmpty()) return ""

        val hasAnyLower = collapsed.any { it.isLowerCase() }
        val tokens = collapsed.split(' ')
        return tokens.mapIndexed { index, token ->
            val forceCap = index == 0
            normalizeCommonToken(
                token = token,
                forceCapitalize = forceCap,
                preserveShortAcronyms = hasAnyLower
            )
        }.joinToString(" ")
    }

    private fun normalizeCommonToken(
        token: String,
        forceCapitalize: Boolean,
        preserveShortAcronyms: Boolean
    ): String {
        if (token.isEmpty()) return token

        val sb = StringBuilder(token.length)
        var i = 0
        var capNextWord = forceCapitalize
        while (i < token.length) {
            val ch = token[i]
            if (ch.isLetter()) {
                val start = i
                while (i < token.length && token[i].isLetter()) {
                    i++
                }
                val word = token.substring(start, i)
                val lowerWord = word.lowercase(Locale.ROOT)

                // Keep possessive/contraction suffixes like 's, 't, 're lowercase
                val isAfterApostrophe = start > 0 && (token[start - 1] == '\'' || token[start - 1] == '’')
                if (isAfterApostrophe) {
                    sb.append(lowerWord)
                } else {
                    val corrected = COMMON_NAME_TYPOS[lowerWord] ?: lowerWord
                    val isAcronym = preserveShortAcronyms &&
                        word.length in 2..4 &&
                        word.all { it.isUpperCase() } &&
                        corrected == lowerWord
                    when {
                        isAcronym -> sb.append(word)
                        !capNextWord && corrected in MINOR_WORDS -> sb.append(corrected)
                        else -> sb.append(corrected.replaceFirstChar { it.titlecase(Locale.ROOT) })
                    }
                }
                capNextWord = false
            } else {
                sb.append(ch)
                if (ch == '-' || ch == '/' || ch == '(' || ch == '[') {
                    capNextWord = true
                }
                i++
            }
        }
        return sb.toString()
    }

    fun normalizeScientificName(raw: String): String {
        val collapsed = raw.trim().replace(WHITESPACE_REGEX, " ")
        if (collapsed.isEmpty()) return ""

        val tokens = collapsed.split(' ')
        var insideCultivarQuote = false
        var genusAssigned = false

        return tokens.map { token ->
            if (token.isEmpty()) return@map token

            val startsQuote = token.startsWith("'") || token.startsWith("‘")
            val endsQuote = token.endsWith("'") || token.endsWith("’")

            if (insideCultivarQuote || startsQuote) {
                if (startsQuote && !endsQuote) {
                    insideCultivarQuote = true
                } else if (insideCultivarQuote && endsQuote) {
                    insideCultivarQuote = false
                }
                return@map normalizeCultivarToken(token)
            }

            val lower = token.lowercase(Locale.ROOT)
            if (lower in HYBRID_MARKERS) {
                return@map lower
            }

            val corrected = SCIENTIFIC_TYPOS[lower] ?: lower
            if (!genusAssigned) {
                genusAssigned = true
                corrected.replaceFirstChar { it.titlecase(Locale.ROOT) }
            } else {
                corrected
            }
        }.joinToString(" ")
    }

    private fun normalizeCultivarToken(token: String): String {
        val sb = StringBuilder(token.length)
        var capNext = true
        for (ch in token) {
            if (ch.isLetter()) {
                if (capNext) {
                    sb.append(ch.titlecaseChar())
                    capNext = false
                } else {
                    sb.append(ch.lowercaseChar())
                }
            } else {
                sb.append(ch)
                if (ch == '-' || ch == '/') {
                    capNext = true
                }
            }
        }
        return sb.toString()
    }
}
