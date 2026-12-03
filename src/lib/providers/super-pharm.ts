import type {
  MedicationCandidate,
  StockStatus,
  UserLocation,
} from '../types';
import { buildNavigationLinks, haversineMeters, normalizeIsraelCoords } from '../geo';
import { UpstreamError } from './errors';

const SP_BASE = 'https://spinventoryapp.super-pharm.co.il/api/InventoryCheck';
const SP_HEADERS = {
  'Content-Type': 'application/json',
  Accept: 'application/json',
  'Accept-Language': 'he-IL,he;q=0.9,en;q=0.8',
  'User-Agent':
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36',
};

function parseSuperPharmResponseText<T>(rawText: string): T {
  const trimmed = rawText.trim();
  const lower = trimmed.toLowerCase();
  if (lower.startsWith('<!doctype') || lower.startsWith('<html') || trimmed.startsWith('<')) {
    throw new UpstreamError(
      'super-pharm',
      'סופר-פארם חוסמת זמנית בקשות משרת ענן מחוץ לישראל (מכבי פארם זמינה כרגיל)',
      503,
    );
  }
  try {
    return JSON.parse(rawText) as T;
  } catch {
    throw new UpstreamError('super-pharm', 'סופר-פארם החזירה תשובה שאינה JSON תקין', 502);
  }
}

interface SpProductRaw {
  superposID?: number;
  productTitle?: string | null;
  productName?: string | null;
  productSubTitle?: string | null;
  primaryBarcode?: string | null;
  barcode?: string | null;
}

interface SpSearchResponse {
  productsSearch?: {
    products?: SpProductRaw[];
  };
}

interface SpAddressPrediction {
  description?: string;
  location?: { lat?: number; lng?: number };
  terms?: Array<{ value?: string }>;
}

interface SpInventoryBranchRaw {
  BranchCode?: string | number;
  BranchName?: string;
  BranchAddress?: string;
  BranchCity?: string;
  BranchOpeningTime?: string;
  TodayCloseTime?: string;
  IsOpen?: boolean;
  Latitude?: number;
  Longitude?: number;
  DistanceInMeters?: number;
}

interface SpInventoryProductRaw {
  ProductSuperPosId?: number;
  AvailableInStock?: number;
}

interface SpInventoryItemRaw {
  BranchNearby?: SpInventoryBranchRaw;
  Products?: SpInventoryProductRaw[];
}

export interface SpBranchStockResult {
  branchCode: string;
  name: string;
  address: string;
  city: string;
  lat: number;
  lng: number;
  distanceMeters: number;
  openingHours: string | null;
  openingHoursLines: string[];
  openingHoursExact: boolean;
  todayCloseTime: string | null;
  isOpen: boolean | null;
  wazeUrl: string;
  googleMapsUrl: string;
  stockBySuperposId: Record<string, StockStatus>;
}

export function mapSuperPharmStockCode(code: number | undefined | null): StockStatus {
  switch (code) {
    case 1:
      return 'in_stock';
    case 2:
      return 'low_stock';
    case 0:
      return 'out_of_stock';
    case 3:
      return 'not_carried';
    default:
      return 'unknown';
  }
}

export function parseSuperPharmInventoryPayload(raw: unknown): SpInventoryItemRaw[] {
  let parsed: unknown = raw;
  if (typeof parsed === 'string') {
    try {
      parsed = JSON.parse(parsed);
    } catch {
      throw new UpstreamError('super-pharm', 'סופר-פארם החזירה תשובה לא תקינה');
    }
  }
  if (!parsed || typeof parsed !== 'object') {
    throw new UpstreamError('super-pharm', 'מבנה נתונים לא צפוי מסופר-פארם');
  }
  const obj = parsed as {
    Status?: number;
    ErrorDescription?: string;
    ObjData?: { InventoryData?: { items?: SpInventoryItemRaw[] } };
  };
  if (obj.Status && obj.Status !== 0 && obj.Status !== 200 && obj.ErrorDescription) {
    throw new UpstreamError('super-pharm', obj.ErrorDescription, obj.Status);
  }
  return obj.ObjData?.InventoryData?.items ?? [];
}

function buildSpCandidateName(p: SpProductRaw): { name: string; subtitle?: string; isPrescription: boolean } {
  const title = (p.productTitle ?? '').trim();
  const pname = (p.productName ?? '').trim();
  const sub = (p.productSubTitle ?? '').trim();
  const isPrescription = title === 'תרופת מרשם';

  if (isPrescription) {
    return {
      name: pname || title,
      subtitle: sub || 'תרופת מרשם',
      isPrescription: true,
    };
  }
  const combined = [title, pname].filter(Boolean).join(' · ');
  return {
    name: combined || sub || `מוצר ${p.superposID ?? ''}`,
    subtitle: sub || undefined,
    isPrescription: false,
  };
}

export async function searchSuperPharmMedications(
  searchTerms: string[],
  fetchFn: typeof fetch = fetch,
): Promise<MedicationCandidate[]> {
  const cleanTerms = Array.from(
    new Set(searchTerms.map((t) => t.trim()).filter((t) => t.length >= 2)),
  ).slice(0, 3);
  if (cleanTerms.length === 0) return [];

  const responses = await Promise.all(
    cleanTerms.map(async (term) => {
      const res = await fetchFn(`${SP_BASE}/SearchProduct`, {
        method: 'POST',
        headers: SP_HEADERS,
        body: JSON.stringify({ searchString: term, page: 3 }),
        signal: AbortSignal.timeout(9000),
        cache: 'no-store',
      });
      if (!res.ok) {
        throw new UpstreamError('super-pharm', `שגיאת תקשורת מול סופר-פארם (${res.status})`, res.status);
      }
      const rawText = await res.text();
      return parseSuperPharmResponseText<SpSearchResponse>(rawText);
    }),
  );

  const byId = new Map<string, MedicationCandidate>();
  for (const data of responses) {
    const products = data.productsSearch?.products ?? [];
    for (const p of products) {
      if (!p.superposID) continue;
      const id = String(p.superposID);
      if (byId.has(id)) continue;
      const { name, subtitle, isPrescription } = buildSpCandidateName(p);
      byId.set(id, {
        chain: 'super-pharm',
        id,
        name,
        subtitle,
        isPrescription,
        barcode: p.primaryBarcode ?? p.barcode ?? null,
      });
    }
  }

  return Array.from(byId.values());
}

export async function checkSuperPharmBatchAvailability(
  superposIds: number[],
  lat: number,
  lng: number,
  fetchFn: typeof fetch = fetch,
): Promise<SpBranchStockResult[]> {
  if (superposIds.length === 0) return [];

  const res = await fetchFn(`${SP_BASE}/CheckInventoryV2`, {
    method: 'POST',
    headers: SP_HEADERS,
    body: JSON.stringify({
      Longitude: lng,
      Latitude: lat,
      branchNumber: 1,
      SuperPosids: superposIds,
    }),
    signal: AbortSignal.timeout(9000),
    cache: 'no-store',
  });

  if (!res.ok) {
    throw new UpstreamError('super-pharm', `בדיקת מלאי בסופר-פארם נכשלה (${res.status})`, res.status);
  }

  const rawText = await res.text();
  const rawJson = parseSuperPharmResponseText<unknown>(rawText);

  const items = parseSuperPharmInventoryPayload(rawJson);
  const results: SpBranchStockResult[] = [];

  for (const item of items) {
    const b = item.BranchNearby;
    if (!b || !b.BranchCode) continue;
    // Note: Super-Pharm swaps Latitude and Longitude fields; normalizeIsraelCoords corrects this
    const coords = normalizeIsraelCoords(b.Latitude, b.Longitude);
    if (!coords) continue;

    const stockBySuperposId: Record<string, StockStatus> = {};
    for (const prod of item.Products ?? []) {
      if (prod.ProductSuperPosId !== undefined && prod.ProductSuperPosId !== null) {
        stockBySuperposId[String(prod.ProductSuperPosId)] = mapSuperPharmStockCode(
          prod.AvailableInStock,
        );
      }
    }

    const distanceMeters =
      typeof b.DistanceInMeters === 'number' && Number.isFinite(b.DistanceInMeters)
        ? Math.round(b.DistanceInMeters)
        : haversineMeters(lat, lng, coords.lat, coords.lng);

    const { wazeUrl, googleMapsUrl } = buildNavigationLinks(coords.lat, coords.lng);
    const branchCode = String(b.BranchCode);

    const openingHoursLines = (b.BranchOpeningTime ?? '')
      .split(/\r?\n/)
      .map((line) => line.trim())
      .filter(Boolean);

    results.push({
      branchCode,
      name: `סופר-פארם ${b.BranchName ?? branchCode}`.trim(),
      address: (b.BranchAddress ?? '').trim(),
      city: (b.BranchCity ?? '').trim(),
      lat: coords.lat,
      lng: coords.lng,
      distanceMeters,
      openingHours: openingHoursLines.length > 0 ? openingHoursLines.join(' · ') : null,
      openingHoursLines,
      openingHoursExact: openingHoursLines.length > 0,
      todayCloseTime: b.TodayCloseTime ?? null,
      isOpen: typeof b.IsOpen === 'boolean' ? b.IsOpen : null,
      wazeUrl,
      googleMapsUrl,
      stockBySuperposId,
    });
  }

  return results;
}

export async function autocompleteSuperPharmAddress(
  input: string,
  fetchFn: typeof fetch = fetch,
): Promise<UserLocation[]> {
  const trimmed = input.trim();
  if (!trimmed) return [];

  const res = await fetchFn(`${SP_BASE}/AddressAutocomplete`, {
    method: 'POST',
    headers: SP_HEADERS,
    body: JSON.stringify({ Input: trimmed }),
    signal: AbortSignal.timeout(8000),
    cache: 'no-store',
  });

  if (!res.ok) {
    throw new UpstreamError('super-pharm', `איתור כתובת נכשל (${res.status})`, res.status);
  }

  const rawText = await res.text();
  const data = parseSuperPharmResponseText<{ predictions?: SpAddressPrediction[] }>(rawText);
  const locations: UserLocation[] = [];

  for (const p of data.predictions ?? []) {
    const coords = normalizeIsraelCoords(p.location?.lat, p.location?.lng);
    if (!coords) continue;

    const terms = (p.terms ?? [])
      .map((t) => (t.value ?? '').trim())
      .filter((v) => v && v !== 'ישראל');
    const cityName = terms.length > 0 ? terms[terms.length - 1] : p.description ?? '';

    locations.push({
      lat: coords.lat,
      lng: coords.lng,
      label: p.description ?? cityName,
      cityName,
    });
  }

  return locations;
}
