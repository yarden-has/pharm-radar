import { NextRequest, NextResponse } from 'next/server';
import { autocompleteSuperPharmAddress } from '@/lib/providers/super-pharm';
import { searchIsraelLocations } from '@/lib/providers/nominatim';

export const runtime = 'nodejs';
export const maxDuration = 20;

export async function GET(req: NextRequest) {
  const q = (req.nextUrl.searchParams.get('q') ?? '').trim();
  if (q.length < 2) {
    return NextResponse.json({ predictions: [] }, { headers: { 'Cache-Control': 'no-store' } });
  }

  try {
    const predictions = await autocompleteSuperPharmAddress(q);
    if (predictions.length > 0) {
      return NextResponse.json(
        { predictions },
        { headers: { 'Cache-Control': 'no-store' } },
      );
    }
  } catch {
    // Fall back to OpenStreetMap Nominatim when Super-Pharm autocomplete fails or geo-blocks
  }

  try {
    const predictions = await searchIsraelLocations(q);
    return NextResponse.json(
      { predictions },
      { headers: { 'Cache-Control': 'no-store' } },
    );
  } catch (err) {
    return NextResponse.json(
      {
        predictions: [],
        error: err instanceof Error ? err.message : 'שגיאה בחיפוש כתובת',
      },
      { status: 502, headers: { 'Cache-Control': 'no-store' } },
    );
  }
}
