import { UpstreamError } from './errors';

const CBS_RESOURCE_ID = '5c78e9fa-c2e2-4771-93ff-7f400a12f7ba';
const DATA_GOV_URL = `https://data.gov.il/api/3/action/datastore_search?resource_id=${CBS_RESOURCE_ID}`;

interface CbsRecord {
  סמל_ישוב?: string | number;
  שם_ישוב?: string;
}

export interface CbsCityMatch {
  code: string;
  officialName: string;
}

const CITY_ALIASES: Record<string, string> = {
  'תל אביב': 'תל אביב - יפו',
  'תל-אביב': 'תל אביב - יפו',
  'תל אביב יפו': 'תל אביב - יפו',
  'תל אביב-יפו': 'תל אביב - יפו',
  'פתח תקוה': 'פתח תקווה',
  'ראשון לציון': 'ראשון לציון',
  'באר שבע': 'באר שבע',
};

const cityCache = new Map<string, CbsCityMatch>();

function normalizeHebrewCity(name: string): string {
  return name
    .replace(/[-–—]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export async function resolveCityToCbsCode(
  cityName: string,
  fetchFn: typeof fetch = fetch,
): Promise<CbsCityMatch | null> {
  const normalized = normalizeHebrewCity(cityName);
  if (!normalized) return null;

  const aliased = CITY_ALIASES[normalized] ?? normalized;
  const cached = cityCache.get(aliased);
  if (cached) return cached;

  const url = `${DATA_GOV_URL}&q=${encodeURIComponent(aliased)}&limit=10`;
  const res = await fetchFn(url, {
    headers: { Accept: 'application/json', 'User-Agent': 'PharmFinderIL/1.0' },
    signal: AbortSignal.timeout(8000),
    cache: 'no-store',
  });

  if (!res.ok) {
    throw new UpstreamError('cbs', `איתור קוד ישוב נכשל (${res.status})`, res.status);
  }

  const data = (await res.json()) as {
    success?: boolean;
    result?: { records?: CbsRecord[] };
  };
  const records = data.result?.records ?? [];
  if (records.length === 0) return null;

  const targetNorm = normalizeHebrewCity(aliased);
  let best: CbsRecord | undefined = records.find(
    (r) => normalizeHebrewCity(r.שם_ישוב ?? '') === targetNorm,
  );
  if (!best) {
    best = records.find((r) =>
      normalizeHebrewCity(r.שם_ישוב ?? '').startsWith(targetNorm),
    );
  }
  if (!best) best = records[0];

  const code = String(best.סמל_ישוב ?? '').trim();
  const officialName = (best.שם_ישוב ?? aliased).trim();
  if (!code) return null;

  const match: CbsCityMatch = { code, officialName };
  cityCache.set(aliased, match);
  cityCache.set(normalized, match);
  return match;
}
