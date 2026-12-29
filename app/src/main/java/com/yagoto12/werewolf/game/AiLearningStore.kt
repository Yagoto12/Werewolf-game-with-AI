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
            sb.append("\n【過去の対戦・観察から学んだ経験（累計${totalGames}戦: 村人${villagerWins}勝 / 人狼${werewolfWins}勝）】\n")
            lessons.take(5).forEachIndexed { idx, lesson ->
                sb.append("${idx + 1}. $lesson\n")
            }
            sb.append("これらの経験も今回の発言や投票判断に活かしてね。")
        }
        return sb.toString().trim()
    }
}

object AiLearningLogic {
    const val MAX_LESSONS = 8

    val INITIAL_TACTICS = listOf(
        "占い師は2日目の朝に占い結果が出たら、自分が占い師だと名乗り出て結果をみんなに共有するのが基本だよ。",
        "人狼は稀に「自分が占い師だ」と嘘をついて（騙り）、偽の占い結果を出すこともある。占い師が2人以上出たら発言の矛盾から本物を見抜こう。"
    )

    fun recordMatch(
        current: AiLearningSnapshot,
        winner: Winner,
        rawLesson: String?
    ): AiLearningSnapshot {
        val cleaned = cleanLesson(rawLesson)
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

    fun addOnlineLesson(
        current: AiLearningSnapshot,
        rawLesson: String?
    ): AiLearningSnapshot {
        val body = cleanLesson(rawLesson) ?: return current
        val tagged = if (body.startsWith("[オンライン観察]")) body else "[オンライン観察] $body"
        val updatedLessons = (listOf(tagged) + current.lessons.filter { it != tagged }).take(MAX_LESSONS)
        return current.copy(
            lessons = updatedLessons,
            lastReflection = tagged
        )
    }

    /**
     * Merges Host and Guest learning snapshots so both players' learned lessons and stats
     * are adopted during 2-player local games.
     */
    fun merge(host: AiLearningSnapshot, guest: AiLearningSnapshot): AiLearningSnapshot {
        val combinedLessons = mutableListOf<String>()
        val maxLen = maxOf(host.lessons.size, guest.lessons.size)
        // Interleave host and guest lessons so both players' knowledge is represented
        for (i in 0 until maxLen) {
            host.lessons.getOrNull(i)?.takeIf { it.isNotBlank() && it !in combinedLessons }?.let {
                combinedLessons.add(it)
            }
            guest.lessons.getOrNull(i)?.takeIf { it.isNotBlank() && it !in combinedLessons }?.let {
                combinedLessons.add(it)
            }
            if (combinedLessons.size >= MAX_LESSONS) break
        }
        return AiLearningSnapshot(
            totalGames = host.totalGames + guest.totalGames,
            villagerWins = host.villagerWins + guest.villagerWins,
            werewolfWins = host.werewolfWins + guest.werewolfWins,
            lessons = combinedLessons.take(MAX_LESSONS),
            lastReflection = host.lastReflection ?: guest.lastReflection
        )
    }

    private fun cleanLesson(raw: String?): String? {
        return raw
            ?.replace("\n", " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(140)
            ?.takeIf { it.isNotBlank() }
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

    fun buildFallbackOnlineObservation(sampleText: String): String {
        val hasSeer = sampleText.contains("占い") || sampleText.contains("白") || sampleText.contains("黒")
        val hasCo = sampleText.contains("CO") || sampleText.contains("カミングアウト")
        val hasVote = sampleText.contains("投票") || sampleText.contains("吊") || sampleText.contains("追放")
        return when {
            hasSeer && hasCo -> "占いCOのタイミングと白黒の伝え方を比較し、対抗COが出た時の発言のブレに注目する。"
            hasVote -> "投票先の理由を具体的に聞き、曖昧に同調する人や話題をそらす人を優先的に調べる。"
            else -> "序盤から短い質問を投げ合って反応の差を見ると、人狼の焦りや村人の素直な推理が見えやすい。"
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

    fun loadMyPlayerName(): String {
        return prefs.getString(KEY_MY_NAME, null)?.trim()?.take(12)?.takeIf { it.isNotEmpty() } ?: "あなた"
    }

    fun saveMyPlayerName(name: String) {
        val cleaned = name.trim().take(12).ifEmpty { "あなた" }
        prefs.edit().putString(KEY_MY_NAME, cleaned).apply()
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
        private const val KEY_MY_NAME = "my_player_name"
        private const val KEY_MODEL_VARIANT = "selected_model_variant"
    }
}
