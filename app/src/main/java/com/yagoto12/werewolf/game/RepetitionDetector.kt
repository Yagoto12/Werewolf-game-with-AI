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
}
