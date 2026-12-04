package il.co.pharmradar.domain

import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.SplitPlan
import il.co.pharmradar.domain.model.SplitStop
import il.co.pharmradar.domain.model.StockStatus
import kotlin.math.max
import kotlin.math.min

object SplitSolver {
    fun isAvailableStatus(status: StockStatus?): Boolean =
        status == StockStatus.IN_STOCK || status == StockStatus.LOW_STOCK

    private fun statusWeight(status: StockStatus?): Int = when (status) {
        StockStatus.IN_STOCK -> 2
        StockStatus.LOW_STOCK -> 1
        else -> 0
    }

    private fun estimateTwoStopRouteMeters(
        userLat: Double,
        userLng: Double,
        a: BranchMultiAvailability,
        b: BranchMultiAvailability,
    ): Int {
        val betweenAB = GeoUtils.haversineMeters(a.lat, a.lng, b.lat, b.lng)
        val routeAB = a.distanceMeters + betweenAB
        val routeBA = b.distanceMeters + betweenAB
        return if (userLat.isFinite() && userLng.isFinite()) {
            min(routeAB, routeBA)
        } else {
            min(a.distanceMeters, b.distanceMeters) + betweenAB
        }
    }

    private fun orderStopsNearestFirst(
        stops: List<BranchMultiAvailability>,
    ): List<BranchMultiAvailability> {
        if (stops.size <= 1) return stops
        val remaining = stops.sortedBy { it.distanceMeters }.toMutableList()
        val ordered = mutableListOf(remaining.removeAt(0))
        while (remaining.isNotEmpty()) {
            val last = ordered.last()
            remaining.sortBy { GeoUtils.haversineMeters(last.lat, last.lng, it.lat, it.lng) }
            ordered.add(remaining.removeAt(0))
        }
        return ordered
    }

    private fun totalChainDistance(ordered: List<BranchMultiAvailability>): Int {
        if (ordered.isEmpty()) return 0
        var total = ordered[0].distanceMeters
        for (i in 1 until ordered.size) {
            total += GeoUtils.haversineMeters(
                ordered[i - 1].lat,
                ordered[i - 1].lng,
                ordered[i].lat,
                ordered[i].lng,
            )
        }
        return total
    }

    private fun assignPickups(
        orderedStops: List<BranchMultiAvailability>,
        requestedMedIds: List<String>,
    ): List<SplitStop> {
        val pickupByStop = linkedMapOf<String, MutableList<String>>()
        for (stop in orderedStops) {
            pickupByStop[stop.id] = mutableListOf()
        }

        for (medId in requestedMedIds) {
            var bestStop: BranchMultiAvailability? = null
            var bestWeight = 0
            for (stop in orderedStops) {
                val w = statusWeight(stop.items[medId]?.status)
                if (w > bestWeight) {
                    bestWeight = w
                    bestStop = stop
                }
            }
            if (bestStop != null) {
                pickupByStop[bestStop.id]?.add(medId)
            }
        }

        return orderedStops
            .map { branch ->
                SplitStop(
                    branch = branch,
                    pickupMedicationIds = pickupByStop[branch.id]?.toList().orEmpty(),
                )
            }
            .filter { it.pickupMedicationIds.isNotEmpty() }
    }

    /**
     * Computes an optimal 2- or 3-stop split plan across nearby branches when no
     * convenient single-stop full match exists (or all full matches are absent).
     */
    fun computeRecommendedSplit(
        branches: List<BranchMultiAvailability>,
        requestedMedIds: List<String>,
        userLat: Double,
        userLng: Double,
    ): SplitPlan? {
        if (requestedMedIds.size < 2) return null

        val closeFullMatch = branches.firstOrNull { it.isFullMatch && it.distanceMeters <= 2500 }
        if (closeFullMatch != null) return null

        val candidates = branches
            .filter { it.availableCount > 0 }
            .sortedBy { it.distanceMeters }
            .take(35)

        if (candidates.isEmpty()) return null

        val reachableSet = hashSetOf<String>()
        for (b in candidates) {
            for (medId in requestedMedIds) {
                if (isAvailableStatus(b.items[medId]?.status)) {
                    reachableSet.add(medId)
                }
            }
        }
        val maxReachable = reachableSet.size
        if (maxReachable == 0) return null

        val bestSingle = candidates.firstOrNull { it.availableCount == maxReachable }
        if (bestSingle != null && maxReachable == requestedMedIds.size) {
            return null
        }

        var bestPair: Pair<BranchMultiAvailability, BranchMultiAvailability>? = null
        var bestPairCoverage = -1
        var bestPairQuality = -1
        var bestPairDistance = Int.MAX_VALUE

        for (i in candidates.indices) {
            for (j in i + 1 until candidates.size) {
                val a = candidates[i]
                val b = candidates[j]
                var coverage = 0
                var quality = 0
                for (medId in requestedMedIds) {
                    val w = max(
                        statusWeight(a.items[medId]?.status),
                        statusWeight(b.items[medId]?.status),
                    )
                    if (w > 0) {
                        coverage += 1
                        quality += w
                    }
                }
                if (coverage == 0) continue
                val dist = estimateTwoStopRouteMeters(userLat, userLng, a, b)
                if (coverage > bestPairCoverage ||
                    (coverage == bestPairCoverage && dist < bestPairDistance) ||
                    (coverage == bestPairCoverage && dist == bestPairDistance && quality > bestPairQuality)
                ) {
                    bestPair = a to b
                    bestPairCoverage = coverage
                    bestPairQuality = quality
                    bestPairDistance = dist
                }
            }
        }

        val chosenStops = if (bestPair != null) {
            mutableListOf(bestPair.first, bestPair.second)
        } else {
            mutableListOf(candidates[0])
        }

        val coveredNow = hashSetOf<String>()
        for (stop in chosenStops) {
            for (medId in requestedMedIds) {
                if (isAvailableStatus(stop.items[medId]?.status)) {
                    coveredNow.add(medId)
                }
            }
        }

        if (coveredNow.size < maxReachable && chosenStops.size < 3) {
            var bestThird: BranchMultiAvailability? = null
            var bestGain = 0
            var bestDist = Int.MAX_VALUE
            for (c in candidates) {
                if (chosenStops.any { it.id == c.id }) continue
                var gain = 0
                for (medId in requestedMedIds) {
                    if (medId !in coveredNow && isAvailableStatus(c.items[medId]?.status)) {
                        gain += 1
                    }
                }
                if (gain > bestGain || (gain == bestGain && gain > 0 && c.distanceMeters < bestDist)) {
                    bestThird = c
                    bestGain = gain
                    bestDist = c.distanceMeters
                }
            }
            if (bestThird != null) {
                chosenStops.add(bestThird)
                for (medId in requestedMedIds) {
                    if (isAvailableStatus(bestThird.items[medId]?.status)) {
                        coveredNow.add(medId)
                    }
                }
            }
        }

        val ordered = orderStopsNearestFirst(chosenStops)
        val stops = assignPickups(ordered, requestedMedIds)
        val coveredMedicationIds = requestedMedIds.filter { it in coveredNow }
        val uncoveredMedicationIds = requestedMedIds.filter { it !in coveredNow }

        if (stops.size < 2 && coveredMedicationIds.size == maxReachable && bestSingle != null) {
            return null
        }

        return SplitPlan(
            stops = stops,
            coveredMedicationIds = coveredMedicationIds,
            uncoveredMedicationIds = uncoveredMedicationIds,
            totalRouteMeters = totalChainDistance(stops.map { it.branch }),
            isComplete = uncoveredMedicationIds.isEmpty(),
        )
    }
}
