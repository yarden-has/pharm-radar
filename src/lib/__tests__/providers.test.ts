import { describe, expect, it } from 'vitest';
import {
  autocompleteSuperPharmAddress,
  checkSuperPharmBatchAvailability,
  mapSuperPharmStockCode,
  parseSuperPharmInventoryPayload,
  searchSuperPharmMedications,
} from '../providers/super-pharm';
import {
  checkMaccabiBatchAvailability,
  inferMaccabiClosedNow,
  parseMaccabiBranchItem,
  parseMaccabiScheduleLines,
} from '../providers/maccabi';
import { searchIsraelLocations } from '../providers/nominatim';
import { UpstreamError } from '../providers/errors';

describe('live pharmacy providers (strict parsing & zero mock fallback)', () => {
  it('maps Super-Pharm AvailableInStock codes accurately', () => {
    expect(mapSuperPharmStockCode(1)).toBe('in_stock');
    expect(mapSuperPharmStockCode(2)).toBe('low_stock');
    expect(mapSuperPharmStockCode(0)).toBe('out_of_stock');
    expect(mapSuperPharmStockCode(3)).toBe('not_carried');
    expect(mapSuperPharmStockCode(99)).toBe('unknown');
  });

  it('unwraps Super-Pharm double-encoded JSON and fixes swapped coordinates', async () => {
    const inner = JSON.stringify({
      ObjData: {
        InventoryData: {
          items: [
            {
              BranchNearby: {
                BranchCode: '109',
                BranchName: 'אבן גבירול',
                BranchAddress: 'אבן גבירול 124',
                BranchCity: 'תל אביב - יפו',
                Latitude: 34.78227,
                Longitude: 32.08689,
                DistanceInMeters: 181.8,
                IsOpen: false,
                TodayCloseTime: '23:00',
                BranchOpeningTime: "א'-ה': 07:30-23:00\r\nשישי: 07:30-19:00",
              },
              Products: [
                { ProductSuperPosId: 275343, AvailableInStock: 1 },
                { ProductSuperPosId: 305784, AvailableInStock: 0 },
              ],
            },
          ],
        },
      },
    });
    // Double-encoded JSON string response from CheckInventoryV2
    const doubleEncoded = JSON.stringify(inner);
    const mockFetch = (async () =>
      new Response(doubleEncoded, { status: 200 })) as unknown as typeof fetch;

    const res = await checkSuperPharmBatchAvailability([275343, 305784], 32.0853, 34.7818, mockFetch);
    expect(res).toHaveLength(1);
    expect(res[0].lat).toBe(32.08689);
    expect(res[0].lng).toBe(34.78227);
    expect(res[0].stockBySuperposId['275343']).toBe('in_stock');
    expect(res[0].stockBySuperposId['305784']).toBe('out_of_stock');
    expect(res[0].isOpen).toBe(false);
    expect(res[0].openingHoursExact).toBe(true);
    expect(res[0].openingHoursLines).toEqual([
      "א'-ה': 07:30-23:00",
      'שישי: 07:30-19:00',
    ]);
  });

  it('throws UpstreamError on invalid Super-Pharm payload instead of falling back', () => {
    expect(() => parseSuperPharmInventoryPayload('not-json')).toThrow(UpstreamError);
  });

  it('parses Maccabi multi-largo branch items including substitutes', () => {
    const parsed = parseMaccabiBranchItem(
      {
        PositionId: 7101,
        SERVICE_NAME: 'מכבי פארם-יפו',
        CITY_NAME: 'תל אביב - יפו',
        STREET_NAME: 'שדרות ירושלים',
        HOUSE_NUMBER: '10',
        COORDINATEX: '34.7600914',
        COORDINATEY: '32.0521746',
        MOBPHONENUMBER: '03-5555555',
        DRUGS_IN_STOCK: [{ searching_largo_code: '58299' }],
        DRUGS_NOT_IN_STOCK: [
          {
            searching_largo_code: '113',
            changable_drug_list: [
              { largo_code: '7913', largo_name: 'DEXAMOL 500MG 20TAB', prescription_drug: 0 },
            ],
          },
        ],
      },
      ['58299', '113'],
      32.0853,
      34.7818,
    );

    expect(parsed).not.toBeNull();
    expect(parsed?.stockByLargoCode['58299']).toBe('in_stock');
    expect(parsed?.stockByLargoCode['113']).toBe('out_of_stock');
    expect(parsed?.substitutesByLargoCode['113']).toHaveLength(1);
    expect(parsed?.substitutesByLargoCode['113'][0].largoCode).toBe('7913');
  });

  it('throws UpstreamError when Maccabi returns HTML/Radware instead of JSON', async () => {
    const htmlFetch = (async () =>
      new Response('<!DOCTYPE html><html><title>Radware</title></html>', {
        status: 200,
      })) as unknown as typeof fetch;

    await expect(
      checkMaccabiBatchAvailability(['113'], '5000', 32.0853, 34.7818, htmlFetch),
    ).rejects.toThrow(UpstreamError);
  });

  it('parses Maccabi schedule lines and identifies closed windows without claiming open', () => {
    const schedule = [
      { Week_Day: '1', Morning: 'X', Afternoon: 'X', Evening: '' },
      { Week_Day: '6', Morning: 'X', Afternoon: '', Evening: '' },
      { Week_Day: '7', Morning: '', Afternoon: '', Evening: '' },
    ];
    const lines = parseMaccabiScheduleLines(schedule);
    expect(lines).toEqual([
      'ראשון: בוקר · צהריים',
      'שישי: בוקר',
      'שבת: סגור',
    ]);

    // Saturday in Israel (UTC+2 -> 2026-12-05T10:00:00Z is Saturday 12:00 Asia/Jerusalem)
    expect(inferMaccabiClosedNow(schedule, new Date('2026-12-05T10:00:00Z'))).toBe(false);
    // Sunday 19:00 Asia/Jerusalem (17:00Z) with no Evening shift -> closed
    expect(inferMaccabiClosedNow(schedule, new Date('2026-12-06T17:00:00Z'))).toBe(false);
    // Sunday 10:00 Asia/Jerusalem (08:00Z) during Morning shift -> null (cannot confirm exact HH:MM)
    expect(inferMaccabiClosedNow(schedule, new Date('2026-12-06T08:00:00Z'))).toBeNull();
  });

  it('throws UpstreamError with Hebrew message when Super-Pharm search returns HTML block page', async () => {
    const htmlFetch = (async () =>
      new Response('<!DOCTYPE html><html><body>Blocked</body></html>', {
        status: 200,
        headers: { 'Content-Type': 'text/html' },
      })) as unknown as typeof fetch;

    let caught: unknown;
    try {
      await searchSuperPharmMedications(['Humalog'], htmlFetch);
    } catch (err) {
      caught = err;
    }

    expect(caught).toBeInstanceOf(UpstreamError);
    expect((caught as UpstreamError).chain).toBe('super-pharm');
    expect((caught as UpstreamError).message).toContain('סופר-פארם');
  });

  it('throws UpstreamError when Super-Pharm address autocomplete returns HTML block page', async () => {
    const htmlFetch = (async () =>
      new Response('<!DOCTYPE html><html><body>Blocked</body></html>', {
        status: 200,
        headers: { 'Content-Type': 'text/html' },
      })) as unknown as typeof fetch;

    await expect(autocompleteSuperPharmAddress('תל אביב', htmlFetch)).rejects.toBeInstanceOf(
      UpstreamError,
    );
  });

  it('maps Nominatim Israel search items to UserLocation[] and filters out non-Israel coordinates', async () => {
    const mockFetch = (async () =>
      new Response(
        JSON.stringify([
          {
            lat: '32.0853',
            lon: '34.7818',
            display_name: 'דיזנגוף 50, תל אביב - יפו, ישראל',
            address: { road: 'דיזנגוף', house_number: '50', city: 'תל אביב - יפו' },
          },
          {
            lat: '48.8566',
            lon: '2.3522',
            display_name: 'Paris, France',
            address: { city: 'Paris' },
          },
        ]),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      )) as unknown as typeof fetch;

    const results = await searchIsraelLocations('דיזנגוף 50', mockFetch);
    expect(results).toHaveLength(1);
    expect(results[0]).toEqual({
      lat: 32.0853,
      lng: 34.7818,
      label: 'דיזנגוף 50, תל אביב - יפו',
      cityName: 'תל אביב - יפו',
    });
  });
});
