import { NextRequest, NextResponse } from 'next/server';
import { normalizeIsraelCoords } from '@/lib/geo';
import { reverseGeocodeIsrael } from '@/lib/providers/nominatim';

export const runtime = 'nodejs';
export const maxDuration = 20;

export async function GET(req: NextRequest) {
  const lat = req.nextUrl.searchParams.get('lat');
  const lng = req.nextUrl.searchParams.get('lng');
  const coords = normalizeIsraelCoords(lat, lng);

  if (!coords) {
    return NextResponse.json(
      { error: 'קואורדינטות לא תקינות בתחומי ישראל' },
      { status: 400 },
    );
  }

  try {
    const location = await reverseGeocodeIsrael(coords.lat, coords.lng);
    return NextResponse.json({ location }, { headers: { 'Cache-Control': 'no-store' } });
  } catch (err) {
    return NextResponse.json(
      {
        error: err instanceof Error ? err.message : 'שגיאה בזיהוי מיקום',
      },
      { status: 502, headers: { 'Cache-Control': 'no-store' } },
    );
  }
}
