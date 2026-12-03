import type { UserLocation } from '../types';
import { normalizeIsraelCoords } from '../geo';
import { UpstreamError } from './errors';

interface NominatimAddress {
  road?: string;
  house_number?: string;
  city?: string;
  town?: string;
  village?: string;
  municipality?: string;
}

interface NominatimResponse {
  lat?: string;
  lon?: string;
  display_name?: string;
  address?: NominatimAddress;
}

function buildLocationFromNominatim(
  lat: number,
  lng: number,
  displayName: string | undefined,
  addr: NominatimAddress | undefined,
): UserLocation {
  const safeAddr = addr ?? {};
  const cityName = (
    safeAddr.city ||
    safeAddr.town ||
    safeAddr.village ||
    safeAddr.municipality ||
    ''
  ).trim();
  const street =
    safeAddr.road && safeAddr.house_number
      ? `${safeAddr.road} ${safeAddr.house_number}`
      : safeAddr.road || '';
  const label =
    [street, cityName].filter(Boolean).join(', ') ||
    displayName ||
    `${lat.toFixed(4)}, ${lng.toFixed(4)}`;

  return {
    lat,
    lng,
    label,
    cityName: cityName || 'תל אביב - יפו',
  };
}

export async function reverseGeocodeIsrael(
  lat: number,
  lng: number,
  fetchFn: typeof fetch = fetch,
): Promise<UserLocation> {
  const url = `https://nominatim.openstreetmap.org/reverse?format=json&lat=${encodeURIComponent(
    String(lat),
  )}&lon=${encodeURIComponent(String(lng))}&accept-language=he`;

  const res = await fetchFn(url, {
    headers: {
      Accept: 'application/json',
      'User-Agent': 'PharmFinderIL/1.0 (https://vercel.com)',
    },
    signal: AbortSignal.timeout(8000),
    cache: 'no-store',
  });

  if (!res.ok) {
    throw new UpstreamError('nominatim', `זיהוי כתובת לפי GPS נכשל (${res.status})`, res.status);
  }

  const data = (await res.json()) as NominatimResponse;
  return buildLocationFromNominatim(lat, lng, data.display_name, data.address);
}

/**
 * Fallback Israeli address/city search via OpenStreetMap Nominatim when Super-Pharm
 * address autocomplete is unavailable or geo-blocked.
 */
export async function searchIsraelLocations(
  query: string,
  fetchFn: typeof fetch = fetch,
): Promise<UserLocation[]> {
  const trimmed = query.trim();
  if (trimmed.length < 2) return [];

  const url = `https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&countrycodes=il&limit=6&accept-language=he&q=${encodeURIComponent(
    trimmed,
  )}`;

  const res = await fetchFn(url, {
    headers: {
      Accept: 'application/json',
      'User-Agent': 'PharmRadarIL/1.0 (https://pharm-radar.vercel.app)',
    },
    signal: AbortSignal.timeout(8000),
    cache: 'no-store',
  });

  if (!res.ok) {
    throw new UpstreamError('nominatim', `חיפוש כתובת נכשל (${res.status})`, res.status);
  }

  const rawText = await res.text();
  let items: NominatimResponse[];
  try {
    items = JSON.parse(rawText) as NominatimResponse[];
  } catch {
    throw new UpstreamError('nominatim', 'שירות הכתובות החזיר תשובה לא תקינה', 502);
  }

  if (!Array.isArray(items)) return [];

  const locations: UserLocation[] = [];
  const seenLabels = new Set<string>();

  for (const item of items) {
    const coords = normalizeIsraelCoords(Number(item.lat), Number(item.lon));
    if (!coords) continue;

    const loc = buildLocationFromNominatim(
      coords.lat,
      coords.lng,
      item.display_name,
      item.address,
    );
    if (seenLabels.has(loc.label)) continue;
    seenLabels.add(loc.label);
    locations.push(loc);
  }

  return locations;
}
