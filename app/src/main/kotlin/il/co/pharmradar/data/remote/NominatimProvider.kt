package il.co.pharmradar.data.remote

import il.co.pharmradar.domain.GeoUtils
import il.co.pharmradar.domain.model.UserLocation
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Serializable
private data class NominatimAddressRaw(
    val road: String? = null,
    @SerialName("house_number") val houseNumber: String? = null,
    val city: String? = null,
    val town: String? = null,
    val village: String? = null,
    val municipality: String? = null,
)

@Serializable
private data class NominatimResponseRaw(
    val lat: String? = null,
    val lon: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    val address: NominatimAddressRaw? = null,
)

class NominatimProvider(
    private val client: OkHttpClient = HttpClientFactory.defaultClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = HttpClientFactory.json,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://nominatim.openstreetmap.org"
        private const val USER_AGENT = "PharmRadarAndroid/1.0 (il.co.pharmradar)"
    }

    private fun buildLocationFromNominatim(
        lat: Double,
        lng: Double,
        displayName: String?,
        addr: NominatimAddressRaw?,
    ): UserLocation {
        val cityName = (
            addr?.city?.takeIf { it.isNotBlank() }
                ?: addr?.town?.takeIf { it.isNotBlank() }
                ?: addr?.village?.takeIf { it.isNotBlank() }
                ?: addr?.municipality?.takeIf { it.isNotBlank() }
                ?: ""
            ).trim()

        val road = addr?.road?.takeIf { it.isNotBlank() }
        val house = addr?.houseNumber?.takeIf { it.isNotBlank() }
        val street = when {
            road != null && house != null -> "$road $house"
            road != null -> road
            else -> ""
        }

        val label = listOf(street, cityName)
            .filter { it.isNotEmpty() }
            .joinToString(", ")
            .ifEmpty {
                displayName?.takeIf { it.isNotBlank() }
                    ?: String.format(java.util.Locale.US, "%.4f, %.4f", lat, lng)
            }

        return UserLocation(
            lat = lat,
            lng = lng,
            label = label,
            cityName = cityName.ifEmpty { "תל אביב - יפו" },
        )
    }

    suspend fun reverseGeocodeIsrael(lat: Double, lng: Double): UserLocation {
        val url =
            "${baseUrl.trimEnd('/')}/reverse?format=json&lat=$lat&lon=$lng&accept-language=he"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        val res = client.executeText(req)
        if (!res.isSuccessful) {
            throw UpstreamError("nominatim", "זיהוי כתובת לפי GPS נכשל (${res.code})", res.code)
        }

        val data = try {
            json.decodeFromString<NominatimResponseRaw>(res.body)
        } catch (_: Exception) {
            throw UpstreamError("nominatim", "שירות הכתובות החזיר תשובה לא תקינה", 502)
        }
        return buildLocationFromNominatim(lat, lng, data.displayName, data.address)
    }

    /**
     * Fallback Israeli address/city search via OpenStreetMap Nominatim when Super-Pharm
     * address autocomplete is unavailable or geo-blocked.
     */
    suspend fun searchIsraelLocations(query: String): List<UserLocation> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val url =
            "${baseUrl.trimEnd('/')}/search?format=json&addressdetails=1&countrycodes=il&limit=6&accept-language=he&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        val res = client.executeText(req)
        if (!res.isSuccessful) {
            throw UpstreamError("nominatim", "חיפוש כתובת נכשל (${res.code})", res.code)
        }

        val items = try {
            json.decodeFromString<List<NominatimResponseRaw>>(res.body)
        } catch (_: Exception) {
            throw UpstreamError("nominatim", "שירות הכתובות החזיר תשובה לא תקינה", 502)
        }

        val locations = mutableListOf<UserLocation>()
        val seenLabels = hashSetOf<String>()

        for (item in items) {
            val coords = GeoUtils.normalizeIsraelCoords(item.lat, item.lon) ?: continue
            val loc = buildLocationFromNominatim(coords.lat, coords.lng, item.displayName, item.address)
            if (!seenLabels.add(loc.label)) continue
            locations.add(loc)
        }

        return locations
    }
}
