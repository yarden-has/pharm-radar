package il.co.pharmradar.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

data class CbsCityMatch(
    val code: String,
    val officialName: String,
)

@Serializable
private data class CbsRecordRaw(
    @SerialName("סמל_ישוב") val cityCode: JsonPrimitive? = null,
    @SerialName("שם_ישוב") val cityName: String? = null,
)

@Serializable
private data class CbsResultRaw(
    val records: List<CbsRecordRaw> = emptyList(),
)

@Serializable
private data class CbsResponseRaw(
    val success: Boolean? = null,
    val result: CbsResultRaw? = null,
)

class CbsCitiesProvider(
    private val client: OkHttpClient = HttpClientFactory.defaultClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = HttpClientFactory.json,
) {
    companion object {
        const val CBS_RESOURCE_ID = "5c78e9fa-c2e2-4771-93ff-7f400a12f7ba"
        const val DEFAULT_BASE_URL = "https://data.gov.il/api/3/action/datastore_search"

        private val CITY_ALIASES = mapOf(
            "תל אביב" to "תל אביב - יפו",
            "תל-אביב" to "תל אביב - יפו",
            "תל אביב יפו" to "תל אביב - יפו",
            "תל אביב-יפו" to "תל אביב - יפו",
            "פתח תקוה" to "פתח תקווה",
            "ראשון לציון" to "ראשון לציון",
            "באר שבע" to "באר שבע",
        )

        private fun normalizeHebrewCity(name: String): String =
            name.replace(Regex("[-–—]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
    }

    private val cityCache = ConcurrentHashMap<String, CbsCityMatch>()

    suspend fun resolveCityToCbsCode(cityName: String): CbsCityMatch? {
        val normalized = normalizeHebrewCity(cityName)
        if (normalized.isEmpty()) return null

        val aliased = CITY_ALIASES[normalized] ?: normalized
        cityCache[aliased]?.let { return it }

        val encoded = URLEncoder.encode(aliased, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("$baseUrl?resource_id=$CBS_RESOURCE_ID&q=$encoded&limit=10")
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", "PharmRadarAndroid/1.0")
            .build()

        val res = client.executeText(req)
        if (!res.isSuccessful) {
            throw UpstreamError("cbs", "איתור קוד ישוב נכשל (${res.code})", res.code)
        }

        val data = try {
            json.decodeFromString<CbsResponseRaw>(res.body)
        } catch (_: Exception) {
            throw UpstreamError("cbs", "שירות קוד ישוב החזיר תשובה לא תקינה", 502)
        }

        val records = data.result?.records.orEmpty()
        if (records.isEmpty()) return null

        val targetNorm = normalizeHebrewCity(aliased)
        val best = records.firstOrNull { normalizeHebrewCity(it.cityName.orEmpty()) == targetNorm }
            ?: records.firstOrNull { normalizeHebrewCity(it.cityName.orEmpty()).startsWith(targetNorm) }
            ?: records.first()

        val code = best.cityCode?.content?.trim().orEmpty()
        val officialName = (best.cityName ?: aliased).trim()
        if (code.isEmpty()) return null

        val match = CbsCityMatch(code = code, officialName = officialName)
        cityCache[aliased] = match
        cityCache[normalized] = match
        return match
    }
}
