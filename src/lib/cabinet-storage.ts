import type { SavedMedication, UserLocation } from './types';

const CABINET_STORAGE_KEY = 'pharm_finder_cabinet_v1';
const LOCATION_STORAGE_KEY = 'pharm_finder_location_v1';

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
