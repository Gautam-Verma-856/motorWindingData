package com.example.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class DuplicateMatchLevel(
    val priority: Int,
    val title: String,
    val badgeLabel: String
) {
    STRONG_DUPLICATE(
        priority = 0,
        title = "Strong Duplicate Found!",
        badgeLabel = "Strong Duplicate"
    ),
    POSSIBLE_DUPLICATE(
        priority = 1,
        title = "Possible Duplicate Found!",
        badgeLabel = "Possible Duplicate"
    ),
    SIMILAR_RECORD(
        priority = 2,
        title = "Similar Motor Record Found!",
        badgeLabel = "Similar Record"
    )
}

enum class CompanyMatchType {
    EXACT,
    SIMILAR,
    NONE
}

enum class FieldMatchStatus {
    MATCH,
    DIFFERENT,
    MISSING,
    BOTH_EMPTY
}

data class DuplicateFieldComparison(
    val label: String,
    val candidateValue: String,
    val existingValue: String,
    val status: FieldMatchStatus
)

data class DuplicateMatchResult(
    val id: String,
    val motorType: String, // "single" or "three"
    val motorTypeLabel: String,
    val companyName: String,
    val motorName: String,
    val category: String,
    val hp: String,
    val pitchTurnSummary: String,
    val swgSummary: String,
    val status: String,
    val createdAt: Long,
    val createdBy: String,
    val matchLevel: DuplicateMatchLevel,
    val companyMatchType: CompanyMatchType,
    val fieldComparisons: List<DuplicateFieldComparison>,
    val matchingFieldLabels: List<String>,
    val differingFieldLabels: List<String>,
    val matchScore: Int
)

object MotorDuplicateDetector {

    private val PUNCTUATION_REGEX = Regex("[.,\\-_/'&()\\[\\]{}:;+\"*]+")
    private val MULTI_SPACE_REGEX = Regex("[\\s\\u00A0]+")
    private val MIXED_FRACTION_REGEX = Regex("^(\\d+)\\s+(\\d+)\\s*/\\s*(\\d+)$")
    private val FRACTION_REGEX = Regex("^(\\d+(?:\\.\\d+)?)\\s*/\\s*(\\d+(?:\\.\\d+)?)$")
    private val NUMBER_TOKEN_REGEX = Regex("\\d+(?:\\.\\d+)?")
    private val SWG_LABEL_REGEX = Regex("(?<=\\d|\\s|^)(?:swg|wire|gauge|size|no\\.?|number)(?=\\s|$|[+\\-/,])|\\b(?:swg|wire|gauge|size)\\b", RegexOption.IGNORE_CASE)
    private val PITCH_TURN_LABEL_REGEX = Regex("(?<=\\d|\\s|^)(?:pitch|turns?|coil|slot|t)(?=\\s|$|[+\\-/,])|\\b(?:pitch|turns?|coil|slot)\\b", RegexOption.IGNORE_CASE)
    private val GENERIC_BRAND_WORDS = setOf(
        "motor", "motors", "pump", "pumps", "electric", "electrical", "electricals",
        "winding", "co", "company", "ltd", "limited", "pvt", "private",
        "ind", "industry", "industries", "enterprise", "enterprises", "eng", "engineering"
    )

    fun normalizeCompanyName(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace(PUNCTUATION_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun buildCompanySearchTokens(raw: String): List<String> {
        val normalized = normalizeCompanyName(raw)
        if (normalized.isEmpty()) return emptyList()
        val rawTokens = normalized.split(" ").filter { it.length >= 2 }
        val stemmed = rawTokens.mapNotNull { token ->
            val stem = stemWord(token)
            if (stem.length >= 2 && stem != token) stem else null
        }
        return (rawTokens + stemmed).distinct().take(10)
    }

    private fun stemWord(word: String): String {
        return when {
            word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
            word.length > 3 && word.endsWith("es") -> word.dropLast(2)
            word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
            else -> word
        }
    }

    fun matchCompanyName(candidateRaw: String, existingRaw: String): CompanyMatchType {
        val normA = normalizeCompanyName(candidateRaw)
        val normB = normalizeCompanyName(existingRaw)
        if (normA.isEmpty() || normB.isEmpty()) return CompanyMatchType.NONE

        if (normA == normB) return CompanyMatchType.EXACT

        val tokensA = normA.split(" ").filter { it.isNotEmpty() }
        val tokensB = normB.split(" ").filter { it.isNotEmpty() }

        // Stemmed token equality (e.g., "ABC Motor" vs "ABC Motors")
        val stemmedA = tokensA.map { stemWord(it) }
        val stemmedB = tokensB.map { stemWord(it) }
        if (stemmedA == stemmedB) return CompanyMatchType.SIMILAR

        // Compact spacing difference (e.g., "ABCMotors" vs "ABC Motors")
        val compactA = normA.replace(" ", "")
        val compactB = normB.replace(" ", "")
        if (compactA == compactB) return CompanyMatchType.SIMILAR

        // Core brand identity tokens match while generic suffixes differ (e.g., "Kirloskar" vs "Kirloskar Pumps")
        val coreA = tokensA.map { stemWord(it) }.filter { it !in GENERIC_BRAND_WORDS }
        val coreB = tokensB.map { stemWord(it) }.filter { it !in GENERIC_BRAND_WORDS }
        if (coreA.isNotEmpty() && coreA == coreB) {
            return CompanyMatchType.SIMILAR
        }

        // Edit distance for close spelling variations / typos (avoid short unrelated brand collisions)
        val minLen = min(normA.length, normB.length)
        val maxLen = max(normA.length, normB.length)
        if (minLen >= 4 && normA.first() == normB.first()) {
            val distance = levenshtein(normA, normB)
            val similarity = 1.0 - (distance.toDouble() / maxLen.toDouble())
            if (distance <= 2 && similarity >= 0.78) {
                return CompanyMatchType.SIMILAR
            }
        }

        return CompanyMatchType.NONE
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    fun parseHpValue(raw: String): Double? {
        val cleaned = raw.trim()
            .lowercase()
            .replace("h.p.", "")
            .replace("h.p", "")
            .replace("hp", "")
            .replace(",", " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        if (cleaned.isEmpty()) return null

        MIXED_FRACTION_REGEX.find(cleaned)?.let { match ->
            val whole = match.groupValues[1].toDoubleOrNull()
            val num = match.groupValues[2].toDoubleOrNull()
            val den = match.groupValues[3].toDoubleOrNull()
            if (whole != null && num != null && den != null && den != 0.0) {
                return whole + (num / den)
            }
        }

        val normalizedFrac = cleaned.replace("-", " ")
        MIXED_FRACTION_REGEX.find(normalizedFrac)?.let { match ->
            val whole = match.groupValues[1].toDoubleOrNull()
            val num = match.groupValues[2].toDoubleOrNull()
            val den = match.groupValues[3].toDoubleOrNull()
            if (whole != null && num != null && den != null && den != 0.0) {
                return whole + (num / den)
            }
        }

        FRACTION_REGEX.find(cleaned)?.let { match ->
            val num = match.groupValues[1].toDoubleOrNull()
            val den = match.groupValues[2].toDoubleOrNull()
            if (num != null && den != null && den != 0.0) {
                return num / den
            }
        }

        return NUMBER_TOKEN_REGEX.find(cleaned)?.value?.toDoubleOrNull()
    }

    fun compareHp(candidateRaw: String, existingRaw: String): FieldMatchStatus {
        val cTrim = candidateRaw.trim()
        val eTrim = existingRaw.trim()
        if (cTrim.isEmpty() && eTrim.isEmpty()) return FieldMatchStatus.BOTH_EMPTY
        if (cTrim.isEmpty() || eTrim.isEmpty()) return FieldMatchStatus.MISSING

        val cNum = parseHpValue(cTrim)
        val eNum = parseHpValue(eTrim)
        if (cNum != null && eNum != null) {
            return if (abs(cNum - eNum) <= 0.01) FieldMatchStatus.MATCH else FieldMatchStatus.DIFFERENT
        }
        val cText = cTrim.lowercase().replace(Regex("\\bh\\.?p\\.?\\b"), "").replace(MULTI_SPACE_REGEX, " ").trim()
        val eText = eTrim.lowercase().replace(Regex("\\bh\\.?p\\.?\\b"), "").replace(MULTI_SPACE_REGEX, " ").trim()
        return if (cText == eText) FieldMatchStatus.MATCH else FieldMatchStatus.DIFFERENT
    }

    private fun normalizeNumericToken(rawToken: String): String {
        val decimal = rawToken.toBigDecimalOrNull() ?: return rawToken
        return decimal.stripTrailingZeros().toPlainString()
    }

    fun normalizePitchOrTurn(raw: String): String {
        val cleaned = PITCH_TURN_LABEL_REGEX.replace(raw.trim().lowercase(), " ")
            .replace(Regex("[\\s\\u00A0,\\-+/=:]+"), "-")
            .trim('-')
            .trim()
        if (cleaned.isEmpty()) return ""
        val tokens = NUMBER_TOKEN_REGEX.findAll(cleaned).map { token ->
            normalizeNumericToken(token.value)
        }.toList()
        return if (tokens.isNotEmpty() && cleaned.none { it.isLetter() }) {
            tokens.joinToString("-")
        } else {
            cleaned
        }
    }

    fun comparePitchOrTurnField(candidateRaw: String, existingRaw: String): FieldMatchStatus {
        val normC = normalizePitchOrTurn(candidateRaw)
        val normE = normalizePitchOrTurn(existingRaw)
        if (normC.isEmpty() && normE.isEmpty()) return FieldMatchStatus.BOTH_EMPTY
        if (normC.isEmpty() || normE.isEmpty()) return FieldMatchStatus.MISSING
        return if (normC == normE) FieldMatchStatus.MATCH else FieldMatchStatus.DIFFERENT
    }

    fun normalizeSwg(raw: String): String {
        val cleaned = SWG_LABEL_REGEX.replace(raw.trim().lowercase(), " ")
            .replace(Regex("[\\s\\u00A0,\\-+/=:]+"), "+")
            .trim('+')
            .trim()
        if (cleaned.isEmpty()) return ""
        val tokens = NUMBER_TOKEN_REGEX.findAll(cleaned).map { token ->
            normalizeNumericToken(token.value)
        }.toList()
        return if (tokens.isNotEmpty() && cleaned.none { it.isLetter() }) {
            tokens.joinToString("+")
        } else {
            cleaned
        }
    }

    fun compareSwgField(candidateRaw: String, existingRaw: String): FieldMatchStatus {
        val normC = normalizeSwg(candidateRaw)
        val normE = normalizeSwg(existingRaw)
        if (normC.isEmpty() && normE.isEmpty()) return FieldMatchStatus.BOTH_EMPTY
        if (normC.isEmpty() || normE.isEmpty()) return FieldMatchStatus.MISSING
        return if (normC == normE) FieldMatchStatus.MATCH else FieldMatchStatus.DIFFERENT
    }

    private fun isSinglePhaseLegacyCategory(cat: String): Boolean {
        val trimmed = cat.trim()
        return trimmed.isEmpty() ||
            trimmed.equals(SinglePhaseCategories.OTHER, ignoreCase = true) ||
            trimmed.equals("General / Other Motors", ignoreCase = true)
    }

    private fun isThreePhaseLegacyCategory(cat: String): Boolean {
        val trimmed = cat.trim()
        return trimmed.isEmpty() ||
            trimmed.equals(ThreePhaseCategories.GENERAL_OTHER, ignoreCase = true) ||
            trimmed.equals(SinglePhaseCategories.OTHER, ignoreCase = true)
    }

    private fun compareSinglePhaseCategory(candidateCat: String, existingCat: String): FieldMatchStatus {
        if (isSinglePhaseLegacyCategory(candidateCat) && isSinglePhaseLegacyCategory(existingCat)) {
            return FieldMatchStatus.MATCH
        }
        if (candidateCat.isBlank() || existingCat.isBlank()) return FieldMatchStatus.MISSING
        if (isSinglePhaseLegacyCategory(candidateCat) || isSinglePhaseLegacyCategory(existingCat)) {
            return FieldMatchStatus.DIFFERENT
        }
        return if (SinglePhaseCategories.matchesCategory(existingCat, candidateCat)) {
            FieldMatchStatus.MATCH
        } else {
            FieldMatchStatus.DIFFERENT
        }
    }

    private fun compareThreePhaseCategory(candidateCat: String, existingCat: String): FieldMatchStatus {
        if (isThreePhaseLegacyCategory(candidateCat) && isThreePhaseLegacyCategory(existingCat)) {
            return FieldMatchStatus.MATCH
        }
        if (candidateCat.isBlank() || existingCat.isBlank()) return FieldMatchStatus.MISSING
        if (isThreePhaseLegacyCategory(candidateCat) || isThreePhaseLegacyCategory(existingCat)) {
            return FieldMatchStatus.DIFFERENT
        }
        return if (ThreePhaseCategories.matchesCategory(existingCat, candidateCat)) {
            FieldMatchStatus.MATCH
        } else {
            FieldMatchStatus.DIFFERENT
        }
    }

    private fun aggregateDimensionStatus(statuses: List<FieldMatchStatus>): FieldMatchStatus {
        if (statuses.any { it == FieldMatchStatus.DIFFERENT }) return FieldMatchStatus.DIFFERENT
        if (statuses.any { it == FieldMatchStatus.MATCH }) return FieldMatchStatus.MATCH
        if (statuses.any { it == FieldMatchStatus.MISSING }) return FieldMatchStatus.MISSING
        return FieldMatchStatus.BOTH_EMPTY
    }

    private fun combinePitchAndTurnStatuses(
        pitchStatus: FieldMatchStatus,
        turnStatus: FieldMatchStatus
    ): FieldMatchStatus {
        return when {
            pitchStatus == FieldMatchStatus.DIFFERENT || turnStatus == FieldMatchStatus.DIFFERENT ->
                FieldMatchStatus.DIFFERENT
            pitchStatus == FieldMatchStatus.MISSING ->
                FieldMatchStatus.MISSING
            pitchStatus == FieldMatchStatus.MATCH ->
                FieldMatchStatus.MATCH
            turnStatus == FieldMatchStatus.MATCH ->
                FieldMatchStatus.MATCH
            turnStatus == FieldMatchStatus.MISSING ->
                FieldMatchStatus.MISSING
            else ->
                FieldMatchStatus.BOTH_EMPTY
        }
    }

    private fun formatSinglePhasePitchTurnSummary(motor: SinglePhaseMotor): String {
        val runP = motor.runningPitch.trim()
        val runT = motor.runningTurn.trim()
        val startP = motor.startingPitch.trim()
        val startT = motor.startingTurn.trim()
        val parts = mutableListOf<String>()
        if (runP.isNotEmpty() || runT.isNotEmpty()) {
            parts.add("Run: P ${runP.ifEmpty { "-" }} / T ${runT.ifEmpty { "-" }}")
        }
        if (startP.isNotEmpty() || startT.isNotEmpty()) {
            parts.add("Start: P ${startP.ifEmpty { "-" }} / T ${startT.ifEmpty { "-" }}")
        }
        return parts.joinToString(" • ").ifEmpty { "Not specified" }
    }

    private fun formatSinglePhaseSwgSummary(motor: SinglePhaseMotor): String {
        val runS = motor.runningSwg.trim()
        val startS = motor.startingSwg.trim()
        val parts = mutableListOf<String>()
        if (runS.isNotEmpty()) parts.add("Run: $runS")
        if (startS.isNotEmpty()) parts.add("Start: $startS")
        return parts.joinToString(" / ").ifEmpty { "Not specified" }
    }

    private fun formatThreePhasePitchTurnSummary(motor: ThreePhaseMotor): String {
        val p = motor.pitch.trim()
        val t = motor.turn.trim()
        return when {
            p.isNotEmpty() && t.isNotEmpty() -> "Pitch: $p • Turn: $t"
            p.isNotEmpty() -> "Pitch: $p"
            t.isNotEmpty() -> "Turn: $t"
            else -> "Not specified"
        }
    }

    fun detectSinglePhaseDuplicates(
        candidate: SinglePhaseMotor,
        existingMotors: List<SinglePhaseMotor>,
        isAdmin: Boolean,
        currentUserId: String,
        excludeId: String = candidate.id
    ): List<DuplicateMatchResult> {
        if (candidate.companyName.isBlank()) return emptyList()

        return existingMotors
            .asSequence()
            .filter { it.id.isNotBlank() && it.id != excludeId }
            .filter { existing ->
                // Role safety: Public checks approved records + own submissions; Admin checks all
                isAdmin ||
                    existing.isExplicitlyApproved() ||
                    (currentUserId.isNotBlank() && existing.createdBy == currentUserId)
            }
            .mapNotNull { existing ->
                evaluateSinglePhasePair(candidate, existing)
            }
            .sortedWith(
                compareBy<DuplicateMatchResult> { it.matchLevel.priority }
                    .thenBy { if (it.companyMatchType == CompanyMatchType.EXACT) 0 else 1 }
                    .thenByDescending { it.matchScore }
                    .thenByDescending { it.createdAt }
            )
            .toList()
    }

    fun detectThreePhaseDuplicates(
        candidate: ThreePhaseMotor,
        existingMotors: List<ThreePhaseMotor>,
        isAdmin: Boolean,
        currentUserId: String,
        excludeId: String = candidate.id
    ): List<DuplicateMatchResult> {
        if (candidate.name.isBlank()) return emptyList()

        return existingMotors
            .asSequence()
            .filter { it.id.isNotBlank() && it.id != excludeId }
            .filter { existing ->
                isAdmin ||
                    existing.isExplicitlyApproved() ||
                    (currentUserId.isNotBlank() && existing.createdBy == currentUserId)
            }
            .mapNotNull { existing ->
                evaluateThreePhasePair(candidate, existing)
            }
            .sortedWith(
                compareBy<DuplicateMatchResult> { it.matchLevel.priority }
                    .thenBy { if (it.companyMatchType == CompanyMatchType.EXACT) 0 else 1 }
                    .thenByDescending { it.matchScore }
                    .thenByDescending { it.createdAt }
            )
            .toList()
    }

    private fun evaluateSinglePhasePair(
        candidate: SinglePhaseMotor,
        existing: SinglePhaseMotor
    ): DuplicateMatchResult? {
        // Priority 1: Company Name MUST match (exact or similar)
        val companyMatch = matchCompanyName(candidate.companyName, existing.companyName)
        if (companyMatch == CompanyMatchType.NONE) return null

        val categoryStatus = compareSinglePhaseCategory(candidate.category, existing.category)
        val hpStatus = compareHp(candidate.hp, existing.hp)

        val runPitchStatus = comparePitchOrTurnField(candidate.runningPitch, existing.runningPitch)
        val runTurnStatus = comparePitchOrTurnField(candidate.runningTurn, existing.runningTurn)
        val startPitchStatus = comparePitchOrTurnField(candidate.startingPitch, existing.startingPitch)
        val startTurnStatus = comparePitchOrTurnField(candidate.startingTurn, existing.startingTurn)
        val overallPitchStatus = aggregateDimensionStatus(listOf(runPitchStatus, startPitchStatus))
        val overallTurnStatus = aggregateDimensionStatus(listOf(runTurnStatus, startTurnStatus))
        val overallPitchTurnStatus = combinePitchAndTurnStatuses(overallPitchStatus, overallTurnStatus)

        val runSwgStatus = compareSwgField(candidate.runningSwg, existing.runningSwg)
        val startSwgStatus = compareSwgField(candidate.startingSwg, existing.startingSwg)
        val overallSwgStatus = aggregateDimensionStatus(listOf(runSwgStatus, startSwgStatus))

        val rpmStatus = compareHp(candidate.rpm, existing.rpm)

        val comparisons = buildList {
            add(
                DuplicateFieldComparison(
                    label = "Company Name",
                    candidateValue = candidate.companyName.trim(),
                    existingValue = existing.companyName.trim(),
                    status = if (companyMatch == CompanyMatchType.EXACT) FieldMatchStatus.MATCH else FieldMatchStatus.DIFFERENT
                )
            )
            if (categoryStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "Category",
                        candidateValue = candidate.category.ifBlank { "Unspecified" },
                        existingValue = existing.category.ifBlank { "Unspecified" },
                        status = categoryStatus
                    )
                )
            }
            if (hpStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "HP",
                        candidateValue = candidate.hp.ifBlank { "-" },
                        existingValue = existing.hp.ifBlank { "-" },
                        status = hpStatus
                    )
                )
            }
            if (overallPitchTurnStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "Pitch / Turn",
                        candidateValue = formatSinglePhasePitchTurnSummary(candidate),
                        existingValue = formatSinglePhasePitchTurnSummary(existing),
                        status = overallPitchTurnStatus
                    )
                )
            }
            if (overallSwgStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "SWG / Wire Size",
                        candidateValue = formatSinglePhaseSwgSummary(candidate),
                        existingValue = formatSinglePhaseSwgSummary(existing),
                        status = overallSwgStatus
                    )
                )
            }
            if (rpmStatus == FieldMatchStatus.MATCH || rpmStatus == FieldMatchStatus.DIFFERENT) {
                add(
                    DuplicateFieldComparison(
                        label = "RPM",
                        candidateValue = candidate.rpm.trim(),
                        existingValue = existing.rpm.trim(),
                        status = rpmStatus
                    )
                )
            }
        }

        val matchLevel = classifyMatchLevel(
            companyMatch = companyMatch,
            categoryStatus = categoryStatus,
            hpStatus = hpStatus,
            pitchTurnStatus = overallPitchTurnStatus,
            swgStatus = overallSwgStatus
        ) ?: return null

        val matchingLabels = comparisons.filter { it.status == FieldMatchStatus.MATCH }.map { it.label }
        val differingLabels = comparisons.filter { it.status == FieldMatchStatus.DIFFERENT }.map { it.label }
        val score = computeScore(companyMatch, categoryStatus, hpStatus, overallPitchTurnStatus, overallSwgStatus, rpmStatus)

        return DuplicateMatchResult(
            id = existing.id,
            motorType = "single",
            motorTypeLabel = "Single Phase",
            companyName = existing.companyName.trim().ifEmpty { "Unknown Company" },
            motorName = existing.companyName.trim().ifEmpty { "Single Phase Motor" },
            category = existing.category.trim().ifEmpty { SinglePhaseCategories.OTHER },
            hp = existing.hp.trim(),
            pitchTurnSummary = formatSinglePhasePitchTurnSummary(existing),
            swgSummary = formatSinglePhaseSwgSummary(existing),
            status = existing.status.trim(),
            createdAt = existing.createdAt,
            createdBy = existing.createdBy,
            matchLevel = matchLevel,
            companyMatchType = companyMatch,
            fieldComparisons = comparisons,
            matchingFieldLabels = matchingLabels,
            differingFieldLabels = differingLabels,
            matchScore = score
        )
    }

    private fun evaluateThreePhasePair(
        candidate: ThreePhaseMotor,
        existing: ThreePhaseMotor
    ): DuplicateMatchResult? {
        // Priority 1: Company / Motor Name MUST match (exact or similar)
        val companyMatch = matchCompanyName(candidate.name, existing.name)
        if (companyMatch == CompanyMatchType.NONE) return null

        val categoryStatus = compareThreePhaseCategory(candidate.category, existing.category)
        val hpStatus = compareHp(candidate.hp, existing.hp)
        val pitchStatus = comparePitchOrTurnField(candidate.pitch, existing.pitch)
        val turnStatus = comparePitchOrTurnField(candidate.turn, existing.turn)
        val overallPitchTurnStatus = combinePitchAndTurnStatuses(pitchStatus, turnStatus)
        val swgStatus = compareSwgField(candidate.swg, existing.swg)
        val rpmStatus = compareHp(candidate.rpm, existing.rpm)

        val comparisons = buildList {
            add(
                DuplicateFieldComparison(
                    label = "Company / Motor Name",
                    candidateValue = candidate.name.trim(),
                    existingValue = existing.name.trim(),
                    status = if (companyMatch == CompanyMatchType.EXACT) FieldMatchStatus.MATCH else FieldMatchStatus.DIFFERENT
                )
            )
            if (categoryStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "Category",
                        candidateValue = candidate.category.ifBlank { "Unspecified" },
                        existingValue = existing.category.ifBlank { "Unspecified" },
                        status = categoryStatus
                    )
                )
            }
            if (hpStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "HP",
                        candidateValue = candidate.hp.ifBlank { "-" },
                        existingValue = existing.hp.ifBlank { "-" },
                        status = hpStatus
                    )
                )
            }
            if (overallPitchTurnStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "Pitch / Turn",
                        candidateValue = formatThreePhasePitchTurnSummary(candidate),
                        existingValue = formatThreePhasePitchTurnSummary(existing),
                        status = overallPitchTurnStatus
                    )
                )
            }
            if (swgStatus != FieldMatchStatus.BOTH_EMPTY) {
                add(
                    DuplicateFieldComparison(
                        label = "SWG / Wire Size",
                        candidateValue = candidate.swg.trim().ifBlank { "-" },
                        existingValue = existing.swg.trim().ifBlank { "-" },
                        status = swgStatus
                    )
                )
            }
            if (rpmStatus == FieldMatchStatus.MATCH || rpmStatus == FieldMatchStatus.DIFFERENT) {
                add(
                    DuplicateFieldComparison(
                        label = "RPM",
                        candidateValue = candidate.rpm.trim(),
                        existingValue = existing.rpm.trim(),
                        status = rpmStatus
                    )
                )
            }
        }

        val matchLevel = classifyMatchLevel(
            companyMatch = companyMatch,
            categoryStatus = categoryStatus,
            hpStatus = hpStatus,
            pitchTurnStatus = overallPitchTurnStatus,
            swgStatus = swgStatus
        ) ?: return null

        val matchingLabels = comparisons.filter { it.status == FieldMatchStatus.MATCH }.map { it.label }
        val differingLabels = comparisons.filter { it.status == FieldMatchStatus.DIFFERENT }.map { it.label }
        val score = computeScore(companyMatch, categoryStatus, hpStatus, overallPitchTurnStatus, swgStatus, rpmStatus)

        return DuplicateMatchResult(
            id = existing.id,
            motorType = "three",
            motorTypeLabel = "Three Phase",
            companyName = existing.name.trim().ifEmpty { "Unknown Company" },
            motorName = existing.name.trim().ifEmpty { "Three Phase Motor" },
            category = existing.category.trim().ifEmpty { ThreePhaseCategories.GENERAL_OTHER },
            hp = existing.hp.trim(),
            pitchTurnSummary = formatThreePhasePitchTurnSummary(existing),
            swgSummary = existing.swg.trim().ifEmpty { "Not specified" },
            status = existing.status.trim(),
            createdAt = existing.createdAt,
            createdBy = existing.createdBy,
            matchLevel = matchLevel,
            companyMatchType = companyMatch,
            fieldComparisons = comparisons,
            matchingFieldLabels = matchingLabels,
            differingFieldLabels = differingLabels,
            matchScore = score
        )
    }

    private fun classifyMatchLevel(
        companyMatch: CompanyMatchType,
        categoryStatus: FieldMatchStatus,
        hpStatus: FieldMatchStatus,
        pitchTurnStatus: FieldMatchStatus,
        swgStatus: FieldMatchStatus
    ): DuplicateMatchLevel? {
        if (companyMatch == CompanyMatchType.NONE) return null
        // Never treat a motor in a different explicit motor category as a duplicate of the target category.
        // Legacy records with blank category have FieldMatchStatus.MISSING and remain comparable.
        if (categoryStatus == FieldMatchStatus.DIFFERENT) return null

        val coreStatuses = listOf(hpStatus, pitchTurnStatus, swgStatus)
        val matchedCoreCount = coreStatuses.count { it == FieldMatchStatus.MATCH }
        val differentCoreCount = coreStatuses.count { it == FieldMatchStatus.DIFFERENT }

        return when (companyMatch) {
            CompanyMatchType.NONE -> null
            CompanyMatchType.EXACT -> {
                when {
                    // Strong Duplicate: Exact company + compatible category + HP, Pitch/Turn, and SWG all match
                    hpStatus == FieldMatchStatus.MATCH &&
                        pitchTurnStatus == FieldMatchStatus.MATCH &&
                        swgStatus == FieldMatchStatus.MATCH -> DuplicateMatchLevel.STRONG_DUPLICATE

                    // Possible Duplicate: Company matches AND at least one core technical field matches
                    // (e.g. HP + SWG match while Pitch is missing or differs)
                    matchedCoreCount >= 1 -> DuplicateMatchLevel.POSSIBLE_DUPLICATE

                    // Company matches and user left all core technical specs blank (no contradicting specs)
                    differentCoreCount == 0 -> DuplicateMatchLevel.POSSIBLE_DUPLICATE

                    // Same company but HP, Pitch/Turn, AND SWG all explicitly differ -> genuinely different motor model
                    else -> null
                }
            }
            CompanyMatchType.SIMILAR -> {
                // Similar Record (NEVER classified as Strong Duplicate):
                // Company name is similar AND at least two core technical specs match
                val allThreeMatch = hpStatus == FieldMatchStatus.MATCH &&
                    pitchTurnStatus == FieldMatchStatus.MATCH &&
                    swgStatus == FieldMatchStatus.MATCH
                if (allThreeMatch || matchedCoreCount >= 2) {
                    DuplicateMatchLevel.SIMILAR_RECORD
                } else {
                    null
                }
            }
        }
    }

    private fun computeScore(
        companyMatch: CompanyMatchType,
        categoryStatus: FieldMatchStatus,
        hpStatus: FieldMatchStatus,
        pitchTurnStatus: FieldMatchStatus,
        swgStatus: FieldMatchStatus,
        rpmStatus: FieldMatchStatus
    ): Int {
        var score = if (companyMatch == CompanyMatchType.EXACT) 100 else 50
        if (hpStatus == FieldMatchStatus.MATCH) score += 30
        if (pitchTurnStatus == FieldMatchStatus.MATCH) score += 25
        if (swgStatus == FieldMatchStatus.MATCH) score += 20
        if (categoryStatus == FieldMatchStatus.MATCH) score += 10
        if (rpmStatus == FieldMatchStatus.MATCH) score += 5
        return score
    }
}
