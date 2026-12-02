import type { BranchMultiAvailability, SplitPlan, SplitStop, StockStatus } from './types';
import { haversineMeters } from './geo';

export function isAvailableStatus(status: StockStatus | undefined): boolean {
  return status === 'in_stock' || status === 'low_stock';
}

function statusWeight(status: StockStatus | undefined): number {
  if (status === 'in_stock') return 2;
  if (status === 'low_stock') return 1;
  return 0;
}

function estimateTwoStopRouteMeters(
  userLat: number,
  userLng: number,
  a: BranchMultiAvailability,
  b: BranchMultiAvailability,
): number {
  const betweenAB = haversineMeters(a.lat, a.lng, b.lat, b.lng);
  const routeAB = a.distanceMeters + betweenAB;
  const routeBA = b.distanceMeters + betweenAB;
  // Return whichever stop order starts closer to the user
  return Number.isFinite(userLat) && Number.isFinite(userLng)
    ? Math.min(routeAB, routeBA)
    : Math.min(a.distanceMeters, b.distanceMeters) + betweenAB;
}

function orderStopsNearestFirst(
  stops: BranchMultiAvailability[],
): BranchMultiAvailability[] {
  if (stops.length <= 1) return stops;
  const remaining = [...stops];
  remaining.sort((a, b) => a.distanceMeters - b.distanceMeters);
  const ordered: BranchMultiAvailability[] = [remaining.shift()!];
  while (remaining.length > 0) {
    const last = ordered[ordered.length - 1];
    remaining.sort(
      (a, b) =>
        haversineMeters(last.lat, last.lng, a.lat, a.lng) -
        haversineMeters(last.lat, last.lng, b.lat, b.lng),
    );
    ordered.push(remaining.shift()!);
  }
  return ordered;
}

function totalChainDistance(ordered: BranchMultiAvailability[]): number {
  if (ordered.length === 0) return 0;
  let total = ordered[0].distanceMeters;
  for (let i = 1; i < ordered.length; i++) {
    total += haversineMeters(
      ordered[i - 1].lat,
      ordered[i - 1].lng,
      ordered[i].lat,
      ordered[i].lng,
    );
  }
  return total;
}

function assignPickups(
  orderedStops: BranchMultiAvailability[],
  requestedMedIds: string[],
): SplitStop[] {
  const pickupByStop = new Map<string, string[]>();
  for (const stop of orderedStops) {
    pickupByStop.set(stop.id, []);
  }

  for (const medId of requestedMedIds) {
    // Pick the best stop for this medication: prefer in_stock over low_stock, then earlier/closer stop
    let bestStop: BranchMultiAvailability | null = null;
    let bestWeight = 0;
    for (const stop of orderedStops) {
      const w = statusWeight(stop.items[medId]?.status);
      if (w > bestWeight) {
        bestWeight = w;
        bestStop = stop;
      }
    }
    if (bestStop) {
      pickupByStop.get(bestStop.id)!.push(medId);
    }
  }

  return orderedStops
    .map((branch) => ({
      branch,
      pickupMedicationIds: pickupByStop.get(branch.id) ?? [],
    }))
    .filter((s) => s.pickupMedicationIds.length > 0);
}

/**
 * Computes an optimal 2- or 3-stop split plan across nearby branches when no
 * convenient single-stop full match exists (or all full matches are absent).
 */
export function computeRecommendedSplit(
  branches: BranchMultiAvailability[],
  requestedMedIds: string[],
  userLat: number,
  userLng: number,
): SplitPlan | null {
  if (requestedMedIds.length < 2) return null;

  // If a branch already carries every medication within 2.5 km, no split is necessary
  const closeFullMatch = branches.find((b) => b.isFullMatch && b.distanceMeters <= 2500);
  if (closeFullMatch) return null;

  const candidates = branches
    .filter((b) => b.availableCount > 0)
    .sort((a, b) => a.distanceMeters - b.distanceMeters)
    .slice(0, 35);

  if (candidates.length === 0) return null;

  const reachableSet = new Set<string>();
  for (const b of candidates) {
    for (const medId of requestedMedIds) {
      if (isAvailableStatus(b.items[medId]?.status)) {
        reachableSet.add(medId);
      }
    }
  }
  const maxReachable = reachableSet.size;
  if (maxReachable === 0) return null;

  // Check if a single branch already covers everything reachable
  const bestSingle = candidates.find((b) => b.availableCount === maxReachable);
  if (bestSingle && maxReachable === requestedMedIds.length) {
    return null;
  }

  // Evaluate all 2-stop pairs
  let bestPair: [BranchMultiAvailability, BranchMultiAvailability] | null = null;
  let bestPairCoverage = -1;
  let bestPairQuality = -1;
  let bestPairDistance = Number.POSITIVE_INFINITY;

  for (let i = 0; i < candidates.length; i++) {
    for (let j = i + 1; j < candidates.length; j++) {
      const a = candidates[i];
      const b = candidates[j];
      let coverage = 0;
      let quality = 0;
      for (const medId of requestedMedIds) {
        const w = Math.max(statusWeight(a.items[medId]?.status), statusWeight(b.items[medId]?.status));
        if (w > 0) {
          coverage += 1;
          quality += w;
        }
      }
      if (coverage === 0) continue;
      const dist = estimateTwoStopRouteMeters(userLat, userLng, a, b);
      if (
        coverage > bestPairCoverage ||
        (coverage === bestPairCoverage && dist < bestPairDistance) ||
        (coverage === bestPairCoverage && dist === bestPairDistance && quality > bestPairQuality)
      ) {
        bestPair = [a, b];
        bestPairCoverage = coverage;
        bestPairQuality = quality;
        bestPairDistance = dist;
      }
    }
  }

  let chosenStops: BranchMultiAvailability[] = bestPair ? [...bestPair] : [candidates[0]];

  // If 1 or 2 stops didn't cover everything reachable, greedily add a 3rd stop
  const coveredNow = new Set<string>();
  for (const stop of chosenStops) {
    for (const medId of requestedMedIds) {
      if (isAvailableStatus(stop.items[medId]?.status)) coveredNow.add(medId);
    }
  }

  if (coveredNow.size < maxReachable && chosenStops.length < 3) {
    let bestThird: BranchMultiAvailability | null = null;
    let bestGain = 0;
    let bestDist = Number.POSITIVE_INFINITY;
    for (const c of candidates) {
      if (chosenStops.some((s) => s.id === c.id)) continue;
      let gain = 0;
      for (const medId of requestedMedIds) {
        if (!coveredNow.has(medId) && isAvailableStatus(c.items[medId]?.status)) {
          gain += 1;
        }
      }
      if (gain > bestGain || (gain === bestGain && gain > 0 && c.distanceMeters < bestDist)) {
        bestThird = c;
        bestGain = gain;
        bestDist = c.distanceMeters;
      }
    }
    if (bestThird) {
      chosenStops = [...chosenStops, bestThird];
      for (const medId of requestedMedIds) {
        if (isAvailableStatus(bestThird.items[medId]?.status)) coveredNow.add(medId);
      }
    }
  }

  const ordered = orderStopsNearestFirst(chosenStops);
  const stops = assignPickups(ordered, requestedMedIds);
  const coveredMedicationIds = requestedMedIds.filter((id) => coveredNow.has(id));
  const uncoveredMedicationIds = requestedMedIds.filter((id) => !coveredNow.has(id));

  if (stops.length < 2 && coveredMedicationIds.length === maxReachable && bestSingle) {
    return null;
  }

  return {
    stops,
    coveredMedicationIds,
    uncoveredMedicationIds,
    totalRouteMeters: totalChainDistance(stops.map((s) => s.branch)),
    isComplete: uncoveredMedicationIds.length === 0,
  };
}
