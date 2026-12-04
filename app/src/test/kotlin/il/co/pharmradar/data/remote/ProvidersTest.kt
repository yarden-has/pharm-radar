package il.co.pharmradar.data.remote

import il.co.pharmradar.domain.model.StockStatus
import il.co.pharmradar.domain.model.UserLocation
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class ProvidersTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `maps Super-Pharm AvailableInStock codes accurately`() {
        assertEquals(StockStatus.IN_STOCK, SuperPharmProvider.mapSuperPharmStockCode(1))
        assertEquals(StockStatus.LOW_STOCK, SuperPharmProvider.mapSuperPharmStockCode(2))
        assertEquals(StockStatus.OUT_OF_STOCK, SuperPharmProvider.mapSuperPharmStockCode(0))
        assertEquals(StockStatus.NOT_CARRIED, SuperPharmProvider.mapSuperPharmStockCode(3))
        assertEquals(StockStatus.UNKNOWN, SuperPharmProvider.mapSuperPharmStockCode(99))
    }

    @Test
    fun `unwraps Super-Pharm double-encoded JSON and fixes swapped coordinates`() = runTest {
        val inner = """
            {
              "ObjData": {
                "InventoryData": {
                  "items": [
                    {
                      "BranchNearby": {
                        "BranchCode": "109",
                        "BranchName": "אבן גבירול",
                        "BranchAddress": "אבן גבירול 124",
                        "BranchCity": "תל אביב - יפו",
                        "Latitude": 34.78227,
                        "Longitude": 32.08689,
                        "DistanceInMeters": 181.8,
                        "IsOpen": false,
                        "TodayCloseTime": "23:00",
                        "BranchOpeningTime": "א'-ה': 07:30-23:00\r\nשישי: 07:30-19:00"
                      },
                      "Products": [
                        { "ProductSuperPosId": 275343, "AvailableInStock": 1 },
                        { "ProductSuperPosId": 305784, "AvailableInStock": 0 }
                      ]
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val doubleEncoded = HttpClientFactory.json.encodeToString(kotlinx.serialization.json.JsonPrimitive(inner))
        server.enqueue(MockResponse().setResponseCode(200).setBody(doubleEncoded))

        val provider = SuperPharmProvider(baseUrl = server.url("/").toString())
        val res = provider.checkBatchAvailability(listOf(275343L, 305784L), 32.0853, 34.7818)
        assertEquals(1, res.size)
        assertEquals(32.08689, res[0].lat, 0.0001)
        assertEquals(34.78227, res[0].lng, 0.0001)
        assertEquals(StockStatus.IN_STOCK, res[0].stockBySuperposId["275343"])
        assertEquals(StockStatus.OUT_OF_STOCK, res[0].stockBySuperposId["305784"])
        assertEquals(false, res[0].isOpen)
        assertTrue(res[0].openingHoursExact)
        assertEquals(listOf("א'-ה': 07:30-23:00", "שישי: 07:30-19:00"), res[0].openingHoursLines)
    }

    @Test(expected = UpstreamError::class)
    fun `throws UpstreamError on invalid Super-Pharm payload instead of falling back`() {
        val provider = SuperPharmProvider()
        provider.parseSuperPharmInventoryPayload("\"not-json\"")
    }

    @Test
    fun `parses Maccabi multi-largo branch items including substitutes`() {
        val parsed = MaccabiProvider.parseMaccabiBranchItem(
            item = MacSearchItem(
                positionId = JsonPrimitive(7101),
                serviceName = "מכבי פארם-יפו",
                cityName = "תל אביב - יפו",
                streetName = "שדרות ירושלים",
                houseNumber = "10",
                coordinateX = "34.7600914",
                coordinateY = "32.0521746",
                mobPhoneNumber = "03-5555555",
                drugsInStock = listOf(MacDrugEntry(searchingLargoCode = JsonPrimitive("58299"))),
                drugsNotInStock = listOf(
                    MacDrugEntry(
                        searchingLargoCode = JsonPrimitive("113"),
                        changableDrugList = listOf(
                            MacSubstituteRaw(
                                largoCode = JsonPrimitive("7913"),
                                largoName = "DEXAMOL 500MG 20TAB",
                                prescriptionDrug = 0,
                            ),
                        ),
                    ),
                ),
            ),
            requestedLargos = listOf("58299", "113"),
            userLat = 32.0853,
            userLng = 34.7818,
        )

        assertNotNull(parsed)
        assertEquals(StockStatus.IN_STOCK, parsed!!.stockByLargoCode["58299"])
        assertEquals(StockStatus.OUT_OF_STOCK, parsed.stockByLargoCode["113"])
        assertEquals(1, parsed.substitutesByLargoCode["113"]?.size)
        assertEquals("7913", parsed.substitutesByLargoCode["113"]?.first()?.largoCode)
    }

    @Test(expected = UpstreamError::class)
    fun `throws UpstreamError when Maccabi returns HTML Radware instead of JSON`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<!DOCTYPE html><html><title>Radware</title></html>"),
        )
        val provider = MaccabiProvider(baseUrl = server.url("/").toString())
        provider.checkBatchAvailability(listOf("113"), "5000", 32.0853, 34.7818)
    }

    @Test
    fun `parses Maccabi schedule lines and identifies closed windows without claiming open`() {
        val schedule = listOf(
            MacScheduleRow(weekDay = "1", morning = "X", afternoon = "X", evening = ""),
            MacScheduleRow(weekDay = "6", morning = "X", afternoon = "", evening = ""),
            MacScheduleRow(weekDay = "7", morning = "", afternoon = "", evening = ""),
        )
        val lines = MaccabiProvider.parseMaccabiScheduleLines(schedule)
        assertEquals(
            listOf("ראשון: בוקר · צהריים", "שישי: בוקר", "שבת: סגור"),
            lines,
        )

        assertEquals(false, MaccabiProvider.inferMaccabiClosedNow(schedule, Instant.parse("2026-12-05T10:00:00Z")))
        assertEquals(false, MaccabiProvider.inferMaccabiClosedNow(schedule, Instant.parse("2026-12-06T17:00:00Z")))
        assertNull(MaccabiProvider.inferMaccabiClosedNow(schedule, Instant.parse("2026-12-06T08:00:00Z")))
    }

    @Test
    fun `throws UpstreamError with Hebrew message when Super-Pharm search returns HTML block page`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html")
                .setBody("<!DOCTYPE html><html><body>Blocked</body></html>"),
        )
        val provider = SuperPharmProvider(baseUrl = server.url("/").toString())
        var caught: UpstreamError? = null
        try {
            provider.searchMedications(listOf("Humalog"))
        } catch (err: UpstreamError) {
            caught = err
        }
        assertNotNull(caught)
        assertEquals("super-pharm", caught!!.chain)
        assertTrue(caught.message.contains("סופר-פארם"))
    }

    @Test(expected = UpstreamError::class)
    fun `throws UpstreamError when Super-Pharm address autocomplete returns HTML block page`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html")
                .setBody("<!DOCTYPE html><html><body>Blocked</body></html>"),
        )
        val provider = SuperPharmProvider(baseUrl = server.url("/").toString())
        provider.autocompleteAddress("תל אביב")
    }

    @Test
    fun `maps Nominatim Israel search items to UserLocation and filters non-Israel coordinates`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      {
                        "lat": "32.0853",
                        "lon": "34.7818",
                        "display_name": "דיזנגוף 50, תל אביב - יפו, ישראל",
                        "address": { "road": "דיזנגוף", "house_number": "50", "city": "תל אביב - יפו" }
                      },
                      {
                        "lat": "48.8566",
                        "lon": "2.3522",
                        "display_name": "Paris, France",
                        "address": { "city": "Paris" }
                      }
                    ]
                    """.trimIndent(),
                ),
        )
        val provider = NominatimProvider(baseUrl = server.url("/").toString())
        val results = provider.searchIsraelLocations("דיזנגוף 50")
        assertEquals(1, results.size)
        assertEquals(
            UserLocation(
                lat = 32.0853,
                lng = 34.7818,
                label = "דיזנגוף 50, תל אביב - יפו",
                cityName = "תל אביב - יפו",
            ),
            results[0],
        )
    }
}
