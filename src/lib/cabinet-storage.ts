import type { GoogleBranchHours, SavedMedication, UserLocation } from './types';

const CABINET_STORAGE_KEY = 'pharm_finder_cabinet_v1';
const LOCATION_STORAGE_KEY = 'pharm_finder_location_v1';
const HOURS_STORAGE_KEY = 'pharm_finder_gmaps_hours_v1';
const HOURS_TTL_MS = 7 * 24 * 60 * 60 * 1000;

export function loadCabinet(): SavedMedication[] {
  if (typeof window === 'undefined') return [];
  try {
    const raw = window.localStorage.getItem(CABINET_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (item): item is SavedMedication =>
        Boolean(item && typeof item.id === 'string' && typeof item.label === 'string' && item.spec),
    );
  } catch {
    return [];
  }
}

export function saveCabinet(items: SavedMedication[]): void {
  if (typeof window === 'undefined') return;
  try {
    window.localStorage.setItem(CABINET_STORAGE_KEY, JSON.stringify(items));
  } catch {
    // Ignore storage quota errors
  }
}

export function loadSavedLocation(): UserLocation | null {
  if (typeof window === 'undefined') return null;
  try {
    const raw = window.localStorage.getItem(LOCATION_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (
      parsed &&
      typeof parsed.lat === 'number' &&
      typeof parsed.lng === 'number' &&
      typeof parsed.label === 'string'
    ) {
      return parsed as UserLocation;
    }
    return null;
  } catch {
    return null;
  }
}

export function saveLocation(location: UserLocation): void {
  if (typeof window === 'undefined') return;
  try {
    window.localStorage.setItem(LOCATION_STORAGE_KEY, JSON.stringify(location));
  } catch {
    // Ignore storage quota errors
  }
}

export function loadCachedBranchHours(): Record<string, GoogleBranchHours> {
  if (typeof window === 'undefined') return {};
  try {
    const raw = window.localStorage.getItem(HOURS_STORAGE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<string, GoogleBranchHours>;
    if (!parsed || typeof parsed !== 'object') return {};
    const cutoff = Date.now() - HOURS_TTL_MS;
    const valid: Record<string, GoogleBranchHours> = {};
    for (const [id, entry] of Object.entries(parsed)) {
      if (
        entry &&
        Array.isArray(entry.weekdayDescriptions) &&
        typeof entry.fetchedAt === 'string' &&
        Date.parse(entry.fetchedAt) >= cutoff
      ) {
        valid[id] = entry;
      }
    }
    return valid;
  } catch {
    return {};
  }
}

export function saveCachedBranchHours(entries: Record<string, GoogleBranchHours>): void {
  if (typeof window === 'undefined') return;
  try {
    const existing = loadCachedBranchHours();
    const merged = { ...existing, ...entries };
    window.localStorage.setItem(HOURS_STORAGE_KEY, JSON.stringify(merged));
  } catch {
    // Ignore storage quota errors
  }
}
