package com.yagoto12.werewolf.game

data class LoopDetectionResult(
    val isLooping: Boolean,
    val cleanText: String,
    val reason: String? = null
)

/**
 * Deterministic detector for intra-turn chanting/looping and cross-turn parroting.
 */
object RepetitionDetector {

    private val STRIP_REGEX = Regex("[\\s。！？!?、,.・…「」『』()（）【】\\[\\]〜~ー\\-]+")
    private val SENTENCE_SPLIT_CHARS = setOf('。', '！', '？', '!', '?', '\n')

    fun normalizeForSimilarity(text: String): String {
        return text.replace(STRIP_REGEX, "").lowercase()
    }

    fun bigramJaccard(a: String, b: String): Double {
        val na = normalizeForSimilarity(a)
        val nb = normalizeForSimilarity(b)
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        if (na == nb) return 1.0
        if (na.length < 2 || nb.length < 2) return 0.0

        val bigramsA = buildSet {
            for (i in 0 until na.length - 1) add(na.substring(i, i + 2))
        }
        val bigramsB = buildSet {
            for (i in 0 until nb.length - 1) add(nb.substring(i, i + 2))
        }
        val intersection = bigramsA.count { it in bigramsB }
        val union = bigramsA.size + bigramsB.size - intersection
        return if (union <= 0) 0.0 else intersection.toDouble() / union.toDouble()
    }

    fun detectIntraTurnLoop(text: String, maxChars: Int = 220): LoopDetectionResult {
        if (text.isBlank()) return LoopDetectionResult(false, text)

        // Rule A: repeated sentence (exact normalized match or high bigram similarity)
        val seenSentences = mutableListOf<String>()
        var segStart = 0
        var i = 0
        while (i < text.length) {
            if (text[i] in SENTENCE_SPLIT_CHARS) {
                var end = i + 1
                while (end < text.length && text[end] in SENTENCE_SPLIT_CHARS) end++
                val sentence = text.substring(segStart, end)
                val norm = normalizeForSimilarity(sentence)
                if (norm.length >= 4) {
                    val isDup = seenSentences.any { prev ->
                        prev == norm || bigramJaccard(prev, norm) >= 0.80
                    }
                    if (isDup) {
                        val before = text.substring(0, segStart).trim()
                        return LoopDetectionResult(true, before, "repeated_sentence")
                    }
                    seenSentences.add(norm)
                }
                segStart = end
                i = end
            } else {
                i++
            }
        }
        // Also check trailing unfinished sentence if long enough
        if (segStart < text.length) {
            val tail = text.substring(segStart)
            val normTail = normalizeForSimilarity(tail)
            if (normTail.length >= 6) {
                val isDup = seenSentences.any { prev ->
                    prev == normTail || bigramJaccard(prev, normTail) >= 0.80
                }
                if (isDup) {
                    val before = text.substring(0, segStart).trim()
                    return LoopDetectionResult(true, before, "repeated_sentence")
                }
            }
        }

        // Rule B1: trailing consecutive phrase loop without punctuation
        val maxUnit = minOf(28, text.length / 2)
        for (len in 3..maxUnit) {
            val unit = text.takeLast(len)
            if (unit.isBlank()) continue
            var repeats = 1
            var pos = text.length - len
            while (pos - len >= 0 && text.substring(pos - len, pos) == unit) {
                repeats++
                pos -= len
            }
            if ((len >= 8 && repeats >= 2) || (len in 3..7 && repeats >= 3)) {
                val trimmed = text.substring(0, pos + len).trim()
                return LoopDetectionResult(true, trimmed, "trailing_ngram_loop")
            }
        }

        // Rule B2: non-adjacent 3x repeat of any phrase of length 8..18
        val maxPhrase = minOf(18, text.length / 3)
        if (maxPhrase >= 8) {
            for (len in maxPhrase downTo 8) {
                val seenPositions = mutableMapOf<String, MutableList<Int>>()
                var idx = 0
                while (idx + len <= text.length) {
                    val sub = text.substring(idx, idx + len)
                    if (sub.isNotBlank() && normalizeForSimilarity(sub).length >= 6) {
                        val positions = seenPositions.getOrPut(sub) { mutableListOf() }
                        if (positions.isEmpty() || idx - positions.last() >= len) {
                            positions.add(idx)
                            if (positions.size >= 3) {
                                val cutAt = positions[1]
                                val trimmed = text.substring(0, cutAt).trim()
                                return LoopDetectionResult(true, trimmed, "ngram_3x_loop")
                            }
                        }
                    }
                    idx++
                }
            }
        }

        // Rule C: runaway length
        if (text.length > maxChars) {
            val prefix = text.take(maxChars)
            val lastStop = prefix.indexOfLast { it == '。' || it == '！' || it == '？' || it == '!' || it == '?' }
            val trimmed = if (lastStop >= 20) {
                prefix.substring(0, lastStop + 1).trim()
            } else {
                prefix.trim()
            }
            return LoopDetectionResult(true, trimmed, "max_length")
        }

        return LoopDetectionResult(false, text)
    }

    fun isCrossTurnRepetition(
        candidate: String,
        recentOwnSpeeches: List<String>,
        recentVillageSpeeches: List<String>
    ): Boolean {
        val normCandidate = normalizeForSimilarity(candidate)
        if (normCandidate.length < 4) return false

        for (own in recentOwnSpeeches) {
            val normOwn = normalizeForSimilarity(own)
            if (normOwn.isEmpty()) continue
            if (normCandidate == normOwn) return true
            if (bigramJaccard(normCandidate, normOwn) >= 0.72) return true
            val shorterLen = minOf(normCandidate.length, normOwn.length)
            if (shorterLen >= 8 && (normCandidate.contains(normOwn) || normOwn.contains(normCandidate))) {
                return true
            }
        }

        for (other in recentVillageSpeeches) {
            val normOther = normalizeForSimilarity(other)
            if (normOther.isEmpty()) continue
            if (normCandidate == normOther) return true
            if (bigramJaccard(normCandidate, normOther) >= 0.80) return true
        }

        return false
    }

    private val OFF_TOPIC_PHILOSOPHY_PATTERNS = listOf(
        Regex("空気(とは|って|の正体|の本質|の意味|そのもの|が何|とは何|ってなに|って何)"),
        Regex("「空気」.{0,8}(とは|って|何|なに|意味|本質|正体|定義)"),
        Regex("何(とは|って|なのか|であるか|を意味する|が本質).{0,6}(何|なに|本質|定義|正体|意味)"),
        Regex("(そもそも|結局|突き詰めると).{0,10}(空気|「何」|何なのか|存在とは|本質とは|意味とは)"),
        Regex("「何」.{0,8}(とは|って|意味|本質|正体|定義|問う)"),
        Regex("(哲学|概念|本質|定義).{0,10}(空気|「何」|問う|突き詰め)"),
        Regex("空気.{0,6}空気.{0,6}空気")
    )

    /**
     * Detects when on-device Gemma spirals into abstract philosophical tangents about
     * "空気" (atmosphere) or "何" (what) instead of discussing the Werewolf game.
     */
    fun detectOffTopicPhilosophy(text: String): LoopDetectionResult {
        if (text.isBlank()) return LoopDetectionResult(false, text)
        val normalized = text.replace(Regex("\\s+"), "")

        val matchedPattern = OFF_TOPIC_PHILOSOPHY_PATTERNS.any { it.containsMatchIn(normalized) }
        val airCount = Regex("空気").findAll(normalized).count()
        val whatCount = Regex("(「何」|何とは|何って|何なのか|なにって|なにかって)").findAll(normalized).count()
        val isExcessive = airCount >= 3 || whatCount >= 2

        if (!matchedPattern && !isExcessive) {
            return LoopDetectionResult(false, text)
        }

        // Try keeping only sentences before the first philosophical detour
        val sentences = text.split(Regex("(?<=[。！？!?\\n])"))
        val kept = mutableListOf<String>()
        for (sentence in sentences) {
            val sn = sentence.replace(Regex("\\s+"), "")
            val bad = OFF_TOPIC_PHILOSOPHY_PATTERNS.any { it.containsMatchIn(sn) } ||
                Regex("空気").findAll(sn).count() >= 2 ||
                Regex("(「何」|何とは|何って|何なのか)").containsMatchIn(sn)
            if (bad) break
            if (sentence.isNotBlank()) kept.add(sentence.trim())
        }
        return LoopDetectionResult(
            isLooping = true,
            cleanText = kept.joinToString(" ").trim(),
            reason = "off_topic_philosophy"
        )
    }

    /**
     * Enforces concise AI chat responses (at most [maxSentences] sentences and [maxChars] chars)
     * so on-device Gemma models never ramble.
     */
    fun clampConciseSpeech(
        text: String,
        maxSentences: Int = 2,
        maxChars: Int = 85
    ): String {
        val collapsed = text.replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        if (collapsed.isEmpty()) return ""
        if (collapsed.length <= maxChars) {
            val parts = collapsed.split(Regex("(?<=[。！？!?])")).filter { it.isNotBlank() }
            if (parts.size <= maxSentences) return collapsed
            return parts.take(maxSentences).joinToString("").trim()
        }

        val parts = collapsed.split(Regex("(?<=[。！？!?])")).filter { it.isNotBlank() }
        val sb = StringBuilder()
        var count = 0
        for (part in parts) {
            val trimmedPart = part.trim()
            if (trimmedPart.isEmpty()) continue
            if (count == 0 && trimmedPart.length > maxChars) {
                return trimmedPart.take((maxChars - 1).coerceAtLeast(1)).trimEnd() + "…"
            }
            if (sb.length + trimmedPart.length > maxChars || count >= maxSentences) {
                break
            }
            sb.append(trimmedPart)
            count++
        }
        val result = sb.toString().trim()
        return if (result.isNotEmpty()) {
            result
        } else {
            collapsed.take((maxChars - 1).coerceAtLeast(1)).trimEnd() + "…"
        }
    }
}
