package il.co.pharmradar.data.remote

import il.co.pharmradar.domain.model.BranchHoursLookupInput
import il.co.pharmradar.domain.model.GoogleBranchHours
import il.co.pharmradar.domain.model.GoogleOpeningPeriod
import il.co.pharmradar.domain.model.GoogleOpeningPeriodPoint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

data class HoursEvaluationResult(
    val isOpen: Boolean,
    val todayCloseTime: String?,
)

@Serializable
private data class PlacesPeriodPointRaw(
    val day: Int? = null,
    val hour: Int? = null,
    val minute: Int? = null,
)

@Serializable
private data class PlacesPeriodRaw(
    val open: PlacesPeriodPointRaw? = null,
    val close: PlacesPeriodPointRaw? = null,
)

@Serializable
private data class PlacesRegularHoursRaw(
    val weekdayDescriptions: List<String> = emptyList(),
    val periods: List<PlacesPeriodRaw> = emptyList(),
)

@Serializable
private data class PlaceItemRaw(
    val id: String? = null,
    val regularOpeningHours: PlacesRegularHoursRaw? = null,
)

@Serializable
private data class PlacesSearchResponseRaw(
    val places: List<PlaceItemRaw> = emptyList(),
)

class GooglePlacesProvider(
    private val client: OkHttpClient = HttpClientFactory.defaultClient,
    private val placesUrl: String = DEFAULT_PLACES_SEARCH_URL,
    private val json: Json = HttpClientFactory.json,
) {
    private data class CacheEntry(val data: GoogleBranchHours?, val expiresAtMs: Long)

    private val memoryCache = ConcurrentHashMap<String, CacheEntry>()

    companion object {
        const val DEFAULT_PLACES_SEARCH_URL = "https://places.googleapis.com/v1/places:searchText"
        private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000
        private const val MINUTES_PER_DAY = 24 * 60
        private const val MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY
        private val JERUSALEM_ZONE = ZoneId.of("Asia/Jerusalem")
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun formatTime(hour: Int, minute: Int): String =
            String.format(java.util.Locale.US, "%02d:%02d", hour, minute)

        /**
         * Evaluates Google Places `regularOpeningHours.periods` against the current time in
         * `Asia/Jerusalem` so cached opening hours stay accurate without extra API calls.
         */
        fun evaluateGoogleHoursNow(
            periods: List<GoogleOpeningPeriod>,
            now: Instant = Instant.now(),
        ): HoursEvaluationResult {
            if (periods.isEmpty()) {
                return HoursEvaluationResult(isOpen = false, todayCloseTime = null)
            }

            if (periods.size == 1 &&
                periods[0].close == null &&
                periods[0].open.day == 0 &&
                periods[0].open.hour == 0 &&
                periods[0].open.minute == 0
            ) {
                return HoursEvaluationResult(isOpen = true, todayCloseTime = "24 שעות")
            }

            val zoned = now.atZone(JERUSALEM_ZONE)
            val day = when (zoned.dayOfWeek) {
                DayOfWeek.SUNDAY -> 0
                DayOfWeek.MONDAY -> 1
                DayOfWeek.TUESDAY -> 2
                DayOfWeek.WEDNESDAY -> 3
                DayOfWeek.THURSDAY -> 4
                DayOfWeek.FRIDAY -> 5
                DayOfWeek.SATURDAY -> 6
            }
            val nowMin = day * MINUTES_PER_DAY + zoned.hour * 60 + zoned.minute

            for (period in periods) {
                val openMin =
                    period.open.day * MINUTES_PER_DAY + period.open.hour * 60 + period.open.minute
                val close = period.close
                if (close == null) {
                    if (nowMin >= openMin) {
                        return HoursEvaluationResult(isOpen = true, todayCloseTime = null)
                    }
                    continue
                }

                var closeMin = close.day * MINUTES_PER_DAY + close.hour * 60 + close.minute
                if (closeMin <= openMin) {
                    closeMin += MINUTES_PER_WEEK
                }

                if ((nowMin >= openMin && nowMin < closeMin) ||
                    (nowMin + MINUTES_PER_WEEK >= openMin && nowMin + MINUTES_PER_WEEK < closeMin)
                ) {
                    return HoursEvaluationResult(
                        isOpen = true,
                        todayCloseTime = formatTime(close.hour, close.minute),
                    )
                }
            }

            return HoursEvaluationResult(isOpen = false, todayCloseTime = null)
        }
    }

    suspend fun fetchGooglePlaceHours(
        branch: BranchHoursLookupInput,
        apiKey: String,
        bypassCache: Boolean = false,
    ): GoogleBranchHours? {
        if (!bypassCache) {
            val cached = memoryCache[branch.id]
            if (cached != null && cached.expiresAtMs > System.currentTimeMillis()) {
                return cached.data
            }
        }

        val textQuery = listOf(branch.name, branch.address, branch.city)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()

        val body = buildJsonObject {
            put("textQuery", textQuery)
            put("languageCode", "he")
            put("regionCode", "IL")
            put("maxResultCount", 1)
            putJsonObject("locationBias") {
                putJsonObject("circle") {
                    putJsonObject("center") {
                        put("latitude", branch.lat)
                        put("longitude", branch.lng)
                    }
                    put("radius", 500.0)
                }
            }
        }.toString()

        val req = Request.Builder()
            .url(placesUrl)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("X-Goog-Api-Key", apiKey)
            .header("X-Goog-FieldMask", "places.id,places.displayName,places.regularOpeningHours")
            .build()

        val res = client.executeText(req)
        if (!res.isSuccessful) {
            return null
        }

        val parsed = try {
            json.decodeFromString<PlacesSearchResponseRaw>(res.body)
        } catch (_: Exception) {
            return null
        }

        val reg = parsed.places.firstOrNull()?.regularOpeningHours
        val descriptions = reg?.weekdayDescriptions?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        if (reg == null || descriptions.isEmpty()) {
            if (!bypassCache) {
                memoryCache[branch.id] = CacheEntry(null, System.currentTimeMillis() + 60L * 60 * 1000)
            }
            return null
        }

        val periods = reg.periods.mapNotNull { p ->
            val o = p.open ?: return@mapNotNull null
            val oDay = o.day ?: return@mapNotNull null
            val oHour = o.hour ?: return@mapNotNull null
            val oMin = o.minute ?: return@mapNotNull null
            val closePt = p.close?.let { c ->
                val cDay = c.day
                val cHour = c.hour
                val cMin = c.minute
                if (cDay != null && cHour != null && cMin != null) {
                    GoogleOpeningPeriodPoint(cDay, cHour, cMin)
                } else {
                    null
                }
            }
            GoogleOpeningPeriod(
                open = GoogleOpeningPeriodPoint(oDay, oHour, oMin),
                close = closePt,
            )
        }

        val result = GoogleBranchHours(
            weekdayDescriptions = descriptions,
            periods = periods,
            fetchedAt = Instant.now().toString(),
        )
        if (!bypassCache) {
            memoryCache[branch.id] = CacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        }
        return result
    }
}
