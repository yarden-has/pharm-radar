import { describe, expect, it } from 'vitest';
import {
  buildNavigationLinks,
  formatDistanceHe,
  haversineMeters,
  normalizeIsraelCoords,
} from '../geo';

describe('geo utilities', () => {
  it('auto-corrects Super-Pharm swapped Latitude/Longitude coordinates within Israel', () => {
    // Super-Pharm sends Latitude=34.78227, Longitude=32.08689
    const fixed = normalizeIsraelCoords(34.78227, 32.08689);
    expect(fixed).toEqual({ lat: 32.08689, lng: 34.78227 });
  });

  it('preserves valid normal Israel coordinates', () => {
    const ok = normalizeIsraelCoords('32.0853', '34.7818');
    expect(ok).toEqual({ lat: 32.0853, lng: 34.7818 });
  });

  it('rejects out-of-bounds or NaN coordinates', () => {
    expect(normalizeIsraelCoords(0, 0)).toBeNull();
    expect(normalizeIsraelCoords(51.5, -0.1)).toBeNull();
    expect(normalizeIsraelCoords('abc', '34.78')).toBeNull();
  });

  it('computes accurate Haversine distance in meters', () => {
    // ~180m in Tel Aviv
    const dist = haversineMeters(32.0853, 34.7818, 32.08689, 34.78227);
    expect(dist).toBeGreaterThan(150);
    expect(dist).toBeLessThan(220);
  });

  it('formats Hebrew distances cleanly', () => {
    expect(formatDistanceHe(180)).toBe('180 מ׳');
    expect(formatDistanceHe(1420)).toBe('1.4 ק״מ');
    expect(formatDistanceHe(12400)).toBe('12 ק״מ');
  });

  it('builds Waze and Google Maps navigation links', () => {
    const links = buildNavigationLinks(32.0853, 34.7818);
    expect(links.wazeUrl).toContain('32.0853,34.7818');
    expect(links.googleMapsUrl).toContain('32.0853,34.7818');
  });
});
