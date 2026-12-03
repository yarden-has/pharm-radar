import { NextRequest, NextResponse } from 'next/server';
import { normalizeIsraelCoords } from '@/lib/geo';
import { checkSuperPharmBatchAvailability } from '@/lib/providers/super-pharm';
import { checkMaccabiBatchAvailability } from '@/lib/providers/maccabi';
import { resolveCityToCbsCode } from '@/lib/providers/cbs-cities';
import { computeRecommendedSplit, isAvailableStatus } from '@/lib/split-solver';
import type {
  BranchMultiAvailability,
  ChainFetchState,
  ItemStockInfo,
  MultiAvailabilityResponse,
  UserLocation,
} from '@/lib/types';

export const runtime = 'nodejs';
export const maxDuration = 20;

interface AvailabilityMedInput {
  id: string;
  label: string;
  superposId?: number | string | null;
  largoCode?: string | number | null;
}

interface AvailabilityRequestBody {
  location?: Partial<UserLocation>;
  medications?: AvailabilityMedInput[];
}

export async function POST(req: NextRequest) {
  let body: AvailabilityRequestBody;
  try {
    body = (await req.json()) as AvailabilityRequestBody;
  } catch {
    return NextResponse.json({ error: 'בקשה לא תקינה' }, { status: 400 });
  }

  const coords = normalizeIsraelCoords(body.location?.lat, body.location?.lng);
  if (!coords) {
    return NextResponse.json(
      { error: 'נא לבחור מיקום תקין בישראל' },
      { status: 400 },
    );
  }

  const location: UserLocation = {
    lat: coords.lat,
    lng: coords.lng,
    label: (body.location?.label ?? '').trim() || 'מיקום נבחר',
    cityName: (body.location?.cityName ?? '').trim() || 'תל אביב - יפו',
  };

  const medications = (body.medications ?? [])
    .filter((m) => m && m.id && m.label)
    .slice(0, 10);

  if (medications.length === 0) {
    return NextResponse.json(
      { error: 'יש לבחור לפחות תרופה אחת לבדיקה' },
      { status: 400 },
    );
  }

  const spIds = Array.from(
    new Set(
      medications
        .map((m) => (m.superposId != null ? Number(m.superposId) : NaN))
        .filter((n) => Number.isFinite(n) && n > 0),
    ),
  );

  const macLargos = Array.from(
    new Set(
      medications
        .map((m) => (m.largoCode != null ? String(m.largoCode).trim() : ''))
        .filter(Boolean),
    ),
  );

  const spState: ChainFetchState = {
    chain: 'super-pharm',
    status: spIds.length > 0 ? 'ok' : 'skipped',
    branchCount: 0,
  };
  const macState: ChainFetchState = {
    chain: 'maccabi',
    status: macLargos.length > 0 ? 'ok' : 'skipped',
    branchCount: 0,
    cityResolved: null,
  };

  const [spResult, macResult] = await Promise.allSettled([
    spIds.length > 0
      ? checkSuperPharmBatchAvailability(spIds, location.lat, location.lng)
      : Promise.resolve([]),
    (async () => {
      if (macLargos.length === 0) return { branches: [], cityResolved: null as string | null };
      const cbs = await resolveCityToCbsCode(location.cityName);
      if (!cbs) {
        throw new Error(`לא זוהה קוד ישוב עבור "${location.cityName}" במאגר מכבי`);
      }
      const branches = await checkMaccabiBatchAvailability(
        macLargos,
        cbs.code,
        location.lat,
        location.lng,
      );
      return { branches, cityResolved: cbs.officialName };
    })(),
  ]);

  const combined: BranchMultiAvailability[] = [];

  if (spResult.status === 'fulfilled') {
    spState.branchCount = spResult.value.length;
    if (spIds.length === 0) {
      spState.errorMessage = 'אף תרופה שנבחרה אינה משויכת לקטלוג סופר-פארם';
    }
    for (const spBranch of spResult.value) {
      const items: Record<string, ItemStockInfo> = {};
      let availableCount = 0;

      for (const med of medications) {
        if (med.superposId == null || !Number.isFinite(Number(med.superposId))) {
          items[med.id] = { medicationId: med.id, status: 'not_carried', unmapped: true };
          continue;
        }
        const status = spBranch.stockBySuperposId[String(med.superposId)] ?? 'unknown';
        if (isAvailableStatus(status)) availableCount += 1;
        items[med.id] = { medicationId: med.id, status };
      }

      combined.push({
        id: `super-pharm:${spBranch.branchCode}`,
        chain: 'super-pharm',
        branchCode: spBranch.branchCode,
        name: spBranch.name,
        address: spBranch.address,
        city: spBranch.city,
        lat: spBranch.lat,
        lng: spBranch.lng,
        distanceMeters: spBranch.distanceMeters,
        openingHours: spBranch.openingHours,
        openingHoursLines: spBranch.openingHoursLines,
        openingHoursExact: spBranch.openingHoursExact,
        isOpen: spBranch.isOpen,
        todayCloseTime: spBranch.todayCloseTime,
        wazeUrl: spBranch.wazeUrl,
        googleMapsUrl: spBranch.googleMapsUrl,
        items,
        availableCount,
        requestedCount: medications.length,
        isFullMatch: availableCount === medications.length,
        controlNumber: 0,
      });
    }
  } else {
    spState.status = 'error';
    spState.errorMessage =
      spResult.reason instanceof Error ? spResult.reason.message : 'שגיאה בבדיקת מלאי בסופר-פארם';
  }

  if (macResult.status === 'fulfilled') {
    macState.branchCount = macResult.value.branches.length;
    macState.cityResolved = macResult.value.cityResolved;
    if (macLargos.length === 0) {
      macState.errorMessage = 'אף תרופה שנבחרה אינה משויכת לקטלוג מכבי פארם';
    }
    for (const macBranch of macResult.value.branches) {
      const items: Record<string, ItemStockInfo> = {};
      let availableCount = 0;

      for (const med of medications) {
        const largo = med.largoCode != null ? String(med.largoCode).trim() : '';
        if (!largo) {
          items[med.id] = { medicationId: med.id, status: 'not_carried', unmapped: true };
          continue;
        }
        const status = macBranch.stockByLargoCode[largo] ?? 'unknown';
        const substitutes = macBranch.substitutesByLargoCode[largo];
        if (isAvailableStatus(status)) availableCount += 1;
        items[med.id] = {
          medicationId: med.id,
          status,
          ...(substitutes && substitutes.length > 0 ? { substitutes } : {}),
        };
      }

      combined.push({
        id: `maccabi:${macBranch.branchCode}`,
        chain: 'maccabi',
        branchCode: macBranch.branchCode,
        name: macBranch.name,
        address: macBranch.address,
        city: macBranch.city,
        lat: macBranch.lat,
        lng: macBranch.lng,
        distanceMeters: macBranch.distanceMeters,
        phone: macBranch.phone,
        openingHours: macBranch.openingHours,
        openingHoursLines: macBranch.openingHoursLines,
        openingHoursExact: macBranch.openingHoursExact,
        isOpen: macBranch.isOpen,
        wazeUrl: macBranch.wazeUrl,
        googleMapsUrl: macBranch.googleMapsUrl,
        items,
        availableCount,
        requestedCount: medications.length,
        isFullMatch: availableCount === medications.length,
        controlNumber: 0,
      });
    }
  } else {
    macState.status = 'error';
    macState.errorMessage =
      macResult.reason instanceof Error ? macResult.reason.message : 'שגיאה בבדיקת מלאי במכבי פארם';
  }

  // Sort: full matches first by distance, then partial matches by coverage count desc & distance asc, then empty
  combined.sort((a, b) => {
    if (a.isFullMatch !== b.isFullMatch) return a.isFullMatch ? -1 : 1;
    if (a.availableCount !== b.availableCount) return b.availableCount - a.availableCount;
    return a.distanceMeters - b.distanceMeters;
  });

  combined.forEach((b, idx) => {
    b.controlNumber = idx + 1;
  });

  const requestedMedIds = medications.map((m) => m.id);
  const fullMatchBranches = combined.filter((b) => b.isFullMatch);
  const partialMatchBranches = combined.filter((b) => !b.isFullMatch && b.availableCount > 0);
  const recommendedSplit = computeRecommendedSplit(
    combined,
    requestedMedIds,
    location.lat,
    location.lng,
  );

  const response: MultiAvailabilityResponse = {
    location,
    medications: medications.map((m) => ({
      id: m.id,
      label: m.label,
      hasSuperPharm: m.superposId != null && Number.isFinite(Number(m.superposId)),
      hasMaccabi: m.largoCode != null && String(m.largoCode).trim().length > 0,
    })),
    branches: combined,
    fullMatchBranches,
    partialMatchBranches,
    recommendedSplit,
    chainStates: {
      'super-pharm': spState,
      maccabi: macState,
    },
    fetchedAt: new Date().toISOString(),
  };

  return NextResponse.json(response, {
    headers: { 'Cache-Control': 'no-store' },
  });
}
