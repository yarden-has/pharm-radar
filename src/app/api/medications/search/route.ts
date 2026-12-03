import { NextRequest, NextResponse } from 'next/server';
import {
  buildUnifiedMatches,
  buildUpstreamSearchTerms,
  containsHebrew,
  parseStrictQuery,
  resolveEnglishSearchTerms,
  scoreCandidate,
} from '@/lib/drug-matcher';
import { searchSuperPharmMedications } from '@/lib/providers/super-pharm';
import { searchMaccabiMedications } from '@/lib/providers/maccabi';
import type { MedicationCandidate, MedicationForm } from '@/lib/types';

export const runtime = 'nodejs';
export const maxDuration = 20;

const VALID_FORMS = new Set<MedicationForm>([
  'any',
  'vial',
  'pen',
  'cartridge',
  'tablet',
  'capsule',
  'syrup',
  'drops',
  'inhaler',
  'cream',
  'suppository',
]);

function annotateAndSort(
  items: MedicationCandidate[],
  parsed: ReturnType<typeof parseStrictQuery>,
): MedicationCandidate[] {
  return items
    .map((item) => {
      const scored = scoreCandidate(item, parsed);
      return {
        ...item,
        matchScore: scored.score,
        matchedQualifiers: scored.matchedQualifiers,
        mismatchedQualifiers: scored.mismatchedQualifiers,
      };
    })
    .sort((a, b) => (b.matchScore ?? 0) - (a.matchScore ?? 0));
}

export async function GET(req: NextRequest) {
  const { searchParams } = req.nextUrl;
  const q = (searchParams.get('q') ?? '').trim();
  const rawForm = (searchParams.get('form') ?? 'any') as MedicationForm;
  const form: MedicationForm = VALID_FORMS.has(rawForm) ? rawForm : 'any';
  const strength = (searchParams.get('strength') ?? '').trim();

  if (q.length < 2) {
    return NextResponse.json(
      { error: 'נא להזין לפחות 2 תווים לחיפוש תרופה' },
      { status: 400 },
    );
  }

  const parsed = parseStrictQuery(q, form, strength);
  const errors: { superPharm?: string; maccabi?: string } = {};

  let superPharmRaw: MedicationCandidate[] = [];
  let maccabiRaw: MedicationCandidate[] = [];
  let resolvedEnglishTerms: string[] = [];

  // Query Super-Pharm + Maccabi with raw query, core term, and first brand token
  const spSearchTerms = buildUpstreamSearchTerms(q, parsed);
  if (!containsHebrew(parsed.primarySearchTerm)) {
    resolvedEnglishTerms = spSearchTerms;
    const [spRes, macRes] = await Promise.allSettled([
      searchSuperPharmMedications(spSearchTerms),
      searchMaccabiMedications(resolvedEnglishTerms),
    ]);

    if (spRes.status === 'fulfilled') {
      superPharmRaw = spRes.value;
    } else {
      errors.superPharm =
        spRes.reason instanceof Error ? spRes.reason.message : 'שגיאה בחיפוש בסופר-פארם';
    }

    if (macRes.status === 'fulfilled') {
      maccabiRaw = macRes.value;
    } else {
      errors.maccabi =
        macRes.reason instanceof Error ? macRes.reason.message : 'שגיאה בחיפוש במכבי פארם';
    }
  } else {
    try {
      superPharmRaw = await searchSuperPharmMedications(spSearchTerms);
    } catch (err) {
      errors.superPharm =
        err instanceof Error ? err.message : 'שגיאה בחיפוש בסופר-פארם';
    }

    resolvedEnglishTerms = resolveEnglishSearchTerms(parsed.primarySearchTerm, superPharmRaw);
    if (resolvedEnglishTerms.length > 0) {
      try {
        maccabiRaw = await searchMaccabiMedications(resolvedEnglishTerms);
      } catch (err) {
        errors.maccabi =
          err instanceof Error ? err.message : 'שגיאה בחיפוש במכבי פארם';
      }
    }
  }

  const spSorted = annotateAndSort(superPharmRaw, parsed);
  const macSorted = annotateAndSort(maccabiRaw, parsed);
  const unified = buildUnifiedMatches(spSorted, macSorted, parsed);

  return NextResponse.json(
    {
      query: q,
      parsedSpec: parsed.effectiveSpec,
      resolvedEnglishTerms,
      unified,
      superPharm: spSorted,
      maccabi: macSorted,
      errors,
    },
    {
      headers: { 'Cache-Control': 'no-store' },
    },
  );
}
