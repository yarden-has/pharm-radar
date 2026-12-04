package il.co.pharmradar.domain

import il.co.pharmradar.domain.model.MedicationCandidate
import il.co.pharmradar.domain.model.MedicationForm
import il.co.pharmradar.domain.model.MedicationSpec
import il.co.pharmradar.domain.model.UnifiedMedicationMatch
import kotlin.math.max
import kotlin.math.roundToInt

data class ParsedStrictQuery(
    val primarySearchTerm: String,
    val secondaryTokens: List<String>,
    val detectedForm: MedicationForm,
    val detectedStrengthTokens: List<String>,
    val effectiveSpec: MedicationSpec,
)

data class CandidateScore(
    val score: Int,
    val matchedQualifiers: List<String>,
    val mismatchedQualifiers: List<String>,
)

object DrugMatcher {
    val HEBREW_FORM_LABELS: Map<MedicationForm, String> = mapOf(
        MedicationForm.ANY to "כל הצורות",
        MedicationForm.VIAL to "בקבוקון (Vial)",
        MedicationForm.PEN to "עט מזרק (Pen)",
        MedicationForm.CARTRIDGE to "מחסנית (Cartridge)",
        MedicationForm.TABLET to "טבליות / קפליות",
        MedicationForm.CAPSULE to "כמוסות",
        MedicationForm.SYRUP to "סירופ / תרחיף",
        MedicationForm.DROPS to "טיפות",
        MedicationForm.INHALER to "משאף / תרסיס",
        MedicationForm.CREAM to "משחה / קרם / ג׳ל",
        MedicationForm.SUPPOSITORY to "פתילות",
    )

    private val HEBREW_TO_ENGLISH_DRUGS: Map<String, String> = mapOf(
        "אקמול" to "ACAMOL",
        "אקמולי" to "ACAMOLI",
        "נורופן" to "NUROFEN",
        "אדוויל" to "ADVIL",
        "דקסמול" to "DEXAMOL",
        "אופטלגין" to "OPTALGIN",
        "אוגמנטין" to "AUGMENTIN",
        "מוקסיפן" to "MOXYPEN",
        "ריטלין" to "RITALIN",
        "קונצרטה" to "CONCERTA",
        "ויואנס" to "VYVANSE",
        "אטנט" to "ATTENT",
        "ציפרלקס" to "CIPRALEX",
        "אלטרוקסין" to "ELTROXIN",
        "אומפרדקס" to "OMEPRADEX",
        "נקסיום" to "NEXIUM",
        "ונטולין" to "VENTOLIN",
        "זינט" to "ZINNAT",
        "אוטריוין" to "OTRIVIN",
        "קלגרון" to "KALGARON",
        "פניסטיל" to "FENISTIL",
        "זירטק" to "ZYRTEC",
        "טלפסט" to "TELFAST",
        "ליפיטור" to "LIPITOR",
        "נורמיטן" to "NORMITEN",
        "גלוקופאג" to "GLUCOPHAGE",
        "אינסולין" to "INSULIN",
        "הומלוג" to "HUMALOG",
        "הומאלוג" to "HUMALOG",
        "לנטוס" to "LANTUS",
        "נובורפיד" to "NOVORAPID",
        "אוזמפיק" to "OZEMPIC",
        "מונגרו" to "MOUNJARO",
        "אספירין" to "ASPIRIN",
        "איבופרופן" to "IBUPROFEN",
        "פרצטמול" to "PARACETAMOL",
        "אזניל" to "AZENIL",
        "זובירקס" to "ZOVIRAX",
        "טמיפלו" to "TAMIFLU",
        "סינולוקס" to "SYNULOX",
        "סטרפסילס" to "STREPSILS",
    )

    val FORM_KEYWORDS: Map<MedicationForm, List<String>> = mapOf(
        MedicationForm.VIAL to listOf("VIAL", "בקבוקון", "בקבוק"),
        MedicationForm.PEN to listOf("PEN", "KWIKPEN", "FLEXPEN", "עט"),
        MedicationForm.CARTRIDGE to listOf("CARTR", "CARTRIDGE", "מחסנית"),
        MedicationForm.TABLET to listOf("TAB", "TABS", "CAPLET", "CAPLETS", "טבליות", "קפליות"),
        MedicationForm.CAPSULE to listOf("CAP", "CAPS", "CAPSULE", "LIQUI-GELS", "כמוסות", "קפסולות"),
        MedicationForm.SYRUP to listOf("SYR", "SUS", "SUSP", "SYRUP", "סירופ", "תרחיף"),
        MedicationForm.DROPS to listOf("DROP", "DROPS", "טיפות"),
        MedicationForm.INHALER to listOf("INH", "INHALER", "SPRAY", "DISKUS", "TURBUHALER", "משאף", "תרסיס"),
        MedicationForm.CREAM to listOf("CREAM", "GEL", "OINT", "OINTMENT", "קרם", "משחה", "ג׳ל"),
        MedicationForm.SUPPOSITORY to listOf("SUPP", "SUPPOS", "פתילות"),
    )

    private val SECONDARY_QUALIFIER_WORDS = setOf(
        "LISPRO",
        "ASPART",
        "GLARGINE",
        "SODIUM",
        "CALCIUM",
        "HYDROCHLORIDE",
        "HCL",
        "FORTE",
        "EXTRA",
        "PLUS",
    )

    private val VARIANT_FLAGS = listOf(
        "FORTE",
        "EXTRA",
        "PLUS",
        "CHILD",
        "KIDS",
        "BABY",
        "MIX",
        "NIGHT",
        "DAY",
        "COLD",
        "SINUS",
        "JUNI",
        "JUNIOR",
    )

    private val HEBREW_REGEX = Regex("[\\u0590-\\u05FF]")
    private val STRENGTH_REGEX = Regex("^\\d+(?:\\.\\d+)?(?:MG|ML|MM|MCG|U|IU|G|%)?$", RegexOption.IGNORE_CASE)
    private val MM_REGEX = Regex("^(\\d+(?:\\.\\d+)?)MM$")
    private val NUM_UNIT_REGEX = Regex("^(\\d+(?:\\.\\d+)?)(MG|ML|MCG|U|IU|G|%)$")
    private val ENGLISH_WORD_REGEX = Regex("[A-Z]{4,}")
    private val GENERIC_FORM_WORD_REGEX = Regex("^(CAPS|TABS|TABLET|CAPLET|FORTE|PLUS|EXTRA|SYRUP|DROPS|CREAM|VIAL|KWIKPEN)$")
    private val NUMBER_REGEX = Regex("\\d+(?:\\.\\d+)?")

    fun containsHebrew(text: String): Boolean = HEBREW_REGEX.containsMatchIn(text)

    private fun normalizeStrengthToken(raw: String): List<String> {
        val upper = raw.uppercase().replace(Regex("\\s+"), "")
        val variants = linkedSetOf(upper)
        MM_REGEX.matchEntire(upper)?.let { m ->
            variants.add("${m.groupValues[1]}ML")
        }
        NUM_UNIT_REGEX.matchEntire(upper)?.let { m ->
            variants.add("${m.groupValues[1]} ${m.groupValues[2]}")
            variants.add(m.groupValues[1])
        }
        return variants.toList()
    }

    /**
     * Parses a strict free-text query (e.g. "Humalog lispro vial 10mm") plus optional explicit
     * form/strength inputs into clean search tokens and structured scoring qualifiers.
     */
    fun parseStrictQuery(
        rawQuery: String,
        explicitForm: MedicationForm = MedicationForm.ANY,
        explicitStrength: String = "",
    ): ParsedStrictQuery {
        val cleaned = rawQuery.trim()
        val tokens = cleaned.split(Regex("[\\s,/]+")).filter { it.isNotEmpty() }

        var detectedForm = explicitForm
        val strengthTokens = mutableListOf<String>()
        val coreTerms = mutableListOf<String>()
        val secondaryTokens = mutableListOf<String>()

        for (token in tokens) {
            val upper = token.uppercase()
            if (STRENGTH_REGEX.matches(token)) {
                strengthTokens.add(token)
                continue
            }

            var matchedForm: MedicationForm? = null
            for ((formKey, keywords) in FORM_KEYWORDS) {
                if (keywords.any { kw -> upper == kw || token == kw }) {
                    matchedForm = formKey
                    break
                }
            }
            if (matchedForm != null) {
                if (detectedForm == MedicationForm.ANY) detectedForm = matchedForm
                continue
            }

            if (upper in SECONDARY_QUALIFIER_WORDS && coreTerms.isNotEmpty()) {
                secondaryTokens.add(upper)
                continue
            }

            coreTerms.add(token)
        }

        if (explicitStrength.isNotBlank()) {
            for (part in explicitStrength.trim().split(Regex("\\s+"))) {
                if (part.isNotEmpty()) strengthTokens.add(part)
            }
        }

        val normalizedStrengths = strengthTokens.flatMap { normalizeStrengthToken(it) }.distinct()
        val primarySearchTerm = if (coreTerms.isNotEmpty()) coreTerms.joinToString(" ") else cleaned

        return ParsedStrictQuery(
            primarySearchTerm = primarySearchTerm,
            secondaryTokens = secondaryTokens,
            detectedForm = detectedForm,
            detectedStrengthTokens = normalizedStrengths,
            effectiveSpec = MedicationSpec(
                query = cleaned,
                form = detectedForm,
                strength = explicitStrength.trim().ifEmpty { strengthTokens.joinToString(" ") },
            ),
        )
    }

    /**
     * Extracts plausible English brand/drug prefix tokens from Super-Pharm's live search results
     * so Hebrew queries (like "אוגמנטין") can bridge to Maccabi's English-only catalog.
     */
    fun extractEnglishDrugTokens(superPharmResults: List<MedicationCandidate>): List<String> {
        val counts = LinkedHashMap<String, Int>()
        for (item in superPharmResults.take(12)) {
            val combined = "${item.name} ${item.subtitle ?: ""}".uppercase()
            for (match in ENGLISH_WORD_REGEX.findAll(combined)) {
                val word = match.value
                if (GENERIC_FORM_WORD_REGEX.matches(word)) continue
                counts[word] = (counts[word] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key }
    }

    /**
     * Resolves English catalog search terms for a Hebrew or mixed query.
     */
    fun resolveEnglishSearchTerms(
        primaryTerm: String,
        superPharmResults: List<MedicationCandidate> = emptyList(),
    ): List<String> {
        val terms = mutableListOf<String>()
        val trimmed = primaryTerm.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (!containsHebrew(trimmed)) {
            terms.add(trimmed)
        } else {
            val cleanHeb = trimmed.replace(Regex("[\"'״׳]"), "")
            for (part in cleanHeb.split(Regex("\\s+"))) {
                val direct = HEBREW_TO_ENGLISH_DRUGS[part]
                if (direct != null) terms.add(direct)
            }
            if (terms.isEmpty()) {
                for ((heb, eng) in HEBREW_TO_ENGLISH_DRUGS) {
                    if (cleanHeb.contains(heb) || heb.contains(cleanHeb)) {
                        terms.add(eng)
                        break
                    }
                }
            }
        }

        for (token in extractEnglishDrugTokens(superPharmResults)) {
            if (terms.none { it.equals(token, ignoreCase = true) }) {
                terms.add(token)
            }
        }

        return terms.take(3)
    }

    /**
     * Builds up to 3 upstream search queries (full raw query, parsed core term, and first core brand token)
     * so portals using contiguous-substring search (like Maccabi) never drop multi-word inputs.
     */
    fun buildUpstreamSearchTerms(rawQuery: String, parsed: ParsedStrictQuery): List<String> {
        val candidates = mutableListOf<String>()
        fun pushUnique(value: String) {
            val trimmed = value.trim()
            if (trimmed.length < 2) return
            if (candidates.none { it.equals(trimmed, ignoreCase = true) }) {
                candidates.add(trimmed)
            }
        }

        pushUnique(rawQuery)
        pushUnique(parsed.primarySearchTerm)
        val firstWord = parsed.primarySearchTerm.split(Regex("\\s+")).firstOrNull().orEmpty()
        if (firstWord.length >= 3) {
            pushUnique(firstWord)
        }

        return candidates.take(3)
    }

    /**
     * Scores how closely a pharmacy catalog candidate matches the user's strict specification
     * (form, strength/volume, and core terms).
     */
    fun scoreCandidate(candidate: MedicationCandidate, parsed: ParsedStrictQuery): CandidateScore {
        val haystack = "${candidate.name} ${candidate.subtitle ?: ""}".uppercase()
        var score = 0
        val matchedQualifiers = mutableListOf<String>()
        val mismatchedQualifiers = mutableListOf<String>()

        for (term in parsed.primarySearchTerm.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            if (haystack.contains(term.uppercase())) {
                score += 20
            }
        }

        if (parsed.detectedForm != MedicationForm.ANY) {
            val expectedKeywords = FORM_KEYWORDS[parsed.detectedForm].orEmpty()
            val hasExpectedForm = expectedKeywords.any { haystack.contains(it.uppercase()) }
            if (hasExpectedForm) {
                score += 45
                matchedQualifiers.add(HEBREW_FORM_LABELS[parsed.detectedForm].orEmpty())
            } else {
                var foundConflict: String? = null
                for ((otherForm, kws) in FORM_KEYWORDS) {
                    if (otherForm == parsed.detectedForm) continue
                    val conflicts = kws.any { kw ->
                        Regex("\\b${Regex.escape(kw.uppercase())}").containsMatchIn(haystack) ||
                            haystack.contains(kw)
                    }
                    if (conflicts) {
                        foundConflict = HEBREW_FORM_LABELS[otherForm]
                        break
                    }
                }
                if (foundConflict != null) {
                    score -= 35
                    mismatchedQualifiers.add("צורה שונה: $foundConflict")
                }
            }
        }

        if (parsed.detectedStrengthTokens.isNotEmpty()) {
            val normalizedHaystack = haystack.replace(Regex("\\s+"), "")
            val matchedStrength = parsed.detectedStrengthTokens.firstOrNull { tok ->
                haystack.contains(tok) || normalizedHaystack.contains(tok.replace(Regex("\\s+"), ""))
            }
            if (matchedStrength != null) {
                score += 30
                matchedQualifiers.add(matchedStrength)
            } else {
                score -= 10
                mismatchedQualifiers.add("מינון/נפח אחר")
            }
        }

        for (sec in parsed.secondaryTokens) {
            if (haystack.contains(sec)) {
                score += 10
                matchedQualifiers.add(sec)
            }
        }

        val rawTokens = parsed.effectiveSpec.query
            .split(Regex("[\\s,/.-]+"))
            .map { it.trim().uppercase() }
            .filter { it.length >= 3 }
        if (rawTokens.isNotEmpty() && rawTokens.all { haystack.contains(it) }) {
            score += 35
        }

        return CandidateScore(score, matchedQualifiers, mismatchedQualifiers)
    }

    private data class CandidateProfile(
        val wordTokens: Set<String>,
        val detectedForm: MedicationForm,
        val numbers: List<String>,
        val variants: Set<String>,
    )

    private fun extractCandidateProfile(cand: MedicationCandidate): CandidateProfile {
        val rawText = "${cand.name} ${cand.subtitle ?: ""}"
        val upper = rawText.uppercase()

        val rawWords = rawText
            .replace(Regex("[\"'״׳()/,.-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        val wordTokens = linkedSetOf<String>()
        for (w in rawWords) {
            val wu = w.uppercase()
            val mapped = HEBREW_TO_ENGLISH_DRUGS[w]
            if (mapped != null) {
                wordTokens.add(mapped)
            } else if (Regex("^[A-Z]{3,}$").matches(wu)) {
                wordTokens.add(wu)
            }
        }

        var detectedForm = MedicationForm.ANY
        for ((formKey, kws) in FORM_KEYWORDS) {
            if (kws.any { upper.contains(it.uppercase()) }) {
                detectedForm = formKey
                break
            }
        }

        val numbers = NUMBER_REGEX.findAll(upper).map { it.value }.distinct().toList()
        val variants = VARIANT_FLAGS.filter { upper.contains(it) }.toMutableSet()
        if (upper.contains("פורטה")) variants.add("FORTE")
        if (upper.contains("ילדים")) variants.add("CHILD")
        if (upper.contains("לילה")) variants.add("NIGHT")
        if (upper.contains("יום")) variants.add("DAY")
        if (upper.contains("צינון")) variants.add("COLD")

        return CandidateProfile(wordTokens, detectedForm, numbers, variants)
    }

    private fun pairSimilarity(sp: MedicationCandidate, mac: MedicationCandidate): Int {
        val a = extractCandidateProfile(sp)
        val b = extractCandidateProfile(mac)

        if (a.detectedForm != MedicationForm.ANY &&
            b.detectedForm != MedicationForm.ANY &&
            a.detectedForm != b.detectedForm
        ) {
            return -100
        }

        for (v in a.variants) {
            if (v !in b.variants) return -40
        }
        for (v in b.variants) {
            if (v !in a.variants) return -40
        }

        var score = 0
        var sharedWords = 0
        for (w in a.wordTokens) {
            if (w in b.wordTokens) {
                sharedWords += 1
                score += 30
            }
        }

        if (sharedWords == 0) return -50

        if (a.detectedForm != MedicationForm.ANY && a.detectedForm == b.detectedForm) {
            score += 25
        }

        val sharedNums = a.numbers.filter { it in b.numbers }
        score += sharedNums.size * 15

        if (a.numbers.isNotEmpty() && b.numbers.isNotEmpty() && sharedNums.isEmpty()) {
            return -50
        }

        return score
    }

    private data class ScoredPair(
        val sp: MedicationCandidate,
        val mac: MedicationCandidate,
        val sim: Double,
    )

    /**
     * Attempts to automatically pair matching Super-Pharm and Maccabi Pharm candidates into
     * unified single rows. Items that cannot be matched with high confidence remain separated
     * (`autoMatched = false`) so the UI surfaces the chain-name difference only when needed.
     */
    fun buildUnifiedMatches(
        superPharm: List<MedicationCandidate>,
        maccabi: List<MedicationCandidate>,
        @Suppress("UNUSED_PARAMETER") parsed: ParsedStrictQuery,
    ): List<UnifiedMedicationMatch> {
        val spPool = superPharm.take(12)
        val macPool = maccabi.take(12)
        val usedMac = hashSetOf<String>()
        val usedSp = hashSetOf<String>()
        val results = mutableListOf<UnifiedMedicationMatch>()

        val pairs = mutableListOf<ScoredPair>()
        for (sp in spPool) {
            for (mac in macPool) {
                val sim = pairSimilarity(sp, mac)
                if (sim >= 50) {
                    val bonus = max(0, (sp.matchScore ?: 0) + (mac.matchScore ?: 0)) * 0.1
                    pairs.add(ScoredPair(sp, mac, sim + bonus))
                }
            }
        }

        pairs.sortByDescending { it.sim }

        for ((sp, mac, sim) in pairs) {
            if (sp.id in usedSp || mac.id in usedMac) continue
            usedSp.add(sp.id)
            usedMac.add(mac.id)

            val displayName = when {
                sp.isPrescription || !containsHebrew(sp.name) -> sp.name
                !sp.subtitle.isNullOrBlank() -> "${sp.name} · ${sp.subtitle}"
                else -> sp.name
            }

            results.add(
                UnifiedMedicationMatch(
                    key = "pair:${sp.id}:${mac.id}",
                    displayName = displayName,
                    superPharm = sp,
                    maccabi = mac,
                    autoMatched = true,
                    confidence = sim.roundToInt(),
                ),
            )
        }

        for (sp in spPool) {
            if (sp.id in usedSp) continue
            val displayName = if (!sp.subtitle.isNullOrBlank() && containsHebrew(sp.name)) {
                "${sp.name} · ${sp.subtitle}"
            } else {
                sp.name
            }
            results.add(
                UnifiedMedicationMatch(
                    key = "sp:${sp.id}",
                    displayName = displayName,
                    superPharm = sp,
                    maccabi = null,
                    autoMatched = false,
                    confidence = sp.matchScore ?: 0,
                ),
            )
        }

        for (mac in macPool) {
            if (mac.id in usedMac) continue
            results.add(
                UnifiedMedicationMatch(
                    key = "mac:${mac.id}",
                    displayName = mac.name,
                    superPharm = null,
                    maccabi = mac,
                    autoMatched = false,
                    confidence = mac.matchScore ?: 0,
                ),
            )
        }

        results.sortWith { a, b ->
            if (a.autoMatched != b.autoMatched) {
                if (a.autoMatched) -1 else 1
            } else {
                val aScore = max(a.superPharm?.matchScore ?: 0, a.maccabi?.matchScore ?: 0) +
                    if (a.autoMatched) a.confidence else 0
                val bScore = max(b.superPharm?.matchScore ?: 0, b.maccabi?.matchScore ?: 0) +
                    if (b.autoMatched) b.confidence else 0
                bScore.compareTo(aScore)
            }
        }

        return results.take(12)
    }
}
