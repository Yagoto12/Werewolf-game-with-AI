package com.yagoto12.werewolf.game

import android.content.Context
import com.yagoto12.werewolf.llm.GemmaModelVariant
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
        val sb = StringBuilder()
        sb.append("【人狼の基本セオリー（最初から知っていること）】\n")
        AiLearningLogic.INITIAL_TACTICS.forEachIndexed { idx, rule ->
            sb.append("${idx + 1}. $rule\n")
        }
        if (totalGames > 0 || lessons.isNotEmpty()) {
            sb.append("\n【過去の対戦から学んだ経験（累計${totalGames}戦: 村人${villagerWins}勝 / 人狼${werewolfWins}勝）】\n")
            lessons.take(4).forEachIndexed { idx, lesson ->
                sb.append("${idx + 1}. $lesson\n")
            }
            sb.append("これらの経験も今回の発言や投票判断に活かしてね。")
        }
        return sb.toString().trim()
    }
}

object AiLearningLogic {
    const val MAX_LESSONS = 6

    val INITIAL_TACTICS = listOf(
        "占い師は2日目の朝に占い結果が出たら、自分が占い師だと名乗り出て結果をみんなに共有するのが基本だよ。",
        "人狼は稀に「自分が占い師だ」と嘘をついて（騙り）、偽の占い結果を出すこともある。占い師が2人以上出たら発言の矛盾から本物を見抜こう。"
    )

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
                    "${totalDays}日間で人狼（$wolfText）を追放して村人勝利。2日目朝の占い結果共有と発言の矛盾チェックが効いた。"
                } else {
                    "${totalDays}日間で人狼（$wolfText）を追放して村人勝利。積極的なツッコミと投票先の確認が効いた。"
                }
            }
            Winner.WEREWOLF -> {
                "人狼（$wolfText）が${totalDays}日目で逃げ切り勝利。村人は早めの情報整理、人狼は冷静な疑い分散や稀な占い師騙りが強い。"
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

    fun loadCpuNames(): List<String> {
        val raw = prefs.getString(KEY_CPU_NAMES, null) ?: return WerewolfRoster.DEFAULT_AI_NAMES
        return try {
            val arr = JSONArray(raw)
            val list = MutableList(WerewolfRoster.DEFAULT_AI_NAMES.size) { idx ->
                arr.optString(idx, WerewolfRoster.DEFAULT_AI_NAMES[idx])
            }
            WerewolfRoster.resolveAiNames(list)
        } catch (_: Exception) {
            WerewolfRoster.DEFAULT_AI_NAMES
        }
    }

    fun saveCpuNames(names: List<String>) {
        val resolved = WerewolfRoster.resolveAiNames(names)
        val arr = JSONArray()
        resolved.forEach { arr.put(it) }
        prefs.edit().putString(KEY_CPU_NAMES, arr.toString()).apply()
    }

    fun loadSelectedModel(): GemmaModelVariant {
        return GemmaModelVariant.fromId(prefs.getString(KEY_MODEL_VARIANT, null))
    }

    fun saveSelectedModel(variant: GemmaModelVariant) {
        prefs.edit().putString(KEY_MODEL_VARIANT, variant.id).apply()
    }

    companion object {
        private const val PREFS_NAME = "werewolf_ai_learning"
        private const val KEY_SNAPSHOT = "snapshot_json"
        private const val KEY_CPU_NAMES = "cpu_names_json"
        private const val KEY_MODEL_VARIANT = "selected_model_variant"
    }
}
