package com.mindcore.oss.ocr

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import com.mindcore.oss.ai.ScreenshotCategory
import com.mindcore.oss.settings.ThemePreferences
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.regex.Pattern

/**
 * Deterministic, zero-dependency local extractor for flight tickets, travel bookings,
 * event tickets, meetings, and scheduled reminders from OCR text.
 *
 * Ensures tickets and upcoming reminders (e.g. "Guwahati -> Montreal" flights) are
 * always detected, categorized as `event_ticket`, given a structured ISO-8601
 * `detected_datetime` and `reminder_snippet`, and persisted to SQLite even when
 * Cloud AI is disabled or the local LiteRT-LM model fails to initialize.
 */
object TicketReminderExtractor {

    private const val TAG = "TicketReminderExtractor"
    private const val PLACES_ASSET_PATH = "config/travel_places.json"
    private const val KEYWORDS_ASSET_PATH = "config/ticket_keywords.json"

    private data class TravelPlacesConfig(
        val iataToCity: Map<String, String> = emptyMap(),
        val cityToIata: Map<String, String> = emptyMap(),
        val iataFalsePositives: Set<String> = emptySet(),
        val knownCityNames: List<String> = emptyList()
    )

    private data class TicketKeywordsConfig(
        val flightStrongKeywords: List<String> = emptyList(),
        val eventTicketKeywords: List<String> = emptyList(),
        val encyclopedicContextIndicators: List<String> = emptyList(),
        val flightNumberRegex: Regex? = null,
        val monthMap: Map<String, Int> = emptyMap(),
        val departContextWords: List<String> = emptyList(),
        val reminderContextWords: List<String> = emptyList(),
        val reminderGlobalPhrases: List<String> = emptyList(),
        val arrivalContextWords: List<String> = emptyList(),
        val bookingContextWords: List<String> = emptyList()
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedPlaces: TravelPlacesConfig? = null

    @Volatile
    private var cachedKeywords: TicketKeywordsConfig? = null

    /**
     * Stores the application context without reading or parsing any JSON asset at startup.
     * Both [PLACES_ASSET_PATH] and [KEYWORDS_ASSET_PATH] load lazily on first extraction and
     * stay cached in memory for subsequent background processing.
     */
    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private fun places(): TravelPlacesConfig {
        cachedPlaces?.let { return it }
        val ctx = appContext ?: return TravelPlacesConfig()
        return synchronized(this) {
            cachedPlaces ?: loadTravelPlaces(ctx).also { cachedPlaces = it }
        }
    }

    private fun keywords(): TicketKeywordsConfig {
        cachedKeywords?.let { return it }
        val ctx = appContext ?: return TicketKeywordsConfig()
        return synchronized(this) {
            cachedKeywords ?: loadTicketKeywords(ctx).also { cachedKeywords = it }
        }
    }

    private val IATA_TO_CITY: Map<String, String>
        get() = places().iataToCity

    private val IATA_FALSE_POSITIVES: Set<String>
        get() = places().iataFalsePositives

    private val KNOWN_CITY_NAMES: List<String>
        get() = places().knownCityNames

    private val CITY_TO_IATA: Map<String, String>
        get() = places().cityToIata

    private val FLIGHT_STRONG_KEYWORDS: List<String>
        get() = keywords().flightStrongKeywords

    private val EVENT_TICKET_KEYWORDS: List<String>
        get() = keywords().eventTicketKeywords

    private val ENCYCLOPEDIC_CONTEXT_INDICATORS: List<String>
        get() = keywords().encyclopedicContextIndicators

    private val FLIGHT_NUMBER_REGEX: Regex?
        get() = keywords().flightNumberRegex

    private val MONTH_MAP: Map<String, Int>
        get() = keywords().monthMap

    private val DEPART_CONTEXT_WORDS: List<String>
        get() = keywords().departContextWords

    private val REMINDER_CONTEXT_WORDS: List<String>
        get() = keywords().reminderContextWords

    private val REMINDER_GLOBAL_PHRASES: List<String>
        get() = keywords().reminderGlobalPhrases

    private val ARRIVAL_CONTEXT_WORDS: List<String>
        get() = keywords().arrivalContextWords

    private val BOOKING_CONTEXT_WORDS: List<String>
        get() = keywords().bookingContextWords

    private fun loadTicketKeywords(context: Context): TicketKeywordsConfig {
        return runCatching {
            val raw = context.assets.open(KEYWORDS_ASSET_PATH).bufferedReader().use { it.readText() }
            val json = JSONObject(raw)

            fun readStrings(key: String): List<String> {
                val arr = json.optJSONArray(key) ?: return emptyList()
                return buildList {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }

            val carrierCodes = readStrings("carrierCodes")
                .map { Regex.escape(it.trim()) }
                .filter { it.isNotEmpty() }
            val flightRegex = if (carrierCodes.isNotEmpty()) {
                Regex("""\b(${carrierCodes.joinToString("|")})\s?-?\s?(\d{2,4})\b""")
            } else {
                null
            }

            val months = buildMap<String, Int> {
                val obj = json.optJSONObject("monthMap") ?: return@buildMap
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next().trim().lowercase(Locale.US)
                    val idx = obj.optInt(key, -1)
                    if (key.isNotEmpty() && idx in 0..11) put(key, idx)
                }
            }

            TicketKeywordsConfig(
                flightStrongKeywords = readStrings("flightStrongKeywords"),
                eventTicketKeywords = readStrings("eventTicketKeywords"),
                encyclopedicContextIndicators = readStrings("encyclopedicContextIndicators"),
                flightNumberRegex = flightRegex,
                monthMap = months,
                departContextWords = readStrings("departContextWords"),
                reminderContextWords = readStrings("reminderContextWords"),
                reminderGlobalPhrases = readStrings("reminderGlobalPhrases"),
                arrivalContextWords = readStrings("arrivalContextWords"),
                bookingContextWords = readStrings("bookingContextWords")
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to load $KEYWORDS_ASSET_PATH", err)
        }.getOrDefault(TicketKeywordsConfig())
    }

    private fun loadTravelPlaces(context: Context): TravelPlacesConfig {
        return runCatching {
            val raw = context.assets.open(PLACES_ASSET_PATH).bufferedReader().use { it.readText() }
            val json = JSONObject(raw)

            val iataMap = buildMap<String, String> {
                val obj = json.optJSONObject("iataToCity") ?: return@buildMap
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val code = keys.next().trim().uppercase(Locale.US)
                    val city = obj.optString(code).trim()
                    if (code.isNotEmpty() && city.isNotEmpty()) put(code, city)
                }
            }

            val cityToIata = buildMap<String, String> {
                for ((code, city) in iataMap) {
                    putIfAbsent(city.lowercase(Locale.US), code)
                }
                val aliases = json.optJSONObject("cityAliases")
                if (aliases != null) {
                    val keys = aliases.keys()
                    while (keys.hasNext()) {
                        val alias = keys.next().trim().lowercase(Locale.US)
                        val code = aliases.optString(alias).trim().uppercase(Locale.US)
                        if (alias.isNotEmpty() && code.isNotEmpty()) put(alias, code)
                    }
                }
            }

            val falsePositives = buildSet<String> {
                val arr = json.optJSONArray("iataFalsePositives") ?: return@buildSet
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().uppercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
                }
            }

            val cities = buildList<String> {
                val arr = json.optJSONArray("knownCityNames") ?: return@buildList
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
                }
            }

            TravelPlacesConfig(
                iataToCity = iataMap,
                cityToIata = cityToIata,
                iataFalsePositives = falsePositives,
                knownCityNames = cities
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to load $PLACES_ASSET_PATH", err)
        }.getOrDefault(TravelPlacesConfig())
    }

    @Immutable
    data class TicketDetails(
        val mode: String,
        val origin: String?,
        val destination: String?,
        val routeLabel: String?,
        val carrierOrNumber: String?,
        val pnr: String?,
        val departureTimeDisplay: String?,
        val arrivalTimeDisplay: String?,
        val isoDateTime: String?,
        val reminderSnippet: String?
    )

    data class ExtractionResult(
        val isTicketOrEvent: Boolean,
        val suggestedTitle: String?,
        val category: ScreenshotCategory?,
        val tags: List<String>,
        val detectedDatetime: String?,
        val reminderSnippet: String?,
        val routeLabel: String?,
        val flightNumber: String?
    ) {
        val hasUsefulMetadata: Boolean
            get() = isTicketOrEvent || !detectedDatetime.isNullOrBlank() || !reminderSnippet.isNullOrBlank()
    }

    private val STRONG_TICKET_BOOKING_EVIDENCE = listOf(
        "boarding pass", "e-ticket", "eticket", "pnr", "booking ref", "booking reference",
        "booking id", "booking confirmation", "booking confirmed", "ticket confirmed",
        "confirmation code", "record locator", "reservation", "irctc", "redbus", "bookmyshow",
        "fare", "passenger", "adult", "economy class", "business class", "non-refundable",
        "check-in", "checkin", "seat no", "seat:", "gate ", "terminal", "layover", "stopover",
        "baggage", "departure", "depart", "arrival", "train no", "train ticket", "coach",
        "berth", "showtime", "event pass", "entry pass", "movie ticket", "bus ticket",
        "hotel booking", "one way", "round trip", "itinerary", "scheduled for",
        "meeting link", "appointment", "ticket"
    )

    private val TRAIN_NUMBER_REGEX = Regex("""(?i)\b(?:train(?:\s+no\.?)?|express|#)\s*:?\s*(\d{5})\b""")
    private val PNR_REGEX = Regex(
        """(?i)\b(?:pnr(?:\s*(?:no\.?|number|code))?|booking\s*(?:ref(?:erence)?|id|code)|confirmation\s*(?:code|no\.?|number)|record\s*locator)\s*[:#\-]?\s*([A-Z0-9]{5,10})\b"""
    )

    private val IATA_ROUTE_REGEX = Regex("""\b([A-Z]{3})\s*(?:→|->|⟶|–|-|—|>|to|TO)\s*([A-Z]{3})\b""")

    private val CITY_ROUTE_REGEX = Regex(
        """\b([A-Z][a-z]+(?:\s+[A-Z][a-z]+)?)\s*(?:→|->|⟶|–|—|\bto\b|\bTO\b)\s*([A-Z][a-z]+(?:\s+[A-Z][a-z]+)?)\b"""
    )

    private val AMOUNT_REGEX = Regex("""(?:₹|Rs\.?|INR|USD|CAD|\$|€|£)\s?\d{1,3}(?:,\d{2,3})*(?:\.\d{1,2})?""")

    private val TIME_24_OR_12_REGEX = Regex(
        """\b([01]?\d|2[0-3]):([0-5]\d)(?:\s*([AaPp]\.?[Mm]\.?))?\b"""
    )

    private val TIME_COMPACT_AMPM_REGEX = Regex(
        """\b(1[0-2]|0?[1-9])(?:[:.]?([0-5]\d))?\s*([AaPp]\.?[Mm]\.?)(?=\b|\s|[.,;!?]|$)"""
    )

    private val DATE_DMY_WORD_REGEX = Regex(
        """\b(\d{1,2})(?:st|nd|rd|th)?[\s,.\-of]+(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t|tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)(?:[\s,.\-]+(20\d{2}))?\b""",
        RegexOption.IGNORE_CASE
    )

    private val DATE_MDY_WORD_REGEX = Regex(
        """\b(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t|tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)[\s,.\-]+(\d{1,2})(?:st|nd|rd|th)?(?:[\s,.\-]+(20\d{2}))?\b""",
        RegexOption.IGNORE_CASE
    )

    private val DATE_ISO_REGEX = Regex("""\b(20\d{2})[-/](0?[1-9]|1[0-2])[-/](0?[1-9]|[12]\d|3[01])\b""")
    private val DATE_NUMERIC_DMY_REGEX = Regex("""\b(0?[1-9]|[12]\d|3[01])[/.\-](0?[1-9]|1[0-2])[/.\-](20\d{2})\b""")

    private fun isGenuineTicketOrEvent(
        lower: String,
        route: RouteMatch?,
        flightNumber: String?,
        departureIso: String?
    ): Boolean {
        val hasStrongEvidence = STRONG_TICKET_BOOKING_EVIDENCE.any { lower.contains(it) }
        val isEncyclopedic = ENCYCLOPEDIC_CONTEXT_INDICATORS.any { lower.contains(it) }
        if (isEncyclopedic && !hasStrongEvidence) {
            return false
        }
        val hasRoute = route != null && route.isStrong
        val hasDateCue = !departureIso.isNullOrBlank()
        return hasStrongEvidence ||
            (hasRoute && (flightNumber != null || hasDateCue)) ||
            (flightNumber != null && hasDateCue)
    }

    /**
     * Rich structured ticket/timing extraction API for `MemoryDetailScreen` and ViewModels.
     * Returns `null` when the text does not describe a ticket, booking, or scheduled event.
     */
    fun extractTicketDetails(rawText: String, title: String? = null): TicketDetails? {
        val combined = buildString {
            if (!title.isNullOrBlank()) {
                appendLine(title.trim())
            }
            append(rawText)
        }
        val cleanText = combined
            .replace('\u00A0', ' ')
            .replace(Regex("[ \t]+"), " ")
            .trim()

        if (cleanText.length < 6) return null

        val lower = cleanText.lowercase(Locale.US)
        val hasFlightKeyword = FLIGHT_STRONG_KEYWORDS.any { lower.contains(it) }
        val hasTrainKeyword = lower.contains("irctc") || lower.contains("train ticket") ||
            lower.contains("train no") || lower.contains("berth") ||
            (lower.contains("train") && !ENCYCLOPEDIC_CONTEXT_INDICATORS.any { lower.contains(it) })
        val hasBusKeyword = lower.contains("bus ticket") || lower.contains("redbus") ||
            (lower.contains("bus") && STRONG_TICKET_BOOKING_EVIDENCE.any { lower.contains(it) })
        val hasEventKeyword = EVENT_TICKET_KEYWORDS.any { lower.contains(it) }
        val flightNumber = if (hasFlightKeyword || lower.contains("airport") || hasIataRoute(cleanText)) {
            FLIGHT_NUMBER_REGEX?.find(cleanText)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }
        } else {
            null
        }
        val trainNumber = if (hasTrainKeyword) {
            TRAIN_NUMBER_REGEX.find(cleanText)?.groupValues?.getOrNull(1)
        } else {
            null
        }

        val route = extractRoute(cleanText, hasFlightKeyword || flightNumber != null || hasTrainKeyword || hasBusKeyword)
        val isFlight = hasFlightKeyword || flightNumber != null || (route != null && route.isStrong)
        val departureIso = extractBestDatetimeIso(cleanText, requireContext = true)
        val isTicketOrEvent = (isFlight || hasTrainKeyword || hasBusKeyword || hasEventKeyword) &&
            isGenuineTicketOrEvent(lower, route, flightNumber, departureIso)
        if (!isTicketOrEvent) return null

        val mode = when {
            isFlight -> "Flight"
            hasTrainKeyword -> "Train"
            hasBusKeyword -> "Bus"
            lower.contains("concert") || lower.contains("movie") || lower.contains("show") || lower.contains("event") || lower.contains("appointment") -> "Event"
            else -> "Ticket"
        }

        val pnr = extractPnr(cleanText)
        val arrivalIso = extractArrivalDatetimeIso(cleanText, departureIso)
        val amount = AMOUNT_REGEX.find(cleanText)?.value?.trim()
        val carrierOrNumber = flightNumber ?: trainNumber

        val originDisplay = route?.let { formatEndpoint(it.originName, it.originCode) }
        val destinationDisplay = route?.let { formatEndpoint(it.destName, it.destCode) }

        val departureDisplay = departureIso?.let { formatFriendlyDateTime(it) }
        val arrivalDisplay = arrivalIso?.let { formatFriendlyDateTime(it) }

        val snippetParts = buildList {
            if (route != null) add(route.compactLabel)
            if (carrierOrNumber != null) add(carrierOrNumber)
            if (departureIso != null) add(formatShortDateTime(departureIso))
            if (amount != null) add(amount)
        }
        val reminderSnippet = if (snippetParts.isNotEmpty()) {
            snippetParts.joinToString(" · ").take(120)
        } else {
            title?.trim()?.takeIf { it.isNotEmpty() } ?: "Upcoming $mode reminder"
        }

        return TicketDetails(
            mode = mode,
            origin = originDisplay,
            destination = destinationDisplay,
            routeLabel = route?.displayLabel,
            carrierOrNumber = carrierOrNumber,
            pnr = pnr,
            departureTimeDisplay = departureDisplay,
            arrivalTimeDisplay = arrivalDisplay,
            isoDateTime = departureIso,
            reminderSnippet = reminderSnippet
        )
    }

    fun extract(ocrText: String): ExtractionResult {
        val cleanText = ocrText
            .replace('\u00A0', ' ')
            .replace(Regex("[ \t]+"), " ")
            .trim()

        if (cleanText.length < 6) {
            return ExtractionResult(false, null, null, emptyList(), null, null, null, null)
        }

        val lower = cleanText.lowercase(Locale.US)
        val hasFlightKeyword = FLIGHT_STRONG_KEYWORDS.any { lower.contains(it) }
        val hasEventKeyword = EVENT_TICKET_KEYWORDS.any { lower.contains(it) }
        val flightNumber = if (hasFlightKeyword || lower.contains("airport") || hasIataRoute(cleanText)) {
            FLIGHT_NUMBER_REGEX?.find(cleanText)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }
        } else {
            null
        }

        val route = extractRoute(cleanText, hasFlightKeyword || flightNumber != null)
        val isFlightCandidate = hasFlightKeyword || flightNumber != null || (route != null && route.isStrong)
        val preliminaryDateTime = extractBestDatetimeIso(cleanText, requireContext = true)
        val isTicketOrEvent = (isFlightCandidate || hasEventKeyword) &&
            isGenuineTicketOrEvent(lower, route, flightNumber, preliminaryDateTime)
        val isFlight = isTicketOrEvent && isFlightCandidate

        val extractedDateTime = if (isTicketOrEvent) {
            extractBestDatetimeIso(cleanText, requireContext = false)
        } else {
            preliminaryDateTime
        }
        val amount = AMOUNT_REGEX.find(cleanText)?.value?.trim()

        if (!isTicketOrEvent && extractedDateTime == null) {
            return ExtractionResult(false, null, null, emptyList(), null, null, null, null)
        }

        val suggestedTitle = when {
            isFlight && route != null -> "Flight: ${route.displayLabel}".take(60)
            isFlight && flightNumber != null -> "Flight $flightNumber Ticket".take(60)
            isFlight -> "Flight Ticket".take(60)
            hasEventKeyword && lower.contains("train") -> (if (route != null) "Train: ${route.displayLabel}" else "Train Ticket").take(60)
            hasEventKeyword && lower.contains("bus") -> (if (route != null) "Bus: ${route.displayLabel}" else "Bus Ticket").take(60)
            hasEventKeyword && lower.contains("hotel") -> "Hotel Booking".take(60)
            hasEventKeyword && lower.contains("movie") -> "Movie Ticket".take(60)
            hasEventKeyword && lower.contains("concert") -> "Concert Ticket".take(60)
            hasEventKeyword -> "Event Ticket / Booking".take(60)
            else -> null
        }

        val tags = buildList {
            if (isFlight) {
                add("flight")
                add("ticket")
                add("travel")
            } else if (isTicketOrEvent) {
                add("ticket")
                add("booking")
            }
            route?.originTag?.let { if (!contains(it)) add(it) }
            route?.destTag?.let { if (!contains(it)) add(it) }
        }.take(5)

        val snippetParts = buildList {
            if (route != null) add(route.compactLabel)
            if (flightNumber != null) add(flightNumber)
            if (extractedDateTime != null) add(formatShortDateTime(extractedDateTime))
            if (amount != null) add(amount)
        }
        val reminderSnippet = if (snippetParts.isNotEmpty()) {
            snippetParts.joinToString(" · ").take(120)
        } else if (isTicketOrEvent) {
            suggestedTitle ?: "Upcoming ticket reminder"
        } else {
            null
        }

        val result = ExtractionResult(
            isTicketOrEvent = isTicketOrEvent,
            suggestedTitle = suggestedTitle,
            category = if (isTicketOrEvent) ScreenshotCategory.EVENT_TICKET else null,
            tags = tags,
            detectedDatetime = extractedDateTime,
            reminderSnippet = reminderSnippet,
            routeLabel = route?.displayLabel,
            flightNumber = flightNumber
        )

        if (isTicketOrEvent) {
            Log.d(
                TAG,
                "Extracted ticket: title=${result.suggestedTitle}, dt=${result.detectedDatetime}, route=${result.routeLabel}, flight=${result.flightNumber}"
            )
        }
        return result
    }

    private data class RouteMatch(
        val displayLabel: String,
        val compactLabel: String,
        val originName: String,
        val destName: String,
        val originCode: String?,
        val destCode: String?,
        val originTag: String?,
        val destTag: String?,
        val isStrong: Boolean
    )

    private fun hasIataRoute(text: String): Boolean {
        return IATA_ROUTE_REGEX.findAll(text).any { match ->
            val from = match.groupValues[1]
            val to = match.groupValues[2]
            from != to && from !in IATA_FALSE_POSITIVES && to !in IATA_FALSE_POSITIVES &&
                (from in IATA_TO_CITY || to in IATA_TO_CITY)
        }
    }

    private fun extractRoute(text: String, hasFlightContext: Boolean): RouteMatch? {
        // 1. Direct known-city pair match (works even across line breaks or "Guwahati (GAU) ... Montreal (YUL)")
        val normalizedForCity = text.replace('\n', ' ')
        val knownCitiesFound = KNOWN_CITY_NAMES
            .mapNotNull { city ->
                val matcher = Pattern.compile("\\b${Pattern.quote(city)}\\b", Pattern.CASE_INSENSITIVE)
                    .matcher(normalizedForCity)
                if (matcher.find()) Triple(matcher.start(), city, city.replace("Montréal", "Montreal")) else null
            }
            .distinctBy { it.third.lowercase(Locale.US) }
            .sortedBy { it.first }

        if (knownCitiesFound.size >= 2) {
            val from = knownCitiesFound[0].third
            val to = knownCitiesFound[1].third
            if (!from.equals(to, ignoreCase = true)) {
                val fromCode = findCodeInTextOrMap(text, from)
                val toCode = findCodeInTextOrMap(text, to)
                return RouteMatch(
                    displayLabel = "$from → $to",
                    compactLabel = "$from → $to",
                    originName = from,
                    destName = to,
                    originCode = fromCode,
                    destCode = toCode,
                    originTag = from.lowercase(Locale.US),
                    destTag = to.lowercase(Locale.US),
                    isStrong = true
                )
            }
        }

        // 2. IATA 3-letter airport code route match (e.g. GAU -> YUL)
        for (match in IATA_ROUTE_REGEX.findAll(text)) {
            val from = match.groupValues[1]
            val to = match.groupValues[2]
            if (from == to || from in IATA_FALSE_POSITIVES || to in IATA_FALSE_POSITIVES) continue
            val fromCity = IATA_TO_CITY[from]
            val toCity = IATA_TO_CITY[to]
            if (fromCity != null && toCity != null) {
                return RouteMatch(
                    displayLabel = "$fromCity → $toCity",
                    compactLabel = "$from → $to",
                    originName = fromCity,
                    destName = toCity,
                    originCode = from,
                    destCode = to,
                    originTag = fromCity.lowercase(Locale.US),
                    destTag = toCity.lowercase(Locale.US),
                    isStrong = true
                )
            }
            if (hasFlightContext) {
                return RouteMatch(
                    displayLabel = "$from → $to",
                    compactLabel = "$from → $to",
                    originName = from,
                    destName = to,
                    originCode = from,
                    destCode = to,
                    originTag = from.lowercase(Locale.US),
                    destTag = to.lowercase(Locale.US),
                    isStrong = false
                )
            }
        }

        // 3. Pair of distinct known IATA codes appearing in flight context (e.g. stacked layout)
        if (hasFlightContext) {
            val foundCodes = Regex("""\b([A-Z]{3})\b""").findAll(text)
                .map { it.value }
                .filter { it in IATA_TO_CITY }
                .distinct()
                .toList()
            if (foundCodes.size >= 2) {
                val from = foundCodes[0]
                val to = foundCodes[1]
                val fromCity = IATA_TO_CITY[from] ?: from
                val toCity = IATA_TO_CITY[to] ?: to
                return RouteMatch(
                    displayLabel = "$fromCity → $toCity",
                    compactLabel = "$from → $to",
                    originName = fromCity,
                    destName = toCity,
                    originCode = from,
                    destCode = to,
                    originTag = fromCity.lowercase(Locale.US),
                    destTag = toCity.lowercase(Locale.US),
                    isStrong = true
                )
            }
        }

        // 4. Generic "City1 to/->/→ City2" when flight/travel context exists
        if (hasFlightContext) {
            val cityStopWords = setOf(
                "flight", "booking", "ticket", "airport", "terminal", "gate", "seat", "check",
                "total", "price", "hours", "minutes", "baggage", "cabin", "economy", "business",
                "refund", "cancel", "change", "your", "from", "with", "click", "view", "view details",
                "terms", "policy", "conditions", "manage", "date", "time", "passenger", "adult"
            )
            for (match in CITY_ROUTE_REGEX.findAll(normalizedForCity)) {
                val from = match.groupValues[1].trim()
                val to = match.groupValues[2].trim()
                if (from.length < 3 || to.length < 3) continue
                if (from.lowercase(Locale.US) in cityStopWords || to.lowercase(Locale.US) in cityStopWords) continue
                if (from.equals(to, ignoreCase = true)) continue
                return RouteMatch(
                    displayLabel = "$from → $to",
                    compactLabel = "$from → $to",
                    originName = from,
                    destName = to,
                    originCode = findCodeInTextOrMap(text, from),
                    destCode = findCodeInTextOrMap(text, to),
                    originTag = from.lowercase(Locale.US).take(20),
                    destTag = to.lowercase(Locale.US).take(20),
                    isStrong = false
                )
            }
        }

        return null
    }

    private data class DateCandidate(
        val year: Int,
        val monthZeroBased: Int,
        val day: Int,
        val startIdx: Int,
        val endIdx: Int,
        val score: Int
    )

    private fun extractBestDatetimeIso(text: String, requireContext: Boolean): String? {
        val nowCal = Calendar.getInstance()
        val currentYear = nowCal.get(Calendar.YEAR)
        val candidates = mutableListOf<DateCandidate>()

        val lowerFullText = text.lowercase(Locale.US)
        val hasGlobalReminderPhrase = REMINDER_GLOBAL_PHRASES.any { lowerFullText.contains(it) } &&
            ENCYCLOPEDIC_CONTEXT_INDICATORS.none { lowerFullText.contains(it) }

        fun scorePosition(startIdx: Int): Int {
            val windowStart = (startIdx - 80).coerceAtLeast(0)
            val prefix = text.substring(windowStart, startIdx).lowercase(Locale.US)
            var score = 0
            if (DEPART_CONTEXT_WORDS.any { prefix.contains(it) }) score += 10
            if (REMINDER_CONTEXT_WORDS.any { prefix.contains(it) }) score += 8
            if (hasGlobalReminderPhrase) score += 6
            if (BOOKING_CONTEXT_WORDS.any { prefix.contains(it) }) score -= 12
            return score
        }

        fun resolveYear(explicitYear: String?, month: Int, day: Int): Int {
            explicitYear?.toIntOrNull()?.let { return it }
            val candidate = Calendar.getInstance().apply {
                set(Calendar.YEAR, currentYear)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
            }
            val diffDays = (candidate.timeInMillis - nowCal.timeInMillis) / (24L * 60L * 60L * 1000L)
            return if (diffDays < -30) currentYear + 1 else currentYear
        }

        for (m in DATE_DMY_WORD_REGEX.findAll(text)) {
            val day = m.groupValues[1].toIntOrNull() ?: continue
            val month = MONTH_MAP[m.groupValues[2].lowercase(Locale.US)] ?: continue
            if (day !in 1..31) continue
            val year = resolveYear(m.groupValues[3].takeIf { it.isNotBlank() }, month, day)
            val bonus = if (m.groupValues[3].isNotBlank()) 3 else 0
            candidates.add(DateCandidate(year, month, day, m.range.first, m.range.last + 1, scorePosition(m.range.first) + bonus))
        }

        for (m in DATE_MDY_WORD_REGEX.findAll(text)) {
            val month = MONTH_MAP[m.groupValues[1].lowercase(Locale.US)] ?: continue
            val day = m.groupValues[2].toIntOrNull() ?: continue
            if (day !in 1..31) continue
            val year = resolveYear(m.groupValues[3].takeIf { it.isNotBlank() }, month, day)
            val bonus = if (m.groupValues[3].isNotBlank()) 3 else 0
            candidates.add(DateCandidate(year, month, day, m.range.first, m.range.last + 1, scorePosition(m.range.first) + bonus))
        }

        for (m in DATE_ISO_REGEX.findAll(text)) {
            val year = m.groupValues[1].toIntOrNull() ?: continue
            val month = (m.groupValues[2].toIntOrNull() ?: continue) - 1
            val day = m.groupValues[3].toIntOrNull() ?: continue
            candidates.add(DateCandidate(year, month, day, m.range.first, m.range.last + 1, scorePosition(m.range.first) + 4))
        }

        for (m in DATE_NUMERIC_DMY_REGEX.findAll(text)) {
            val day = m.groupValues[1].toIntOrNull() ?: continue
            val month = (m.groupValues[2].toIntOrNull() ?: continue) - 1
            val year = m.groupValues[3].toIntOrNull() ?: continue
            candidates.add(DateCandidate(year, month, day, m.range.first, m.range.last + 1, scorePosition(m.range.first) + 2))
        }

        if (candidates.isEmpty()) return null

        val best = candidates.maxWithOrNull(
            compareBy<DateCandidate> { it.score }
                .thenBy { -it.startIdx }
        ) ?: return null

        if (requireContext && best.score < 5) {
            return null
        }

        val timeNear = extractNearestTime(text, best.startIdx, best.endIdx)
        val cal = Calendar.getInstance().apply {
            clear()
            isLenient = false
            set(Calendar.YEAR, best.year)
            set(Calendar.MONTH, best.monthZeroBased)
            set(Calendar.DAY_OF_MONTH, best.day)
            if (timeNear != null) {
                set(Calendar.HOUR_OF_DAY, timeNear.first)
                set(Calendar.MINUTE, timeNear.second)
                set(Calendar.SECOND, 0)
            }
        }
        return runCatching {
            val pattern = if (timeNear != null) "yyyy-MM-dd'T'HH:mm:ss" else "yyyy-MM-dd"
            SimpleDateFormat(pattern, Locale.US).format(cal.time)
        }.getOrNull()
    }

    private fun extractNearestTime(text: String, dateStart: Int, dateEnd: Int): Pair<Int, Int>? {
        val windowStart = (dateStart - 40).coerceAtLeast(0)
        val windowEnd = (dateEnd + 60).coerceAtMost(text.length)
        val window = text.substring(windowStart, windowEnd)

        val candidates = mutableListOf<Pair<Int, Pair<Int, Int>>>()
        for (m in TIME_24_OR_12_REGEX.findAll(window)) {
            var hour = m.groupValues[1].toIntOrNull() ?: continue
            val minute = m.groupValues[2].toIntOrNull() ?: continue
            val amPm = m.groupValues[3].replace(".", "").lowercase(Locale.US)
            if (amPm == "pm" && hour in 1..11) hour += 12
            if (amPm == "am" && hour == 12) hour = 0
            if (hour !in 0..23 || minute !in 0..59) continue
            val absIdx = windowStart + m.range.first
            val dist = kotlin.math.abs(absIdx - dateEnd)
            candidates.add(dist to (hour to minute))
        }
        if (candidates.isEmpty()) {
            for (m in TIME_COMPACT_AMPM_REGEX.findAll(window)) {
                var hour = m.groupValues[1].toIntOrNull() ?: continue
                val minute = m.groupValues[2].toIntOrNull() ?: 0
                val amPm = m.groupValues[3].replace(".", "").lowercase(Locale.US)
                if (amPm == "pm" && hour in 1..11) hour += 12
                if (amPm == "am" && hour == 12) hour = 0
                if (hour !in 0..23 || minute !in 0..59) continue
                val absIdx = windowStart + m.range.first
                val dist = kotlin.math.abs(absIdx - dateEnd)
                candidates.add(dist to (hour to minute))
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }

    private fun formatEndpoint(cityOrCode: String, code: String?): String {
        if (code.isNullOrBlank()) return cityOrCode
        return if (cityOrCode.equals(code, ignoreCase = true)) {
            code.uppercase(Locale.US)
        } else {
            "$cityOrCode (${code.uppercase(Locale.US)})"
        }
    }

    private fun findCodeInTextOrMap(text: String, cityName: String): String? {
        val mapped = CITY_TO_IATA[cityName.lowercase(Locale.US)]
        if (mapped != null) return mapped
        val parenRegex = Regex("""(?i)\b${Pattern.quote(cityName)}\s*\(([A-Z]{3})\)""")
        return parenRegex.find(text)?.groupValues?.getOrNull(1)?.uppercase(Locale.US)
    }

    private fun extractPnr(text: String): String? {
        val match = PNR_REGEX.find(text) ?: return null
        val candidate = match.groupValues[1].uppercase(Locale.US)
        val stopWords = setOf("NUMBER", "STATUS", "TICKET", "FLIGHT", "DETAILS", "CONFIRMED", "PASSENGER")
        if (candidate in stopWords) return null
        return candidate
    }

    private fun extractArrivalDatetimeIso(text: String, departureIso: String?): String? {
        val nowCal = Calendar.getInstance()
        val currentYear = nowCal.get(Calendar.YEAR)
        val arrivalCandidates = mutableListOf<DateCandidate>()

        fun arrivalScore(startIdx: Int): Int {
            val windowStart = (startIdx - 48).coerceAtLeast(0)
            val prefix = text.substring(windowStart, startIdx).lowercase(Locale.US)
            return if (ARRIVAL_CONTEXT_WORDS.any { prefix.contains(it) }) 10 else -1
        }

        fun resolveYear(explicitYear: String?, month: Int, day: Int): Int {
            explicitYear?.toIntOrNull()?.let { return it }
            val candidate = Calendar.getInstance().apply {
                set(Calendar.YEAR, currentYear)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
            }
            val diffDays = (candidate.timeInMillis - nowCal.timeInMillis) / (24L * 60L * 60L * 1000L)
            return if (diffDays < -30) currentYear + 1 else currentYear
        }

        for (m in DATE_DMY_WORD_REGEX.findAll(text)) {
            val score = arrivalScore(m.range.first)
            if (score <= 0) continue
            val day = m.groupValues[1].toIntOrNull() ?: continue
            val month = MONTH_MAP[m.groupValues[2].lowercase(Locale.US)] ?: continue
            if (day !in 1..31) continue
            val year = resolveYear(m.groupValues[3].takeIf { it.isNotBlank() }, month, day)
            arrivalCandidates.add(DateCandidate(year, month, day, m.range.first, m.range.last + 1, score))
        }

        for (m in DATE_MDY_WORD_REGEX.findAll(text)) {
            val score = arrivalScore(m.range.first)
            if (score <= 0) continue
            val month = MONTH_MAP[m.groupValues[1].lowercase(Locale.US)] ?: continue
            val day = m.groupValues[2].toIntOrNull() ?: continue
            if (day !in 1..31) continue
            val year = resolveYear(m.groupValues[3].takeIf { it.isNotBlank() }, month, day)
            arrivalCandidates.add(DateCandidate(year, month, day, m.range.first, m.range.last + 1, score))
        }

        val best = arrivalCandidates.firstOrNull() ?: return null
        val timeNear = extractNearestTime(text, best.startIdx, best.endIdx)
        val cal = Calendar.getInstance().apply {
            clear()
            isLenient = false
            set(Calendar.YEAR, best.year)
            set(Calendar.MONTH, best.monthZeroBased)
            set(Calendar.DAY_OF_MONTH, best.day)
            if (timeNear != null) {
                set(Calendar.HOUR_OF_DAY, timeNear.first)
                set(Calendar.MINUTE, timeNear.second)
                set(Calendar.SECOND, 0)
            }
        }
        val iso = runCatching {
            val pattern = if (timeNear != null) "yyyy-MM-dd'T'HH:mm:ss" else "yyyy-MM-dd"
            SimpleDateFormat(pattern, Locale.US).format(cal.time)
        }.getOrNull()
        return iso?.takeIf { it != departureIso }
    }

    private fun formatFriendlyDateTime(iso: String): String {
        val timePat = ThemePreferences.timePattern()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss" to "EEE, d MMM yyyy · $timePat",
            "yyyy-MM-dd'T'HH:mm" to "EEE, d MMM yyyy · $timePat",
            "yyyy-MM-dd" to "EEE, d MMM yyyy"
        )
        for ((inPat, outPat) in patterns) {
            runCatching {
                val parsed = SimpleDateFormat(inPat, Locale.US).apply { isLenient = false }.parse(iso)
                if (parsed != null) {
                    return SimpleDateFormat(outPat, Locale.getDefault()).format(parsed)
                }
            }
        }
        return iso
    }

    private fun formatShortDateTime(iso: String): String {
        val timePat = ThemePreferences.timePattern()
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss" to "EEE, d MMM · $timePat", "yyyy-MM-dd" to "EEE, d MMM yyyy")
        for ((inPat, outPat) in patterns) {
            runCatching {
                val parsed = SimpleDateFormat(inPat, Locale.US).apply { isLenient = false }.parse(iso)
                if (parsed != null) {
                    return SimpleDateFormat(outPat, Locale.getDefault()).format(parsed)
                }
            }
        }
        return iso
    }
}
