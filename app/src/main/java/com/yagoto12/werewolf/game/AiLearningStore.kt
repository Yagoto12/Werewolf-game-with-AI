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
    val toneStyles: List<String> = emptyList(),
    val lastReflection: String? = null,
    val lastToneStyle: String? = null
) {
    fun buildPromptSection(role: Role? = null, config: GameConfig? = null): String {
        val sb = StringBuilder()
        sb.append(WerewolfKnowledgeDataset.buildPromptKnowledge(role, config))
        if (totalGames > 0 || lessons.isNotEmpty()) {
            sb.append("\n\n【過去の対戦・観察から学んだ戦術（累計${totalGames}戦: 村人${villagerWins}勝 / 人狼${werewolfWins}勝）】\n")
            lessons.take(5).forEachIndexed { idx, lesson ->
                sb.append("${idx + 1}. $lesson\n")
            }
            sb.append("これらの戦術を今回の発言や投票判断に活かしてね。")
        }
        if (toneStyles.isNotEmpty()) {
            sb.append("\n\n【過去の対戦・観察から学んだ口調・言い回しのヒント】\n")
            toneStyles.take(3).forEachIndexed { idx, tone ->
                sb.append("${idx + 1}. $tone\n")
            }
            sb.append("自分の性格や口癖を保ちつつ、自然な言い回しの雰囲気も取り入れてね。")
        }
        return sb.toString().trim()
    }
}

object AiLearningLogic {
    const val MAX_LESSONS = 8
    const val MAX_TONES = 6

    data class ExtractedLearning(
        val tactic: String?,
        val tone: String?
    )

    val INITIAL_TACTICS = WerewolfKnowledgeDataset.NOVICE_RULES +
        WerewolfKnowledgeDataset.FORTUNE_TELLER_RULES +
        WerewolfKnowledgeDataset.PSYCHIC_RULES +
        WerewolfKnowledgeDataset.HUNTER_RULES +
        WerewolfKnowledgeDataset.MADMAN_RULES +
        WerewolfKnowledgeDataset.BAKER_RULES +
        WerewolfKnowledgeDataset.LOVER_RULES +
        WerewolfKnowledgeDataset.WEREWOLF_RULES

    private val SPIRIT_SECTION_HEADERS = listOf(
        "霊界チャット", "【霊界】", "=== 霊界", "墓場ログ", "観戦チャット", "霊界ログ", "死者チャット"
    )
    private val LIVING_SECTION_HEADERS = listOf(
        "1日目", "2日目", "3日目", "4日目", "5日目", "昼の議論", "生存者", "【投票】", "=== 投票"
    )
    private val SPIRIT_MARKERS = listOf(
        "霊界", "墓場", "墓下", "霊話", "観戦チャット", "観戦者",
        "[霊]", "(霊)", "【霊】", "死者", "亡霊", "幽霊", "天国"
    )
    private val SYSTEM_SPEAKERS = setOf("GM", "鯖", "システム", "進行", "system", "gm")
    private val GAME_KEYWORDS = listOf(
        "人狼", "狼", "村人", "村", "占い", "霊能", "霊媒", "CO", "co", "黒", "白",
        "○", "●", "◯", "吊", "投票", "怪し", "疑", "噛", "襲撃", "ライン", "グレー",
        "真", "偽", "潜伏", "対抗", "ローラー", "ロラ", "確定", "視点", "矛盾", "護衛",
        "狩人", "騎士", "GJ", "gj", "狂人", "PP", "pp", "パワープレイ",
        "パン屋", "パン", "恋人", "後追い", "相方",
        "役職", "追放", "議論", "推理", "盤面", "進行", "騙り", "偽物", "本物"
    )
    private val SMALL_TALK_WORDS = listOf(
        "よろしく", "よろ", "お疲れ", "おつ", "乙", "ありがとう", "あり", "おはよう", "おは",
        "こんにちは", "こんばんは", "はじめまして", "またね", "おやすみ", "ばいばい",
        "ノシ", "ﾉｼ", "草", "笑", "ww", "ｗｗ", "はい", "了解", "りょ", "おけ", "OK", "ok",
        "なるほど", "確かに", "うん", "おお", "へー", "ふーん", "すごい", "眠い", "暇",
        "飯", "風呂", "待機", "入室", "退室", "参加しました", "部屋", "おじゃま",
        "どんまい", "ドンマイ", "ナイス", "gg", "GG"
    )
    private val SPEAKER_COLON_REGEX = Regex("^([^:：\\n]{1,18})[:：]\\s*(.+)$")
    private val SPEAKER_BRACKET_REGEX = Regex("^【([^】\\n]{1,18})】\\s*(.+)$")
    private val NORMALIZE_BODY_REGEX = Regex("[\\s。！？!?、,.・…「」『』()（）【】\\[\\]〜~ー\\-]+")

    fun filterTextForLearning(
        rawText: String,
        deadPlayerNames: Set<String> = emptySet()
    ): String {
        val normalizedDead = deadPlayerNames.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val kept = mutableListOf<String>()
        var inSpiritSection = false

        for (rawLine in rawText.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (SPIRIT_SECTION_HEADERS.any { line.contains(it) }) {
                inSpiritSection = true
                continue
            }
            if (inSpiritSection && LIVING_SECTION_HEADERS.any { line.contains(it) }) {
                inSpiritSection = false
            }
            if (inSpiritSection) continue
            if (SPIRIT_MARKERS.any { line.contains(it) }) continue

            var speaker: String? = null
            var body = line
            val colonMatch = SPEAKER_COLON_REGEX.find(line)
            val bracketMatch = if (colonMatch == null) SPEAKER_BRACKET_REGEX.find(line) else null
            if (colonMatch != null) {
                speaker = colonMatch.groupValues[1].trim()
                body = colonMatch.groupValues[2].trim()
            } else if (bracketMatch != null) {
                val tag = bracketMatch.groupValues[1].trim()
                if (!tag.contains("投票") && !tag.contains("追放") && !tag.contains("結果")) {
                    speaker = tag
                    body = bracketMatch.groupValues[2].trim()
                }
            }

            if (speaker != null) {
                if (speaker in normalizedDead) continue
                if (SYSTEM_SPEAKERS.any { speaker.equals(it, ignoreCase = true) }) continue
            }

            val hasGameKeyword = GAME_KEYWORDS.any { body.contains(it) }
            if (!hasGameKeyword) {
                val compactBody = body.replace(NORMALIZE_BODY_REGEX, "")
                if (compactBody.length <= 5) continue
                if (SMALL_TALK_WORDS.any { body.contains(it) }) continue
            }

            kept.add(line)
        }

        return kept.joinToString("\n")
    }

    fun filterGameLogsForLearning(
        logs: List<GameLogEntry>,
        players: List<Player>
    ): String {
        val playerNames = players.map { it.name }.sortedByDescending { it.length }
        val deadNames = mutableSetOf<String>()
        val kept = mutableListOf<String>()

        for (entry in logs) {
            when (entry.type) {
                LogEntryType.SEER_RESULT,
                LogEntryType.PSYCHIC_RESULT,
                LogEntryType.GUARD_RESULT,
                LogEntryType.BAKER_NOTICE,
                LogEntryType.SYSTEM -> Unit

                LogEntryType.VOTE -> {
                    kept.add(entry.text.replace("\n", " "))
                }

                LogEntryType.ELIMINATION -> {
                    kept.add(entry.text)
                    val matched = playerNames.firstOrNull { entry.text.contains(it) }
                    if (matched != null) deadNames.add(matched)
                }

                LogEntryType.SPEECH -> {
                    val speaker = entry.speakerName?.trim().orEmpty()
                    if (speaker.isNotEmpty() && speaker in deadNames) continue
                    val line = if (speaker.isNotEmpty()) "$speaker: ${entry.text}" else entry.text
                    val filtered = filterTextForLearning(line, deadNames)
                    if (filtered.isNotBlank()) kept.add(filtered)
                }
            }
        }
        return kept.joinToString("\n")
    }

    fun parseTacticAndTone(rawOutput: String): ExtractedLearning {
        var tactic: String? = null
        var tone: String? = null
        val tacticPrefixes = listOf("戦術:", "戦術：", "教訓:", "教訓：")
        val tonePrefixes = listOf("口調:", "口調：", "話し方:", "話し方：")

        val lines = rawOutput.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val tacticMatch = tacticPrefixes.firstOrNull { line.startsWith(it) }
            val toneMatch = tonePrefixes.firstOrNull { line.startsWith(it) }
            when {
                tacticMatch != null -> {
                    tactic = cleanLesson(line.removePrefix(tacticMatch))
                }
                toneMatch != null -> {
                    tone = cleanTone(line.removePrefix(toneMatch))
                }
            }
        }
        if (tactic == null && tone == null && lines.isNotEmpty()) {
            tactic = cleanLesson(lines.first())
        }
        return ExtractedLearning(tactic = tactic, tone = tone)
    }

    fun recordMatch(
        current: AiLearningSnapshot,
        winner: Winner,
        rawLesson: String?,
        rawTone: String? = null
    ): AiLearningSnapshot {
        val cleanedLesson = cleanLesson(rawLesson)
        val cleanedTone = cleanTone(rawTone)
        val updatedLessons = if (cleanedLesson != null) {
            (listOf(cleanedLesson) + current.lessons.filter { it != cleanedLesson }).take(MAX_LESSONS)
        } else {
            current.lessons
        }
        val updatedTones = if (cleanedTone != null) {
            (listOf(cleanedTone) + current.toneStyles.filter { it != cleanedTone }).take(MAX_TONES)
        } else {
            current.toneStyles
        }

        return current.copy(
            totalGames = current.totalGames + 1,
            villagerWins = current.villagerWins + if (winner == Winner.VILLAGERS) 1 else 0,
            werewolfWins = current.werewolfWins + if (winner == Winner.WEREWOLF) 1 else 0,
            lessons = updatedLessons,
            toneStyles = updatedTones,
            lastReflection = cleanedLesson ?: current.lastReflection,
            lastToneStyle = cleanedTone ?: current.lastToneStyle
        )
    }

    fun addOnlineLesson(
        current: AiLearningSnapshot,
        rawLesson: String?,
        rawTone: String? = null
    ): AiLearningSnapshot {
        val lessonBody = cleanLesson(rawLesson)
        val toneBody = cleanTone(rawTone)
        if (lessonBody == null && toneBody == null) return current

        val taggedLesson = lessonBody?.let {
            if (it.startsWith("[オンライン観察]")) it else "[オンライン観察] $it"
        }
        val taggedTone = toneBody?.let {
            if (it.startsWith("[オンライン観察]")) it else "[オンライン観察] $it"
        }
        val updatedLessons = if (taggedLesson != null) {
            (listOf(taggedLesson) + current.lessons.filter { it != taggedLesson }).take(MAX_LESSONS)
        } else {
            current.lessons
        }
        val updatedTones = if (taggedTone != null) {
            (listOf(taggedTone) + current.toneStyles.filter { it != taggedTone }).take(MAX_TONES)
        } else {
            current.toneStyles
        }
        return current.copy(
            lessons = updatedLessons,
            toneStyles = updatedTones,
            lastReflection = taggedLesson ?: current.lastReflection,
            lastToneStyle = taggedTone ?: current.lastToneStyle
        )
    }

    /**
     * Merges Host and Guest learning snapshots so both players' learned lessons, tone styles,
     * and stats are adopted during 2-player local games.
     */
    fun merge(host: AiLearningSnapshot, guest: AiLearningSnapshot): AiLearningSnapshot {
        val combinedLessons = mutableListOf<String>()
        val maxLessonLen = maxOf(host.lessons.size, guest.lessons.size)
        for (i in 0 until maxLessonLen) {
            host.lessons.getOrNull(i)?.takeIf { it.isNotBlank() && it !in combinedLessons }?.let {
                combinedLessons.add(it)
            }
            guest.lessons.getOrNull(i)?.takeIf { it.isNotBlank() && it !in combinedLessons }?.let {
                combinedLessons.add(it)
            }
            if (combinedLessons.size >= MAX_LESSONS) break
        }

        val combinedTones = mutableListOf<String>()
        val maxToneLen = maxOf(host.toneStyles.size, guest.toneStyles.size)
        for (i in 0 until maxToneLen) {
            host.toneStyles.getOrNull(i)?.takeIf { it.isNotBlank() && it !in combinedTones }?.let {
                combinedTones.add(it)
            }
            guest.toneStyles.getOrNull(i)?.takeIf { it.isNotBlank() && it !in combinedTones }?.let {
                combinedTones.add(it)
            }
            if (combinedTones.size >= MAX_TONES) break
        }

        return AiLearningSnapshot(
            totalGames = host.totalGames + guest.totalGames,
            villagerWins = host.villagerWins + guest.villagerWins,
            werewolfWins = host.werewolfWins + guest.werewolfWins,
            lessons = combinedLessons.take(MAX_LESSONS),
            toneStyles = combinedTones.take(MAX_TONES),
            lastReflection = host.lastReflection ?: guest.lastReflection,
            lastToneStyle = host.lastToneStyle ?: guest.lastToneStyle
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

    private fun cleanTone(raw: String?): String? {
        return raw
            ?.replace("\n", " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(100)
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
                when {
                    config.safeSeerCount > 0 && config.safePsychicCount > 0 ->
                        "${totalDays}日間で人狼（$wolfText）を追放して村人勝利。占い・霊能のライン確認と矛盾チェックが効いた。"
                    config.safeSeerCount > 0 ->
                        "${totalDays}日間で人狼（$wolfText）を追放して村人勝利。2日目朝の占い結果共有と発言の矛盾チェックが効いた。"
                    else ->
                        "${totalDays}日間で人狼（$wolfText）を追放して村人勝利。積極的なツッコミと投票先の確認が効いた。"
                }
            }
            Winner.WEREWOLF -> {
                "人狼（$wolfText）が${totalDays}日目で逃げ切り勝利。村人は残り吊り回数とライン整理、人狼は視点漏れの防止が強い。"
            }
            Winner.FOX -> {
                "妖狐が${totalDays}日目まで潜伏し続けて単独勝利。12C聴狂では狭いグレーに潜む妖狐の呪殺と潜伏位置の精査が重要。"
            }
            Winner.LOVERS -> {
                "恋人陣営が${totalDays}日目まで2人とも生き残って逆転勝利！露骨に庇わず自然に盤面を誘導した動きが効いた。"
            }
        }
    }

    fun buildFallbackOnlineObservation(sampleText: String): String {
        val hasSeer = sampleText.contains("占い") || sampleText.contains("白") || sampleText.contains("黒")
        val hasPsychic = sampleText.contains("霊能") || sampleText.contains("霊媒")
        val hasCo = sampleText.contains("CO") || sampleText.contains("カミングアウト")
        val hasVote = sampleText.contains("投票") || sampleText.contains("吊") || sampleText.contains("追放")
        return when {
            hasPsychic && hasSeer -> "占い結果と霊能結果の整合性を照らし合わせ、偽確定のラインから優先的に詰めていく。"
            hasSeer && hasCo -> "占いCOのタイミングと白黒の伝え方を比較し、対抗COが出た時の発言のブレに注目する。"
            hasVote -> "投票先の理由を具体的に聞き、曖昧に同調する人や話題をそらす人を優先的に調べる。"
            else -> "序盤から短い質問を投げ合って反応の差を見ると、人狼の焦りや村人の素直な推理が見えやすい。"
        }
    }

    fun buildFallbackToneStyle(filteredText: String): String {
        return when {
            filteredText.contains("？") || filteredText.contains("?") ->
                "「それどういう意味？」「なんでそう思ったの？」のように短く問い返すタメ口。"
            filteredText.contains("CO") || filteredText.contains("黒") || filteredText.contains("白") ->
                "「ここは白確として見よう」「ライン繋がってない？」と簡潔に結論を言い切る口調。"
            else ->
                "テンポよく1〜2文でツッコミを入れ、自分の理由を率直に添えるカジュアルな口調。"
        }
    }

    fun toJsonString(snapshot: AiLearningSnapshot): String {
        val obj = JSONObject()
        obj.put("totalGames", snapshot.totalGames)
        obj.put("villagerWins", snapshot.villagerWins)
        obj.put("werewolfWins", snapshot.werewolfWins)
        obj.put("lastReflection", snapshot.lastReflection ?: "")
        obj.put("lastToneStyle", snapshot.lastToneStyle ?: "")
        val lessonArr = JSONArray()
        snapshot.lessons.forEach { lessonArr.put(it) }
        obj.put("lessons", lessonArr)
        val toneArr = JSONArray()
        snapshot.toneStyles.forEach { toneArr.put(it) }
        obj.put("toneStyles", toneArr)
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
            val toneArr = obj.optJSONArray("toneStyles") ?: JSONArray()
            val tones = mutableListOf<String>()
            for (i in 0 until toneArr.length()) {
                val item = toneArr.optString(i).trim()
                if (item.isNotEmpty()) tones.add(item)
            }
            val last = obj.optString("lastReflection").takeIf { it.isNotBlank() }
            val lastTone = obj.optString("lastToneStyle").takeIf { it.isNotBlank() }
            AiLearningSnapshot(
                totalGames = obj.optInt("totalGames", 0),
                villagerWins = obj.optInt("villagerWins", 0),
                werewolfWins = obj.optInt("werewolfWins", 0),
                lessons = lessons,
                toneStyles = tones,
                lastReflection = last,
                lastToneStyle = lastTone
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

    fun loadGuestGemma31bEnabled(): Boolean {
        return prefs.getBoolean(KEY_GUEST_G3_1B_ENABLED, true)
    }

    fun saveGuestGemma31bEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GUEST_G3_1B_ENABLED, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "werewolf_ai_learning"
        private const val KEY_SNAPSHOT = "snapshot_json"
        private const val KEY_CPU_NAMES = "cpu_names_json"
        private const val KEY_MY_NAME = "my_player_name"
        private const val KEY_MODEL_VARIANT = "selected_model_variant"
        private const val KEY_GUEST_G3_1B_ENABLED = "guest_g3_1b_enabled"
    }
}
