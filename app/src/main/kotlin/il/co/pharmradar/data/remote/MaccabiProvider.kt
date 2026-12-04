package il.co.pharmradar.data.remote

import il.co.pharmradar.domain.GeoUtils
import il.co.pharmradar.domain.model.MedicationCandidate
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.StockStatus
import il.co.pharmradar.domain.model.SubstituteDrug
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min

data class MacBranchStockResult(
    val branchCode: String,
    val name: String,
    val address: String,
    val city: String,
    val lat: Double,
    val lng: Double,
    val distanceMeters: Int,
    val phone: String?,
    val openingHours: String?,
    val openingHoursLines: List<String>,
    val openingHoursExact: Boolean,
    val isOpen: Boolean?,
    val wazeUrl: String,
    val googleMapsUrl: String,
    val stockByLargoCode: Map<String, StockStatus>,
    val substitutesByLargoCode: Map<String, List<SubstituteDrug>>,
)

@Serializable
data class MacScheduleRow(
    @SerialName("Week_Day") val weekDay: String? = null,
    @SerialName("Morning") val morning: String? = null,
    @SerialName("Afternoon") val afternoon: String? = null,
    @SerialName("Evening") val evening: String? = null,
)

@Serializable
data class MacSubstituteRaw(
    @SerialName("largo_code") val largoCode: JsonPrimitive? = null,
    @SerialName("largo_name") val largoName: String? = null,
    @SerialName("prescription_drug") val prescriptionDrug: Int? = null,
)

@Serializable
data class MacDrugEntry(
    @SerialName("searching_largo_code") val searchingLargoCode: JsonPrimitive? = null,
    @SerialName("changable_drug_list") val changableDrugList: List<MacSubstituteRaw> = emptyList(),
)

@Serializable
data class MacSearchItem(
    @SerialName("PositionId") val positionId: JsonPrimitive? = null,
    @SerialName("ItemKey") val itemKey: String? = null,
    @SerialName("CITY_CODE") val cityCode: String? = null,
    @SerialName("CITY_NAME") val cityName: String? = null,
    @SerialName("SERVICE_NAME") val serviceName: String? = null,
    @SerialName("MACABI_BRUNCH_NAME") val macabiBranchName: String? = null,
    @SerialName("STREET_NAME") val streetName: String? = null,
    @SerialName("HOUSE_NUMBER") val houseNumber: String? = null,
    @SerialName("COORDINATEX") val coordinateX: String? = null,
    @SerialName("COORDINATEY") val coordinateY: String? = null,
    @SerialName("MOBPHONENUMBER") val mobPhoneNumber: String? = null,
    @SerialName("PHONENUMBER") val phoneNumber: String? = null,
    @SerialName("DRUGS_IN_STOCK") val drugsInStock: List<MacDrugEntry> = emptyList(),
    @SerialName("DRUGS_FEW_IN_STOCK") val drugsFewInStock: List<MacDrugEntry> = emptyList(),
    @SerialName("DRUGS_NOT_IN_STOCK") val drugsNotInStock: List<MacDrugEntry> = emptyList(),
    @SerialName("SCHEDULE_DETAILS") val scheduleDetails: List<MacScheduleRow> = emptyList(),
)

@Serializable
private data class MacCatalogItem(
    @SerialName("largo_code") val largoCode: JsonPrimitive,
    val name: String,
    val category: String? = null,
    @SerialName("prescription_drug") val prescriptionDrug: Int? = null,
)

@Serializable
private data class MacCatalogResponse(
    val results: List<MacCatalogItem> = emptyList(),
)

@Serializable
private data class MacSearchResponse(
    @SerialName("NumOfPages") val numOfPages: Int? = null,
    @SerialName("Items") val items: List<MacSearchItem> = emptyList(),
)

class MaccabiProvider(
    private val client: OkHttpClient = HttpClientFactory.defaultClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = HttpClientFactory.json,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://serguide.maccabi4u.co.il"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        private const val REFERER = "https://serguide.maccabi4u.co.il/heb/pharmacy/"

        private val MACCABI_DAY_NAMES = mapOf(
            "1" to "ראשון",
            "2" to "שני",
            "3" to "שלישי",
            "4" to "רביעי",
            "5" to "חמישי",
            "6" to "שישי",
            "7" to "שבת",
        )

        private val JERUSALEM_ZONE = ZoneId.of("Asia/Jerusalem")

        fun parseMaccabiScheduleLines(details: List<MacScheduleRow>?): List<String> {
            if (details.isNullOrEmpty()) return emptyList()
            return details
                .filter { !it.weekDay.isNullOrBlank() }
                .map { d ->
                    val dayLabel = MACCABI_DAY_NAMES[d.weekDay] ?: "יום ${d.weekDay}"
                    val shifts = listOfNotNull(
                        if (d.morning == "X") "בוקר" else null,
                        if (d.afternoon == "X") "צהריים" else null,
                        if (d.evening == "X") "ערב" else null,
                    )
                    if (shifts.isNotEmpty()) "$dayLabel: ${shifts.joinToString(" · ")}" else "$dayLabel: סגור"
                }
        }

        fun formatMaccabiSchedule(details: List<MacScheduleRow>?): String? {
            val lines = parseMaccabiScheduleLines(details).filterNot { it.endsWith(": סגור") }
            return if (lines.isNotEmpty()) lines.take(3).joinToString(" · ") else null
        }

        /**
         * Determines when a Maccabi branch is definitely closed based on Asia/Jerusalem local time
         * and scheduled shifts. Returns `false` if definitively closed, or `null` when inside an active
         * shift window (since Maccabi's public API omits exact HH:MM open/close times).
         */
        fun inferMaccabiClosedNow(
            details: List<MacScheduleRow>?,
            now: Instant = Instant.now(),
        ): Boolean? {
            if (details.isNullOrEmpty()) return null
            val zoned = now.atZone(JERUSALEM_ZONE)
            val todayCode = when (zoned.dayOfWeek) {
                DayOfWeek.SUNDAY -> "1"
                DayOfWeek.MONDAY -> "2"
                DayOfWeek.TUESDAY -> "3"
                DayOfWeek.WEDNESDAY -> "4"
                DayOfWeek.THURSDAY -> "5"
                DayOfWeek.FRIDAY -> "6"
                DayOfWeek.SATURDAY -> "7"
            }
            val hourVal = zoned.hour

            val todayRow = details.firstOrNull { it.weekDay == todayCode } ?: return false
            val hasMorning = todayRow.morning == "X"
            val hasAfternoon = todayRow.afternoon == "X"
            val hasEvening = todayRow.evening == "X"

            if (!hasMorning && !hasAfternoon && !hasEvening) return false
            if (hourVal < 7 || hourVal >= 22) return false
            if (hourVal < 13 && !hasMorning) return false
            if (hourVal in 13..16 && !hasAfternoon) return false
            if (hourVal >= 17 && !hasEvening) return false

            return null
        }

        fun parseMaccabiBranchItem(
            item: MacSearchItem,
            requestedLargos: List<String>,
            userLat: Double,
            userLng: Double,
        ): MacBranchStockResult? {
            val coords = GeoUtils.normalizeIsraelCoords(item.coordinateY, item.coordinateX) ?: return null

            val stockByLargoCode = linkedMapOf<String, StockStatus>()
            val substitutesByLargoCode = linkedMapOf<String, List<SubstituteDrug>>()

            fun applyList(entries: List<MacDrugEntry>, status: StockStatus) {
                for (entry in entries) {
                    val largo = entry.searchingLargoCode?.content?.trim().orEmpty()
                    if (largo.isEmpty()) continue
                    if (stockByLargoCode[largo] == null || stockByLargoCode[largo] == StockStatus.OUT_OF_STOCK) {
                        stockByLargoCode[largo] = status
                    }
                    if (entry.changableDrugList.isNotEmpty()) {
                        val subs = entry.changableDrugList.mapNotNull { s ->
                            val code = s.largoCode?.content?.trim().orEmpty()
                            val name = s.largoName?.trim().orEmpty()
                            if (code.isEmpty() || name.isEmpty()) return@mapNotNull null
                            SubstituteDrug(
                                largoCode = code,
                                name = name,
                                isPrescription = s.prescriptionDrug == 1,
                            )
                        }
                        if (subs.isNotEmpty()) {
                            substitutesByLargoCode[largo] = subs
                        }
                    }
                }
            }

            applyList(item.drugsInStock, StockStatus.IN_STOCK)
            applyList(item.drugsFewInStock, StockStatus.LOW_STOCK)
            applyList(item.drugsNotInStock, StockStatus.OUT_OF_STOCK)

            for (largo in requestedLargos) {
                if (!stockByLargoCode.containsKey(largo)) {
                    stockByLargoCode[largo] = StockStatus.UNKNOWN
                }
            }

            val distanceMeters = GeoUtils.haversineMeters(userLat, userLng, coords.lat, coords.lng)
            val nav = GeoUtils.buildNavigationLinks(coords.lat, coords.lng)
            val street = "${item.streetName.orEmpty()} ${item.houseNumber.orEmpty()}".trim()
            val branchCode = item.positionId?.content?.trim()
                ?: item.itemKey?.trim()
                ?: "${coords.lat},${coords.lng}"

            val openingHoursLines = parseMaccabiScheduleLines(item.scheduleDetails)

            return MacBranchStockResult(
                branchCode = branchCode,
                name = (item.serviceName ?: item.macabiBranchName ?: "מכבי פארם").trim(),
                address = street,
                city = item.cityName.orEmpty().trim(),
                lat = coords.lat,
                lng = coords.lng,
                distanceMeters = distanceMeters,
                phone = item.mobPhoneNumber?.takeIf { it.isNotBlank() }
                    ?: item.phoneNumber?.takeIf { it.isNotBlank() },
                openingHours = formatMaccabiSchedule(item.scheduleDetails),
                openingHoursLines = openingHoursLines,
                openingHoursExact = false,
                isOpen = inferMaccabiClosedNow(item.scheduleDetails),
                wazeUrl = nav.wazeUrl,
                googleMapsUrl = nav.googleMapsUrl,
                stockByLargoCode = stockByLargoCode,
                substitutesByLargoCode = substitutesByLargoCode,
            )
        }
    }

    private suspend inline fun <reified T> fetchMacJson(request: Request): T {
        val res = client.executeText(request)
        if (!res.isSuccessful) {
            throw UpstreamError(
                "maccabi",
                "שגיאת תקשורת מול מכבי פארם (${res.code})",
                res.code,
            )
        }
        if (isHtmlBlockPayload(res.body)) {
            throw UpstreamError(
                "maccabi",
                "אתר מכבי פארם החזיר דף חסימה זמני במקום נתוני מלאי (נסו שוב בעוד רגע)",
                503,
            )
        }
        return try {
            json.decodeFromString<T>(res.body)
        } catch (_: Exception) {
            throw UpstreamError("maccabi", "מכבי פארם החזירה תשובה שאינה JSON תקין")
        }
    }

    private fun Request.Builder.withMacHeaders(): Request.Builder =
        header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)

    suspend fun searchMedications(englishTerms: List<String>): List<MedicationCandidate> = coroutineScope {
        val cleanTerms = englishTerms
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(3)
        if (cleanTerms.isEmpty()) return@coroutineScope emptyList()

        val responses = cleanTerms.map { term ->
            async {
                val encoded = URLEncoder.encode(term, StandardCharsets.UTF_8.name())
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/Api/api/mac_pharmacy/v1/medications/catalog?largo=&name=$encoded&category=&item_state=")
                    .get()
                    .withMacHeaders()
                    .build()
                fetchMacJson<MacCatalogResponse>(req)
            }
        }.awaitAll()

        val byId = linkedMapOf<String, MedicationCandidate>()
        for (res in responses) {
            for (m in res.results) {
                val id = m.largoCode.content.trim()
                if (id.isEmpty() || id in byId) continue
                byId[id] = MedicationCandidate(
                    chain = PharmacyChain.MACCABI,
                    id = id,
                    name = m.name,
                    brandOrCategory = m.category,
                    isPrescription = m.prescriptionDrug == 1,
                )
            }
        }

        byId.values.toList()
    }

    suspend fun checkBatchAvailability(
        largoCodes: List<String>,
        cityCode: String,
        userLat: Double,
        userLng: Double,
    ): List<MacBranchStockResult> = coroutineScope {
        if (largoCodes.isEmpty()) return@coroutineScope emptyList()
        val largoParam = largoCodes.joinToString(",")

        suspend fun fetchPage(pageNumber: Int): MacSearchResponse {
            val body = buildJsonObject {
                put("City", cityCode)
                put("ChapterId", "006")
                put("InitiatorCode", "001")
                put("isKosher", 0)
                put("IsMobileApplication", 0)
                put("PageNumber", pageNumber)
                put("largo", largoParam)
            }.toString()
            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/webapi/api/SearchPage/GetSearchPageSearch/")
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .withMacHeaders()
                .build()
            return fetchMacJson(req)
        }

        val firstPage = fetchPage(1)
        val allItems = firstPage.items.toMutableList()
        val totalPages = min(firstPage.numOfPages ?: 1, 5)

        if (totalPages > 1) {
            val restPages = (2..totalPages).map { pageNum ->
                async { fetchPage(pageNum) }
            }.awaitAll()
            for (p in restPages) {
                allItems.addAll(p.items)
            }
        }

        val parsed = mutableListOf<MacBranchStockResult>()
        val seenCodes = hashSetOf<String>()
        for (item in allItems) {
            val branch = parseMaccabiBranchItem(item, largoCodes, userLat, userLng) ?: continue
            if (!seenCodes.add(branch.branchCode)) continue
            parsed.add(branch)
        }

        parsed
    }
}
