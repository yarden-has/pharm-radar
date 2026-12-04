package il.co.pharmradar.data.remote

import il.co.pharmradar.domain.model.BranchHoursLookupInput
import il.co.pharmradar.domain.model.GoogleOpeningPeriod
import il.co.pharmradar.domain.model.GoogleOpeningPeriodPoint
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

class GooglePlacesTest {
    private lateinit var server: MockWebServer

    private val samplePeriods = listOf(
        GoogleOpeningPeriod(
            open = GoogleOpeningPeriodPoint(0, 8, 0),
            close = GoogleOpeningPeriodPoint(0, 19, 0),
        ),
        GoogleOpeningPeriod(
            open = GoogleOpeningPeriodPoint(5, 8, 0),
            close = GoogleOpeningPeriodPoint(5, 13, 30),
        ),
    )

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
    fun `evaluates open status and exact close time in Asia Jerusalem`() {
        assertEquals(
            HoursEvaluationResult(isOpen = true, todayCloseTime = "19:00"),
            GooglePlacesProvider.evaluateGoogleHoursNow(
                samplePeriods,
                Instant.parse("2026-12-06T08:15:00Z"),
            ),
        )
        assertEquals(
            HoursEvaluationResult(isOpen = false, todayCloseTime = null),
            GooglePlacesProvider.evaluateGoogleHoursNow(
                samplePeriods,
                Instant.parse("2026-12-06T17:30:00Z"),
            ),
        )
        assertEquals(
            HoursEvaluationResult(isOpen = false, todayCloseTime = null),
            GooglePlacesProvider.evaluateGoogleHoursNow(
                samplePeriods,
                Instant.parse("2026-12-05T10:00:00Z"),
            ),
        )
    }

    @Test
    fun `handles 24_7 and midnight-wrap periods`() {
        assertEquals(
            HoursEvaluationResult(isOpen = true, todayCloseTime = "24 שעות"),
            GooglePlacesProvider.evaluateGoogleHoursNow(
                listOf(GoogleOpeningPeriod(open = GoogleOpeningPeriodPoint(0, 0, 0))),
                Instant.parse("2026-12-05T21:00:00Z"),
            ),
        )

        val wrap = listOf(
            GoogleOpeningPeriod(
                open = GoogleOpeningPeriodPoint(6, 20, 0),
                close = GoogleOpeningPeriodPoint(0, 2, 0),
            ),
        )
        assertEquals(
            HoursEvaluationResult(isOpen = true, todayCloseTime = "02:00"),
            GooglePlacesProvider.evaluateGoogleHoursNow(
                wrap,
                Instant.parse("2026-12-05T23:00:00Z"),
            ),
        )
    }

    @Test
    fun `parses Google Places API New searchText response and caches by branch id`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "places": [
                        {
                          "id": "place_123",
                          "regularOpeningHours": {
                            "weekdayDescriptions": [
                              "יום ראשון: 08:00–19:00",
                              "יום שני: 08:00–19:00"
                            ],
                            "periods": [
                              { "open": { "day": 0, "hour": 8, "minute": 0 }, "close": { "day": 0, "hour": 19, "minute": 0 } }
                            ]
                          }
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val provider = GooglePlacesProvider(placesUrl = server.url("/v1/places:searchText").toString())
        val branch = BranchHoursLookupInput(
            id = "maccabi:test-cache",
            name = "מכבי פארם-יפו",
            address = "התקומה 36",
            city = "תל אביב - יפו",
            lat = 32.0521,
            lng = 34.7601,
        )

        val first = provider.fetchGooglePlaceHours(branch, "test-key")
        val second = provider.fetchGooglePlaceHours(branch, "test-key")

        assertNotNull(first)
        assertEquals(
            listOf("יום ראשון: 08:00–19:00", "יום שני: 08:00–19:00"),
            first!!.weekdayDescriptions,
        )
        assertEquals(first, second)
        assertEquals(1, server.requestCount)
    }
}
