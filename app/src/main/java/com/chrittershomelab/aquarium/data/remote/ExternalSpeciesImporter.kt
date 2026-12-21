package com.chrittershomelab.aquarium.data.remote

import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.SpeciesNameNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.math.roundToInt

/**
 * Draft species record extracted from an external aquarium database webpage.
 */
data class ImportedSpeciesDraft(
    val sourceUrl: String,
    val commonName: String = "",
    val scientificName: String = "",
    val imageUrl: String? = null,
    val maxSizeCm: Double? = null,
    val maxSizeIn: Double? = null,
    val minTempF: Double? = null,
    val maxTempF: Double? = null,
    val minPh: Double? = null,
    val maxPh: Double? = null,
    val minGh: Double? = null,
    val maxGh: Double? = null,
    val minKh: Double? = null,
    val maxKh: Double? = null,
    val minTankGallons: Double? = null,
    val diet: String? = null,
    val temperament: String? = null,
    val careNotes: String? = null,
    val missingRequiredFields: List<String> = emptyList()
) {
    val estimatedBioloadScore: Double
        get() {
            val inches = maxSizeIn ?: maxSizeCm?.let { roundOneDecimal(it / CM_PER_INCH) } ?: return DEFAULT_BIOLOAD_SCORE
            if (inches <= 0.0) return DEFAULT_BIOLOAD_SCORE
            return roundOneDecimal((inches * 1.8).coerceIn(1.2, 40.0))
        }

    val hasWaterParameters: Boolean
        get() = minTempF != null || maxTempF != null ||
            minPh != null || maxPh != null ||
            minGh != null || maxGh != null ||
            minKh != null || maxKh != null

    val hasCareMetadata: Boolean
        get() = minTankGallons != null ||
            !diet.isNullOrBlank() ||
            !temperament.isNullOrBlank() ||
            !careNotes.isNullOrBlank()

    companion object {
        internal const val CM_PER_INCH = 2.54
        internal const val DEFAULT_BIOLOAD_SCORE = 3.0

        internal fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0
    }
}

/**
 * Fetches and parses species profiles from external aquarium databases (such as
 * Lily Ichthyology, Seriously Fish, FishBase mirrors, etc.) as a fallback when
 * a species is missing from the offline index.
 */
class ExternalSpeciesImporter(
    baseOkHttpClient: OkHttpClient = OkHttpClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .apply {
            interceptors().clear()
        }
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun importFromUrl(rawUrl: String): Result<ImportedSpeciesDraft> = withContext(ioDispatcher) {
        val normalizedUrl = normalizeUrl(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Please enter a valid web URL (e.g. database.lilyichthyology.com/fish/141/).")
            )

        try {
            val request = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cache-Control", "no-cache")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                if (!response.isSuccessful) {
                    val message = when (code) {
                        403, 406, 451 ->
                            "This website blocked automated requests (HTTP $code). Try another source or add the species manually."
                        429 ->
                            "This website rate-limited requests (HTTP 429). Please wait a moment and try again."
                        404, 410 ->
                            "Species page not found (HTTP $code). Double-check the URL."
                        in 500..599 ->
                            "The website returned a server error (HTTP $code). Try again later."
                        else ->
                            "Failed to load page (HTTP $code)."
                    }
                    return@withContext Result.failure(IOException(message))
                }

                val body = response.body
                    ?: return@withContext Result.failure(IOException("The website returned an empty response."))

                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (contentType.isNotBlank() &&
                    !contentType.contains("text/html") &&
                    !contentType.contains("application/xhtml+xml") &&
                    !contentType.contains("text/plain")
                ) {
                    return@withContext Result.failure(
                        IOException("URL did not return an HTML webpage (Content-Type: $contentType).")
                    )
                }

                val contentLength = body.contentLength()
                if (contentLength > MAX_HTML_BYTES) {
                    return@withContext Result.failure(
                        IOException("The webpage is too large to parse safely.")
                    )
                }

                val html = readUtf8Bounded(body.byteStream(), MAX_HTML_BYTES)
                if (html.isBlank()) {
                    return@withContext Result.failure(IOException("The webpage returned empty HTML."))
                }

                if (looksLikeBotChallenge(html)) {
                    return@withContext Result.failure(
                        IOException("This website is protected by a bot/captcha challenge and cannot be imported automatically.")
                    )
                }

                val finalUrl = response.request.url.toString()
                val draft = parseHtml(html = html, baseUrl = finalUrl)

                if (draft.commonName.isBlank() && draft.scientificName.isBlank()) {
                    return@withContext Result.failure(
                        IOException("Could not detect a species name on that page. Check that the link points to a species profile.")
                    )
                }

                Result.success(draft)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            Result.failure(IOException("Request timed out after $TIMEOUT_SECONDS seconds. Check your connection or try another site."))
        } catch (e: UnknownHostException) {
            val host = normalizedUrl.toHttpUrlOrNull()?.host ?: rawUrl.trim()
            Result.failure(IOException("Could not reach \"$host\". Check the URL or your internet connection.", e))
        } catch (e: SSLException) {
            Result.failure(IOException("Secure connection (SSL/TLS) failed for this website.", e))
        } catch (e: IOException) {
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Network error while loading the page."
            Result.failure(IOException(msg, e))
        } catch (e: Exception) {
            Result.failure(IOException(e.localizedMessage ?: "Unexpected error while importing species."))
        }
    }

    companion object {
        private const val TIMEOUT_SECONDS = 10L
        private const val CALL_TIMEOUT_SECONDS = 15L
        private const val MAX_HTML_BYTES = 5 * 1024 * 1024 // 5 MB
        private const val LITERS_TO_US_GALLONS = 0.264172
        private const val PPM_PER_DKH_OR_DGH = HardnessUnit.PPM_PER_DEGREE
        private const val MIN_CONTENT_IMAGE_DIMENSION = 140
        private const val MAX_SHORT_TEXT_LENGTH = 240
        private const val MAX_CARE_NOTES_LENGTH = 600
        private const val LILY_ICHTHYOLOGY_HOST = "database.lilyichthyology.com"

        internal const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val BINOMIAL_EXACT_REGEX = Regex("""^[A-Z][a-z]+(?:-[a-z]+)?\s+[a-z]{2,}(?:-[a-z]+)?$""")
        private val BINOMIAL_IN_TEXT_REGEX = Regex("""\b([A-Z][a-z]+(?:-[a-z]+)?\s+[a-z]{2,}(?:-[a-z]+)?)\b""")
        private val PAREN_BINOMIAL_REGEX = Regex("""\(\s*([A-Z][a-z]+(?:-[a-z]+)?\s+[a-z]{2,}(?:-[a-z]+)?)\s*\)""")
        private val BR_TAG_REGEX = Regex("""(?i)<br\s*/?>|\r?\n""")

        private val TITLE_SEPARATORS = listOf(" | ", " — ", " – ", " :: ", " - ", " : ")
        private val IGNORED_SITE_NAMES = setOf(
            "home", "index", "database", "fish", "species", "profile", "page",
            "welcome", "search", "catalog", "catalogue", "results",
            "lily ichthyology", "lily ichthyology database", "fish database"
        )
        private val IGNORED_IMAGE_TOKENS = listOf(
            "favicon", "logo", "sprite", "icon", "badge", "avatar", "placeholder",
            "banner", "pixel", "spacer", "button", "arrow", "loading", "spinner", "flag",
            "facebook", "twitter", "instagram", "youtube", "pinterest", "tiktok"
        )
        private val BOT_CHALLENGE_MARKERS = listOf(
            "cf-browser-verification",
            "just a moment...",
            "checking your browser before accessing",
            "enable javascript and cookies to continue",
            "g-recaptcha",
            "hcaptcha"
        )

        private const val NUMBER_PATTERN = """\d+(?:[.,]\d+)?"""
        private const val RANGE_SEP_PATTERN = """\s*(?:-|–|—|to)\s*"""

        private val SIZE_WITH_UNIT_REGEX = Regex(
            """($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(cm|mm|in(?:ch(?:es)?)?|["”″])(?![a-zA-Z])""",
            RegexOption.IGNORE_CASE
        )
        private val SIZE_FALLBACK_REGEX = Regex(
            """(?:max(?:imum)?\s+)?(?:adult\s+)?(?:size|length|grows\s+(?:up\s+)?to)\s*[:\-–]?\s*(?:up\s+to\s+|about\s+|approx\.?\s*)?($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(cm|mm|in(?:ch(?:es)?)?|["”″])(?![a-zA-Z])""",
            RegexOption.IGNORE_CASE
        )
        private val TEMP_F_REGEX = Regex(
            """($NUMBER_PATTERN)(?:\s*°?\s*F)?(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*°?\s*F\b""",
            RegexOption.IGNORE_CASE
        )
        private val TEMP_C_REGEX = Regex(
            """($NUMBER_PATTERN)(?:\s*°?\s*C)?(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*°?\s*C\b""",
            RegexOption.IGNORE_CASE
        )
        private val TEMP_FALLBACK_REGEX = Regex(
            """(?:water\s+)?temp(?:erature)?\s*[:\-–]?\s*($NUMBER_PATTERN)(?:\s*°?\s*[FC])?(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*°?\s*([FC])\b""",
            RegexOption.IGNORE_CASE
        )
        private val RANGE_NUMBER_REGEX = Regex(
            """($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?"""
        )
        private val PH_FALLBACK_REGEX = Regex(
            """\bpH\s*[:\-–(]?\s*($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?""",
            RegexOption.IGNORE_CASE
        )
        private val GH_FALLBACK_REGEX = Regex(
            """\b(?:dGH|GH|general\s+hardness|total\s+hardness)\s*[:\-–(]?\s*($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(°?\s*dgh|°?\s*dh|ppm|mg/l)?""",
            RegexOption.IGNORE_CASE
        )
        private val KH_FALLBACK_REGEX = Regex(
            """\b(?:dKH|KH|carbonate\s+hardness)\s*[:\-–(]?\s*($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(°?\s*dkh|°?\s*dh|ppm|mg/l)?""",
            RegexOption.IGNORE_CASE
        )
        private val HARDNESS_VALUE_REGEX = Regex(
            """($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(°?\s*dgh|°?\s*dkh|°?\s*dh|ppm|mg/l)?""",
            RegexOption.IGNORE_CASE
        )
        private val TANK_GAL_REGEX = Regex(
            """($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(?:us\s*)?(?:gallons?|gal|g)\b""",
            RegexOption.IGNORE_CASE
        )
        private val TANK_LITER_REGEX = Regex(
            """($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(?:liters?|litres?|l)\b""",
            RegexOption.IGNORE_CASE
        )
        private val TANK_FALLBACK_REGEX = Regex(
            """(?:min(?:imum)?\s+)?(?:tank|aquarium)\s*(?:size|volume)?\s*[:\-–]?\s*($NUMBER_PATTERN)(?:$RANGE_SEP_PATTERN($NUMBER_PATTERN))?\s*(?:us\s*)?(gallons?|gal|liters?|litres?|l)\b""",
            RegexOption.IGNORE_CASE
        )
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        /**
         * Normalizes user-supplied URLs, prepending `https://` when the scheme is omitted.
         * Returns null if the resulting URL is not a valid HTTP/HTTPS URL.
         */
        internal fun normalizeUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

            val candidate = when {
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.contains("://") -> return null // Disallow non-http schemes like file:// or javascript://
                else -> "https://$trimmed"
            }

            val parsed = candidate.toHttpUrlOrNull() ?: return null
            if (parsed.scheme != "http" && parsed.scheme != "https") return null
            if (!parsed.host.contains('.')) return null
            return parsed.toString()
        }

        internal fun parseHtml(html: String, baseUrl: String): ImportedSpeciesDraft {
            val doc = Jsoup.parse(html, baseUrl)
            val host = baseUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.US).orEmpty()

            if (host == LILY_ICHTHYOLOGY_HOST || host.endsWith(".lilyichthyology.com")) {
                parseLilyIchthyology(doc, baseUrl)?.let { return it }
            }

            return parseGenericHtml(doc, baseUrl)
        }

        /**
         * Dedicated extractor for `database.lilyichthyology.com`.
         *
         * Handles the real Bootstrap card template (where the main species `<h1>` outside
         * `<header>` holds the scientific name plus a conservation badge, `<h5 class="common">`
         * holds the common name, and stat cards use `<C>22.2 C</C> - <C>27.8 C</C>` and
         * `<br>`-separated `Parameters` lines) as well as pages where `<h1>` is the common name
         * with an italicized/binomial subtitle immediately below.
         *
         * Returns null only if the document has no recognizable Lily Ichthyology structure,
         * allowing generic scraping to act as a fallback.
         */
        private fun parseLilyIchthyology(doc: Document, baseUrl: String): ImportedSpeciesDraft? {
            val siteName = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim().orEmpty()
            val cardValues = extractLilyCardValues(doc)
            val breadcrumbScientific = doc.selectFirst("nav[aria-label=breadcrumb] .breadcrumb-item.active")
                ?.text()
                ?.cleanSpaces()
                ?.takeIf { it.isNotBlank() && !isGenericSiteName(it, siteName, baseUrl) }

            val speciesHeadingEl = doc.select("h1").firstOrNull { element ->
                val isLayoutHeader = element.parents().any { parent ->
                    parent.tagName().equals("header", ignoreCase = true) ||
                        parent.tagName().equals("nav", ignoreCase = true) ||
                        parent.tagName().equals("footer", ignoreCase = true)
                }
                if (isLayoutHeader) return@firstOrNull false
                val cleaned = headingTextWithoutBadges(element)
                cleaned.length in 2..120 && !isGenericSiteName(cleaned, siteName, baseUrl)
            }
            val speciesHeadingText = speciesHeadingEl?.let(::headingTextWithoutBadges).orEmpty()

            val commonSubtitleEl = doc.selectFirst("h5.common, .common")
                ?.takeIf { el ->
                    el.parents().none { it.tagName().equals("header", ignoreCase = true) }
                }
            val commonSubtitleText = commonSubtitleEl?.text()?.cleanSpaces()
                ?.takeIf { it.length in 2..140 && !isGenericSiteName(it, siteName, baseUrl) }

            val isLilyTemplate = cardValues.isNotEmpty() ||
                commonSubtitleText != null ||
                breadcrumbScientific != null ||
                doc.selectFirst(".header-image-div, .slideshow-container, .photocard") != null
            if (!isLilyTemplate) return null

            val genericLabeledValues = extractLabeledValues(doc)
            val combinedLabeledValues = cardValues + genericLabeledValues

            val genusValue = findLabelValue(cardValues, listOf("genus"))
                ?.cleanSpaces()
                ?.takeIf { it.length >= 2 }

            // Determine whether <h1> holds the scientific name (real Lily template) or common name
            val headingMatchesScientific = speciesHeadingText.isNotBlank() && (
                BINOMIAL_EXACT_REGEX.matches(speciesHeadingText) ||
                    (breadcrumbScientific != null && speciesHeadingText.equals(breadcrumbScientific, ignoreCase = true)) ||
                    (genusValue != null && speciesHeadingText.startsWith("$genusValue ", ignoreCase = true)) ||
                    commonSubtitleText != null
                )

            var rawCommonName = ""
            var rawScientificName: String? = null

            if (headingMatchesScientific) {
                rawScientificName = speciesHeadingText.takeIf { it.isNotBlank() }
                rawCommonName = commonSubtitleText.orEmpty()
            } else if (speciesHeadingText.isNotBlank()) {
                rawCommonName = speciesHeadingText
                rawScientificName = extractSubtitleScientificName(speciesHeadingEl)
            }

            if (rawScientificName.isNullOrBlank()) {
                rawScientificName = extractSubtitleScientificName(speciesHeadingEl)
                    ?: breadcrumbScientific
                    ?: extractScientificName(doc, rawCommonName, combinedLabeledValues)
            }

            if (rawCommonName.isBlank()) {
                rawCommonName = extractCommonName(
                    doc = doc,
                    baseUrl = baseUrl,
                    labeledValues = combinedLabeledValues,
                    preferHeadingOverTitle = true,
                    excludeScientificName = rawScientificName
                )
            }

            // Never let a generic site name leak into commonName
            if (isGenericSiteName(rawCommonName, siteName, baseUrl)) {
                rawCommonName = ""
            }
            val commonName = cleanCommonName(rawCommonName, rawScientificName)
                .takeUnless { isGenericSiteName(it, siteName, baseUrl) }
                .orEmpty()

            val imageUrl = extractLilyImageUrl(doc) ?: extractImageUrl(doc)
            val cleanBodyText = extractCleanVisibleText(doc)

            val (maxSizeCm, maxSizeIn) = extractMaxSize(combinedLabeledValues, cleanBodyText)
            val (minTempF, maxTempF) = extractTempRangeF(
                labeledValues = combinedLabeledValues,
                visibleText = cleanBodyText,
                roundCelsiusToWholeF = true
            )
            val (minPh, maxPh) = extractPhRange(combinedLabeledValues, cleanBodyText)
            val (minGh, maxGh) = extractHardnessRange(
                labeledValues = combinedLabeledValues,
                visibleText = cleanBodyText,
                labelKeys = listOf("general hardness", "total hardness", "dgh", "gh", "water hardness", "hardness"),
                excludeKeys = listOf("carbonate", "kh", "alkalinity"),
                fallbackRegex = GH_FALLBACK_REGEX
            )
            val (minKh, maxKh) = extractHardnessRange(
                labeledValues = combinedLabeledValues,
                visibleText = cleanBodyText,
                labelKeys = listOf("carbonate hardness", "dkh", "kh", "alkalinity"),
                excludeKeys = listOf("general", "gh"),
                fallbackRegex = KH_FALLBACK_REGEX
            )
            val minTankGallons = extractMinTankGallons(combinedLabeledValues, cleanBodyText)
            val diet = extractTextField(
                labeledValues = combinedLabeledValues,
                labelKeys = listOf("diet", "feeding", "food", "nutrition"),
                maxLength = MAX_SHORT_TEXT_LENGTH
            )
            val temperament = extractTextField(
                labeledValues = combinedLabeledValues,
                labelKeys = listOf("temperament", "behavior", "behaviour", "disposition", "aggression", "social"),
                maxLength = MAX_SHORT_TEXT_LENGTH
            )
            val careNotes = extractCareNotes(doc, combinedLabeledValues)

            return buildDraft(
                sourceUrl = baseUrl,
                commonName = commonName,
                scientificName = rawScientificName,
                imageUrl = imageUrl,
                maxSizeCm = maxSizeCm,
                maxSizeIn = maxSizeIn,
                minTempF = minTempF,
                maxTempF = maxTempF,
                minPh = minPh,
                maxPh = maxPh,
                minGh = minGh,
                maxGh = maxGh,
                minKh = minKh,
                maxKh = maxKh,
                minTankGallons = minTankGallons,
                diet = diet,
                temperament = temperament,
                careNotes = careNotes
            )
        }

        private fun parseGenericHtml(doc: Document, baseUrl: String): ImportedSpeciesDraft {
            val labeledValues = extractLabeledValues(doc)

            val rawCommonName = extractCommonName(doc, baseUrl, labeledValues)
            val scientificName = extractScientificName(doc, rawCommonName, labeledValues)
            val commonName = cleanCommonName(rawCommonName, scientificName)
            val imageUrl = extractImageUrl(doc)

            val cleanBodyText = extractCleanVisibleText(doc)

            val (maxSizeCm, maxSizeIn) = extractMaxSize(labeledValues, cleanBodyText)
            val (minTempF, maxTempF) = extractTempRangeF(labeledValues, cleanBodyText)
            val (minPh, maxPh) = extractPhRange(labeledValues, cleanBodyText)
            val (minGh, maxGh) = extractHardnessRange(
                labeledValues = labeledValues,
                visibleText = cleanBodyText,
                labelKeys = listOf("general hardness", "total hardness", "dgh", "gh", "water hardness", "hardness"),
                excludeKeys = listOf("carbonate", "kh", "alkalinity"),
                fallbackRegex = GH_FALLBACK_REGEX
            )
            val (minKh, maxKh) = extractHardnessRange(
                labeledValues = labeledValues,
                visibleText = cleanBodyText,
                labelKeys = listOf("carbonate hardness", "dkh", "kh", "alkalinity"),
                excludeKeys = listOf("general", "gh"),
                fallbackRegex = KH_FALLBACK_REGEX
            )
            val minTankGallons = extractMinTankGallons(labeledValues, cleanBodyText)
            val diet = extractTextField(
                labeledValues = labeledValues,
                labelKeys = listOf("diet", "feeding", "food", "nutrition"),
                maxLength = MAX_SHORT_TEXT_LENGTH
            )
            val temperament = extractTextField(
                labeledValues = labeledValues,
                labelKeys = listOf("temperament", "behavior", "behaviour", "disposition", "aggression", "social"),
                maxLength = MAX_SHORT_TEXT_LENGTH
            )
            val careNotes = extractCareNotes(doc, labeledValues)

            return buildDraft(
                sourceUrl = baseUrl,
                commonName = commonName,
                scientificName = scientificName,
                imageUrl = imageUrl,
                maxSizeCm = maxSizeCm,
                maxSizeIn = maxSizeIn,
                minTempF = minTempF,
                maxTempF = maxTempF,
                minPh = minPh,
                maxPh = maxPh,
                minGh = minGh,
                maxGh = maxGh,
                minKh = minKh,
                maxKh = maxKh,
                minTankGallons = minTankGallons,
                diet = diet,
                temperament = temperament,
                careNotes = careNotes
            )
        }

        private fun buildDraft(
            sourceUrl: String,
            commonName: String,
            scientificName: String?,
            imageUrl: String?,
            maxSizeCm: Double?,
            maxSizeIn: Double?,
            minTempF: Double?,
            maxTempF: Double?,
            minPh: Double?,
            maxPh: Double?,
            minGh: Double?,
            maxGh: Double?,
            minKh: Double?,
            maxKh: Double?,
            minTankGallons: Double?,
            diet: String?,
            temperament: String?,
            careNotes: String?
        ): ImportedSpeciesDraft {
            val normalizedCommon = if (commonName.isNotBlank()) {
                SpeciesNameNormalizer.normalizeCommonName(commonName)
            } else {
                ""
            }
            val normalizedScientific = scientificName?.takeIf { it.isNotBlank() }?.let {
                SpeciesNameNormalizer.normalizeScientificName(it)
            }.orEmpty()

            val missingFields = buildList {
                if (normalizedCommon.isBlank()) add("Common Name")
                if (normalizedScientific.isBlank()) add("Scientific Name")
            }

            return ImportedSpeciesDraft(
                sourceUrl = sourceUrl,
                commonName = normalizedCommon,
                scientificName = normalizedScientific,
                imageUrl = imageUrl,
                maxSizeCm = maxSizeCm,
                maxSizeIn = maxSizeIn,
                minTempF = minTempF,
                maxTempF = maxTempF,
                minPh = minPh,
                maxPh = maxPh,
                minGh = minGh,
                maxGh = maxGh,
                minKh = minKh,
                maxKh = maxKh,
                minTankGallons = minTankGallons,
                diet = diet,
                temperament = temperament,
                careNotes = careNotes,
                missingRequiredFields = missingFields
            )
        }

        private fun headingTextWithoutBadges(heading: Element): String {
            val clone = heading.clone()
            clone.select(".badge, span.badge, .vote-button-display, script, style").remove()
            return clone.text().cleanSpaces()
        }

        private fun extractSubtitleScientificName(heading: Element?): String? {
            if (heading == null) return null
            var sibling = heading.nextElementSibling()
            var checked = 0
            while (sibling != null && checked < 3) {
                if (sibling.tagName().equals("h3", ignoreCase = true) ||
                    sibling.hasClass("card")
                ) {
                    break
                }
                for (tag in sibling.select("em, i")) {
                    extractExactBinomial(tag.text())?.let { return it }
                    extractBinomialFromString(tag.text())?.let { return it }
                }
                val text = sibling.text().cleanSpaces()
                if (text.length <= 80) {
                    extractExactBinomial(text)?.let { return it }
                    extractBinomialFromString(text)?.let { return it }
                }
                sibling = sibling.nextElementSibling()
                checked++
            }
            return null
        }

        private fun extractLilyCardValues(doc: Document): List<Pair<String, String>> {
            val pairs = mutableListOf<Pair<String, String>>()
            for (card in doc.select(".card")) {
                val title = card.selectFirst(".card-header .card-title, .card-title")
                    ?.text()
                    ?.cleanLabel()
                    ?.takeIf { it.length in 2..60 }
                    ?: continue

                val bodyParagraph = card.selectFirst(".card-body p.card-text")
                    ?: card.selectFirst(".card-body")
                    ?: continue

                val bodyClone = bodyParagraph.clone()
                bodyClone.select(".card-text-org, .vote-button-display, script, style").remove()
                val fullText = bodyClone.text().cleanSpaces()
                if (fullText.isNotEmpty()) {
                    pairs += title to fullText
                }

                // Split <br>-separated sub-lines (e.g. "pH: 6.0 - 7.5...<br>KH: 2 - 15 dKH<br>Minimum tank size: 15 gallons")
                val rawHtmlLines = bodyClone.html().split(BR_TAG_REGEX)
                for (lineHtml in rawHtmlLines) {
                    val lineText = Jsoup.parseBodyFragment(lineHtml).text().cleanSpaces()
                    if (lineText.length !in 4..280) continue
                    val colonIndex = lineText.indexOf(':')
                    if (colonIndex in 2..40) {
                        val key = lineText.substring(0, colonIndex).cleanLabel()
                        val value = lineText.substring(colonIndex + 1).cleanSpaces()
                        if (key.split(' ').size <= 4 && value.isNotEmpty()) {
                            pairs += key to value
                        }
                    }
                }
            }
            return pairs
        }

        private fun extractLilyImageUrl(doc: Document): String? {
            val selectors = listOf(
                ".header-image-div img",
                ".slideshow-container .mySlides img",
                ".slideshow-container img",
                ".photocard img"
            )
            for (selector in selectors) {
                for (img in doc.select(selector)) {
                    val resolved = resolveImgUrl(img) ?: continue
                    if (isCandidateContentImage(resolved)) {
                        return resolved
                    }
                }
            }
            return null
        }

        private fun readUtf8Bounded(stream: java.io.InputStream, maxBytes: Int): String {
            stream.use { input ->
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        throw IOException("The webpage is too large to parse safely.")
                    }
                    out.write(buffer, 0, read)
                }
                return out.toString(Charsets.UTF_8.name())
            }
        }

        private fun looksLikeBotChallenge(html: String): Boolean {
            if (html.length > 30_000) return false
            val lower = html.lowercase(Locale.US)
            return BOT_CHALLENGE_MARKERS.any { lower.contains(it) } &&
                !lower.contains("<h1")
        }

        private fun extractCommonName(
            doc: Document,
            baseUrl: String,
            labeledValues: List<Pair<String, String>>,
            preferHeadingOverTitle: Boolean = true,
            excludeScientificName: String? = null
        ): String {
            val siteName = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim().orEmpty()
            val hostRoot = baseUrl.toHttpUrlOrNull()?.host
                ?.removePrefix("www.")
                ?.removePrefix("database.")
                ?.substringBefore('.')
                .orEmpty()

            fun isUsableCommonCandidate(candidate: String): Boolean {
                val trimmed = candidate.cleanSpaces()
                if (trimmed.length !in 2..100) return false
                if (isGenericSiteName(trimmed, siteName, baseUrl)) return false
                if (!excludeScientificName.isNullOrBlank() &&
                    trimmed.equals(excludeScientificName, ignoreCase = true)
                ) return false
                return true
            }

            findLabelValue(
                labeledValues,
                listOf("common name", "popular name", "name"),
                excludeKeys = listOf("scientific", "latin", "binomial", "botanical", "species", "family", "order", "genus", "site", "file", "image", "author", "user")
            )
                ?.takeIf(::isUsableCommonCandidate)
                ?.let { return it }

            val rawTitle = doc.title().cleanSpaces()
            val rawH1 = doc.select("h1").firstOrNull { element ->
                val isLayoutHeader = element.parents().any { parent ->
                    parent.tagName().equals("header", ignoreCase = true) ||
                        parent.tagName().equals("nav", ignoreCase = true) ||
                        parent.tagName().equals("footer", ignoreCase = true)
                }
                if (isLayoutHeader) return@firstOrNull false
                val text = headingTextWithoutBadges(element)
                isUsableCommonCandidate(text)
            }?.let(::headingTextWithoutBadges).orEmpty()
            val rawOgTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.cleanSpaces().orEmpty()

            val cleanedTitle = stripSiteSuffix(rawTitle, siteName, hostRoot)
            val cleanedH1 = stripSiteSuffix(rawH1, siteName, hostRoot)
            val cleanedOgTitle = stripSiteSuffix(rawOgTitle, siteName, hostRoot)

            val ordered = if (preferHeadingOverTitle) {
                listOf(cleanedH1, cleanedOgTitle, cleanedTitle)
            } else {
                listOf(cleanedTitle, cleanedH1, cleanedOgTitle)
            }

            return ordered.firstOrNull(::isUsableCommonCandidate).orEmpty()
        }

        private fun stripSiteSuffix(raw: String, siteName: String, hostRoot: String): String {
            var current = raw.cleanSpaces()
            if (current.isEmpty()) return ""

            for (sep in TITLE_SEPARATORS) {
                val idx = current.lastIndexOf(sep)
                if (idx > 1) {
                    val left = current.substring(0, idx).trim()
                    val right = current.substring(idx + sep.length).trim()
                    val rightLower = right.lowercase(Locale.US)
                    val matchesSite = (siteName.isNotBlank() && rightLower.contains(siteName.lowercase(Locale.US))) ||
                        (hostRoot.length >= 4 && rightLower.replace(" ", "").contains(hostRoot.lowercase(Locale.US))) ||
                        rightLower.contains("lily ichthyology") ||
                        rightLower.contains("ichthyology") ||
                        rightLower.contains("fishbase") ||
                        rightLower.contains("database") ||
                        rightLower.contains("aquarium") ||
                        rightLower.contains("seriously fish") ||
                        rightLower.contains("wikipedia") ||
                        rightLower.contains("planetcatfish") ||
                        rightLower.contains("fish profile") ||
                        rightLower.contains("care guide") ||
                        rightLower.contains("species profile") ||
                        sep == " | " || sep == " — " || sep == " :: " ||
                        (sep == " - " && right.split(' ').size <= 4)
                    if (matchesSite && left.length >= 2) {
                        current = left
                    }
                }
            }
            return current.trim()
        }

        private fun cleanCommonName(rawCommonName: String, scientificName: String?): String {
            var name = rawCommonName.cleanSpaces()
            if (name.isEmpty()) return ""

            if (!scientificName.isNullOrBlank()) {
                val parenMatch = Regex("""\s*\(\s*${Regex.escape(scientificName)}\s*\)\s*$""", RegexOption.IGNORE_CASE)
                name = name.replace(parenMatch, "").trim()
                val trailMatch = Regex("""\s*[-–—,:]\s*${Regex.escape(scientificName)}\s*$""", RegexOption.IGNORE_CASE)
                name = name.replace(trailMatch, "").trim()
            }

            // Strip generic suffix like "Care Guide" / "Care Sheet" / "Fish Profile"
            name = name.replace(
                Regex("""\s+(?:care\s+(?:guide|sheet|profile)|species\s+profile|fish\s+profile)\s*$""", RegexOption.IGNORE_CASE),
                ""
            ).trim()
            return name
        }

        private fun extractScientificName(
            doc: Document,
            rawCommonName: String,
            labeledValues: List<Pair<String, String>>
        ): String? {
            // 1. Explicit label rows ("Scientific Name", "Binomial", "Latin Name")
            findLabelValue(
                labeledValues,
                listOf("scientific name", "binomial name", "binomial", "latin name", "species name", "taxonomy")
            )?.let { value ->
                extractBinomialFromString(value)?.let { return it }
            }

            // 2. Parenthesized binomial in heading or common name
            val headingTexts = buildList {
                add(rawCommonName)
                doc.select("h1, h2").take(3).forEach { add(it.text()) }
                doc.selectFirst("meta[property=og:title]")?.attr("content")?.let { add(it) }
                add(doc.title())
            }
            for (text in headingTexts) {
                PAREN_BINOMIAL_REGEX.find(text.cleanSpaces())?.groupValues?.getOrNull(1)?.let { return it }
            }

            // 3. <i> or <em> tags inside/near headings (h1-h3 and their parent container)
            val headingContainers = mutableSetOf<Element>()
            doc.select("h1, h2").take(3).forEach { heading ->
                headingContainers.add(heading)
                heading.parent()?.let { headingContainers.add(it) }
                heading.nextElementSibling()?.let { headingContainers.add(it) }
            }
            for (container in headingContainers) {
                for (tag in container.select("i, em")) {
                    extractExactBinomial(tag.text())?.let { return it }
                }
            }

            // 4. First matching <i> or <em> in main/article/body
            val mainScope = doc.selectFirst("main, article, [role=main]") ?: doc.body()
            for (tag in mainScope.select("i, em")) {
                extractExactBinomial(tag.text())?.let { return it }
            }

            // 5. Fallback: exact binomial inside <h2> / subtitle near <h1>
            doc.selectFirst("h1")?.nextElementSibling()?.let { sibling ->
                val text = sibling.text().cleanSpaces()
                if (text.length <= 60) {
                    extractExactBinomial(text)?.let { return it }
                }
            }

            return null
        }

        private fun extractExactBinomial(raw: String): String? {
            val cleaned = raw.cleanSpaces().trim(',', '.', ';', ':', '(', ')', '[', ']')
            return cleaned.takeIf { BINOMIAL_EXACT_REGEX.matches(it) }
        }

        private fun extractBinomialFromString(raw: String): String? {
            val cleaned = raw.cleanSpaces()
            extractExactBinomial(cleaned)?.let { return it }
            return BINOMIAL_IN_TEXT_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
        }

        private fun extractImageUrl(doc: Document): String? {
            // 1. Open Graph / Twitter Card image
            val metaSelectors = listOf(
                "meta[property=og:image]",
                "meta[property=og:image:secure_url]",
                "meta[name=twitter:image]",
                "meta[name=twitter:image:src]"
            )
            for (selector in metaSelectors) {
                val meta = doc.selectFirst(selector) ?: continue
                val resolved = meta.absUrl("content").trim()
                    .ifBlank { meta.attr("content").trim().takeIf { it.startsWith("http") }.orEmpty() }
                if (isCandidateContentImage(resolved)) {
                    return resolved
                }
            }

            // 2. First large content image inside main/article or document body
            val scope = doc.selectFirst("main, article, [role=main], .species-profile, .fish-profile") ?: doc.body()

            val imgs = scope.select("img")
            var fallbackCandidate: String? = null
            for (img in imgs) {
                val candidate = resolveImgUrl(img) ?: continue
                if (!isCandidateContentImage(candidate)) continue

                val width = img.attr("width").filter { it.isDigit() }.toIntOrNull()
                val height = img.attr("height").filter { it.isDigit() }.toIntOrNull()
                if ((width != null && width < MIN_CONTENT_IMAGE_DIMENSION) ||
                    (height != null && height < MIN_CONTENT_IMAGE_DIMENSION)
                ) {
                    continue
                }
                if (width != null || height != null) {
                    return candidate
                }
                if (fallbackCandidate == null) {
                    fallbackCandidate = candidate
                }
            }
            return fallbackCandidate
        }

        private fun resolveImgUrl(img: Element): String? {
            val attrs = listOf("src", "data-src", "data-lazy-src", "data-original")
            for (attr in attrs) {
                val abs = img.absUrl(attr).trim()
                if (abs.startsWith("http://") || abs.startsWith("https://")) return abs
            }
            val srcset = img.attr("srcset").trim()
            if (srcset.isNotEmpty()) {
                val firstEntry = srcset.split(',').firstOrNull()?.trim()?.substringBefore(' ').orEmpty()
                if (firstEntry.startsWith("http://") || firstEntry.startsWith("https://")) return firstEntry
                val baseUri = img.baseUri()
                if (baseUri.isNotBlank() && firstEntry.isNotBlank()) {
                    val resolved = runCatching { baseUri.toHttpUrlOrNull()?.resolve(firstEntry)?.toString() }.getOrNull()
                    if (!resolved.isNullOrBlank()) return resolved
                }
            }
            return null
        }

        private fun isCandidateContentImage(url: String): Boolean {
            if (url.isBlank()) return false
            if (!url.startsWith("http://") && !url.startsWith("https://")) return false
            val lower = url.lowercase(Locale.US)
            if (lower.startsWith("data:") || lower.endsWith(".svg") || lower.contains(".svg?")) return false
            return IGNORED_IMAGE_TOKENS.none { token ->
                lower.contains("/$token") || lower.contains("${token}_") || lower.contains("-$token") ||
                    lower.contains("$token.")
            }
        }

        private fun extractLabeledValues(doc: Document): List<Pair<String, String>> {
            val pairs = mutableListOf<Pair<String, String>>()

            // Table rows: <tr><th>Label</th><td>Value</td></tr> or <tr><td>Label</td><td>Value</td></tr>
            for (row in doc.select("tr")) {
                val cells = row.select("> th, > td")
                if (cells.size >= 2) {
                    val key = cells[0].text().cleanLabel()
                    val value = cells[1].text().cleanSpaces()
                    if (key.length in 2..60 && value.isNotEmpty()) {
                        pairs += key to value
                    }
                }
            }

            // Definition lists: <dt>Label</dt><dd>Value</dd>
            for (dt in doc.select("dt")) {
                val dd = dt.nextElementSibling()
                if (dd != null && dd.tagName().equals("dd", ignoreCase = true)) {
                    val key = dt.text().cleanLabel()
                    val value = dd.text().cleanSpaces()
                    if (key.length in 2..60 && value.isNotEmpty()) {
                        pairs += key to value
                    }
                }
            }

            // Inline "Label: Value" entries inside list items, paragraphs, and compact divs
            for (el in doc.select("li, p, div")) {
                if (el.children().size > 3) continue
                val text = el.text().cleanSpaces()
                if (text.length !in 5..280) continue
                val colonIndex = text.indexOf(':')
                if (colonIndex in 2..40) {
                    val key = text.substring(0, colonIndex).cleanLabel()
                    val value = text.substring(colonIndex + 1).cleanSpaces()
                    if (key.split(' ').size <= 4 && value.isNotEmpty()) {
                        pairs += key to value
                    }
                }
            }

            return pairs
        }

        private fun extractCleanVisibleText(doc: Document): String {
            val clone = doc.clone()
            clone.select("script, style, noscript, svg, nav, footer").remove()
            return clone.body().text().cleanSpaces()
        }

        private fun extractMaxSize(
            labeledValues: List<Pair<String, String>>,
            visibleText: String
        ): Pair<Double?, Double?> {
            val labelValue = findLabelValue(
                labeledValues,
                listOf("max size", "max length", "maximum size", "maximum length", "adult size", "adult length", "total length", "standard length", "size", "length"),
                excludeKeys = listOf("tank", "aquarium", "fin")
            )
            if (labelValue != null) {
                parseSizeToCmAndIn(labelValue)?.let { return it }
            }

            SIZE_FALLBACK_REGEX.find(visibleText)?.let { match ->
                val rawFirst = parseDecimal(match.groupValues[1]) ?: return@let
                val rawSecond = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal)
                val maxVal = listOfNotNull(rawFirst, rawSecond).maxOrNull() ?: return@let
                val unit = match.groupValues[3]
                return convertSizePair(maxVal, unit) ?: (null to null)
            }

            return null to null
        }

        private fun parseSizeToCmAndIn(text: String): Pair<Double, Double>? {
            val matches = SIZE_WITH_UNIT_REGEX.findAll(text).toList()
            if (matches.isEmpty()) return null

            // Prefer cm if available, otherwise inches/mm
            val preferred = matches.firstOrNull { it.groupValues[3].lowercase(Locale.US).startsWith("cm") }
                ?: matches.first()
            val first = parseDecimal(preferred.groupValues[1]) ?: return null
            val second = preferred.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal)
            val maxVal = listOfNotNull(first, second).maxOrNull() ?: return null
            return convertSizePair(maxVal, preferred.groupValues[3])
        }

        private fun convertSizePair(value: Double, unitRaw: String): Pair<Double, Double>? {
            if (value <= 0.0) return null
            val unit = unitRaw.lowercase(Locale.US)
            val cm = when {
                unit.startsWith("cm") -> value
                unit.startsWith("mm") -> value / 10.0
                unit.startsWith("in") || unit == "\"" || unit == "”" || unit == "″" ->
                    value * ImportedSpeciesDraft.CM_PER_INCH
                else -> return null
            }
            if (cm !in 0.3..500.0) return null
            val inches = cm / ImportedSpeciesDraft.CM_PER_INCH
            return ImportedSpeciesDraft.roundOneDecimal(cm) to ImportedSpeciesDraft.roundOneDecimal(inches)
        }

        private fun extractTempRangeF(
            labeledValues: List<Pair<String, String>>,
            visibleText: String,
            roundCelsiusToWholeF: Boolean = false
        ): Pair<Double?, Double?> {
            val labelValue = findLabelValue(
                labeledValues,
                listOf("temperature range", "water temperature", "water temp", "temperature", "temp")
            )
            if (labelValue != null) {
                parseTempRangeF(labelValue, roundCelsiusToWholeF = roundCelsiusToWholeF)?.let { return it }
            }

            TEMP_FALLBACK_REGEX.find(visibleText)?.let { match ->
                val v1 = parseDecimal(match.groupValues[1]) ?: return@let
                val v2 = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal) ?: v1
                val unit = match.groupValues[3].uppercase(Locale.US)
                return normalizeTempPairToF(
                    v1 = v1,
                    v2 = v2,
                    isCelsius = unit == "C",
                    roundCelsiusToWholeF = roundCelsiusToWholeF
                ) ?: (null to null)
            }

            return null to null
        }

        private fun parseTempRangeF(text: String, roundCelsiusToWholeF: Boolean = false): Pair<Double, Double>? {
            TEMP_F_REGEX.find(text)?.let { match ->
                val v1 = parseDecimal(match.groupValues[1])
                val v2 = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal) ?: v1
                if (v1 != null && v2 != null) {
                    normalizeTempPairToF(v1, v2, isCelsius = false, roundCelsiusToWholeF = false)?.let { return it }
                }
            }
            TEMP_C_REGEX.find(text)?.let { match ->
                val v1 = parseDecimal(match.groupValues[1])
                val v2 = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal) ?: v1
                if (v1 != null && v2 != null) {
                    normalizeTempPairToF(
                        v1 = v1,
                        v2 = v2,
                        isCelsius = true,
                        roundCelsiusToWholeF = roundCelsiusToWholeF
                    )?.let { return it }
                }
            }
            return null
        }

        private fun normalizeTempPairToF(
            v1: Double,
            v2: Double,
            isCelsius: Boolean,
            roundCelsiusToWholeF: Boolean = false
        ): Pair<Double, Double>? {
            val rawMin = minOf(v1, v2)
            val rawMax = maxOf(v1, v2)
            val minF = if (isCelsius) (rawMin * 9.0 / 5.0) + 32.0 else rawMin
            val maxF = if (isCelsius) (rawMax * 9.0 / 5.0) + 32.0 else rawMax
            if (minF !in 32.0..115.0 || maxF !in 32.0..115.0) return null
            return if (isCelsius && roundCelsiusToWholeF) {
                minF.roundToInt().toDouble() to maxF.roundToInt().toDouble()
            } else {
                ImportedSpeciesDraft.roundOneDecimal(minF) to ImportedSpeciesDraft.roundOneDecimal(maxF)
            }
        }

        private fun extractPhRange(
            labeledValues: List<Pair<String, String>>,
            visibleText: String
        ): Pair<Double?, Double?> {
            val labelValue = findLabelValue(
                labeledValues,
                listOf("ph range", "water ph", "ph", "acidity")
            )
            if (labelValue != null) {
                parseBoundedRange(labelValue, 0.0, 14.0)?.let { return it }
            }
            PH_FALLBACK_REGEX.find(visibleText)?.let { match ->
                val v1 = parseDecimal(match.groupValues[1]) ?: return@let
                val v2 = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal) ?: v1
                val min = minOf(v1, v2)
                val max = maxOf(v1, v2)
                if (min in 0.0..14.0 && max in 0.0..14.0) {
                    return ImportedSpeciesDraft.roundOneDecimal(min) to ImportedSpeciesDraft.roundOneDecimal(max)
                }
            }
            return null to null
        }

        private fun extractHardnessRange(
            labeledValues: List<Pair<String, String>>,
            visibleText: String,
            labelKeys: List<String>,
            excludeKeys: List<String>,
            fallbackRegex: Regex
        ): Pair<Double?, Double?> {
            val labelValue = findLabelValue(labeledValues, labelKeys, excludeKeys)
            if (labelValue != null) {
                parseHardnessText(labelValue)?.let { return it }
            }
            fallbackRegex.find(visibleText)?.let { match ->
                val v1 = parseDecimal(match.groupValues[1]) ?: return@let
                val v2 = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal) ?: v1
                val unit = match.groupValues[3]
                return normalizeHardnessPair(v1, v2, unit) ?: (null to null)
            }
            return null to null
        }

        private fun parseHardnessText(text: String): Pair<Double, Double>? {
            val match = HARDNESS_VALUE_REGEX.find(text) ?: return null
            val v1 = parseDecimal(match.groupValues[1]) ?: return null
            val v2 = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal) ?: v1
            return normalizeHardnessPair(v1, v2, match.groupValues[3])
        }

        private fun normalizeHardnessPair(v1: Double, v2: Double, unitRaw: String): Pair<Double, Double>? {
            val unit = unitRaw.lowercase(Locale.US)
            val isPpm = unit.contains("ppm") || unit.contains("mg/l")
            val min = minOf(v1, v2).let { if (isPpm) it / PPM_PER_DKH_OR_DGH else it }
            val max = maxOf(v1, v2).let { if (isPpm) it / PPM_PER_DKH_OR_DGH else it }
            if (min !in 0.0..60.0 || max !in 0.0..60.0) return null
            return ImportedSpeciesDraft.roundOneDecimal(min) to ImportedSpeciesDraft.roundOneDecimal(max)
        }

        private fun extractMinTankGallons(
            labeledValues: List<Pair<String, String>>,
            visibleText: String
        ): Double? {
            val labelValue = findLabelValue(
                labeledValues,
                listOf("minimum tank size", "min tank size", "min tank", "tank size", "aquarium size", "minimum aquarium", "tank volume", "recommended tank")
            )
            if (labelValue != null) {
                parseTankGallons(labelValue)?.let { return it }
            }

            TANK_FALLBACK_REGEX.find(visibleText)?.let { match ->
                val v1 = parseDecimal(match.groupValues[1]) ?: return@let
                val unit = match.groupValues[3].lowercase(Locale.US)
                val gallons = if (unit.startsWith("l")) v1 * LITERS_TO_US_GALLONS else v1
                if (gallons in 0.5..10_000.0) {
                    return ImportedSpeciesDraft.roundOneDecimal(gallons)
                }
            }
            return null
        }

        private fun parseTankGallons(text: String): Double? {
            TANK_GAL_REGEX.find(text)?.let { match ->
                val v = parseDecimal(match.groupValues[1])
                if (v != null && v in 0.5..10_000.0) return ImportedSpeciesDraft.roundOneDecimal(v)
            }
            TANK_LITER_REGEX.find(text)?.let { match ->
                val v = parseDecimal(match.groupValues[1])
                val gal = v?.times(LITERS_TO_US_GALLONS)
                if (gal != null && gal in 0.5..10_000.0) return ImportedSpeciesDraft.roundOneDecimal(gal)
            }
            return null
        }

        private fun extractTextField(
            labeledValues: List<Pair<String, String>>,
            labelKeys: List<String>,
            maxLength: Int
        ): String? {
            val value = findLabelValue(labeledValues, labelKeys) ?: return null
            val cleaned = value.cleanSpaces()
            if (cleaned.length < 2) return null
            return if (cleaned.length > maxLength) cleaned.take(maxLength - 1).trimEnd() + "…" else cleaned
        }

        private fun extractCareNotes(doc: Document, labeledValues: List<Pair<String, String>>): String? {
            findLabelValue(
                labeledValues,
                listOf("care notes", "care", "notes", "maintenance", "habitat", "other information", "description", "overview", "summary")
            )?.takeIf { it.length >= 15 }?.let { raw ->
                return truncateText(raw, MAX_CARE_NOTES_LENGTH)
            }

            val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content")?.cleanSpaces()
                ?.takeIf { it.length >= 30 }
                ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.cleanSpaces()
                    ?.takeIf { it.length >= 30 }
            if (metaDesc != null) {
                return truncateText(metaDesc, MAX_CARE_NOTES_LENGTH)
            }

            val scope = doc.selectFirst("main, article, [role=main]") ?: doc.body()
            val candidateParagraphs = scope.select("p")
                .map { it.text().cleanSpaces() }
                .filter { it.length >= 50 && !looksLikeCookieOrBoilerplate(it) }
            val proseParagraph = candidateParagraphs.firstOrNull { text ->
                text.count { it == ':' } < 3
            } ?: candidateParagraphs.firstOrNull()
            return proseParagraph?.let { truncateText(it, MAX_CARE_NOTES_LENGTH) }
        }

        private fun parseBoundedRange(text: String, minAllowed: Double, maxAllowed: Double): Pair<Double, Double>? {
            val match = RANGE_NUMBER_REGEX.find(text) ?: return null
            val v1 = parseDecimal(match.groupValues[1]) ?: return null
            val v2 = match.groupValues[2].takeIf { it.isNotBlank() }?.let(::parseDecimal) ?: v1
            val min = minOf(v1, v2)
            val max = maxOf(v1, v2)
            if (min !in minAllowed..maxAllowed || max !in minAllowed..maxAllowed) return null
            return ImportedSpeciesDraft.roundOneDecimal(min) to ImportedSpeciesDraft.roundOneDecimal(max)
        }

        private fun findLabelValue(
            labeledValues: List<Pair<String, String>>,
            candidateKeys: List<String>,
            excludeKeys: List<String> = emptyList()
        ): String? {
            // Exact match pass first
            for (candidate in candidateKeys) {
                val exact = labeledValues.firstOrNull { (key, _) ->
                    key == candidate && excludeKeys.none { ex -> key.contains(ex) }
                }
                if (exact != null) return exact.second
            }
            // Contains match pass
            for (candidate in candidateKeys) {
                val partial = labeledValues.firstOrNull { (key, _) ->
                    key.contains(candidate) &&
                        excludeKeys.none { ex -> key.contains(ex) } &&
                        // Avoid matching "ph" inside words like "photo", "morph", "amphibian", "graph"
                        (candidate.length > 2 || Regex("""\b${Regex.escape(candidate)}\b""").containsMatchIn(key))
                }
                if (partial != null) return partial.second
            }
            return null
        }

        private fun parseDecimal(raw: String): Double? =
            raw.trim().replace(',', '.').toDoubleOrNull()

        private fun truncateText(text: String, maxLength: Int): String {
            val cleaned = text.cleanSpaces()
            return if (cleaned.length > maxLength) cleaned.take(maxLength - 1).trimEnd() + "…" else cleaned
        }

        private fun isGenericSiteName(text: String, siteName: String, baseUrl: String): Boolean {
            val lower = text.cleanSpaces().lowercase(Locale.US)
            if (lower.isEmpty() || lower in IGNORED_SITE_NAMES) return true
            val normalizedSiteName = siteName.cleanSpaces().lowercase(Locale.US)
            if (normalizedSiteName.isNotEmpty() && lower == normalizedSiteName) return true
            val host = baseUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.US).orEmpty()
            val hostRoot = host.removePrefix("www.").removePrefix("database.").substringBefore('.')
            if (hostRoot.length >= 5) {
                val compactText = lower.replace(" ", "")
                if (compactText == hostRoot || compactText == "${hostRoot}database") return true
            }
            return false
        }

        private fun looksLikeCookieOrBoilerplate(text: String): Boolean {
            val lower = text.lowercase(Locale.US)
            return lower.contains("cookie") ||
                lower.contains("all rights reserved") ||
                lower.contains("privacy policy") ||
                lower.contains("subscribe to our newsletter")
        }

        private fun String.cleanSpaces(): String =
            this.replace('\u00A0', ' ').replace(MULTI_SPACE_REGEX, " ").trim()

        private fun String.cleanLabel(): String =
            this.cleanSpaces().trimEnd(':', '-', '–', '—').lowercase(Locale.US)
    }
}
