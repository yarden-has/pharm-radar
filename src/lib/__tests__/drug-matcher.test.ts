import { describe, expect, it } from 'vitest';
import {
  buildUnifiedMatches,
  buildUpstreamSearchTerms,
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

  it('auto-matches identical cross-chain items and keeps conflicting forms separate', () => {
    const parsed = parseStrictQuery('Humalog vial 10ml');
    const spList: MedicationCandidate[] = [
      { chain: 'super-pharm', id: '305784', name: 'HUMALOG VIAL 10ML', isPrescription: true, matchScore: 95 },
      { chain: 'super-pharm', id: '361114', name: 'HUMALOG KWIKPEN', isPrescription: true, matchScore: 20 },
    ];
    const macList: MedicationCandidate[] = [
      { chain: 'maccabi', id: '69988', name: 'HUMALOG INSULIN VIAL 10ML', isPrescription: true, matchScore: 95 },
      { chain: 'maccabi', id: '18782', name: 'HUMALOG INSULIN MIX 25 KWIKPE', isPrescription: true, matchScore: 10 },
    ];

    const unified = buildUnifiedMatches(spList, macList, parsed);
    const vialMatch = unified.find((u) => u.superPharm?.id === '305784');
    expect(vialMatch).toBeDefined();
    expect(vialMatch?.autoMatched).toBe(true);
    expect(vialMatch?.maccabi?.id).toBe('69988');

    // Conflicting MIX 25 vs plain KWIKPEN should NOT auto-match
    const kwikpen = unified.find((u) => u.superPharm?.id === '361114');
    expect(kwikpen?.autoMatched).toBe(false);
    expect(kwikpen?.maccabi).toBeNull();
  });

  it('builds raw + core upstream queries and auto-matches HUMALOG KWIKPEN PEN JUNI cleanly', () => {
    const raw = 'HUMALOG KWIKPEN PEN JUNI';
    const parsed = parseStrictQuery(raw);
    const terms = buildUpstreamSearchTerms(raw, parsed);
    expect(terms).toContain('HUMALOG KWIKPEN PEN JUNI');
    expect(terms).toContain('HUMALOG');

    const spList: MedicationCandidate[] = [
      { chain: 'super-pharm', id: '643742', name: 'HUMALOG KWIKPEN PEN JUNI.', isPrescription: true, matchScore: 100 },
      { chain: 'super-pharm', id: '361114', name: 'HUMALOG KWIKPEN', isPrescription: true, matchScore: 65 },
    ];
    const macList: MedicationCandidate[] = [
      { chain: 'maccabi', id: '85372', name: 'HUMALOG KWIKPEN PEN JUNI.', isPrescription: true, matchScore: 100 },
      { chain: 'maccabi', id: '18784', name: 'HUMALOG KWIKPEN INS.100U 3MLX5', isPrescription: true, matchScore: 65 },
    ];

    const unified = buildUnifiedMatches(spList, macList, parsed);
    expect(unified[0].autoMatched).toBe(true);
    expect(unified[0].superPharm?.id).toBe('643742');
    expect(unified[0].maccabi?.id).toBe('85372');
  });

  it('auto-pairs MIX 25 with MIX 25 and never MIX 50', () => {
    const parsed = parseStrictQuery('HUMALOG MIX');
    const spList: MedicationCandidate[] = [
      { chain: 'super-pharm', id: '361112', name: 'HUMALOG MIX 25 KWIKPEN', isPrescription: true, matchScore: 60 },
    ];
    const macList: MedicationCandidate[] = [
      { chain: 'maccabi', id: '18783', name: 'HUMALOG INSULIN MIX 50 KWIKPEN', isPrescription: true, matchScore: 60 },
      { chain: 'maccabi', id: '18782', name: 'HUMALOG INSULIN MIX 25 KWIKPE', isPrescription: true, matchScore: 60 },
    ];

    const unified = buildUnifiedMatches(spList, macList, parsed);
    const mix25 = unified.find((u) => u.superPharm?.id === '361112');
    expect(mix25?.autoMatched).toBe(true);
    expect(mix25?.maccabi?.id).toBe('18782');
  });
});
