package il.co.pharmradar.ui.components

import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.SplitPlan
import il.co.pharmradar.domain.model.SplitStop
import il.co.pharmradar.domain.model.UserLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PharmacyMapBoundsTest {

    private val telAviv = UserLocation(
        lat = 32.0853,
        lng = 34.7818,
        label = "תל אביב - יפו",
        cityName = "תל אביב - יפו",
    )

    private fun makeBranch(
        id: String,
        lat: Double,
        lng: Double,
        controlNumber: Int = 1,
    ) = BranchMultiAvailability(
        id = id,
        chain = PharmacyChain.SUPER_PHARM,
        branchCode = id,
        name = "סניף $id",
        address = "רחוב $id",
        city = "תל אביב - יפו",
        lat = lat,
        lng = lng,
        distanceMeters = 250,
        wazeUrl = "https://waze.com/ul?ll=$lat,$lng&navigate=yes",
        googleMapsUrl = "https://www.google.com/maps/search/?api=1&query=$lat,$lng",
        items = emptyMap(),
        availableCount = 1,
        requestedCount = 1,
        isFullMatch = true,
        controlNumber = controlNumber,
    )

    @Test
    fun `isValidMapCoordinate accepts valid Israeli coordinates and rejects invalid ones`() {
        assertTrue(isValidMapCoordinate(32.0853, 34.7818))
        assertTrue(isValidMapCoordinate(-85.0, 180.0))
        assertTrue(isValidMapCoordinate(85.0, -180.0))

        assertFalse(isValidMapCoordinate(0.0, 0.0))
        assertFalse(isValidMapCoordinate(Double.NaN, 34.7818))
        assertFalse(isValidMapCoordinate(32.0853, Double.POSITIVE_INFINITY))
        assertFalse(isValidMapCoordinate(86.0, 34.7818))
        assertFalse(isValidMapCoordinate(-86.0, 34.7818))
        assertFalse(isValidMapCoordinate(32.0853, 181.0))
        assertFalse(isValidMapCoordinate(32.0853, -181.0))
    }

    @Test
    fun `selectCameraTargetPoints falls back to user location when no branches exist`() {
        val points = selectCameraTargetPoints(
            location = telAviv,
            branches = emptyList(),
            splitPlan = null,
            showSplitRoute = false,
        )
        assertEquals(listOf(MapLatLng(telAviv.lat, telAviv.lng)), points)
    }

    @Test
    fun `selectCameraTargetPoints filters invalid branch coordinates`() {
        val valid = makeBranch("valid", 32.09, 34.79, 1)
        val zero = makeBranch("zero", 0.0, 0.0, 2)
        val nan = makeBranch("nan", Double.NaN, 34.80, 3)

        val points = selectCameraTargetPoints(
            location = telAviv,
            branches = listOf(zero, valid, nan),
            splitPlan = null,
            showSplitRoute = false,
        )

        assertEquals(
            listOf(
                MapLatLng(telAviv.lat, telAviv.lng),
                MapLatLng(valid.lat, valid.lng),
            ),
            points,
        )
    }

    @Test
    fun `selectCameraTargetPoints prioritizes split route stops when showSplitRoute is true`() {
        val stop1 = makeBranch("stop1", 32.091, 34.791, 1)
        val stop2 = makeBranch("stop2", 32.095, 34.795, 2)
        val other = makeBranch("other", 32.120, 34.820, 3)
        val splitPlan = SplitPlan(
            stops = listOf(
                SplitStop(stop1, listOf("med1")),
                SplitStop(stop2, listOf("med2")),
            ),
            coveredMedicationIds = listOf("med1", "med2"),
            uncoveredMedicationIds = emptyList(),
            totalRouteMeters = 900,
            isComplete = true,
        )

        val points = selectCameraTargetPoints(
            location = telAviv,
            branches = listOf(other, stop1, stop2),
            splitPlan = splitPlan,
            showSplitRoute = true,
        )

        assertEquals(
            listOf(
                MapLatLng(telAviv.lat, telAviv.lng),
                MapLatLng(stop1.lat, stop1.lng),
                MapLatLng(stop2.lat, stop2.lng),
            ),
            points,
        )
    }

    @Test
    fun `selectCameraTargetPoints includes split stops and caps non-stop branches`() {
        val nonStops = (1..20).map { i ->
            makeBranch("b$i", 32.08 + i * 0.001, 34.78 + i * 0.001, i)
        }
        val lateStop = makeBranch("lateStop", 32.15, 34.85, 21)
        val splitPlan = SplitPlan(
            stops = listOf(SplitStop(lateStop, listOf("med1"))),
            coveredMedicationIds = listOf("med1"),
            uncoveredMedicationIds = emptyList(),
            totalRouteMeters = 500,
            isComplete = true,
        )

        val points = selectCameraTargetPoints(
            location = telAviv,
            branches = nonStops + lateStop,
            splitPlan = splitPlan,
            showSplitRoute = false,
            maxNonStopBranches = 15,
        )

        // 1 user location + 1 split stop + 15 capped non-stop branches = 17
        assertEquals(17, points.size)
        assertTrue(points.contains(MapLatLng(telAviv.lat, telAviv.lng)))
        assertTrue(points.contains(MapLatLng(lateStop.lat, lateStop.lng)))
    }

    @Test
    fun `hasNonDegenerateSpan distinguishes single or identical points from spread points`() {
        assertFalse(hasNonDegenerateSpan(emptyList()))
        assertFalse(hasNonDegenerateSpan(listOf(MapLatLng(32.0853, 34.7818))))
        assertFalse(
            hasNonDegenerateSpan(
                listOf(
                    MapLatLng(32.0853, 34.7818),
                    MapLatLng(32.08531, 34.78181),
                ),
            ),
        )
        assertTrue(
            hasNonDegenerateSpan(
                listOf(
                    MapLatLng(32.0853, 34.7818),
                    MapLatLng(32.0860, 34.7818),
                ),
            ),
        )
    }
}
