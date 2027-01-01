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
    BAKER(
        displayName = "パン屋",
        description = "生存している限り毎朝焼きたてのパンを村に届けます。パンが届かなくなったらパン屋が脱落した合図です。"
    ),
    MADMAN(
        displayName = "狂人",
        description = "人間扱い（占い結果は白）ですが人狼陣営です。必ず占い師か霊能者を騙って村を混乱させ、人狼の勝利を導きましょう。"
    ),
    LISTENING_MADMAN(
        displayName = "聴狂人",
        description = "人狼の夜の密談を聴くことができる狂人（人間扱い・人狼陣営）。人狼の名前は見えないため、人狼の指示を聴いて占い師や霊能者を騙り連携します。"
    ),
    FREEMASON(
        displayName = "共有者",
        description = "2人で互いが村人陣営と分かっている確白の役職です。初日FOで進行役を担い、村の議論を導きます。"
    ),
    FOX(
        displayName = "妖狐",
        description = "第3陣営です。人狼に襲撃されても死にませんが、占い師に占われると呪殺されます。決着時に生き残っていれば妖狐陣営の単独勝利です。"
    ),
    LOVER(
        displayName = "恋人",
        description = "第3陣営です。2人で結ばれており、片方が脱落すると後を追って死亡します。夜に2人で相談でき、決着時に生き残っていれば単独勝利です。"
    ),
    VILLAGER(
        displayName = "村人",
        description = "議論と投票で人狼を見つけ出し、全員追放すれば村人陣営の勝利です。"
    );

    /** True for roles that win with the werewolf side (including Madman and Listening Madman). */
    val isWerewolfTeam: Boolean
        get() = this == WEREWOLF || this == MADMAN || this == LISTENING_MADMAN

    /** True for either Madman variant. */
    val isMadmanRole: Boolean
        get() = this == MADMAN || this == LISTENING_MADMAN

    /** True only for actual werewolves (parity count, Seer/Psychic black result, attack immunity). */
    val countsAsWerewolf: Boolean
        get() = this == WEREWOLF

    /** True for Lover third-party faction. */
    val isLoverTeam: Boolean
        get() = this == LOVER

    /** True for Fox third-party faction. */
    val isFoxTeam: Boolean
        get() = this == FOX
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
    GUEST,
    ONLINE_MATCH
}

enum class ConnectionTransportMode(val label: String, val description: String) {
    WIFI_LAN(
        label = "Wi-Fi",
        description = "同じWi-Fiやテザリング環境で接続します（NFCタッチ / IP入力・最大4人）"
    ),
    NEARBY_CONNECTIONS(
        label = "Nearby",
        description = "Google Nearby Connectionsでルーター不要・簡単に近くの人と接続します（最大4人）"
    ),
    ONLINE_MQTT(
        label = "5G/LTE野良",
        description = "5G/LTE回線で全国のプレイヤーと自動マッチング（12C聴狂固定・最大8人＋AI）"
    )
}

data class GameConfig(
    val totalPlayers: Int = 5,
    val werewolfCount: Int = 1,
    val seerCount: Int = 1,
    val psychicCount: Int = 0,
    val hunterCount: Int = 0,
    val bakerCount: Int = 0,
    val madmanCount: Int = 0,
    val listeningMadmanCount: Int = 0,
    val freemasonCount: Int = 0,
    val foxCount: Int = 0,
    val loversCount: Int = 0,
    val hostMode: GameHostMode = GameHostMode.PARENT_DEVICE
) {
    val safeTotalPlayers: Int get() = totalPlayers.coerceIn(5, 12)
    val maxWerewolfCount: Int
        get() = when {
            safeTotalPlayers >= 11 -> 4
            safeTotalPlayers >= 8 -> 3
            else -> 2
        }
    val safeWerewolfCount: Int get() = werewolfCount.coerceIn(1, maxWerewolfCount)
    val safeSeerCount: Int get() = seerCount.coerceIn(0, 1)
    val safePsychicCount: Int get() = psychicCount.coerceIn(0, 1)
    val safeHunterCount: Int get() = hunterCount.coerceIn(0, 1)
    val safeBakerCount: Int get() = bakerCount.coerceIn(0, 1)
    val safeListeningMadmanCount: Int get() = listeningMadmanCount.coerceIn(0, 1)
    // Listening Madman and regular Madman are mutually exclusive
    val safeMadmanCount: Int
        get() = if (safeListeningMadmanCount > 0) 0 else madmanCount.coerceIn(0, 1)
    val safeFreemasonCount: Int
        get() = if (freemasonCount >= 2 && safeTotalPlayers >= 7) 2 else 0
    val safeFoxCount: Int
        get() = if (foxCount >= 1 && safeTotalPlayers >= 6) 1 else 0
    val safeLoversCount: Int
        get() = if (loversCount >= 2 && safeTotalPlayers >= 6) 2 else 0

    val villagerCount: Int
        get() = (
            safeTotalPlayers -
                safeWerewolfCount -
                safeSeerCount -
                safePsychicCount -
                safeHunterCount -
                safeBakerCount -
                safeMadmanCount -
                safeListeningMadmanCount -
                safeFreemasonCount -
                safeFoxCount -
                safeLoversCount
            ).coerceAtLeast(0)

    val is12CListeningMadman: Boolean
        get() = safeTotalPlayers == 12 &&
            safeWerewolfCount == 2 &&
            safeSeerCount == 1 &&
            safePsychicCount == 1 &&
            safeHunterCount == 1 &&
            safeListeningMadmanCount == 1 &&
            safeFreemasonCount == 2 &&
            safeFoxCount == 1 &&
            safeBakerCount == 0 &&
            safeLoversCount == 0 &&
            villagerCount == 3

    fun roleSummary(): String {
        val parts = mutableListOf<String>()
        if (is12CListeningMadman) parts.add("【12C聴狂】")
        parts.add("人狼 ${safeWerewolfCount}人")
        if (safeListeningMadmanCount > 0) parts.add("聴狂人 ${safeListeningMadmanCount}人")
        if (safeMadmanCount > 0) parts.add("狂人 ${safeMadmanCount}人")
        if (safeSeerCount > 0) parts.add("占い師 ${safeSeerCount}人")
        if (safePsychicCount > 0) parts.add("霊能者 ${safePsychicCount}人")
        if (safeHunterCount > 0) parts.add("狩人 ${safeHunterCount}人")
        if (safeFreemasonCount > 0) parts.add("共有者 ${safeFreemasonCount}人")
        if (safeBakerCount > 0) parts.add("パン屋 ${safeBakerCount}人")
        if (safeFoxCount > 0) parts.add("妖狐 ${safeFoxCount}人")
        if (safeLoversCount > 0) parts.add("恋人 ${safeLoversCount}人")
        if (villagerCount > 0) parts.add("村人 ${villagerCount}人")
        return parts.joinToString(" / ")
    }

    companion object {
        /**
         * 12C聴狂: 村3 / 狼2 / 占1 / 霊1 / 聴狂1 / 狩1 / 共2 / 狐1 (計12人)
         */
        fun preset12CListeningMadman(hostMode: GameHostMode = GameHostMode.PARENT_DEVICE): GameConfig {
            return GameConfig(
                totalPlayers = 12,
                werewolfCount = 2,
                seerCount = 1,
                psychicCount = 1,
                hunterCount = 1,
                bakerCount = 0,
                madmanCount = 0,
                listeningMadmanCount = 1,
                freemasonCount = 2,
                foxCount = 1,
                loversCount = 0,
                hostMode = hostMode
            )
        }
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
    NIGHT_CHAT,
    HUMAN_WEREWOLF,
    WAITING_PARTNER,
    AI_PROCESSING
}

enum class NightChatChannel {
    WEREWOLF,
    LOVER
}

data class NightChatMessage(
    val id: Long,
    val channel: NightChatChannel,
    val speakerId: String,
    val speakerName: String,
    val text: String,
    val isStreaming: Boolean = false
)

enum class Winner(val title: String, val subtitle: String) {
    VILLAGERS(
        title = "村人陣営の勝利！",
        subtitle = "人狼をすべて追放し、村に平和が戻りました。"
    ),
    WEREWOLF(
        title = "人狼陣営の勝利！",
        subtitle = "村は人狼に支配されてしまいました。"
    ),
    FOX(
        title = "妖狐陣営の勝利！",
        subtitle = "妖狐が最後まで生き残り、村と人狼を出し抜いて単独勝利を収めました！"
    ),
    LOVERS(
        title = "恋人陣営の勝利！",
        subtitle = "固い絆で結ばれた2人が最後まで生き残り、単独勝利を収めました！"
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
    GUARD_RESULT,
    BAKER_NOTICE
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
    const val SPECTATOR_ID_PREFIX = "spectator_"
    val GUEST_PLAYER_IDS = listOf("guest", "guest_2", "guest_3", "guest_4", "guest_5", "guest_6", "guest_7")
    const val MAX_LOCAL_HUMAN_PLAYERS = 4
    const val MAX_HUMAN_PLAYERS = 8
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
                thinkingStyle = "細かい理屈より「なんか焦って見える」「急に静かになった」みたいな直感と発言の勢いで人狼を嗅ぎ分ける。",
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
        ),
        Player(
            id = "ai_10",
            name = "ジャック",
            isHuman = false,
            personality = "リスクを恐れず役職や投票先を問い詰めるスピード派。",
            avatarColorIndex = 10,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "迷わず「今日誰を吊るか」「占い師は誰が本物か」を具体的に決めようとする行動派。",
                speechHabits = "「で、誰に入れるの？」「具体的に名前出そうよ」「そこハッキリさせて」",
                votingTendency = "名前を濁して結論を先延ばしにする人に投票する。",
                temperature = 0.82
            )
        ),
        Player(
            id = "ai_11",
            name = "ケイト",
            isHuman = false,
            personality = "数字と確率で淡々と精査するクレバーな参謀タイプ。",
            avatarColorIndex = 11,
            thinkingProfile = AiThinkingProfile(
                thinkingStyle = "残り吊り回数と役職内訳から「真偽どちらを吊ると得か」を計算して投票先を選ぶ。",
                speechHabits = "「確率で考えるとね」「内訳的に矛盾してるよ」「この進行が一番損しないと思う」",
                votingTendency = "内訳や役職バランスで嘘が濃厚な人に投票する。",
                temperature = 0.68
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
        val mentionsSeer = trimmed.contains("占い師") || trimmed.contains("占いCO") || trimmed.contains("占った")
        if (latestResult == null) {
            if (mentionsSeer && trimmed.isNotEmpty()) return trimmed
            val prefix = "【占い師CO】実は私が本物の占い師だよ！"
            return if (trimmed.isEmpty()) prefix else "$prefix $trimmed"
        }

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

    fun shouldStartFromFirstNight(
        multiplayerMode: MultiplayerMode,
        isOnlineMatchSession: Boolean
    ): Boolean {
        return multiplayerMode == MultiplayerMode.SOLO ||
            multiplayerMode == MultiplayerMode.ONLINE_MATCH ||
            isOnlineMatchSession
    }

    fun isFirstNightNoKill(
        day: Int,
        multiplayerMode: MultiplayerMode,
        isOnlineMatchSession: Boolean
    ): Boolean {
        return day == 1 && shouldStartFromFirstNight(multiplayerMode, isOnlineMatchSession)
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
        val aiCount = (totalPlayers.coerceIn(5, 12) - humanCount).coerceIn(1, AI_TEMPLATES.size)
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

    const val DEFAULT_HUMAN_PAIRING_BOOST_PROB = 0.25f

    fun createPlayers(
        config: GameConfig = GameConfig(),
        customAiNames: List<String> = DEFAULT_AI_NAMES,
        random: Random = Random.Default,
        includeGuest: Boolean = false,
        hostName: String = "あなた",
        guestName: String = "ゲスト",
        guestPlayers: List<Pair<String, String>> = emptyList(),
        humanPairingBoostProb: Float = DEFAULT_HUMAN_PAIRING_BOOST_PROB,
        spectatorHost: Boolean = false
    ): List<Player> {
        val resolvedGuests = when {
            guestPlayers.isNotEmpty() -> guestPlayers.take(if (spectatorHost) MAX_HUMAN_PLAYERS else MAX_HUMAN_PLAYERS - 1)
            includeGuest -> listOf(GUEST_PLAYER_ID to guestName)
            else -> emptyList()
        }
        val total = config.safeTotalPlayers
        val humanCount = (if (spectatorHost) 0 else 1) + resolvedGuests.size
        val aiCount = (total - humanCount).coerceIn(1, AI_TEMPLATES.size + 1)
        val resolvedNames = resolveAiNames(customAiNames)

        val usedHumanNames = mutableSetOf<String>()
        val hostPlayer = if (!spectatorHost) {
            val resolvedHostName = deduplicateHumanName(hostName, usedHumanNames, fallback = "親機")
            usedHumanNames.add(resolvedHostName)
            Player(
                id = HOST_PLAYER_ID,
                name = resolvedHostName,
                isHuman = true,
                personality = "プレイヤー",
                avatarColorIndex = 0
            )
        } else {
            null
        }
        val guestAvatarColors = listOf(2, 4, 6, 8, 9, 10, 11)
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
        val humans = listOfNotNull(hostPlayer) + guestList

        val ais = (0 until aiCount).map { index ->
            if (index < AI_TEMPLATES.size) {
                AI_TEMPLATES[index].copy(name = resolvedNames[index])
            } else {
                Player(
                    id = "ai_${index + 1}",
                    name = "レオ",
                    isHuman = false,
                    personality = "全体を俯瞰して筋道を立てる冷静なプレイヤー。",
                    avatarColorIndex = 0,
                    thinkingProfile = AiThinkingProfile(
                        thinkingStyle = "全体の票数と役職COの整合性から冷静に人外を絞り込む。",
                        speechHabits = "「整理するとさ」「今の話ちょっと気になるな」",
                        votingTendency = "矛盾が一番大きい人に投票する。",
                        temperature = 0.78
                    )
                )
            }
        }
        val basePlayers = humans + ais
        val humanIndexSet = (0 until humans.size).toSet()

        val indices = basePlayers.indices.shuffled(random).toMutableList()
        var cursor = 0
        val wolfCount = config.safeWerewolfCount.coerceAtMost(indices.size)
        if (humans.size >= 2 && wolfCount >= 2 && humanPairingBoostProb > 0f) {
            val wolfSlice = indices.subList(0, wolfCount)
            val humanWolves = wolfSlice.filter { it in humanIndexSet }
            val aiWolfPos = wolfSlice.indexOfFirst { it !in humanIndexSet }
            val candidateHumanPos = (wolfCount until indices.size).firstOrNull { indices[it] in humanIndexSet }
            if (humanWolves.size == 1 && aiWolfPos >= 0 && candidateHumanPos != null &&
                random.nextFloat() < humanPairingBoostProb
            ) {
                val tmp = indices[aiWolfPos]
                indices[aiWolfPos] = indices[candidateHumanPos]
                indices[candidateHumanPos] = tmp
            }
        }
        val werewolfIndices = indices.subList(cursor, (cursor + config.safeWerewolfCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeWerewolfCount).coerceAtMost(indices.size)
        val seerIndices = indices.subList(cursor, (cursor + config.safeSeerCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeSeerCount).coerceAtMost(indices.size)
        val psychicIndices = indices.subList(cursor, (cursor + config.safePsychicCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safePsychicCount).coerceAtMost(indices.size)
        val hunterIndices = indices.subList(cursor, (cursor + config.safeHunterCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeHunterCount).coerceAtMost(indices.size)
        val bakerIndices = indices.subList(cursor, (cursor + config.safeBakerCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeBakerCount).coerceAtMost(indices.size)
        val madmanIndices = indices.subList(cursor, (cursor + config.safeMadmanCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeMadmanCount).coerceAtMost(indices.size)
        val listeningMadmanIndices = indices.subList(cursor, (cursor + config.safeListeningMadmanCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeListeningMadmanCount).coerceAtMost(indices.size)
        val freemasonIndices = indices.subList(cursor, (cursor + config.safeFreemasonCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeFreemasonCount).coerceAtMost(indices.size)
        val foxIndices = indices.subList(cursor, (cursor + config.safeFoxCount).coerceAtMost(indices.size)).toSet()
        cursor = (cursor + config.safeFoxCount).coerceAtMost(indices.size)
        val loverIndices = if (config.safeLoversCount == 2 && cursor + 2 <= indices.size) {
            if (humans.size >= 2 && humanPairingBoostProb > 0f) {
                val loverSlice = indices.subList(cursor, cursor + 2)
                val humanLovers = loverSlice.filter { it in humanIndexSet }
                val aiLoverPos = loverSlice.indexOfFirst { it !in humanIndexSet }
                val candidateHumanPos = (cursor + 2 until indices.size).firstOrNull { indices[it] in humanIndexSet }
                if (humanLovers.size == 1 && aiLoverPos >= 0 && candidateHumanPos != null &&
                    random.nextFloat() < humanPairingBoostProb
                ) {
                    val globalAiPos = cursor + aiLoverPos
                    val tmp = indices[globalAiPos]
                    indices[globalAiPos] = indices[candidateHumanPos]
                    indices[candidateHumanPos] = tmp
                }
            }
            indices.subList(cursor, cursor + 2).toSet()
        } else {
            emptySet()
        }

        return basePlayers.mapIndexed { index, player ->
            val role = when (index) {
                in werewolfIndices -> Role.WEREWOLF
                in seerIndices -> Role.SEER
                in psychicIndices -> Role.PSYCHIC
                in hunterIndices -> Role.HUNTER
                in bakerIndices -> Role.BAKER
                in madmanIndices -> Role.MADMAN
                in listeningMadmanIndices -> Role.LISTENING_MADMAN
                in freemasonIndices -> Role.FREEMASON
                in foxIndices -> Role.FOX
                in loverIndices -> Role.LOVER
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

    /**
     * When one Lover dies, the remaining living Lover follows them in death.
     * Returns updated players list and any newly fallen chain-death victims.
     */
    fun applyLoverChainDeaths(players: List<Player>): Pair<List<Player>, List<Player>> {
        val lovers = players.filter { it.role == Role.LOVER }
        if (lovers.size < 2) return players to emptyList()
        val anyDead = lovers.any { !it.isAlive }
        if (!anyDead) return players to emptyList()
        val victims = lovers.filter { it.isAlive }
        if (victims.isEmpty()) return players to emptyList()
        val victimIds = victims.map { it.id }.toSet()
        val updated = players.map { p ->
            if (p.id in victimIds) p.copy(isAlive = false) else p
        }
        return updated to victims
    }

    fun checkWinner(players: List<Player>): Winner? {
        val alivePlayers = players.filter { it.isAlive }
        val aliveLovers = alivePlayers.filter { it.role == Role.LOVER }
        val aliveFoxes = alivePlayers.filter { it.role == Role.FOX }
        val aliveWerewolves = alivePlayers.count { it.role.countsAsWerewolf }
        // In standard Jinro rules, Fox does not count toward human/werewolf parity.
        val aliveHumansForParity = alivePlayers.count { !it.role.countsAsWerewolf && it.role != Role.FOX }

        val standardEnd = aliveWerewolves == 0 || aliveWerewolves >= aliveHumansForParity
        return when {
            aliveLovers.isNotEmpty() && (standardEnd || alivePlayers.size <= 2) -> Winner.LOVERS
            aliveFoxes.isNotEmpty() && standardEnd -> Winner.FOX
            aliveWerewolves == 0 -> Winner.VILLAGERS
            aliveWerewolves >= aliveHumansForParity -> Winner.WEREWOLF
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

    data class SuspicionQuestionMatch(
        val addressedAiIds: List<String>,
        val questionText: String
    )

    private val SUSPICION_QUERY_PATTERNS = listOf(
        "誰が怪し", "誰怪し", "誰があやし", "だれが怪し", "だれがあやし",
        "誰が人狼", "誰が狼", "だれが人狼", "だれが狼",
        "怪しいの誰", "怪しいのは誰", "誰を疑", "だれを疑", "誰疑",
        "誰を吊", "誰吊", "だれを吊", "誰に入れる", "誰入れ", "だれに入れる",
        "誰が黒", "誰っぽい"
    )

    fun detectSuspicionQuestion(text: String, players: List<Player>): SuspicionQuestionMatch? {
        val compact = text.replace(Regex("\\s+"), "")
        if (SUSPICION_QUERY_PATTERNS.none { compact.contains(it) }) return null
        val aliveAis = players.filter { !it.isHuman && it.isAlive }
        val addressed = aliveAis
            .mapNotNull { ai ->
                val idx = text.indexOf(ai.name)
                if (idx >= 0) idx to ai.id else null
            }
            .sortedBy { it.first }
            .map { it.second }
            .distinct()
        return SuspicionQuestionMatch(
            addressedAiIds = addressed,
            questionText = text.trim()
        )
    }

    fun ensureSuspicionAnswer(
        rawSpeech: String,
        speakerId: String,
        alivePlayers: List<Player>,
        random: Random = Random.Default
    ): String {
        val cleaned = rawSpeech.trim()
        val others = alivePlayers.filter { it.id != speakerId }
        if (others.isEmpty()) return cleaned
        val mentionsSuspect = others.any { cleaned.contains(it.name) }
        if (mentionsSuspect && cleaned.length >= 8) {
            return cleaned
        }
        val first = others.random(random)
        val second = others.filter { it.id != first.id }.randomOrNull(random)
        val reasonPool = listOf(
            "発言の根拠が少し曖昧でラインが見えにくいから",
            "他の人の意見に乗るばかりで自分からの考察が少ないから",
            "会話の流れと投票のタイミングが少し引っかかったから"
        )
        val reason = reasonPool.random(random)
        return if (second != null && random.nextFloat() < 0.35f) {
            "今は${first.name}と${second.name}が怪しいかな。特に${first.name}は${reason}だよ。"
        } else {
            "今は${first.name}が一番怪しいと思う。理由は${reason}かな。"
        }
    }

    fun ensureLynchOpinionSpeech(
        rawSpeech: String,
        speakerId: String,
        alivePlayers: List<Player>,
        random: Random = Random.Default
    ): String {
        val cleaned = rawSpeech.trim()
        val others = alivePlayers.filter { it.id != speakerId }
        if (others.isEmpty()) return cleaned
        val mentionsCandidate = others.any { cleaned.contains(it.name) }
        if (mentionsCandidate && cleaned.length >= 8) {
            return cleaned
        }
        val candidate = others.random(random)
        return if (cleaned.isEmpty()) {
            "時間もないし、今日は${candidate.name}を吊るのが一番いいと思う！"
        } else {
            "俺は今日は${candidate.name}を吊りたいかな。$cleaned"
        }
    }

    const val HOST_DEVICE_ID = "host"
    const val MIN_GUEST_AI_PLAYERS = 2
    const val MAX_GUEST_AI_PLAYERS = 4
    const val DEFAULT_AI_DEVICE_SPLIT_BOOST_PROB = 0.35f

    /**
     * Assigns each AI player to an AI-capable compute device (host or guest worker).
     * - Each guest AI worker (e.g. Gemma 3 1B on AQUOS sense5G) handles 2 to 4 AI players
     *   when enough AI players exist, while leaving at least 1 AI player for the host when possible.
     * - When exactly 2 AI-capable devices exist (host + 1 guest worker), paired AI roles
     *   (2 AI Werewolves or 2 AI Lovers) have a boosted chance to split 1 per device.
     */
    fun assignAiComputeOwners(
        players: List<Player>,
        aiWorkerDeviceIds: List<String>,
        splitPairBoostProb: Float = DEFAULT_AI_DEVICE_SPLIT_BOOST_PROB,
        random: Random = Random.Default
    ): Map<String, String> {
        val ais = players.filter { !it.isHuman }
        if (ais.isEmpty()) return emptyMap()
        if (aiWorkerDeviceIds.isEmpty()) {
            return ais.associate { it.id to HOST_DEVICE_ID }
        }

        val workers = aiWorkerDeviceIds.distinct()
        val shuffledAis = ais.shuffled(random).toMutableList()
        val ownerById = mutableMapOf<String, String>()
        var cursor = 0

        val remainingBudgetForHost = if (shuffledAis.size >= 2) 1 else 0
        val availableForWorkers = (shuffledAis.size - remainingBudgetForHost).coerceAtLeast(0)
        val idealPerWorker = (shuffledAis.size / (workers.size + 1))
            .coerceIn(MIN_GUEST_AI_PLAYERS, MAX_GUEST_AI_PLAYERS)

        for ((idx, workerId) in workers.withIndex()) {
            val workersLeft = workers.size - idx
            val budgetLeft = (availableForWorkers - cursor).coerceAtLeast(0)
            val takeCount = if (budgetLeft == 0) {
                0
            } else {
                val maxAllowed = (budgetLeft - (workersLeft - 1).coerceAtMost(budgetLeft - 1)).coerceAtMost(MAX_GUEST_AI_PLAYERS)
                idealPerWorker.coerceAtMost(maxAllowed).coerceAtLeast(1)
            }
            repeat(takeCount) {
                if (cursor < shuffledAis.size) {
                    ownerById[shuffledAis[cursor].id] = workerId
                    cursor++
                }
            }
        }
        while (cursor < shuffledAis.size) {
            ownerById[shuffledAis[cursor].id] = HOST_DEVICE_ID
            cursor++
        }

        // When there are exactly 2 AI-capable devices (Host + 1 Guest worker),
        // slightly increase the chance that AI werewolf/lover pairs split 1 per device.
        if (workers.size == 1 && splitPairBoostProb > 0f) {
            val guestWorkerId = workers.first()
            val pairGroups = listOf(
                ais.filter { it.role == Role.WEREWOLF },
                ais.filter { it.role == Role.LOVER }
            ).filter { it.size == 2 }

            for (pair in pairGroups) {
                val a = pair[0]
                val b = pair[1]
                val ownerA = ownerById[a.id]
                val ownerB = ownerById[b.id]
                if (ownerA != null && ownerA == ownerB && random.nextFloat() < splitPairBoostProb) {
                    val otherDevice = if (ownerA == HOST_DEVICE_ID) guestWorkerId else HOST_DEVICE_ID
                    val pairedIds = pairGroups.flatten().map { it.id }.toSet()
                    val swapCandidate = ais.firstOrNull { candidate ->
                        candidate.id !in pairedIds && ownerById[candidate.id] == otherDevice
                    } ?: ais.firstOrNull { candidate ->
                        candidate.id != a.id && candidate.id != b.id && ownerById[candidate.id] == otherDevice
                    }
                    if (swapCandidate != null) {
                        ownerById[b.id] = otherDevice
                        ownerById[swapCandidate.id] = ownerA
                    }
                }
            }
        }

        return ownerById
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
