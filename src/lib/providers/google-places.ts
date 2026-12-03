import type { GoogleBranchHours, GoogleOpeningPeriod } from '../types';

const PLACES_SEARCH_URL = 'https://places.googleapis.com/v1/places:searchText';
const CACHE_TTL_MS = 24 * 60 * 60 * 1000;

const memoryCache = new Map<string, { data: GoogleBranchHours | null; expiresAt: number }>();

export interface BranchHoursLookupInput {
  id: string;
  name: string;
  address: string;
  city: string;
  lat: number;
  lng: number;
}

interface PlacesSearchResponse {
  places?: Array<{
    id?: string;
    regularOpeningHours?: {
      weekdayDescriptions?: string[];
      periods?: Array<{
        open?: { day?: number; hour?: number; minute?: number };
        close?: { day?: number; hour?: number; minute?: number };
      }>;
    };
  }>;
}

const WEEKDAY_MAP: Record<string, number> = {
  Sun: 0,
  Mon: 1,
  Tue: 2,
  Wed: 3,
  Thu: 4,
  Fri: 5,
  Sat: 6,
};

const MINUTES_PER_DAY = 24 * 60;
const MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY;

function formatTime(hour: number, minute: number): string {
  const h = String(hour).padStart(2, '0');
  const m = String(minute).padStart(2, '0');
  return `${h}:${m}`;
}

/**
 * Evaluates Google Places `regularOpeningHours.periods` against the current time in
 * `Asia/Jerusalem` so cached opening hours stay accurate without extra API calls.
 */
export function evaluateGoogleHoursNow(
  periods: GoogleOpeningPeriod[],
  now: Date = new Date(),
): { isOpen: boolean; todayCloseTime: string | null } {
  if (!Array.isArray(periods) || periods.length === 0) {
    return { isOpen: false, todayCloseTime: null };
  }

  // Google Places represents 24/7 with a single period starting Sunday 00:00 and no close
  if (
    periods.length === 1 &&
    !periods[0].close &&
    periods[0].open.day === 0 &&
    periods[0].open.hour === 0 &&
    periods[0].open.minute === 0
  ) {
    return { isOpen: true, todayCloseTime: '24 שעות' };
  }

  const formatter = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Asia/Jerusalem',
    weekday: 'short',
    hour: 'numeric',
    minute: 'numeric',
    hour12: false,
  });
  const parts = formatter.formatToParts(now);
  const weekdayStr = parts.find((p) => p.type === 'weekday')?.value ?? '';
  let hourVal = Number.parseInt(parts.find((p) => p.type === 'hour')?.value ?? '', 10);
  const minuteVal = Number.parseInt(parts.find((p) => p.type === 'minute')?.value ?? '', 10);

  if (hourVal === 24) hourVal = 0;
  const day = WEEKDAY_MAP[weekdayStr];
  if (day === undefined || !Number.isFinite(hourVal) || !Number.isFinite(minuteVal)) {
    return { isOpen: false, todayCloseTime: null };
  }

  const nowMin = day * MINUTES_PER_DAY + hourVal * 60 + minuteVal;

  for (const period of periods) {
    const openMin =
      period.open.day * MINUTES_PER_DAY + period.open.hour * 60 + period.open.minute;

    if (!period.close) {
      if (nowMin >= openMin) {
        return { isOpen: true, todayCloseTime: null };
      }
      continue;
    }

    let closeMin =
      period.close.day * MINUTES_PER_DAY + period.close.hour * 60 + period.close.minute;
    if (closeMin <= openMin) {
      closeMin += MINUTES_PER_WEEK;
    }

    if (
      (nowMin >= openMin && nowMin < closeMin) ||
      (nowMin + MINUTES_PER_WEEK >= openMin && nowMin + MINUTES_PER_WEEK < closeMin)
    ) {
      return {
        isOpen: true,
        todayCloseTime: formatTime(period.close.hour, period.close.minute),
      };
    }
  }

  return { isOpen: false, todayCloseTime: null };
}

export async function fetchGooglePlaceHours(
  branch: BranchHoursLookupInput,
  apiKey: string,
  fetchFn: typeof fetch = fetch,
  bypassCache = false,
): Promise<GoogleBranchHours | null> {
  if (!bypassCache) {
    const cached = memoryCache.get(branch.id);
    if (cached && cached.expiresAt > Date.now()) {
      return cached.data;
    }
  }

  const textQuery = [branch.name, branch.address, branch.city].filter(Boolean).join(' ').trim();
  const res = await fetchFn(PLACES_SEARCH_URL, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Goog-Api-Key': apiKey,
      'X-Goog-FieldMask': 'places.id,places.displayName,places.regularOpeningHours',
    },
    body: JSON.stringify({
      textQuery,
      languageCode: 'he',
      regionCode: 'IL',
      maxResultCount: 1,
      locationBias: {
        circle: {
          center: { latitude: branch.lat, longitude: branch.lng },
          radius: 500.0,
        },
      },
    }),
    signal: AbortSignal.timeout(8000),
    cache: 'no-store',
  });

  if (!res.ok) {
    return null;
  }

  const data = (await res.json()) as PlacesSearchResponse;
  const reg = data.places?.[0]?.regularOpeningHours;
  if (!reg || !Array.isArray(reg.weekdayDescriptions) || reg.weekdayDescriptions.length === 0) {
    if (!bypassCache) {
      memoryCache.set(branch.id, { data: null, expiresAt: Date.now() + 60 * 60 * 1000 });
    }
    return null;
  }

  const periods: GoogleOpeningPeriod[] = (reg.periods ?? [])
    .filter(
      (p) =>
        p.open &&
        typeof p.open.day === 'number' &&
        typeof p.open.hour === 'number' &&
        typeof p.open.minute === 'number',
    )
    .map((p) => ({
      open: {
        day: p.open!.day!,
        hour: p.open!.hour!,
        minute: p.open!.minute!,
      },
      ...(p.close &&
      typeof p.close.day === 'number' &&
      typeof p.close.hour === 'number' &&
      typeof p.close.minute === 'number'
        ? {
            close: {
              day: p.close.day,
              hour: p.close.hour,
              minute: p.close.minute,
            },
          }
        : {}),
    }));

  const result: GoogleBranchHours = {
    weekdayDescriptions: reg.weekdayDescriptions.map((line) => line.trim()).filter(Boolean),
    periods,
    fetchedAt: new Date().toISOString(),
  };

  if (!bypassCache) {
    memoryCache.set(branch.id, { data: result, expiresAt: Date.now() + CACHE_TTL_MS });
  }
  return result;
}
