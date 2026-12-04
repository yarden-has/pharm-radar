package il.co.pharmradar.domain

import il.co.pharmradar.domain.model.MedicationCandidate
import il.co.pharmradar.domain.model.MedicationForm
import il.co.pharmradar.domain.model.PharmacyChain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrugMatcherTest {
    @Test
    fun `parses strict Humalog query including 10mm to 10ML alias and vial form`() {
        val parsed = DrugMatcher.parseStrictQuery("Humalog lispro vial 10mm", MedicationForm.ANY, "")
        assertEquals("Humalog", parsed.primarySearchTerm)
        assertTrue(parsed.secondaryTokens.contains("LISPRO"))
        assertEquals(MedicationForm.VIAL, parsed.detectedForm)
        assertTrue(parsed.detectedStrengthTokens.contains("10ML"))
    }

    @Test
    fun `scores HUMALOG VIAL 10ML above KWIKPEN and MIX 25 when user specifies vial 10ml`() {
        val parsed = DrugMatcher.parseStrictQuery("Humalog lispro vial 10mm", MedicationForm.VIAL, "10ml")
        val vial = MedicationCandidate(
            chain = PharmacyChain.SUPER_PHARM,
            id = "305784",
            name = "HUMALOG VIAL 10ML",
            isPrescription = true,
        )
        val pen = MedicationCandidate(
            chain = PharmacyChain.SUPER_PHARM,
            id = "361114",
            name = "HUMALOG KWIKPEN",
            isPrescription = true,
        )
        val mixPen = MedicationCandidate(
            chain = PharmacyChain.MACCABI,
            id = "18782",
            name = "HUMALOG INSULIN MIX 25 KWIKPE",
            isPrescription = true,
        )

        val sVial = DrugMatcher.scoreCandidate(vial, parsed)
        val sPen = DrugMatcher.scoreCandidate(pen, parsed)
        val sMix = DrugMatcher.scoreCandidate(mixPen, parsed)

        assertTrue(sVial.score > sPen.score)
        assertTrue(sVial.score > sMix.score)
        assertTrue(sVial.matchedQualifiers.contains("10ML"))
        assertTrue(sPen.mismatchedQualifiers.isNotEmpty())
    }

    @Test
    fun `resolves Hebrew drug names to English Maccabi catalog terms`() {
        assertTrue(DrugMatcher.resolveEnglishSearchTerms("אקמול").contains("ACAMOL"))
        assertTrue(DrugMatcher.resolveEnglishSearchTerms("הומלוג").contains("HUMALOG"))
        assertTrue(DrugMatcher.resolveEnglishSearchTerms("אוגמנטין").contains("AUGMENTIN"))
    }

    @Test
    fun `auto-matches identical cross-chain items and keeps conflicting forms separate`() {
        val parsed = DrugMatcher.parseStrictQuery("Humalog vial 10ml")
        val spList = listOf(
            MedicationCandidate(
                chain = PharmacyChain.SUPER_PHARM,
                id = "305784",
                name = "HUMALOG VIAL 10ML",
                isPrescription = true,
                matchScore = 95,
            ),
            MedicationCandidate(
                chain = PharmacyChain.SUPER_PHARM,
                id = "361114",
                name = "HUMALOG KWIKPEN",
                isPrescription = true,
                matchScore = 20,
            ),
        )
        val macList = listOf(
            MedicationCandidate(
                chain = PharmacyChain.MACCABI,
                id = "69988",
                name = "HUMALOG INSULIN VIAL 10ML",
                isPrescription = true,
                matchScore = 95,
            ),
            MedicationCandidate(
                chain = PharmacyChain.MACCABI,
                id = "18782",
                name = "HUMALOG INSULIN MIX 25 KWIKPE",
                isPrescription = true,
                matchScore = 10,
            ),
        )

        val unified = DrugMatcher.buildUnifiedMatches(spList, macList, parsed)
        val vialMatch = unified.firstOrNull { it.superPharm?.id == "305784" }
        assertNotNull(vialMatch)
        assertTrue(vialMatch!!.autoMatched)
        assertEquals("69988", vialMatch.maccabi?.id)

        val kwikpen = unified.firstOrNull { it.superPharm?.id == "361114" }
        assertNotNull(kwikpen)
        assertFalse(kwikpen!!.autoMatched)
        assertNull(kwikpen.maccabi)
    }

    @Test
    fun `builds raw and core upstream queries and auto-matches HUMALOG KWIKPEN PEN JUNI cleanly`() {
        val raw = "HUMALOG KWIKPEN PEN JUNI"
        val parsed = DrugMatcher.parseStrictQuery(raw)
        val terms = DrugMatcher.buildUpstreamSearchTerms(raw, parsed)
        assertTrue(terms.contains("HUMALOG KWIKPEN PEN JUNI"))
        assertTrue(terms.contains("HUMALOG"))

        val spList = listOf(
            MedicationCandidate(
                chain = PharmacyChain.SUPER_PHARM,
                id = "643742",
                name = "HUMALOG KWIKPEN PEN JUNI.",
                isPrescription = true,
                matchScore = 100,
            ),
            MedicationCandidate(
                chain = PharmacyChain.SUPER_PHARM,
                id = "361114",
                name = "HUMALOG KWIKPEN",
                isPrescription = true,
                matchScore = 65,
            ),
        )
        val macList = listOf(
            MedicationCandidate(
                chain = PharmacyChain.MACCABI,
                id = "85372",
                name = "HUMALOG KWIKPEN PEN JUNI.",
                isPrescription = true,
                matchScore = 100,
            ),
            MedicationCandidate(
                chain = PharmacyChain.MACCABI,
                id = "18784",
                name = "HUMALOG KWIKPEN INS.100U 3MLX5",
                isPrescription = true,
                matchScore = 65,
            ),
        )

        val unified = DrugMatcher.buildUnifiedMatches(spList, macList, parsed)
        assertTrue(unified[0].autoMatched)
        assertEquals("643742", unified[0].superPharm?.id)
        assertEquals("85372", unified[0].maccabi?.id)
    }

    @Test
    fun `auto-pairs MIX 25 with MIX 25 and never MIX 50`() {
        val parsed = DrugMatcher.parseStrictQuery("HUMALOG MIX")
        val spList = listOf(
            MedicationCandidate(
                chain = PharmacyChain.SUPER_PHARM,
                id = "361112",
                name = "HUMALOG MIX 25 KWIKPEN",
                isPrescription = true,
                matchScore = 60,
            ),
        )
        val macList = listOf(
            MedicationCandidate(
                chain = PharmacyChain.MACCABI,
                id = "18783",
                name = "HUMALOG INSULIN MIX 50 KWIKPEN",
                isPrescription = true,
                matchScore = 60,
            ),
            MedicationCandidate(
                chain = PharmacyChain.MACCABI,
                id = "18782",
                name = "HUMALOG INSULIN MIX 25 KWIKPE",
                isPrescription = true,
                matchScore = 60,
            ),
        )

        val unified = DrugMatcher.buildUnifiedMatches(spList, macList, parsed)
        val mix25 = unified.firstOrNull { it.superPharm?.id == "361112" }
        assertNotNull(mix25)
        assertTrue(mix25!!.autoMatched)
        assertEquals("18782", mix25.maccabi?.id)
    }
}
