import { describe, expect, it, vi } from 'vitest';
import {
  evaluateGoogleHoursNow,
  fetchGooglePlaceHours,
} from '../providers/google-places';

describe('google-places provider', () => {
  const samplePeriods = [
    { open: { day: 0, hour: 8, minute: 0 }, close: { day: 0, hour: 19, minute: 0 } },
    { open: { day: 5, hour: 8, minute: 0 }, close: { day: 5, hour: 13, minute: 30 } },
  ];

  it('evaluates open status and exact close time in Asia/Jerusalem', () => {
    // Sunday 2026-12-06 10:15 Asia/Jerusalem -> 08:15Z
    expect(evaluateGoogleHoursNow(samplePeriods, new Date('2026-12-06T08:15:00Z'))).toEqual({
      isOpen: true,
      todayCloseTime: '19:00',
    });

    // Sunday 2026-12-06 19:30 Asia/Jerusalem -> 17:30Z (closed)
    expect(evaluateGoogleHoursNow(samplePeriods, new Date('2026-12-06T17:30:00Z'))).toEqual({
      isOpen: false,
      todayCloseTime: null,
    });

    // Saturday 2026-12-05 12:00 Asia/Jerusalem -> 10:00Z (closed)
    expect(evaluateGoogleHoursNow(samplePeriods, new Date('2026-12-05T10:00:00Z'))).toEqual({
      isOpen: false,
      todayCloseTime: null,
    });
  });

  it('handles 24/7 and midnight-wrap periods', () => {
    expect(
      evaluateGoogleHoursNow(
        [{ open: { day: 0, hour: 0, minute: 0 } }],
        new Date('2026-12-05T21:00:00Z'),
      ),
    ).toEqual({ isOpen: true, todayCloseTime: '24 שעות' });

    const wrap = [{ open: { day: 6, hour: 20, minute: 0 }, close: { day: 0, hour: 2, minute: 0 } }];
    // Sunday 2026-12-06 01:00 Asia/Jerusalem -> 2026-12-05T23:00:00Z
    expect(evaluateGoogleHoursNow(wrap, new Date('2026-12-05T23:00:00Z'))).toEqual({
      isOpen: true,
      todayCloseTime: '02:00',
    });
  });

  it('parses Google Places API (New) searchText response and caches by branch id', async () => {
    const fetchMock = vi.fn(async () =>
      new Response(
        JSON.stringify({
          places: [
            {
              id: 'place_123',
              regularOpeningHours: {
                weekdayDescriptions: [
                  'יום ראשון: 08:00–19:00',
                  'יום שני: 08:00–19:00',
                ],
                periods: samplePeriods,
              },
            },
          ],
        }),
        { status: 200 },
      ),
    );

    const branch = {
      id: 'maccabi:test-cache',
      name: 'מכבי פארם-יפו',
      address: 'התקומה 36',
      city: 'תל אביב - יפו',
      lat: 32.0521,
      lng: 34.7601,
    };

    const first = await fetchGooglePlaceHours(branch, 'test-key', fetchMock as unknown as typeof fetch);
    const second = await fetchGooglePlaceHours(branch, 'test-key', fetchMock as unknown as typeof fetch);

    expect(first?.weekdayDescriptions).toEqual([
      'יום ראשון: 08:00–19:00',
      'יום שני: 08:00–19:00',
    ]);
    expect(second).toEqual(first);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
