import { describe, expect, it } from 'vitest';
import {
  parseStrictQuery,
  resolveEnglishSearchTerms,
  scoreCandidate,
} from '../drug-matcher';
import type { MedicationCandidate } from '../types';

describe('drug-matcher', () => {
  it('parses strict Humalog query including 10mm->10ML alias and vial form', () => {
    const parsed = parseStrictQuery('Humalog lispro vial 10mm', 'any', '');
    expect(parsed.primarySearchTerm).toBe('Humalog');
    expect(parsed.secondaryTokens).toContain('LISPRO');
    expect(parsed.detectedForm).toBe('vial');
    expect(parsed.detectedStrengthTokens).toContain('10ML');
  });

  it('scores HUMALOG VIAL 10ML above KWIKPEN and MIX 25 when user specifies vial 10ml', () => {
    const parsed = parseStrictQuery('Humalog lispro vial 10mm', 'vial', '10ml');
    const vial: MedicationCandidate = {
      chain: 'super-pharm',
      id: '305784',
      name: 'HUMALOG VIAL 10ML',
      isPrescription: true,
    };
    const pen: MedicationCandidate = {
      chain: 'super-pharm',
      id: '361114',
      name: 'HUMALOG KWIKPEN',
      isPrescription: true,
    };
    const mixPen: MedicationCandidate = {
      chain: 'maccabi',
      id: '18782',
      name: 'HUMALOG INSULIN MIX 25 KWIKPE',
      isPrescription: true,
    };

    const sVial = scoreCandidate(vial, parsed);
    const sPen = scoreCandidate(pen, parsed);
    const sMix = scoreCandidate(mixPen, parsed);

    expect(sVial.score).toBeGreaterThan(sPen.score);
    expect(sVial.score).toBeGreaterThan(sMix.score);
    expect(sVial.matchedQualifiers).toContain('10ML');
    expect(sPen.mismatchedQualifiers.length).toBeGreaterThan(0);
  });

  it('resolves Hebrew drug names to English Maccabi catalog terms', () => {
    expect(resolveEnglishSearchTerms('אקמול')).toContain('ACAMOL');
    expect(resolveEnglishSearchTerms('הומלוג')).toContain('HUMALOG');
    expect(resolveEnglishSearchTerms('אוגמנטין')).toContain('AUGMENTIN');
  });
});
