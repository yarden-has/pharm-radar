import type { UserLocation } from '../types';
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
  display_name?: string;
  address?: NominatimAddress;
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
  const addr = data.address ?? {};
  const cityName = (addr.city || addr.town || addr.village || addr.municipality || '').trim();
  const street =
    addr.road && addr.house_number ? `${addr.road} ${addr.house_number}` : addr.road || '';
  const label = [street, cityName].filter(Boolean).join(', ') || data.display_name || `${lat.toFixed(4)}, ${lng.toFixed(4)}`;

  return {
    lat,
    lng,
    label,
    cityName: cityName || 'תל אביב - יפו',
  };
}
