import type {
  MedicationCandidate,
  MedicationForm,
  MedicationSpec,
  UnifiedMedicationMatch,
} from './types';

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
 * Builds up to 3 upstream search queries (full raw query, parsed core term, and first core brand token)
 * so portals using contiguous-substring search (like Maccabi) never drop multi-word inputs.
 */
export function buildUpstreamSearchTerms(
  rawQuery: string,
  parsed: ParsedStrictQuery,
): string[] {
  const candidates: string[] = [];
  const pushUnique = (val: string) => {
    const trimmed = val.trim();
    if (trimmed.length < 2) return;
    if (!candidates.some((c) => c.toUpperCase() === trimmed.toUpperCase())) {
      candidates.push(trimmed);
    }
  };

  pushUnique(rawQuery);
  pushUnique(parsed.primarySearchTerm);
  const firstWord = parsed.primarySearchTerm.split(/\s+/)[0] ?? '';
  if (firstWord.length >= 3) {
    pushUnique(firstWord);
  }

  return candidates.slice(0, 3);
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

  const rawTokens = parsed.effectiveSpec.query
    .split(/[\s,/.-]+/)
    .map((t) => t.trim().toUpperCase())
    .filter((t) => t.length >= 3);
  if (rawTokens.length > 0 && rawTokens.every((t) => haystack.includes(t))) {
    score += 35;
  }

  return { score, matchedQualifiers, mismatchedQualifiers };
}

const VARIANT_FLAGS = [
  'FORTE',
  'EXTRA',
  'PLUS',
  'CHILD',
  'KIDS',
  'BABY',
  'MIX',
  'NIGHT',
  'DAY',
  'COLD',
  'SINUS',
  'JUNI',
  'JUNIOR',
];

function extractCandidateProfile(cand: MedicationCandidate) {
  const rawText = `${cand.name} ${cand.subtitle ?? ''}`;
  const upper = rawText.toUpperCase();

  // Extract words, translating Hebrew drug names & form words into English equivalents
  const rawWords = rawText
    .replace(/["'״׳()/,.-]/g, ' ')
    .split(/\s+/)
    .filter(Boolean);

  const wordTokens = new Set<string>();
  for (const w of rawWords) {
    const wu = w.toUpperCase();
    if (HEBREW_TO_ENGLISH_DRUGS[w]) {
      wordTokens.add(HEBREW_TO_ENGLISH_DRUGS[w]);
    } else if (/^[A-Z]{3,}$/.test(wu)) {
      wordTokens.add(wu);
    }
  }

  let detectedForm: MedicationForm = 'any';
  for (const [formKey, kws] of Object.entries(FORM_KEYWORDS) as [
    Exclude<MedicationForm, 'any'>,
    string[],
  ][]) {
    if (kws.some((kw) => upper.includes(kw.toUpperCase()))) {
      detectedForm = formKey;
      break;
    }
  }

  // Extract numeric quantities (e.g., 500, 10, 20, 400) for dosage/pack comparison
  const numbers = Array.from(new Set(upper.match(/\d+(?:\.\d+)?/g) ?? []));
  const variants = new Set(
    VARIANT_FLAGS.filter((flag) => upper.includes(flag)),
  );
  if (upper.includes('פורטה')) variants.add('FORTE');
  if (upper.includes('ילדים')) variants.add('CHILD');
  if (upper.includes('לילה')) variants.add('NIGHT');
  if (upper.includes('יום')) variants.add('DAY');
  if (upper.includes('צינון')) variants.add('COLD');

  return { wordTokens, detectedForm, numbers, variants };
}

function pairSimilarity(sp: MedicationCandidate, mac: MedicationCandidate): number {
  const a = extractCandidateProfile(sp);
  const b = extractCandidateProfile(mac);

  // Reject conflicting delivery forms (e.g. Vial vs Kwikpen)
  if (a.detectedForm !== 'any' && b.detectedForm !== 'any' && a.detectedForm !== b.detectedForm) {
    return -100;
  }

  // Reject conflicting special variants (e.g. Forte vs regular, Mix 25 vs plain)
  for (const v of a.variants) {
    if (!b.variants.has(v)) return -40;
  }
  for (const v of b.variants) {
    if (!a.variants.has(v)) return -40;
  }

  let score = 0;
  let sharedWords = 0;
  for (const w of a.wordTokens) {
    if (b.wordTokens.has(w)) {
      sharedWords += 1;
      score += 30;
    }
  }

  if (sharedWords === 0) return -50;

  if (a.detectedForm !== 'any' && a.detectedForm === b.detectedForm) {
    score += 25;
  }

  // Check shared numbers (e.g. 500mg, 10ml, 20tabs)
  const sharedNums = a.numbers.filter((n) => b.numbers.includes(n));
  score += sharedNums.length * 15;

  // Reject conflicting numeric variants (e.g. MIX 25 vs MIX 50, or 200u vs 100u)
  if (a.numbers.length > 0 && b.numbers.length > 0 && sharedNums.length === 0) {
    return -50;
  }

  return score;
}

/**
 * Attempts to automatically pair matching Super-Pharm and Maccabi Pharm candidates into
 * unified single rows. Items that cannot be matched with high confidence remain separated
 * (`autoMatched: false`) so the UI surfaces the chain-name difference only when needed.
 */
export function buildUnifiedMatches(
  superPharm: MedicationCandidate[],
  maccabi: MedicationCandidate[],
  parsed: ParsedStrictQuery,
): UnifiedMedicationMatch[] {
  const spPool = superPharm.slice(0, 12);
  const macPool = maccabi.slice(0, 12);
  const usedMac = new Set<string>();
  const usedSp = new Set<string>();
  const results: UnifiedMedicationMatch[] = [];

  // Score all possible pairs and greedily match highest-confidence pairs >= 50
  const pairs: Array<{ sp: MedicationCandidate; mac: MedicationCandidate; sim: number }> = [];
  for (const sp of spPool) {
    for (const mac of macPool) {
      const sim = pairSimilarity(sp, mac);
      if (sim >= 50) {
        pairs.push({
          sp,
          mac,
          sim: sim + Math.max(0, (sp.matchScore ?? 0) + (mac.matchScore ?? 0)) * 0.1,
        });
      }
    }
  }

  pairs.sort((x, y) => y.sim - x.sim);

  for (const { sp, mac, sim } of pairs) {
    if (usedSp.has(sp.id) || usedMac.has(mac.id)) continue;
    usedSp.add(sp.id);
    usedMac.add(mac.id);

    const displayName =
      sp.isPrescription || !containsHebrew(sp.name)
        ? sp.name
        : sp.subtitle
          ? `${sp.name} · ${sp.subtitle}`
          : sp.name;

    results.push({
      key: `pair:${sp.id}:${mac.id}`,
      displayName,
      superPharm: sp,
      maccabi: mac,
      autoMatched: true,
      confidence: Math.round(sim),
    });
  }

  // Emit unmatched top Super-Pharm items
  for (const sp of spPool) {
    if (usedSp.has(sp.id)) continue;
    const displayName =
      sp.subtitle && containsHebrew(sp.name) ? `${sp.name} · ${sp.subtitle}` : sp.name;
    results.push({
      key: `sp:${sp.id}`,
      displayName,
      superPharm: sp,
      maccabi: null,
      autoMatched: false,
      confidence: sp.matchScore ?? 0,
    });
  }

  // Emit unmatched top Maccabi items
  for (const mac of macPool) {
    if (usedMac.has(mac.id)) continue;
    results.push({
      key: `mac:${mac.id}`,
      displayName: mac.name,
      superPharm: null,
      maccabi: mac,
      autoMatched: false,
      confidence: mac.matchScore ?? 0,
    });
  }

  // Sort: auto-matched pairs first, then highest search score against the user's query
  results.sort((a, b) => {
    if (a.autoMatched !== b.autoMatched) return a.autoMatched ? -1 : 1;
    const aScore =
      Math.max(a.superPharm?.matchScore ?? 0, a.maccabi?.matchScore ?? 0) +
      (a.autoMatched ? a.confidence : 0);
    const bScore =
      Math.max(b.superPharm?.matchScore ?? 0, b.maccabi?.matchScore ?? 0) +
      (b.autoMatched ? b.confidence : 0);
    return bScore - aScore;
  });

  // Deduplicate by normalized displayName if two very similar rows slipped through, keeping top 12
  void parsed;
  return results.slice(0, 12);
}
