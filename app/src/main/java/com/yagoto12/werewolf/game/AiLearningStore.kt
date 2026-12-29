package com.yagoto12.werewolf.game

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AiLearningSnapshot(
    val totalGames: Int = 0,
    val villagerWins: Int = 0,
    val werewolfWins: Int = 0,
    val lessons: List<String> = emptyList(),
    val lastReflection: String? = null
) {
    fun buildPromptSection(): String {
        if (totalGames == 0 && lessons.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("【過去の対戦から学んだ経験（累計${totalGames}戦: 村人${villagerWins}勝 / 人狼${werewolfWins}勝）】\n")
        if (lessons.isNotEmpty()) {
            lessons.take(4).forEachIndexed { idx, lesson ->
                sb.append("${idx + 1}. $lesson\n")
            }
        }
        sb.append("これらの教訓を今回の発言や投票判断に活かしてください。")
        return sb.toString().trim()
    }
}

object AiLearningLogic {
    const val MAX_LESSONS = 6

    fun recordMatch(
        current: AiLearningSnapshot,
        winner: Winner,
        rawLesson: String?
    ): AiLearningSnapshot {
        val cleaned = rawLesson
            ?.replace("\n", " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(140)
            ?.takeIf { it.isNotBlank() }

        val updatedLessons = if (cleaned != null) {
            (listOf(cleaned) + current.lessons.filter { it != cleaned }).take(MAX_LESSONS)
        } else {
            current.lessons
        }

        return current.copy(
            totalGames = current.totalGames + 1,
            villagerWins = current.villagerWins + if (winner == Winner.VILLAGERS) 1 else 0,
            werewolfWins = current.werewolfWins + if (winner == Winner.WEREWOLF) 1 else 0,
            lessons = updatedLessons,
            lastReflection = cleaned ?: current.lastReflection
        )
    }

    fun buildFallbackLesson(
        winner: Winner,
        config: GameConfig,
        totalDays: Int,
        werewolfNames: List<String>
    ): String {
        val wolfText = werewolfNames.joinToString("・")
        return when (winner) {
            Winner.VILLAGERS -> {
                if (config.safeSeerCount > 0) {
                    "${totalDays}日間で人狼（$wolfText）を追放し村人勝利。占い師の情報共有と発言の矛盾チェックが有効。"
                } else {
                    "${totalDays}日間で人狼（$wolfText）を追放し村人勝利。積極的な質問と投票先の整合性確認が有効。"
                }
            }
            Winner.WEREWOLF -> {
                "人狼（$wolfText）が${totalDays}日目で逃げ切り勝利。村人は早い段階で議論を深め、人狼は冷静に疑いを分散する戦術が有効。"
            }
        }
    }

    fun toJsonString(snapshot: AiLearningSnapshot): String {
        val obj = JSONObject()
        obj.put("totalGames", snapshot.totalGames)
        obj.put("villagerWins", snapshot.villagerWins)
        obj.put("werewolfWins", snapshot.werewolfWins)
        obj.put("lastReflection", snapshot.lastReflection ?: "")
        val arr = JSONArray()
        snapshot.lessons.forEach { arr.put(it) }
        obj.put("lessons", arr)
        return obj.toString()
    }

    fun fromJsonString(json: String?): AiLearningSnapshot {
        if (json.isNullOrBlank()) return AiLearningSnapshot()
        return try {
            val obj = JSONObject(json)
            val arr = obj.optJSONArray("lessons") ?: JSONArray()
            val lessons = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) lessons.add(item)
            }
            val last = obj.optString("lastReflection").takeIf { it.isNotBlank() }
            AiLearningSnapshot(
                totalGames = obj.optInt("totalGames", 0),
                villagerWins = obj.optInt("villagerWins", 0),
                werewolfWins = obj.optInt("werewolfWins", 0),
                lessons = lessons,
                lastReflection = last
            )
        } catch (_: Exception) {
            AiLearningSnapshot()
        }
    }
}

class AiLearningStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AiLearningSnapshot {
        return AiLearningLogic.fromJsonString(prefs.getString(KEY_SNAPSHOT, null))
    }

    fun save(snapshot: AiLearningSnapshot) {
        prefs.edit().putString(KEY_SNAPSHOT, AiLearningLogic.toJsonString(snapshot)).apply()
    }

    fun clear(): AiLearningSnapshot {
        prefs.edit().remove(KEY_SNAPSHOT).apply()
        return AiLearningSnapshot()
    }

    companion object {
        private const val PREFS_NAME = "werewolf_ai_learning"
        private const val KEY_SNAPSHOT = "snapshot_json"
    }
}
