package il.co.pharmradar.data

import il.co.pharmradar.data.remote.CbsCitiesProvider
import il.co.pharmradar.data.remote.GooglePlacesProvider
import il.co.pharmradar.data.remote.MaccabiProvider
import il.co.pharmradar.data.remote.NominatimProvider
import il.co.pharmradar.data.remote.SuperPharmProvider
import il.co.pharmradar.domain.model.AvailabilityMedInput
import il.co.pharmradar.domain.model.ChainStatus
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.StockStatus
import il.co.pharmradar.domain.model.UserLocation
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PharmacyRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: PharmacyRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/sp/SearchProduct") -> MockResponse().setResponseCode(200).setBody(
                        """
                        {
                          "productsSearch": {
                            "products": [
                              { "superposID": 305784, "productTitle": "תרופת מרשם", "productName": "HUMALOG VIAL 10ML", "productSubTitle": "100U/ML" }
                            ]
                          }
                        }
                        """.trimIndent(),
                    )
                    path.startsWith("/mac/Api/api/mac_pharmacy/v1/medications/catalog") ->
                        MockResponse().setResponseCode(200).setBody(
                            """
                            {
                              "results": [
                                { "largo_code": 69988, "name": "HUMALOG INSULIN VIAL 10ML", "prescription_drug": 1 }
                              ]
                            }
                            """.trimIndent(),
                        )
                    path.startsWith("/cbs") -> MockResponse().setResponseCode(200).setBody(
                        """
                        {
                          "success": true,
                          "result": {
                            "records": [
                              { "סמל_ישוב": "5000", "שם_ישוב": "תל אביב - יפו" }
                            ]
                          }
                        }
                        """.trimIndent(),
                    )
                    path.startsWith("/sp/CheckInventoryV2") -> MockResponse().setResponseCode(200).setBody(
                        """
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
                                    "DistanceInMeters": 180,
                                    "IsOpen": true
                                  },
                                  "Products": [
                                    { "ProductSuperPosId": 305784, "AvailableInStock": 1 },
                                    { "ProductSuperPosId": 275343, "AvailableInStock": 0 }
                                  ]
                                }
                              ]
                            }
                          }
                        }
                        """.trimIndent(),
                    )
                    path.startsWith("/mac/webapi/api/SearchPage/GetSearchPageSearch") ->
                        MockResponse().setResponseCode(200).setBody(
                            """
                            {
                              "NumOfPages": 1,
                              "Items": [
                                {
                                  "PositionId": 7101,
                                  "SERVICE_NAME": "מכבי פארם-יפו",
                                  "CITY_NAME": "תל אביב - יפו",
                                  "STREET_NAME": "שדרות ירושלים",
                                  "HOUSE_NUMBER": "10",
                                  "COORDINATEX": "34.7600",
                                  "COORDINATEY": "32.0521",
                                  "DRUGS_IN_STOCK": [{ "searching_largo_code": "113" }],
                                  "DRUGS_NOT_IN_STOCK": [{ "searching_largo_code": "69988" }]
                                }
                              ]
                            }
                            """.trimIndent(),
                        )
                    path.startsWith("/sp/AddressAutocomplete") -> MockResponse().setResponseCode(503).setBody("Blocked")
                    path.startsWith("/nom/search") -> MockResponse().setResponseCode(200).setBody(
                        """
                        [
                          {
                            "lat": "32.0853",
                            "lon": "34.7818",
                            "display_name": "דיזנגוף 50, תל אביב - יפו",
                            "address": { "road": "דיזנגוף", "house_number": "50", "city": "תל אביב - יפו" }
                          }
                        ]
                        """.trimIndent(),
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()

        repository = PharmacyRepository(
            superPharm = SuperPharmProvider(baseUrl = server.url("/sp").toString()),
            maccabi = MaccabiProvider(baseUrl = server.url("/mac").toString()),
            cbsCities = CbsCitiesProvider(baseUrl = server.url("/cbs").toString()),
            nominatim = NominatimProvider(baseUrl = server.url("/nom").toString()),
            googlePlaces = GooglePlacesProvider(placesUrl = server.url("/gp").toString()),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `searchMedications pairs Super-Pharm and Maccabi Hebrew query cleanly`() = runTest {
        val result = repository.searchMedications("הומלוג בקבוקון 10ml")
        assertTrue(result.unified.isNotEmpty())
        val first = result.unified.first()
        assertTrue(first.autoMatched)
        assertEquals("305784", first.superPharm?.id)
        assertEquals("69988", first.maccabi?.id)
    }

    @Test
    fun `checkAvailability merges both chains and computes split order`() = runTest {
        val loc = UserLocation(32.0853, 34.7818, "תל אביב - יפו", "תל אביב - יפו")
        val meds = listOf(
            AvailabilityMedInput("m1", "Humalog Vial", 305784L, "69988"),
            AvailabilityMedInput("m2", "Acamol", 275343L, "113"),
        )

        val response = repository.checkAvailability(loc, meds)
        assertEquals(2, response.branches.size)
        assertEquals(ChainStatus.OK, response.chainStates[PharmacyChain.SUPER_PHARM]?.status)
        assertEquals(ChainStatus.OK, response.chainStates[PharmacyChain.MACCABI]?.status)
        assertEquals("תל אביב - יפו", response.chainStates[PharmacyChain.MACCABI]?.cityResolved)
        assertEquals(1, response.branches[0].controlNumber)
        assertEquals(2, response.branches[1].controlNumber)
        assertEquals(StockStatus.IN_STOCK, response.branches[0].items["m1"]?.status)
        assertNotNull(response.recommendedSplit)
        assertTrue(response.recommendedSplit!!.isComplete)
        assertEquals(2, response.recommendedSplit!!.stops.size)
    }

    @Test
    fun `autocompleteLocations falls back to Nominatim when Super-Pharm fails`() = runTest {
        val results = repository.autocompleteLocations("דיזנגוף 50")
        assertEquals(1, results.size)
        assertEquals("תל אביב - יפו", results[0].cityName)
    }
}
