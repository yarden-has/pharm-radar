import type {
  MedicationCandidate,
  StockStatus,
  SubstituteDrug,
} from '../types';
import { buildNavigationLinks, haversineMeters, normalizeIsraelCoords } from '../geo';
import { UpstreamError } from './errors';

const MAC_BASE = 'https://serguide.maccabi4u.co.il';
const MAC_HEADERS = {
  Accept: 'application/json',
  'Content-Type': 'application/json',
  'User-Agent':
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36',
  Referer: 'https://serguide.maccabi4u.co.il/heb/pharmacy/',
};

interface MacCatalogItem {
  largo_code: number | string;
  name: string;
  category?: string;
  prescription_drug?: number;
}

interface MacDrugEntry {
  searching_largo_code?: string | number;
  changable_drug_list?: Array<{
    largo_code?: string | number;
    largo_name?: string;
    prescription_drug?: number;
  }>;
}

interface MacScheduleRow {
  Week_Day?: string;
  Morning?: string;
  Afternoon?: string;
  Evening?: string;
}

interface MacSearchItem {
  PositionId?: number | string;
  ItemKey?: string;
  CITY_CODE?: string;
  CITY_NAME?: string;
  SERVICE_NAME?: string;
  MACABI_BRUNCH_NAME?: string;
  STREET_NAME?: string;
  HOUSE_NUMBER?: string;
  COORDINATEX?: string;
  COORDINATEY?: string;
  MOBPHONENUMBER?: string | null;
  PHONENUMBER?: string | null;
  DRUGS_IN_STOCK?: MacDrugEntry[];
  DRUGS_FEW_IN_STOCK?: MacDrugEntry[];
  DRUGS_NOT_IN_STOCK?: MacDrugEntry[];
  SCHEDULE_DETAILS?: MacScheduleRow[];
}

interface MacSearchResponse {
  NumOfPages?: number;
  Items?: MacSearchItem[];
  Errors?: Array<{ Message?: string; Type?: string }>;
}

export interface MacBranchStockResult {
  branchCode: string;
  name: string;
  address: string;
  city: string;
  lat: number;
  lng: number;
  distanceMeters: number;
  phone: string | null;
  openingHours: string | null;
  openingHoursLines: string[];
  openingHoursExact: boolean;
  isOpen: boolean | null;
  wazeUrl: string;
  googleMapsUrl: string;
  stockByLargoCode: Record<string, StockStatus>;
  substitutesByLargoCode: Record<string, SubstituteDrug[]>;
}

async function fetchMacJson<T>(
  url: string,
  init: RequestInit,
  fetchFn: typeof fetch,
): Promise<T> {
  const res = await fetchFn(url, {
    ...init,
    headers: { ...MAC_HEADERS, ...(init.headers ?? {}) },
    signal: AbortSignal.timeout(9000),
    cache: 'no-store',
  });
  if (!res.ok) {
    throw new UpstreamError('maccabi', `שגיאת תקשורת מול מכבי פארם (${res.status})`, res.status);
  }
  const text = await res.text();
  const trimmed = text.trim();
  if (trimmed.startsWith('<!DOCTYPE') || trimmed.startsWith('<html') || trimmed.startsWith('<')) {
    throw new UpstreamError(
      'maccabi',
      'אתר מכבי פארם החזיר דף חסימה זמני במקום נתוני מלאי (נסו שוב בעוד רגע)',
      503,
    );
  }
  try {
    return JSON.parse(text) as T;
  } catch {
    throw new UpstreamError('maccabi', 'מכבי פארם החזירה תשובה שאינה JSON תקין');
  }
}

const MACCABI_DAY_NAMES: Record<string, string> = {
  '1': 'ראשון',
  '2': 'שני',
  '3': 'שלישי',
  '4': 'רביעי',
  '5': 'חמישי',
  '6': 'שישי',
  '7': 'שבת',
};

export function parseMaccabiScheduleLines(details?: MacScheduleRow[]): string[] {
  if (!Array.isArray(details) || details.length === 0) return [];
  return details
    .filter((d) => d.Week_Day)
    .map((d) => {
      const dayLabel = MACCABI_DAY_NAMES[d.Week_Day ?? ''] ?? `יום ${d.Week_Day}`;
      const shifts = [
        d.Morning === 'X' ? 'בוקר' : '',
        d.Afternoon === 'X' ? 'צהריים' : '',
        d.Evening === 'X' ? 'ערב' : '',
      ].filter(Boolean);
      return shifts.length > 0 ? `${dayLabel}: ${shifts.join(' · ')}` : `${dayLabel}: סגור`;
    });
}

export function formatMaccabiSchedule(details?: MacScheduleRow[]): string | null {
  const lines = parseMaccabiScheduleLines(details).filter((l) => !l.endsWith(': סגור'));
  return lines.length > 0 ? lines.slice(0, 3).join(' · ') : null;
}

/**
 * Determines when a Maccabi branch is definitely closed based on Asia/Jerusalem local time
 * and scheduled shifts. Returns `false` if definitively closed, or `null` when inside an active
 * shift window (since Maccabi's public API omits exact HH:MM open/close times).
 */
export function inferMaccabiClosedNow(
  details?: MacScheduleRow[],
  now: Date = new Date(),
): boolean | null {
  if (!Array.isArray(details) || details.length === 0) return null;

  const formatter = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Asia/Jerusalem',
    weekday: 'short',
    hour: 'numeric',
    hour12: false,
  });
  const parts = formatter.formatToParts(now);
  const weekdayStr = parts.find((p) => p.type === 'weekday')?.value ?? '';
  const hourVal = Number.parseInt(parts.find((p) => p.type === 'hour')?.value ?? '', 10);

  const weekMap: Record<string, string> = {
    Sun: '1',
    Mon: '2',
    Tue: '3',
    Wed: '4',
    Thu: '5',
    Fri: '6',
    Sat: '7',
  };
  const todayCode = weekMap[weekdayStr];
  if (!todayCode || !Number.isFinite(hourVal)) return null;

  const todayRow = details.find((d) => d.Week_Day === todayCode);
  if (!todayRow) return false;

  const hasMorning = todayRow.Morning === 'X';
  const hasAfternoon = todayRow.Afternoon === 'X';
  const hasEvening = todayRow.Evening === 'X';

  if (!hasMorning && !hasAfternoon && !hasEvening) return false;
  if (hourVal < 7 || hourVal >= 22) return false;
  if (hourVal < 13 && !hasMorning) return false;
  if (hourVal >= 13 && hourVal < 17 && !hasAfternoon) return false;
  if (hourVal >= 17 && !hasEvening) return false;

  return null;
}

export function parseMaccabiBranchItem(
  item: MacSearchItem,
  requestedLargos: string[],
  userLat: number,
  userLng: number,
): MacBranchStockResult | null {
  const coords = normalizeIsraelCoords(item.COORDINATEY, item.COORDINATEX);
  if (!coords) return null;

  const stockByLargoCode: Record<string, StockStatus> = {};
  const substitutesByLargoCode: Record<string, SubstituteDrug[]> = {};

  const applyList = (entries: MacDrugEntry[] | undefined, status: StockStatus) => {
    for (const entry of entries ?? []) {
      const largo = entry.searching_largo_code != null ? String(entry.searching_largo_code) : '';
      if (!largo) continue;
      // Do not downgrade an already better status if duplicated
      if (!stockByLargoCode[largo] || stockByLargoCode[largo] === 'out_of_stock') {
        stockByLargoCode[largo] = status;
      }
      if (Array.isArray(entry.changable_drug_list) && entry.changable_drug_list.length > 0) {
        substitutesByLargoCode[largo] = entry.changable_drug_list
          .filter((s) => s.largo_code && s.largo_name)
          .map((s) => ({
            largoCode: String(s.largo_code),
            name: String(s.largo_name),
            isPrescription: s.prescription_drug === 1,
          }));
      }
    }
  };

  applyList(item.DRUGS_IN_STOCK, 'in_stock');
  applyList(item.DRUGS_FEW_IN_STOCK, 'low_stock');
  applyList(item.DRUGS_NOT_IN_STOCK, 'out_of_stock');

  for (const largo of requestedLargos) {
    if (!stockByLargoCode[largo]) {
      stockByLargoCode[largo] = 'unknown';
    }
  }

  const distanceMeters = haversineMeters(userLat, userLng, coords.lat, coords.lng);
  const { wazeUrl, googleMapsUrl } = buildNavigationLinks(coords.lat, coords.lng);
  const street = `${item.STREET_NAME ?? ''} ${item.HOUSE_NUMBER ?? ''}`.trim();
  const branchCode = String(item.PositionId ?? item.ItemKey ?? `${coords.lat},${coords.lng}`);

  const openingHoursLines = parseMaccabiScheduleLines(item.SCHEDULE_DETAILS);

  return {
    branchCode,
    name: (item.SERVICE_NAME ?? item.MACABI_BRUNCH_NAME ?? 'מכבי פארם').trim(),
    address: street,
    city: (item.CITY_NAME ?? '').trim(),
    lat: coords.lat,
    lng: coords.lng,
    distanceMeters,
    phone: item.MOBPHONENUMBER || item.PHONENUMBER || null,
    openingHours: formatMaccabiSchedule(item.SCHEDULE_DETAILS),
    openingHoursLines,
    openingHoursExact: false,
    isOpen: inferMaccabiClosedNow(item.SCHEDULE_DETAILS),
    wazeUrl,
    googleMapsUrl,
    stockByLargoCode,
    substitutesByLargoCode,
  };
}

export async function searchMaccabiMedications(
  englishTerms: string[],
  fetchFn: typeof fetch = fetch,
): Promise<MedicationCandidate[]> {
  const cleanTerms = Array.from(
    new Set(englishTerms.map((t) => t.trim()).filter((t) => t.length >= 2)),
  ).slice(0, 3);
  if (cleanTerms.length === 0) return [];

  const responses = await Promise.all(
    cleanTerms.map((term) =>
      fetchMacJson<{ results?: MacCatalogItem[] }>(
        `${MAC_BASE}/Api/api/mac_pharmacy/v1/medications/catalog?largo=&name=${encodeURIComponent(term)}&category=&item_state=`,
        { method: 'GET' },
        fetchFn,
      ),
    ),
  );

  const byId = new Map<string, MedicationCandidate>();
  for (const res of responses) {
    for (const m of res.results ?? []) {
      const id = String(m.largo_code);
      if (byId.has(id)) continue;
      byId.set(id, {
        chain: 'maccabi',
        id,
        name: m.name,
        brandOrCategory: m.category,
        isPrescription: m.prescription_drug === 1,
      });
    }
  }

  return Array.from(byId.values());
}

export async function checkMaccabiBatchAvailability(
  largoCodes: string[],
  cityCode: string,
  userLat: number,
  userLng: number,
  fetchFn: typeof fetch = fetch,
): Promise<MacBranchStockResult[]> {
  if (largoCodes.length === 0) return [];
  const largoParam = largoCodes.join(',');

  const fetchPage = (pageNumber: number) =>
    fetchMacJson<MacSearchResponse>(
      `${MAC_BASE}/webapi/api/SearchPage/GetSearchPageSearch/`,
      {
        method: 'POST',
        body: JSON.stringify({
          City: cityCode,
          ChapterId: '006',
          InitiatorCode: '001',
          isKosher: 0,
          IsMobileApplication: 0,
          PageNumber: pageNumber,
          largo: largoParam,
        }),
      },
      fetchFn,
    );

  const firstPage = await fetchPage(1);
  const allItems: MacSearchItem[] = [...(firstPage.Items ?? [])];
  const totalPages = Math.min(firstPage.NumOfPages ?? 1, 5);

  if (totalPages > 1) {
    const restPages = await Promise.all(
      Array.from({ length: totalPages - 1 }, (_, i) => fetchPage(i + 2)),
    );
    for (const p of restPages) {
      allItems.push(...(p.Items ?? []));
    }
  }

  const parsed: MacBranchStockResult[] = [];
  const seenCodes = new Set<string>();
  for (const item of allItems) {
    const branch = parseMaccabiBranchItem(item, largoCodes, userLat, userLng);
    if (!branch || seenCodes.has(branch.branchCode)) continue;
    seenCodes.add(branch.branchCode);
    parsed.push(branch);
  }

  return parsed;
}
