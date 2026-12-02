const EARTH_RADIUS_METERS = 6_371_000;

const ISRAEL_LAT_MIN = 29.0;
const ISRAEL_LAT_MAX = 33.6;
const ISRAEL_LNG_MIN = 34.0;
const ISRAEL_LNG_MAX = 36.0;

function toRad(deg: number): number {
  return (deg * Math.PI) / 180;
}

/**
 * Computes great-circle distance in meters between two WGS84 points.
 */
export function haversineMeters(lat1: number, lng1: number, lat2: number, lng2: number): number {
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return Math.round(EARTH_RADIUS_METERS * c);
}

function isWithinIsrael(lat: number, lng: number): boolean {
  return (
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    lat >= ISRAEL_LAT_MIN &&
    lat <= ISRAEL_LAT_MAX &&
    lng >= ISRAEL_LNG_MIN &&
    lng <= ISRAEL_LNG_MAX
  );
}

/**
 * Validates coordinates against Israel bounds and auto-corrects Super-Pharm's
 * known Latitude/Longitude field swap when reversed.
 */
export function normalizeIsraelCoords(
  rawLat: number | string | null | undefined,
  rawLng: number | string | null | undefined,
): { lat: number; lng: number } | null {
  const lat = typeof rawLat === 'string' ? Number.parseFloat(rawLat) : Number(rawLat);
  const lng = typeof rawLng === 'string' ? Number.parseFloat(rawLng) : Number(rawLng);

  if (isWithinIsrael(lat, lng)) {
    return { lat, lng };
  }
  if (isWithinIsrael(lng, lat)) {
    return { lat: lng, lng: lat };
  }
  return null;
}

/**
 * Formats distance in concise Hebrew units (meters under 1 km, km otherwise).
 */
export function formatDistanceHe(meters: number): string {
  if (!Number.isFinite(meters) || meters < 0) return '—';
  if (meters < 1000) {
    return `${Math.round(meters)} מ׳`;
  }
  const km = meters / 1000;
  return `${km >= 10 ? Math.round(km) : km.toFixed(1)} ק״מ`;
}

export function buildNavigationLinks(lat: number, lng: number): {
  wazeUrl: string;
  googleMapsUrl: string;
} {
  return {
    wazeUrl: `https://www.waze.com/ul?ll=${lat},${lng}&navigate=yes`,
    googleMapsUrl: `https://www.google.com/maps/search/?api=1&query=${lat},${lng}`,
  };
}
