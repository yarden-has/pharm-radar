import type { MedicationCandidate, MedicationForm, MedicationSpec } from './types';

export const HEBREW_FORM_LABELS: Record<MedicationForm, string> = {
  any: 'כל הצורות',
  vial: 'בקבוקון (Vial)',
  pen: 'עט מזרק (Pen)',
  cartridge: 'מחסנית (Cartridge)',
  tablet: 'טבליות / קפליות',
  capsule: 'כמוסות',
  syrup: 'סירופ / תרחיף',
  drops: 'טיפות',
  inhaler: 'משאף / תרסיס',
  cream: 'משחה / קרם / ג׳ל',
  suppository: 'פתילות',
};

const HEBREW_TO_ENGLISH_DRUGS: Record<string, string> = {
  אקמול: 'ACAMOL',
  אקמולי: 'ACAMOLI',
  נורופן: 'NUROFEN',
  אדוויל: 'ADVIL',
  דקסמול: 'DEXAMOL',
  אופטלגין: 'OPTALGIN',
  אוגמנטין: 'AUGMENTIN',
  מוקסיפן: 'MOXYPEN',
  ריטלין: 'RITALIN',
  קונצרטה: 'CONCERTA',
  ויואנס: 'VYVANSE',
  אטנט: 'ATTENT',
  ציפרלקס: 'CIPRALEX',
  אלטרוקסין: 'ELTROXIN',
  אומפרדקס: 'OMEPRADEX',
  נקסיום: 'NEXIUM',
  ונטולין: 'VENTOLIN',
  זינט: 'ZINNAT',
  אוטריוין: 'OTRIVIN',
  קלגרון: 'KALGARON',
  פניסטיל: 'FENISTIL',
  זירטק: 'ZYRTEC',
  טלפסט: 'TELFAST',
  ליפיטור: 'LIPITOR',
  נורמיטן: 'NORMITEN',
  גלוקופאג: 'GLUCOPHAGE',
  אינסולין: 'INSULIN',
  הומלוג: 'HUMALOG',
  הומאלוג: 'HUMALOG',
  לנטוס: 'LANTUS',
  נובורפיד: 'NOVORAPID',
  אוזמפיק: 'OZEMPIC',
  מונגרו: 'MOUNJARO',
  אספירין: 'ASPIRIN',
  איבופרופן: 'IBUPROFEN',
  פרצטמול: 'PARACETAMOL',
  אזניל: 'AZENIL',
  זובירקס: 'ZOVIRAX',
  טמיפלו: 'TAMIFLU',
  סינולוקס: 'SYNULOX',
  סטרפסילס: 'STREPSILS',
};

export const FORM_KEYWORDS: Record<Exclude<MedicationForm, 'any'>, string[]> = {
  vial: ['VIAL', 'בקבוקון', 'בקבוק'],
  pen: ['PEN', 'KWIKPEN', 'FLEXPEN', 'עט'],
  cartridge: ['CARTR', 'CARTRIDGE', 'מחסנית'],
  tablet: ['TAB', 'TABS', 'CAPLET', 'CAPLETS', 'טבליות', 'קפליות'],
  capsule: ['CAP', 'CAPS', 'CAPSULE', 'LIQUI-GELS', 'כמוסות', 'קפסולות'],
  syrup: ['SYR', 'SUS', 'SUSP', 'SYRUP', 'סירופ', 'תרחיף'],
  drops: ['DROP', 'DROPS', 'טיפות'],
  inhaler: ['INH', 'INHALER', 'SPRAY', 'DISKUS', 'TURBUHALER', 'משאף', 'תרסיס'],
  cream: ['CREAM', 'GEL', 'OINT', 'OINTMENT', 'קרם', 'משחה', 'ג׳ל'],
  suppository: ['SUPP', 'SUPPOS', 'פתילות'],
};

// Ingredient aliases that often fail direct search on pharmacy portals (e.g., searching "lispro" yields unrelated hits)
const SECONDARY_QUALIFIER_WORDS = new Set([
  'LISPRO',
  'ASPART',
  'GLARGINE',
  'SODIUM',
  'CALCIUM',
  'HYDROCHLORIDE',
  'HCL',
  'FORTE',
  'EXTRA',
  'PLUS',
]);

export function containsHebrew(text: string): boolean {
  return /[\u0590-\u05FF]/.test(text);
}

function normalizeStrengthToken(raw: string): string[] {
  const upper = raw.toUpperCase().replace(/\s+/g, '');
  const variants = new Set<string>([upper]);
  // Common user typo: "10mm" instead of "10ml" for liquid/vial medications
  const mmMatch = upper.match(/^(\d+(?:\.\d+)?)MM$/);
  if (mmMatch) {
    variants.add(`${mmMatch[1]}ML`);
  }
  const numUnit = upper.match(/^(\d+(?:\.\d+)?)(MG|ML|MCG|U|IU|G|%)$/);
  if (numUnit) {
    variants.add(`${numUnit[1]} ${numUnit[2]}`);
    variants.add(numUnit[1]);
  }
  return Array.from(variants);
}

export interface ParsedStrictQuery {
  primarySearchTerm: string;
  secondaryTokens: string[];
  detectedForm: MedicationForm;
  detectedStrengthTokens: string[];
  effectiveSpec: MedicationSpec;
}

/**
 * Parses a strict free-text query (e.g. "Humalog lispro vial 10mm") plus optional explicit
 * form/strength inputs into clean search tokens and structured scoring qualifiers.
 */
export function parseStrictQuery(
  rawQuery: string,
  explicitForm: MedicationForm = 'any',
  explicitStrength = '',
): ParsedStrictQuery {
  const cleaned = rawQuery.trim();
  const tokens = cleaned.split(/[\s,/]+/).filter(Boolean);

  let detectedForm: MedicationForm = explicitForm;
  const strengthTokens: string[] = [];
  const coreTerms: string[] = [];
  const secondaryTokens: string[] = [];

  for (const token of tokens) {
    const upper = token.toUpperCase();
    const isStrength = /^\d+(?:\.\d+)?(?:MG|ML|MM|MCG|U|IU|G|%)?$/i.test(token);
    if (isStrength) {
      strengthTokens.push(token);
      continue;
    }

    let matchedForm: MedicationForm | null = null;
    for (const [formKey, keywords] of Object.entries(FORM_KEYWORDS) as [
      Exclude<MedicationForm, 'any'>,
      string[],
    ][]) {
      if (keywords.some((kw) => upper === kw || token === kw)) {
        matchedForm = formKey;
        break;
      }
    }
    if (matchedForm) {
      if (detectedForm === 'any') detectedForm = matchedForm;
      continue;
    }

    if (SECONDARY_QUALIFIER_WORDS.has(upper) && coreTerms.length > 0) {
      secondaryTokens.push(upper);
      continue;
    }

    coreTerms.push(token);
  }

  if (explicitStrength.trim()) {
    for (const part of explicitStrength.trim().split(/\s+/)) {
      strengthTokens.push(part);
    }
  }

  const normalizedStrengths = Array.from(
    new Set(strengthTokens.flatMap((t) => normalizeStrengthToken(t))),
  );

  const primarySearchTerm =
    coreTerms.length > 0 ? coreTerms.join(' ') : cleaned;

  return {
    primarySearchTerm,
    secondaryTokens,
    detectedForm,
    detectedStrengthTokens: normalizedStrengths,
    effectiveSpec: {
      query: cleaned,
      form: detectedForm,
      strength: explicitStrength.trim() || strengthTokens.join(' '),
    },
  };
}

/**
 * Extracts plausible English brand/drug prefix tokens from Super-Pharm's live search results
 * so Hebrew queries (like "אוגמנטין") can bridge to Maccabi's English-only catalog.
 */
export function extractEnglishDrugTokens(superPharmResults: MedicationCandidate[]): string[] {
  const counts = new Map<string, number>();
  for (const item of superPharmResults.slice(0, 12)) {
    const combined = `${item.name} ${item.subtitle ?? ''}`.toUpperCase();
    const matches = combined.match(/[A-Z]{4,}/g) ?? [];
    for (const word of matches) {
      if (/^(CAPS|TABS|TABLET|CAPLET|FORTE|PLUS|EXTRA|SYRUP|DROPS|CREAM|VIAL|KWIKPEN)$/.test(word)) {
        continue;
      }
      counts.set(word, (counts.get(word) ?? 0) + 1);
    }
  }
  return Array.from(counts.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 3)
    .map(([w]) => w);
}

/**
 * Resolves English catalog search terms for a Hebrew or mixed query.
 */
export function resolveEnglishSearchTerms(
  primaryTerm: string,
  superPharmResults: MedicationCandidate[] = [],
): string[] {
  const terms: string[] = [];
  const trimmed = primaryTerm.trim();
  if (!trimmed) return [];

  if (!containsHebrew(trimmed)) {
    terms.push(trimmed);
  } else {
    const cleanHeb = trimmed.replace(/["'״׳]/g, '');
    for (const part of cleanHeb.split(/\s+/)) {
      const direct = HEBREW_TO_ENGLISH_DRUGS[part];
      if (direct) terms.push(direct);
    }
    if (terms.length === 0) {
      for (const [heb, eng] of Object.entries(HEBREW_TO_ENGLISH_DRUGS)) {
        if (cleanHeb.includes(heb) || heb.includes(cleanHeb)) {
          terms.push(eng);
          break;
        }
      }
    }
  }

  for (const token of extractEnglishDrugTokens(superPharmResults)) {
    if (!terms.some((t) => t.toUpperCase() === token.toUpperCase())) {
      terms.push(token);
    }
  }

  return terms.slice(0, 3);
}

/**
 * Scores how closely a pharmacy catalog candidate matches the user's strict specification
 * (form, strength/volume, and core terms).
 */
export function scoreCandidate(
  candidate: MedicationCandidate,
  parsed: ParsedStrictQuery,
): {
  score: number;
  matchedQualifiers: string[];
  mismatchedQualifiers: string[];
} {
  const haystack = `${candidate.name} ${candidate.subtitle ?? ''}`.toUpperCase();
  let score = 0;
  const matchedQualifiers: string[] = [];
  const mismatchedQualifiers: string[] = [];

  for (const term of parsed.primarySearchTerm.split(/\s+/).filter(Boolean)) {
    const up = term.toUpperCase();
    if (haystack.includes(up)) {
      score += 20;
    }
  }

  if (parsed.detectedForm !== 'any') {
    const expectedKeywords = FORM_KEYWORDS[parsed.detectedForm];
    const hasExpectedForm = expectedKeywords.some((kw) => haystack.includes(kw.toUpperCase()));
    if (hasExpectedForm) {
      score += 45;
      matchedQualifiers.push(HEBREW_FORM_LABELS[parsed.detectedForm]);
    } else {
      // Check if candidate explicitly carries a conflicting delivery form
      let foundConflict: string | null = null;
      for (const [otherForm, kws] of Object.entries(FORM_KEYWORDS) as [
        Exclude<MedicationForm, 'any'>,
        string[],
      ][]) {
        if (otherForm === parsed.detectedForm) continue;
        if (kws.some((kw) => new RegExp(`\\b${kw.toUpperCase()}`).test(haystack) || haystack.includes(kw))) {
          foundConflict = HEBREW_FORM_LABELS[otherForm];
          break;
        }
      }
      if (foundConflict) {
        score -= 35;
        mismatchedQualifiers.push(`צורה שונה: ${foundConflict}`);
      }
    }
  }

  if (parsed.detectedStrengthTokens.length > 0) {
    const normalizedHaystack = haystack.replace(/\s+/g, '');
    const matchedStrength = parsed.detectedStrengthTokens.find(
      (tok) => haystack.includes(tok) || normalizedHaystack.includes(tok.replace(/\s+/g, '')),
    );
    if (matchedStrength) {
      score += 30;
      matchedQualifiers.push(matchedStrength);
    } else {
      score -= 10;
      mismatchedQualifiers.push(`מינון/נפח אחר`);
    }
  }

  for (const sec of parsed.secondaryTokens) {
    if (haystack.includes(sec)) {
      score += 10;
      matchedQualifiers.push(sec);
    }
  }

  return { score, matchedQualifiers, mismatchedQualifiers };
}
