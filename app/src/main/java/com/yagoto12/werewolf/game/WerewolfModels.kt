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
    VILLAGER(
        displayName = "村人",
        description = "議論と投票で人狼を見つけ出し、全員追放すれば村人陣営の勝利です。"
    );

    val isWerewolfTeam: Boolean
        get() = this == WEREWOLF
}

enum class MultiplayerMode {
    SOLO,
    HOST,
    GUEST
}

data class GameConfig(
    val totalPlayers: Int = 5,
    val werewolfCount: Int = 1,
    val seerCount: Int = 1
) {
    val safeTotalPlayers: Int get() = totalPlayers.coerceIn(5, 8)
    val safeWerewolfCount: Int get() = werewolfCount.coerceIn(1, 2)
    val safeSeerCount: Int get() = seerCount.coerceIn(0, 1)
    val villagerCount: Int get() = (safeTotalPlayers - safeWerewolfCount - safeSeerCount).coerceAtLeast(1)

    fun roleSummary(): String {
        val parts = mutableListOf<String>()
        parts.add("人狼 ${safeWerewolfCount}人")
        if (safeSeerCount > 0) parts.add("占い師 ${safeSeerCount}人")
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

data class Player(
    val id: String,
    val name: String,
    val isHuman: Boolean,
    val personality: String,
    val role: Role = Role.VILLAGER,
    val isAlive: Boolean = true,
    val avatarColorIndex: Int = 0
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

data class SpeechPacing(
    val delayMs: Long,
    val isQuickInterjection: Boolean
)

enum class LogEntryType {
    SYSTEM,
    SPEECH,
    VOTE,
    ELIMINATION,
    SEER_RESULT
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

    val AI_TEMPLATES = listOf(
        Player(
            id = "ai_1",
            name = "アリス",
            isHuman = false,
            personality = "クールだけどフレンドリー。発言の矛盾にすぐ気づいて軽くツッコむタイプ。",
            avatarColorIndex = 1
        ),
        Player(
            id = "ai_2",
            name = "ボブ",
            isHuman = false,
            personality = "ノリが良くて直感派。思ったことをそのままタメ口でバンバン言うタイプ。",
            avatarColorIndex = 2
        ),
        Player(
            id = "ai_3",
            name = "チャーリー",
            isHuman = false,
            personality = "ちょっと慎重で観察好き。みんなの反応や投票先をゆるく見て推理するタイプ。",
            avatarColorIndex = 3
        ),
        Player(
            id = "ai_4",
            name = "デイジー",
            isHuman = false,
            personality = "明るくて話しやすいけど、怪しいと思った相手にはズバッと質問するタイプ。",
            avatarColorIndex = 4
        ),
        Player(
            id = "ai_5",
            name = "エレン",
            isHuman = false,
            personality = "元気で行動派。どんどん話題を振って議論を盛り上げるタイプ。",
            avatarColorIndex = 5
        ),
        Player(
            id = "ai_6",
            name = "フランク",
            isHuman = false,
            personality = "ツッコミ気質で疑り深い。話をそらされるとすぐ「ちょっと待って！」と追及するタイプ。",
            avatarColorIndex = 6
        ),
        Player(
            id = "ai_7",
            name = "グレース",
            isHuman = false,
            personality = "落ち着いてるけど気さく。みんなの意見をまとめて流れを整理してくれるタイプ。",
            avatarColorIndex = 7
        )
    )

    val DEFAULT_AI_NAMES: List<String> = AI_TEMPLATES.map { it.name }

    private val INTERJECTION_KEYWORDS = listOf(
        "占い師", "占った", "人狼", "怪しい", "嘘", "うそ", "違う", "いや",
        "まじ", "マジ", "黒", "白", "CO", "？", "?"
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
        includeGuest: Boolean = false
    ): List<String> {
        val humanCount = if (includeGuest) 2 else 1
        val aiCount = (totalPlayers.coerceIn(5, 8) - humanCount).coerceIn(1, AI_TEMPLATES.size)
        return resolveAiNames(customNames).take(aiCount)
    }

    fun createPlayers(
        config: GameConfig = GameConfig(),
        customAiNames: List<String> = DEFAULT_AI_NAMES,
        random: Random = Random.Default,
        includeGuest: Boolean = false,
        hostName: String = "あなた",
        guestName: String = "ゲスト"
    ): List<Player> {
        val total = config.safeTotalPlayers
        val humanCount = if (includeGuest) 2 else 1
        val aiCount = (total - humanCount).coerceIn(1, AI_TEMPLATES.size)
        val resolvedNames = resolveAiNames(customAiNames)

        val resolvedHostName = hostName.trim().take(12).ifEmpty { "親機" }
        val resolvedGuestName = guestName.trim().take(12).ifEmpty { "子機" }

        val hostPlayer = Player(
            id = HOST_PLAYER_ID,
            name = resolvedHostName,
            isHuman = true,
            personality = "プレイヤー",
            avatarColorIndex = 0
        )
        val humans = if (includeGuest) {
            listOf(
                hostPlayer,
                Player(
                    id = GUEST_PLAYER_ID,
                    name = resolvedGuestName,
                    isHuman = true,
                    personality = "プレイヤー（子機）",
                    avatarColorIndex = 2
                )
            )
        } else {
            listOf(hostPlayer)
        }

        val ais = AI_TEMPLATES.take(aiCount).mapIndexed { index, template ->
            template.copy(name = resolvedNames[index])
        }
        val basePlayers = humans + ais

        val indices = basePlayers.indices.shuffled(random)
        val werewolfIndices = indices.take(config.safeWerewolfCount).toSet()
        val seerIndices = indices.drop(config.safeWerewolfCount).take(config.safeSeerCount).toSet()

        return basePlayers.mapIndexed { index, player ->
            val role = when (index) {
                in werewolfIndices -> Role.WEREWOLF
                in seerIndices -> Role.SEER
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
        val aliveWerewolves = players.count { it.isAlive && it.role == Role.WEREWOLF }
        val aliveVillageTeam = players.count { it.isAlive && !it.role.isWerewolfTeam }
        return when {
            aliveWerewolves == 0 -> Winner.VILLAGERS
            aliveWerewolves >= aliveVillageTeam -> Winner.WEREWOLF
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
