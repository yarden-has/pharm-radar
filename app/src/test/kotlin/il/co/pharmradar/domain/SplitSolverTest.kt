package il.co.pharmradar.domain

import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.ItemStockInfo
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.StockStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitSolverTest {
    private fun makeBranch(
        id: String,
        lat: Double,
        lng: Double,
        distanceMeters: Int,
        statuses: Map<String, StockStatus>,
    ): BranchMultiAvailability {
        val items = statuses.mapValues { (k, v) -> ItemStockInfo(medicationId = k, status = v) }
        val availableCount = statuses.values.count {
            it == StockStatus.IN_STOCK || it == StockStatus.LOW_STOCK
        }
        return BranchMultiAvailability(
            id = id,
            chain = if (id.startsWith("sp")) PharmacyChain.SUPER_PHARM else PharmacyChain.MACCABI,
            branchCode = id,
            name = id,
            address = "רחוב 1",
            city = "תל אביב",
            lat = lat,
            lng = lng,
            distanceMeters = distanceMeters,
            wazeUrl = "https://waze.com",
            googleMapsUrl = "https://maps.google.com",
            items = items,
            availableCount = availableCount,
            requestedCount = statuses.size,
            isFullMatch = availableCount == statuses.size,
            controlNumber = 1,
        )
    }

    @Test
    fun `returns null when a nearby branch already has all medications in stock`() {
        val branches = listOf(
            makeBranch(
                "sp-1",
                32.086,
                34.782,
                200,
                mapOf("m1" to StockStatus.IN_STOCK, "m2" to StockStatus.IN_STOCK),
            ),
            makeBranch(
                "mac-1",
                32.087,
                34.783,
                300,
                mapOf("m1" to StockStatus.IN_STOCK, "m2" to StockStatus.OUT_OF_STOCK),
            ),
        )
        assertNull(SplitSolver.computeRecommendedSplit(branches, listOf("m1", "m2"), 32.085, 34.781))
    }

    @Test
    fun `finds an optimal 2-stop split covering all medications when no single branch has everything`() {
        val branches = listOf(
            makeBranch(
                "sp-1",
                32.086,
                34.782,
                180,
                mapOf(
                    "m1" to StockStatus.IN_STOCK,
                    "m2" to StockStatus.IN_STOCK,
                    "m3" to StockStatus.OUT_OF_STOCK,
                ),
            ),
            makeBranch(
                "mac-1",
                32.088,
                34.784,
                420,
                mapOf(
                    "m1" to StockStatus.OUT_OF_STOCK,
                    "m2" to StockStatus.LOW_STOCK,
                    "m3" to StockStatus.IN_STOCK,
                ),
            ),
            makeBranch(
                "sp-far",
                32.12,
                34.81,
                4500,
                mapOf(
                    "m1" to StockStatus.OUT_OF_STOCK,
                    "m2" to StockStatus.OUT_OF_STOCK,
                    "m3" to StockStatus.IN_STOCK,
                ),
            ),
        )

        val plan = SplitSolver.computeRecommendedSplit(
            branches,
            listOf("m1", "m2", "m3"),
            32.0853,
            34.7818,
        )
        assertNotNull(plan)
        assertTrue(plan!!.isComplete)
        assertEquals(2, plan.stops.size)
        assertEquals("sp-1", plan.stops[0].branch.id)
        assertEquals(listOf("m1", "m2"), plan.stops[0].pickupMedicationIds)
        assertEquals("mac-1", plan.stops[1].branch.id)
        assertEquals(listOf("m3"), plan.stops[1].pickupMedicationIds)
    }

    @Test
    fun `reports uncovered medications honestly when one item is out of stock everywhere`() {
        val branches = listOf(
            makeBranch(
                "sp-1",
                32.086,
                34.782,
                180,
                mapOf(
                    "m1" to StockStatus.IN_STOCK,
                    "m2" to StockStatus.OUT_OF_STOCK,
                    "m3" to StockStatus.OUT_OF_STOCK,
                ),
            ),
            makeBranch(
                "mac-1",
                32.088,
                34.784,
                420,
                mapOf(
                    "m1" to StockStatus.OUT_OF_STOCK,
                    "m2" to StockStatus.IN_STOCK,
                    "m3" to StockStatus.OUT_OF_STOCK,
                ),
            ),
        )

        val plan = SplitSolver.computeRecommendedSplit(
            branches,
            listOf("m1", "m2", "m3"),
            32.0853,
            34.7818,
        )
        assertNotNull(plan)
        assertFalse(plan!!.isComplete)
        assertEquals(listOf("m1", "m2"), plan.coveredMedicationIds)
        assertEquals(listOf("m3"), plan.uncoveredMedicationIds)
    }
}
