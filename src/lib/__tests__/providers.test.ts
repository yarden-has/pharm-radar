import { describe, expect, it } from 'vitest';
import {
  checkSuperPharmBatchAvailability,
  mapSuperPharmStockCode,
  parseSuperPharmInventoryPayload,
} from '../providers/super-pharm';
import {
  checkMaccabiBatchAvailability,
  parseMaccabiBranchItem,
} from '../providers/maccabi';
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
                IsOpen: true,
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
});
