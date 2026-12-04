package il.co.pharmradar.data.remote

import il.co.pharmradar.domain.GeoUtils
import il.co.pharmradar.domain.model.MedicationCandidate
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.StockStatus
import il.co.pharmradar.domain.model.UserLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class SpBranchStockResult(
    val branchCode: String,
    val name: String,
    val address: String,
    val city: String,
    val lat: Double,
    val lng: Double,
    val distanceMeters: Int,
    val openingHours: String?,
    val openingHoursLines: List<String>,
    val openingHoursExact: Boolean,
    val todayCloseTime: String?,
    val isOpen: Boolean?,
    val wazeUrl: String,
    val googleMapsUrl: String,
    val stockBySuperposId: Map<String, StockStatus>,
)

@Serializable
private data class SpProductRaw(
    val superposID: Long? = null,
    val productTitle: String? = null,
    val productName: String? = null,
    val productSubTitle: String? = null,
    val primaryBarcode: String? = null,
    val barcode: String? = null,
)

@Serializable
private data class SpProductsSearchRaw(
    val products: List<SpProductRaw> = emptyList(),
)

@Serializable
private data class SpSearchResponseRaw(
    val productsSearch: SpProductsSearchRaw? = null,
)

@Serializable
private data class SpAddressTermRaw(
    val value: String? = null,
)

@Serializable
private data class SpLatLngRaw(
    val lat: Double? = null,
    val lng: Double? = null,
)

@Serializable
private data class SpAddressPredictionRaw(
    val description: String? = null,
    val location: SpLatLngRaw? = null,
    val terms: List<SpAddressTermRaw> = emptyList(),
)

@Serializable
private data class SpAddressResponseRaw(
    val predictions: List<SpAddressPredictionRaw> = emptyList(),
)

@Serializable
internal data class SpInventoryBranchRaw(
    @SerialName("BranchCode") val branchCode: JsonPrimitive? = null,
    @SerialName("BranchName") val branchName: String? = null,
    @SerialName("BranchAddress") val branchAddress: String? = null,
    @SerialName("BranchCity") val branchCity: String? = null,
    @SerialName("BranchOpeningTime") val branchOpeningTime: String? = null,
    @SerialName("TodayCloseTime") val todayCloseTime: String? = null,
    @SerialName("IsOpen") val isOpen: Boolean? = null,
    @SerialName("Latitude") val latitude: Double? = null,
    @SerialName("Longitude") val longitude: Double? = null,
    @SerialName("DistanceInMeters") val distanceInMeters: Double? = null,
)

@Serializable
internal data class SpInventoryProductRaw(
    @SerialName("ProductSuperPosId") val productSuperPosId: Long? = null,
    @SerialName("AvailableInStock") val availableInStock: Int? = null,
)

@Serializable
internal data class SpInventoryItemRaw(
    @SerialName("BranchNearby") val branchNearby: SpInventoryBranchRaw? = null,
    @SerialName("Products") val products: List<SpInventoryProductRaw> = emptyList(),
)

@Serializable
private data class SpInventoryDataWrapperRaw(
    val items: List<SpInventoryItemRaw> = emptyList(),
)

@Serializable
private data class SpObjDataRaw(
    @SerialName("InventoryData") val inventoryData: SpInventoryDataWrapperRaw? = null,
)

@Serializable
private data class SpInventoryPayloadRaw(
    @SerialName("Status") val status: Int? = null,
    @SerialName("ErrorDescription") val errorDescription: String? = null,
    @SerialName("ObjData") val objData: SpObjDataRaw? = null,
)

class SuperPharmProvider(
    private val client: OkHttpClient = HttpClientFactory.defaultClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = HttpClientFactory.json,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://spinventoryapp.super-pharm.co.il/api/InventoryCheck"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        fun mapSuperPharmStockCode(code: Int?): StockStatus = when (code) {
            1 -> StockStatus.IN_STOCK
            2 -> StockStatus.LOW_STOCK
            0 -> StockStatus.OUT_OF_STOCK
            3 -> StockStatus.NOT_CARRIED
            else -> StockStatus.UNKNOWN
        }
    }

    private fun buildPostRequest(path: String, jsonBody: String): Request =
        Request.Builder()
            .url("${baseUrl.trimEnd('/')}/$path")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Accept-Language", "he-IL,he;q=0.9,en;q=0.8")
            .header("User-Agent", USER_AGENT)
            .build()

    private fun parseSuperPharmJsonElement(rawText: String): JsonElement {
        if (isHtmlBlockPayload(rawText)) {
            throw UpstreamError(
                chain = "super-pharm",
                message = "סופר-פארם חוסמת זמנית בקשות מרשת זו (מכבי פארם זמינה כרגיל)",
                statusCode = 503,
            )
        }
        return try {
            json.parseToJsonElement(rawText)
        } catch (_: Exception) {
            throw UpstreamError(
                chain = "super-pharm",
                message = "סופר-פארם החזירה תשובה שאינה JSON תקין",
                statusCode = 502,
            )
        }
    }

    internal fun parseSuperPharmInventoryPayload(rawText: String): List<SpInventoryItemRaw> {
        var element: JsonElement = parseSuperPharmJsonElement(rawText)
        if (element is JsonPrimitive && element.isString) {
            val innerText = element.content
            element = try {
                json.parseToJsonElement(innerText)
            } catch (_: Exception) {
                throw UpstreamError("super-pharm", "סופר-פארם החזירה תשובה לא תקינה")
            }
        }
        if (element !is JsonObject) {
            throw UpstreamError("super-pharm", "מבנה נתונים לא צפוי מסופר-פארם")
        }
        val payload = try {
            json.decodeFromJsonElement(SpInventoryPayloadRaw.serializer(), element)
        } catch (_: Exception) {
            throw UpstreamError("super-pharm", "מבנה נתונים לא צפוי מסופר-פארם")
        }
        if (payload.status != null && payload.status != 0 && payload.status != 200 &&
            !payload.errorDescription.isNullOrBlank()
        ) {
            throw UpstreamError("super-pharm", payload.errorDescription, payload.status)
        }
        return payload.objData?.inventoryData?.items.orEmpty()
    }

    private fun buildSpCandidateName(p: SpProductRaw): Triple<String, String?, Boolean> {
        val title = p.productTitle.orEmpty().trim()
        val pname = p.productName.orEmpty().trim()
        val sub = p.productSubTitle.orEmpty().trim()
        val isPrescription = title == "תרופת מרשם"

        return if (isPrescription) {
            Triple(
                pname.ifEmpty { title },
                sub.ifEmpty { "תרופת מרשם" },
                true,
            )
        } else {
            val combined = listOf(title, pname).filter { it.isNotEmpty() }.joinToString(" · ")
            Triple(
                combined.ifEmpty { sub.ifEmpty { "מוצר ${p.superposID ?: ""}" } },
                sub.ifEmpty { null },
                false,
            )
        }
    }

    suspend fun searchMedications(searchTerms: List<String>): List<MedicationCandidate> = coroutineScope {
        val cleanTerms = searchTerms
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(3)
        if (cleanTerms.isEmpty()) return@coroutineScope emptyList()

        val responses = cleanTerms.map { term ->
            async {
                val payload = buildJsonObject {
                    put("searchString", term)
                    put("page", 3)
                }.toString()
                val res = client.executeText(buildPostRequest("SearchProduct", payload))
                if (!res.isSuccessful) {
                    throw UpstreamError(
                        "super-pharm",
                        "שגיאת תקשורת מול סופר-פארם (${res.code})",
                        res.code,
                    )
                }
                val el = parseSuperPharmJsonElement(res.body)
                json.decodeFromJsonElement(SpSearchResponseRaw.serializer(), el)
            }
        }.awaitAll()

        val byId = linkedMapOf<String, MedicationCandidate>()
        for (data in responses) {
            val products = data.productsSearch?.products.orEmpty()
            for (p in products) {
                val spId = p.superposID ?: continue
                val id = spId.toString()
                if (id in byId) continue
                val (name, subtitle, isPrescription) = buildSpCandidateName(p)
                byId[id] = MedicationCandidate(
                    chain = PharmacyChain.SUPER_PHARM,
                    id = id,
                    name = name,
                    subtitle = subtitle,
                    isPrescription = isPrescription,
                    barcode = p.primaryBarcode ?: p.barcode,
                )
            }
        }

        byId.values.toList()
    }

    suspend fun checkBatchAvailability(
        superposIds: List<Long>,
        lat: Double,
        lng: Double,
    ): List<SpBranchStockResult> {
        if (superposIds.isEmpty()) return emptyList()

        val body = buildJsonObject {
            put("Longitude", lng)
            put("Latitude", lat)
            put("branchNumber", 1)
            putJsonArray("SuperPosids") {
                superposIds.forEach { add(it) }
            }
        }.toString()

        val res = client.executeText(buildPostRequest("CheckInventoryV2", body))
        if (!res.isSuccessful) {
            throw UpstreamError(
                "super-pharm",
                "בדיקת מלאי בסופר-פארם נכשלה (${res.code})",
                res.code,
            )
        }

        val items = parseSuperPharmInventoryPayload(res.body)
        val results = mutableListOf<SpBranchStockResult>()

        for (item in items) {
            val b = item.branchNearby ?: continue
            val rawCode = b.branchCode?.content?.trim().orEmpty()
            if (rawCode.isEmpty()) continue
            val coords = GeoUtils.normalizeIsraelCoords(b.latitude, b.longitude) ?: continue

            val stockBySuperposId = linkedMapOf<String, StockStatus>()
            for (prod in item.products) {
                val posId = prod.productSuperPosId ?: continue
                stockBySuperposId[posId.toString()] = mapSuperPharmStockCode(prod.availableInStock)
            }

            val distanceMeters = if (b.distanceInMeters != null && b.distanceInMeters.isFinite()) {
                kotlin.math.round(b.distanceInMeters).toInt()
            } else {
                GeoUtils.haversineMeters(lat, lng, coords.lat, coords.lng)
            }

            val nav = GeoUtils.buildNavigationLinks(coords.lat, coords.lng)
            val openingHoursLines = b.branchOpeningTime.orEmpty()
                .split(Regex("\\r?\\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            results.add(
                SpBranchStockResult(
                    branchCode = rawCode,
                    name = "סופר-פארם ${b.branchName ?: rawCode}".trim(),
                    address = b.branchAddress.orEmpty().trim(),
                    city = b.branchCity.orEmpty().trim(),
                    lat = coords.lat,
                    lng = coords.lng,
                    distanceMeters = distanceMeters,
                    openingHours = if (openingHoursLines.isNotEmpty()) {
                        openingHoursLines.joinToString(" · ")
                    } else {
                        null
                    },
                    openingHoursLines = openingHoursLines,
                    openingHoursExact = openingHoursLines.isNotEmpty(),
                    todayCloseTime = b.todayCloseTime,
                    isOpen = b.isOpen,
                    wazeUrl = nav.wazeUrl,
                    googleMapsUrl = nav.googleMapsUrl,
                    stockBySuperposId = stockBySuperposId,
                ),
            )
        }

        return results
    }

    suspend fun autocompleteAddress(input: String): List<UserLocation> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return emptyList()

        val body = buildJsonObject {
            put("Input", trimmed)
        }.toString()

        val res = client.executeText(buildPostRequest("AddressAutocomplete", body))
        if (!res.isSuccessful) {
            throw UpstreamError("super-pharm", "איתור כתובת נכשל (${res.code})", res.code)
        }

        val el = parseSuperPharmJsonElement(res.body)
        val data = json.decodeFromJsonElement(SpAddressResponseRaw.serializer(), el)
        val locations = mutableListOf<UserLocation>()

        for (p in data.predictions) {
            val coords = GeoUtils.normalizeIsraelCoords(p.location?.lat, p.location?.lng) ?: continue
            val terms = p.terms
                .map { it.value.orEmpty().trim() }
                .filter { it.isNotEmpty() && it != "ישראל" }
            val cityName = terms.lastOrNull() ?: p.description.orEmpty()
            locations.add(
                UserLocation(
                    lat = coords.lat,
                    lng = coords.lng,
                    label = p.description ?: cityName,
                    cityName = cityName,
                ),
            )
        }

        return locations
    }
}
