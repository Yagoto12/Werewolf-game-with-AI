package com.yagoto12.werewolf.game

import kotlin.random.Random

enum class Role(val displayName: String, val description: String) {
    WEREWOLF(
        displayName = "人狼",
        description = "村人に紛れ込み、夜に村人陣営を襲撃します。人狼が村人陣営と同数以上になれば勝利です。"
    ),
    SEER(
        displayName = "占い師",
        description = "夜に1人を占い、その人が人狼かどうかを知ることができます。2日目の朝に結果を共有すると効果的です。"
    ),
    PSYCHIC(
        displayName = "霊能者",
        description = "前日に投票で追放された人が人狼か人間かを知ることができます。状況に応じてCOし、占い師の真偽を見抜きます。"
    ),
    HUNTER(
        displayName = "狩人",
        description = "夜に自分以外の1人を人狼の襲撃から守ることができます。序盤は正体を隠して重要役職を守り抜きましょう。"
    ),
    MADMAN(
        displayName = "狂人",
        description = "人間扱い（占い結果は白）ですが人狼陣営です。役職騙りやミスリードで村を混乱させ、人狼の勝利を導きましょう。"
    ),
    VILLAGER(
        displayName = "村人",
        description = "議論と投票で人狼を見つけ出し、全員追放すれば村人陣営の勝利です。"
    );

    /** True for roles that win with the werewolf side (including Madman). */
    val isWerewolfTeam: Boolean
        get() = this == WEREWOLF || this == MADMAN

    /** True only for actual werewolves (parity count, Seer/Psychic black result, attack immunity). */
    val countsAsWerewolf: Boolean
        get() = this == WEREWOLF
}

enum class GameHostMode(val label: String, val description: String) {
    PARENT_DEVICE(
        label = "親機",
        description = "親機（あなた）が進行役になり、議論開始や投票への切り替えを操作します。"
    ),
    FIRST_AI(
        label = "AIの1人目",
        description = "1人目のAIが司会進行役になり、自動で議論を回して投票へ進めます。"
    )
}

enum class MultiplayerMode {
    SOLO,
    HOST,
    GUEST
}

enum class ConnectionTransportMode(val label: String, val description: String) {
    WIFI_LAN(
        label = "Wi-Fi",
        description = "同じWi-Fiやテザリング環境で接続します（NFCタッチ / IP入力・最大4人）"
    ),
    NEARBY_CONNECTIONS(
        label = "Nearby",
        description = "Google Nearby Connectionsでルーター不要・簡単に近くの人と接続します（最大4人）"
    )
}

data class GameConfig(
    val totalPlayers: Int = 5,
    val werewolfCount: Int = 1,
    val seerCount: Int = 1,
    val psychicCount: Int = 0,
    val hunterCount: Int = 0,
    val madmanCount: Int = 0,
    val hostMode: GameHostMode = GameHostMode.PARENT_DEVICE
) {
    val safeTotalPlayers: Int get() = totalPlayers.coerceIn(5, 10)
    val maxWerewolfCount: Int get() = if (safeTotalPlayers >= 8) 3 else 2
    val safeWerewolfCount: Int get() = werewolfCount.coerceIn(1, maxWerewolfCount)
    val safeSeerCount: Int get() = seerCount.coerceIn(0, 1)
    val safePsychicCount: Int get() = psychicCount.coerceIn(0, 1)
    val safeHunterCount: Int get() = hunterCount.coerceIn(0, 1)
    val safeMadmanCount: Int get() = madmanCount.coerceIn(0, 1)
    val villagerCount: Int
        get() = (
            safeTotalPlayers -
                safeWerewolfCount -
                safeSeerCount -
                safePsychicCount -
                safeHunterCount -
                safeMadmanCount
            ).coerceAtLeast(1)

    fun roleSummary(): String {
        val parts = mutableListOf<String>()
        parts.add("人狼 ${safeWerewolfCount}人")
        if (safeMadmanCount > 0) parts.add("狂人 ${safeMadmanCount}人")
        if (safeSeerCount > 0) parts.add("占い師 ${safeSeerCount}人")
        if (safePsychicCount > 0) parts.add("霊能者 ${safePsychicCount}人")
        if (safeHunterCount > 0) parts.add("狩人 ${safeHunterCount}人")
        parts.add("村人 ${villagerCount}人")
        return parts.joinToString(" / ")
    }
}

enum class GamePhase {
    START,
    ONLINE_OBSERVER,
    ROLE_REVEAL,
    DAY_DISCUSSION,
    DAY_VOTE,
    NIGHT_ACTION,
    GAME_OVER
}

enum class NightSubPhase {
    NONE,
    HUMAN_SEER,
    HUMAN_HUNTER,
    HUMAN_WEREWOLF,
    WAITING_PARTNER,
    AI_PROCESSING
}

enum class Winner(val title: String, val subtitle: String) {
    VILLAGERS(
        title = "村人陣営の勝利！",
        subtitle = "人狼をすべて追放し、村に平和が戻りました。"
    ),
    WEREWOLF(
        title = "人狼陣営の勝利！",
        subtitle = "村は人狼に支配されてしまいました。"
    )
}

enum class PsychicCoReason {
    NONE,
    COUNTER_CO,
    AVOIDANCE_CO,
    RESULT_REPORT,
    EARLY_PROACTIVE_CO
}

data class AiThinkingProfile(
    val thinkingStyle: String,
    val speechHabits: String,
    val votingTendency: String,
    val temperature: Double
) {
    companion object {
        val DEFAULT = AiThinkingProfile(
            thinkingStyle = "周りの発言を聞いて冷静に考える。",
            speechHabits = "〜だよ、〜かな",
            votingTendency = "一番怪しいと思った人に投票する。",
            temperature = 0.85
        )
    }
}

data class Player(
    val id: String,
    val name: String,
    val isHuman: Boolean,
    val personality: String,
    val role: Role = Role.VILLAGER,
    val isAlive: Boolean = true,
    val avatarColorIndex: Int = 0,
    val thinkingProfile: AiThinkingProfile = AiThinkingProfile.DEFAULT
)

data class SeerResult(
    val day: Int,
    val targetId: String,
    val targetName: String,
    val isWerewolf: Boolean
) {
    fun formatShort(): String {
        val label = if (isWerewolf) "人狼" else "人間"
        return "${day}日目夜: $targetName → 【$label】"
    }
}

data class PsychicResult(
    val day: Int,
    val targetId: String,
    val targetName: String,
    val isWerewolf: Boolean
) {
    fun formatShort(): String {
        val label = if (isWerewolf) "人狼" else "人間"
        return "${day}日目追放: $targetName → 【$label】"
    }
}

data class GuardResult(
    val day: Int,
    val targetId: String,
    val targetName: String,
    val isGj: Boolean
) {
    fun formatShort(): String {
        val label = if (isGj) "護衛成功(GJ!)" else "襲撃なし"
        return "${day}日目夜: $targetName → 【$label】"
    }
}

data class SpeechPacing(
    val delayMs: Long,
    val isQuickInterjection: Boolean
)

enum class LogEntryType {
    SYSTEM,
    SPEECH,
    VOTE,
    ELIMINATION,
    SEER_RESULT,
    PSYCHIC_RESULT,
    GUARD_RESULT
}

data class GameLogEntry(
    val id: Long,
    val type: LogEntryType,
    val speakerName: String? = null,
    val speakerId: String? = null,
    val text: String,
    val isStreaming: Boolean = false
)

object WerewolfRoster {
    const val HOST_PLAYER_ID = "human"
    const val GUEST_PLAYER_ID = "guest"
    val GUEST_PLAYER_IDS = listOf("guest", "guest_2", "guest_3")
    const val MAX_HUMAN_PLAYERS = 4
    const val FIRST_AI_ID = "ai_1"

    val AI_TEMPLATES = listOf(
        Player(
            id = "ai_1",
            name = "アリス",
            isHuman = false,
            personality = "論理派の分析家。矛盾点や辻褄が合わない部分を鋭く見抜く。",
            avatarColorIndex = 1,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "「誰が誰を庇ったか」「さっき言ったことと矛盾していないか」という論理と事実だけで推理する。感情的な同調は絶対にしない。",
                speechHabits = "「ちょっと矛盾してない？」「冷静に考えるとさ」「〜ってことだよね？」",
                votingTendency = "発言の根拠が曖昧な人や、論点をずらした人に投票する。",
                temperature = 0.70
            )
        ),
        Player(
            id = "ai_2",
            name = "ボブ",
            isHuman = false,
            personality = "ノリと直感の熱血ムードメーカー。勢いで場を動かす。",
            avatarColorIndex = 2,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "細かい理屈より「なんか焦って見える」「急に静かになった」みたいな直感と空気感で人狼を嗅ぎ分ける。",
                speechHabits = "「まじかよ！」「いや絶対〜っしょ！」「なんか怪しくね？」",
                votingTendency = "直感で一番ピンときた怪しい人に迷わず投票する。",
                temperature = 0.96
            )
        ),
        Player(
            id = "ai_3",
            name = "チャーリー",
            isHuman = false,
            personality = "裏を読む慎重な観察者。少数派の意見や視線の動きを気にする。",
            avatarColorIndex = 3,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "多数派の意見をあえて疑い、「なぜみんなその人を吊りたがるのか」「人狼が誘導してないか」と一歩引いて裏を読む。",
                speechHabits = "「んー、ちょっと待って」「逆にさ、」「よく見てみると〜な気がするんだよね」",
                votingTendency = "大勢に便乗して安全な位置にいようとする人に投票する。",
                temperature = 0.78
            )
        ),
        Player(
            id = "ai_4",
            name = "デイジー",
            isHuman = false,
            personality = "共感から核心を突く心理派。優しい質問でボロを出させる。",
            avatarColorIndex = 4,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "相手の気持ちに共感するふりをしつつ、「なんでそう思ったの？」と理由を深掘りして、人狼の作り話のボロを引き出す。",
                speechHabits = "「そっかー、でもさ」「ねぇ、どうしてそう思ったの？」「〜かなって思うんだけど」",
                votingTendency = "質問したときに苦しい言い訳や曖昧な返事をした人に投票する。",
                temperature = 0.86
            )
        ),
        Player(
            id = "ai_5",
            name = "エレン",
            isHuman = false,
            personality = "攻めの主導権タイプ。仮説を投げて反応を試す。",
            avatarColorIndex = 5,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "待っていても人狼は見つからないと考え、あえて強めの仮説や揺さぶりをかけて相手の反応（慌てるか冷静か）をテストする。",
                speechHabits = "「はっきりさせようよ！」「もし〜が人狼だとしたらさ」「よし、聞いてみよ！」",
                votingTendency = "揺さぶりをかけたときに一番過剰反応または逃避した人に投票する。",
                temperature = 0.92
            )
        ),
        Player(
            id = "ai_6",
            name = "フランク",
            isHuman = false,
            personality = "徹底懐疑のツッコミ役。無難な発言を許さない。",
            avatarColorIndex = 6,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "最初は全員を人狼候補として疑う。「村人っぽい無難なことしか言わない人」ほど人狼が潜伏しやすいと警戒する。",
                speechHabits = "「いや、それおかしくない？」「証拠あるの？」「誤魔化さないでよ」",
                votingTendency = "当たり障りのない意見ばかりでリスクを取らない人に投票する。",
                temperature = 0.80
            )
        ),
        Player(
            id = "ai_7",
            name = "グレース",
            isHuman = false,
            personality = "盤面全体を整理するまとめ役。残り人数と陣営バランスを見る。",
            avatarColorIndex = 7,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "「残り何人で、人狼は何人いるか」「占い結果の整合性は取れているか」など、盤面全体の勝ち筋から逆算して判断する。",
                speechHabits = "「ちょっと整理するとさ」「今の盤面だと〜」「みんなで考えてみよっか」",
                votingTendency = "盤面計算上、最も人狼である確率が高いラインの人に投票する。",
                temperature = 0.72
            )
        ),
        Player(
            id = "ai_8",
            name = "ヘンリー",
            isHuman = false,
            personality = "口数は少なめだが一撃が重い職人気質。投票行動の変化を見逃さない。",
            avatarColorIndex = 8,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "言葉よりも「誰が誰に投票したか」「急に意見を変えたのは誰か」という行動の一貫性を重視して推理する。",
                speechHabits = "「さっきと意見変わったよね」「俺が気になるのは〜」「シンプルにそこじゃない？」",
                votingTendency = "議論中と言動がズレた人や、投票先をコロコロ変える人に投票する。",
                temperature = 0.75
            )
        ),
        Player(
            id = "ai_9",
            name = "アイリス",
            isHuman = false,
            personality = "勢いと記憶力で場のラインを繋ぐ情報通。誰が誰を庇ったかをすぐ覚える。",
            avatarColorIndex = 9,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "過去の発言と人間関係のライン（「AがBを庇った」「Cだけ話題を変えた」）を記憶し、セットで人外を探す。",
                speechHabits = "「あれ、さっき庇ってなかった？」「ライン見えてきたかも！」「今の反応ちょっと引っかかったな」",
                votingTendency = "偽っぽく見える相手と不自然にラインが繋がっている人に投票する。",
                temperature = 0.88
            )
        )
    )

    val DEFAULT_AI_NAMES: List<String> = AI_TEMPLATES.map { it.name }

    /**
     * Ensures that when an AI Seer does their Day 2+ morning Coming Out, the speech
     * unmistakably declares "占い師" and shares the latest inspection result.
     */
    fun ensureSeerCoSpeech(rawSpeech: String, latestResult: SeerResult?): String {
        val trimmed = rawSpeech.trim()
        if (latestResult == null) return trimmed

        val mentionsSeer = trimmed.contains("占い師") || trimmed.contains("占いCO") || trimmed.contains("占った")
        val mentionsTarget = trimmed.contains(latestResult.targetName)
        val resultWord = if (latestResult.isWerewolf) "人狼" else "人間"
        val mentionsResult = trimmed.contains(resultWord) ||
            (latestResult.isWerewolf && trimmed.contains("黒")) ||
            (!latestResult.isWerewolf && trimmed.contains("白"))

        if (mentionsSeer && mentionsTarget && mentionsResult) {
            return trimmed
        }

        val guaranteedPrefix = "【占い師CO】実は私が占い師だよ！昨夜${latestResult.targetName}を占ったら【$resultWord】だった！"
        return if (trimmed.isEmpty()) {
            guaranteedPrefix
        } else {
            "$guaranteedPrefix $trimmed"
        }
    }

    /**
     * Decides whether an AI Psychic should CO right now based on jinrodou.com/psychic/:
     * - Already claimed + fresh execution result -> report immediately
     * - Counter Psychic CO appeared -> immediate counter-CO
     * - Accused as werewolf/black -> immediate avoidance CO
     * - Day 2+ with fresh result and no counter -> early proactive CO (or slight delay when Hunter exists)
     */
    fun shouldPsychicCoNow(
        day: Int,
        alreadyClaimed: Boolean,
        lastReportedDay: Int,
        latestResult: PsychicResult?,
        hasCounterPsychicClaim: Boolean,
        isTargetedByBlackOrHeavySuspicion: Boolean,
        hasHunterInGame: Boolean,
        hasSeerBlackClaimOnAnyone: Boolean,
        daySpeechCount: Int
    ): PsychicCoReason {
        if (alreadyClaimed) {
            return if (latestResult != null && lastReportedDay < latestResult.day) {
                PsychicCoReason.RESULT_REPORT
            } else {
                PsychicCoReason.NONE
            }
        }
        if (hasCounterPsychicClaim) {
            return PsychicCoReason.COUNTER_CO
        }
        if (isTargetedByBlackOrHeavySuspicion) {
            return PsychicCoReason.AVOIDANCE_CO
        }
        if (day >= 2 && latestResult != null) {
            // If no Hunter exists, hiding risks silent death and takeover -> CO proactively.
            // If Hunter exists and a Seer gave a black claim, wait 1 turn or CO to request protection.
            if (!hasHunterInGame || !hasSeerBlackClaimOnAnyone || daySpeechCount >= 2) {
                return PsychicCoReason.EARLY_PROACTIVE_CO
            }
        }
        return PsychicCoReason.NONE
    }

    /**
     * Ensures that when an AI Psychic does a CO or result report, the speech
     * unmistakably declares "霊能" (on initial CO) and shares the executed player's result if available.
     */
    fun ensurePsychicCoSpeech(
        rawSpeech: String,
        latestResult: PsychicResult?,
        alreadyClaimed: Boolean
    ): String {
        val trimmed = rawSpeech.trim()
        if (latestResult == null) {
            if (alreadyClaimed || trimmed.contains("霊能") || trimmed.contains("霊媒")) {
                return trimmed
            }
            val prefix = "【霊能CO】私が本物の霊能者だよ！"
            return if (trimmed.isEmpty()) prefix else "$prefix $trimmed"
        }

        val mentionsPsychic = alreadyClaimed ||
            trimmed.contains("霊能") || trimmed.contains("霊媒")
        val mentionsTarget = trimmed.contains(latestResult.targetName)
        val resultWord = if (latestResult.isWerewolf) "人狼" else "人間"
        val mentionsResult = trimmed.contains(resultWord) ||
            (latestResult.isWerewolf && trimmed.contains("黒")) ||
            (!latestResult.isWerewolf && trimmed.contains("白"))

        if (mentionsPsychic && mentionsTarget && mentionsResult) {
            return trimmed
        }

        val guaranteedPrefix = if (alreadyClaimed) {
            "【霊能結果】昨日追放された${latestResult.targetName}は【$resultWord】だったよ！"
        } else {
            "【霊能CO】私が霊能者だよ！昨日追放された${latestResult.targetName}は【$resultWord】だったよ！"
        }
        return if (trimmed.isEmpty()) {
            guaranteedPrefix
        } else {
            "$guaranteedPrefix $trimmed"
        }
    }

    private val INTERJECTION_KEYWORDS = listOf(
        "占い師", "占った", "霊能", "霊能者", "霊能CO", "狩人", "護衛", "GJ", "狂人", "PP",
        "人狼", "怪しい", "嘘", "うそ", "違う", "いや", "まじ", "マジ", "黒", "白", "CO", "？", "?"
    )

    fun resolveAiNames(customNames: List<String>): List<String> {
        return DEFAULT_AI_NAMES.mapIndexed { index, defaultName ->
            customNames.getOrNull(index)
                ?.trim()
                ?.take(12)
                ?.takeIf { it.isNotEmpty() }
                ?: defaultName
        }
    }

    fun previewAiNames(
        totalPlayers: Int,
        customNames: List<String> = DEFAULT_AI_NAMES,
        includeGuest: Boolean = false,
        guestCount: Int = if (includeGuest) 1 else 0
    ): List<String> {
        val humanCount = (1 + guestCount.coerceIn(0, MAX_HUMAN_PLAYERS - 1))
        val aiCount = (totalPlayers.coerceIn(5, 10) - humanCount).coerceIn(1, AI_TEMPLATES.size)
        return resolveAiNames(customNames).take(aiCount)
    }

    fun deduplicateHumanName(rawName: String, existingNames: Set<String>, fallback: String = "ゲスト"): String {
        val base = rawName.trim().take(12).ifEmpty { fallback }
        if (base !in existingNames) return base
        var suffix = 2
        while (suffix <= 20) {
            val suffixText = suffix.toString()
            val candidate = base.take(12 - suffixText.length) + suffixText
            if (candidate !in existingNames) return candidate
            suffix++
        }
        return base
    }

    fun createPlayers(
        config: GameConfig = GameConfig(),
        customAiNames: List<String> = DEFAULT_AI_NAMES,
        random: Random = Random.Default,
        includeGuest: Boolean = false,
        hostName: String = "あなた",
        guestName: String = "ゲスト",
        guestPlayers: List<Pair<String, String>> = emptyList()
    ): List<Player> {
        val resolvedGuests = when {
            guestPlayers.isNotEmpty() -> guestPlayers.take(MAX_HUMAN_PLAYERS - 1)
            includeGuest -> listOf(GUEST_PLAYER_ID to guestName)
            else -> emptyList()
        }
        val total = config.safeTotalPlayers
        val humanCount = 1 + resolvedGuests.size
        val aiCount = (total - humanCount).coerceIn(1, AI_TEMPLATES.size)
        val resolvedNames = resolveAiNames(customAiNames)

        val usedHumanNames = mutableSetOf<String>()
        val resolvedHostName = deduplicateHumanName(hostName, usedHumanNames, fallback = "親機")
        usedHumanNames.add(resolvedHostName)

        val hostPlayer = Player(
            id = HOST_PLAYER_ID,
            name = resolvedHostName,
            isHuman = true,
            personality = "プレイヤー",
            avatarColorIndex = 0
        )
        val guestAvatarColors = listOf(2, 4, 6)
        val guestList = resolvedGuests.mapIndexed { idx, (guestId, rawGuestName) ->
            val uniqueName = deduplicateHumanName(rawGuestName, usedHumanNames, fallback = "子機${idx + 1}")
            usedHumanNames.add(uniqueName)
            Player(
                id = guestId,
                name = uniqueName,
                isHuman = true,
                personality = "プレイヤー（子機${idx + 1}）",
                avatarColorIndex = guestAvatarColors.getOrElse(idx) { 2 }
            )
        }
        val humans = listOf(hostPlayer) + guestList

        val ais = AI_TEMPLATES.take(aiCount).mapIndexed { index, template ->
            template.copy(name = resolvedNames[index])
        }
        val basePlayers = humans + ais

        val indices = basePlayers.indices.shuffled(random)
        var cursor = 0
        val werewolfIndices = indices.subList(cursor, (cursor + config.safeWerewolfCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeWerewolfCount).coerceAtMost(indices.size)
        val seerIndices = indices.subList(cursor, (cursor + config.safeSeerCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeSeerCount).coerceAtMost(indices.size)
        val psychicIndices = indices.subList(cursor, (cursor + config.safePsychicCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safePsychicCount).coerceAtMost(indices.size)
        val hunterIndices = indices.subList(cursor, (cursor + config.safeHunterCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeHunterCount).coerceAtMost(indices.size)
        val madmanIndices = indices.subList(cursor, (cursor + config.safeMadmanCount).coerceAtMost(indices.size)).toSet()

        return basePlayers.mapIndexed { index, player ->
            val role = when (index) {
                in werewolfIndices -> Role.WEREWOLF
                in seerIndices -> Role.SEER
                in psychicIndices -> Role.PSYCHIC
                in hunterIndices -> Role.HUNTER
                in madmanIndices -> Role.MADMAN
                else -> Role.VILLAGER
            }
            player.copy(role = role, isAlive = true)
        }
    }

    fun createPlayersWithRandomWerewolf(random: Random = Random.Default): List<Player> {
        return createPlayers(
            config = GameConfig(totalPlayers = 5, werewolfCount = 1, seerCount = 0),
            customAiNames = DEFAULT_AI_NAMES,
            random = random
        )
    }

    fun checkWinner(players: List<Player>): Winner? {
        val aliveWerewolves = players.count { it.isAlive && it.role.countsAsWerewolf }
        // Madman counts as human/village side for parity checks (jinrodou.com/madman/).
        val aliveNonWerewolves = players.count { it.isAlive && !it.role.countsAsWerewolf }
        return when {
            aliveWerewolves == 0 -> Winner.VILLAGERS
            aliveWerewolves >= aliveNonWerewolves -> Winner.WEREWOLF
            else -> null
        }
    }

    fun pickNextSpeaker(
        aliveAis: List<Player>,
        lastSpeakerId: String?,
        recentText: String?,
        random: Random = Random.Default
    ): Player? {
        if (aliveAis.isEmpty()) return null
        if (aliveAis.size == 1) return aliveAis.first()

        val candidates = aliveAis.filter { it.id != lastSpeakerId }.ifEmpty { aliveAis }

        if (!recentText.isNullOrBlank()) {
            val mentioned = candidates.filter { recentText.contains(it.name) }
            if (mentioned.isNotEmpty() && random.nextFloat() < 0.85f) {
                return mentioned.random(random)
            }
        }
        return candidates.random(random)
    }

    fun computeNextSpeechPacing(
        recentText: String?,
        nextSpeaker: Player,
        random: Random = Random.Default
    ): SpeechPacing {
        val text = recentText.orEmpty()
        val isMentioned = text.isNotBlank() && text.contains(nextSpeaker.name)
        val hasTrigger = text.isNotBlank() && INTERJECTION_KEYWORDS.any { text.contains(it) }
        val wantsQuickInterjection = when {
            isMentioned -> random.nextFloat() < 0.80f
            hasTrigger -> random.nextFloat() < 0.45f
            else -> random.nextFloat() < 0.15f
        }

        return if (wantsQuickInterjection) {
            SpeechPacing(
                delayMs = random.nextLong(300L, 801L),
                isQuickInterjection = true
            )
        } else {
            SpeechPacing(
                delayMs = random.nextLong(1000L, 3001L),
                isQuickInterjection = false
            )
        }
    }
}

/**
 * Replaces pronoun-like human player names (e.g. "あなた") with neutral Japanese names inside
 * LLM prompts so Gemma treats the human player as an equal suspect rather than the assistant/user
 * pronoun boundary, and maps aliases seamlessly back to display names in outputs.
 */
class PromptAliasMapper private constructor(
    private val idToPromptName: Map<String, String>,
    private val aliasToRealName: List<Pair<String, String>>,
    private val realToAlias: List<Pair<String, String>>
) {
    fun promptNameOf(player: Player): String {
        return idToPromptName[player.id] ?: player.name
    }

    fun toPromptLogText(rawText: String, players: List<Player>): String {
        if (realToAlias.isEmpty()) return rawText
        var result = rawText
        for ((real, alias) in realToAlias) {
            if (real.isNotEmpty() && players.any { it.name == real }) {
                result = result.replace(real, alias)
            }
        }
        return result
    }

    fun toDisplayText(rawLlmText: String): String {
        if (aliasToRealName.isEmpty()) return rawLlmText
        var result = rawLlmText
        for ((alias, real) in aliasToRealName) {
            result = result.replace(alias, real)
        }
        return result
    }

    fun toDisplayTextStreaming(rawLlmText: String): String {
        val converted = toDisplayText(rawLlmText)
        if (aliasToRealName.isEmpty() || converted.isEmpty()) return converted
        val maxHoldback = aliasToRealName.maxOf { it.first.length - 1 }.coerceAtLeast(0)
        val checkLen = minOf(maxHoldback, converted.length)
        for (len in checkLen downTo 1) {
            val suffix = converted.takeLast(len)
            if (aliasToRealName.any { (alias, _) -> alias.length > len && alias.startsWith(suffix) }) {
                return converted.dropLast(len)
            }
        }
        return converted
    }

    fun matchCandidate(reply: String, candidates: List<Player>): Player? {
        if (reply.isBlank() || candidates.isEmpty()) return null
        val trimmed = reply.trim()
        val exactMatch = candidates.firstOrNull { candidate ->
            val pName = promptNameOf(candidate)
            trimmed == pName || trimmed == candidate.name
        }
        if (exactMatch != null) return exactMatch

        val tokens = candidates.flatMap { candidate ->
            val pName = promptNameOf(candidate)
            if (pName != candidate.name) {
                listOf(pName to candidate, candidate.name to candidate)
            } else {
                listOf(candidate.name to candidate)
            }
        }.sortedByDescending { it.first.length }

        return tokens.firstOrNull { (name, _) ->
            name.isNotEmpty() && reply.contains(name)
        }?.second
    }

    companion object {
        private val PRONOUN_LIKE_NAMES = setOf(
            "あなた", "アナタ", "自分", "私", "わたし", "僕", "ぼく", "俺", "おれ",
            "プレイヤー", "ユーザー", "主"
        )
        private val ALIAS_POOL = listOf(
            "ユウト", "ソウタ", "ハルキ", "レン", "ミナト", "リク", "カイト", "ユイ"
        )

        fun create(players: List<Player>): PromptAliasMapper {
            val usedNames = players.map { it.name.trim() }.toMutableSet()
            val idToPrompt = mutableMapOf<String, String>()
            val aliasToReal = mutableListOf<Pair<String, String>>()
            val realToAlias = mutableListOf<Pair<String, String>>()

            for (player in players) {
                val trimmed = player.name.trim()
                if (trimmed in PRONOUN_LIKE_NAMES) {
                    val alias = ALIAS_POOL.firstOrNull { it !in usedNames } ?: "ケンタ"
                    usedNames.add(alias)
                    idToPrompt[player.id] = alias
                    aliasToReal.add(alias to player.name)
                    realToAlias.add(player.name to alias)
                } else {
                    idToPrompt[player.id] = player.name
                }
            }

            return PromptAliasMapper(
                idToPromptName = idToPrompt,
                aliasToRealName = aliasToReal.sortedByDescending { it.first.length },
                realToAlias = realToAlias.sortedByDescending { it.first.length }
            )
        }
    }
}
