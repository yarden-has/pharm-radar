import { NextRequest, NextResponse } from 'next/server';
import {
  fetchGooglePlaceHours,
  type BranchHoursLookupInput,
} from '@/lib/providers/google-places';
import type { GoogleBranchHours } from '@/lib/types';

export const runtime = 'nodejs';
export const maxDuration = 20;

interface HoursRequestBody {
  branches?: BranchHoursLookupInput[];
}

export async function POST(req: NextRequest) {
  const apiKey = process.env.GOOGLE_MAPS_API_KEY?.trim();
  if (!apiKey) {
    return NextResponse.json(
      { configured: false, hoursByBranchId: {} },
      { headers: { 'Cache-Control': 'no-store' } },
    );
  }

  let body: HoursRequestBody;
  try {
    body = (await req.json()) as HoursRequestBody;
  } catch {
    return NextResponse.json({ error: 'בקשה לא תקינה' }, { status: 400 });
  }

  const branches = (body.branches ?? [])
    .filter(
      (b) =>
        b &&
        typeof b.id === 'string' &&
        typeof b.name === 'string' &&
        Number.isFinite(b.lat) &&
        Number.isFinite(b.lng),
    )
    .slice(0, 15);

  const hoursByBranchId: Record<string, GoogleBranchHours> = {};

  // Process in batches of 5 to keep latency fast within Vercel Hobby limits
  for (let i = 0; i < branches.length; i += 5) {
    const batch = branches.slice(i, i + 5);
    const settled = await Promise.allSettled(
      batch.map(async (b) => ({
        id: b.id,
        hours: await fetchGooglePlaceHours(b, apiKey),
      })),
    );
    for (const res of settled) {
      if (res.status === 'fulfilled' && res.value.hours) {
        hoursByBranchId[res.value.id] = res.value.hours;
      }
    }
  }

  return NextResponse.json(
    { configured: true, hoursByBranchId },
    { headers: { 'Cache-Control': 'no-store' } },
  );
}
