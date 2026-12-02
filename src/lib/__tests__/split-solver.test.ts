import { describe, expect, it } from 'vitest';
import { computeRecommendedSplit } from '../split-solver';
import type { BranchMultiAvailability } from '../types';

function makeBranch(
  id: string,
  lat: number,
  lng: number,
  distanceMeters: number,
  statuses: Record<string, 'in_stock' | 'low_stock' | 'out_of_stock'>,
): BranchMultiAvailability {
  const items: BranchMultiAvailability['items'] = {};
  let availableCount = 0;
  const keys = Object.keys(statuses);
  for (const k of keys) {
    items[k] = { medicationId: k, status: statuses[k] };
    if (statuses[k] === 'in_stock' || statuses[k] === 'low_stock') availableCount += 1;
  }
  return {
    id,
    chain: id.startsWith('sp') ? 'super-pharm' : 'maccabi',
    branchCode: id,
    name: id,
    address: 'רחוב 1',
    city: 'תל אביב',
    lat,
    lng,
    distanceMeters,
    wazeUrl: 'https://waze.com',
    googleMapsUrl: 'https://maps.google.com',
    items,
    availableCount,
    requestedCount: keys.length,
    isFullMatch: availableCount === keys.length,
    controlNumber: 1,
  };
}

describe('split-solver', () => {
  it('returns null when a nearby branch already has all medications in stock', () => {
    const branches = [
      makeBranch('sp-1', 32.086, 34.782, 200, { m1: 'in_stock', m2: 'in_stock' }),
      makeBranch('mac-1', 32.087, 34.783, 300, { m1: 'in_stock', m2: 'out_of_stock' }),
    ];
    expect(computeRecommendedSplit(branches, ['m1', 'm2'], 32.085, 34.781)).toBeNull();
  });

  it('finds an optimal 2-stop split covering all medications when no single branch has everything', () => {
    const branches = [
      makeBranch('sp-1', 32.086, 34.782, 180, {
        m1: 'in_stock',
        m2: 'in_stock',
        m3: 'out_of_stock',
      }),
      makeBranch('mac-1', 32.088, 34.784, 420, {
        m1: 'out_of_stock',
        m2: 'low_stock',
        m3: 'in_stock',
      }),
      makeBranch('sp-far', 32.12, 34.81, 4500, {
        m1: 'out_of_stock',
        m2: 'out_of_stock',
        m3: 'in_stock',
      }),
    ];

    const plan = computeRecommendedSplit(branches, ['m1', 'm2', 'm3'], 32.0853, 34.7818);
    expect(plan).not.toBeNull();
    expect(plan?.isComplete).toBe(true);
    expect(plan?.stops).toHaveLength(2);
    expect(plan?.stops[0].branch.id).toBe('sp-1');
    expect(plan?.stops[0].pickupMedicationIds).toEqual(['m1', 'm2']);
    expect(plan?.stops[1].branch.id).toBe('mac-1');
    expect(plan?.stops[1].pickupMedicationIds).toEqual(['m3']);
  });

  it('reports uncovered medications honestly when one item is out of stock everywhere', () => {
    const branches = [
      makeBranch('sp-1', 32.086, 34.782, 180, {
        m1: 'in_stock',
        m2: 'out_of_stock',
        m3: 'out_of_stock',
      }),
      makeBranch('mac-1', 32.088, 34.784, 420, {
        m1: 'out_of_stock',
        m2: 'in_stock',
        m3: 'out_of_stock',
      }),
    ];

    const plan = computeRecommendedSplit(branches, ['m1', 'm2', 'm3'], 32.0853, 34.7818);
    expect(plan).not.toBeNull();
    expect(plan?.isComplete).toBe(false);
    expect(plan?.coveredMedicationIds).toEqual(['m1', 'm2']);
    expect(plan?.uncoveredMedicationIds).toEqual(['m3']);
  });
});
