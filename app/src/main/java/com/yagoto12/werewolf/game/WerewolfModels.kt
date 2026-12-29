package com.yagoto12.werewolf.game

import kotlin.random.Random

enum class Role(val displayName: String, val description: String) {
    WEREWOLF(
        displayName = "人狼",
        description = "村人に紛れ込み、夜に村人陣営を襲撃します。人狼が村人陣営と同数以上になれば勝利です。"
    ),
    SEER(
        displayName = "占い師",
        description = "夜に1人を占い、その人が人狼かどうかを知ることができます。村人陣営の勝利に貢献しましょう。"
    ),
    VILLAGER(
        displayName = "村人",
        description = "議論と投票で人狼を見つけ出し、全員追放すれば村人陣営の勝利です。"
    );

    val isWerewolfTeam: Boolean
        get() = this == WEREWOLF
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
    val AI_TEMPLATES = listOf(
        Player(
            id = "ai_1",
            name = "アリス",
            isHuman = false,
            personality = "冷静で論理的。発言の矛盾を鋭く指摘するタイプ。",
            avatarColorIndex = 1
        ),
        Player(
            id = "ai_2",
            name = "ボブ",
            isHuman = false,
            personality = "明るく直感派。思ったことをストレートに話すタイプ。",
            avatarColorIndex = 2
        ),
        Player(
            id = "ai_3",
            name = "チャーリー",
            isHuman = false,
            personality = "慎重で観察力が高い。周囲の反応や投票先をよく見ているタイプ。",
            avatarColorIndex = 3
        ),
        Player(
            id = "ai_4",
            name = "デイジー",
            isHuman = false,
            personality = "丁寧で協調的だが、怪しい相手にはしっかり質問するタイプ。",
            avatarColorIndex = 4
        ),
        Player(
            id = "ai_5",
            name = "エレン",
            isHuman = false,
            personality = "大胆で行動派。積極的に議論を引っ張って場を動かすタイプ。",
            avatarColorIndex = 5
        ),
        Player(
            id = "ai_6",
            name = "フランク",
            isHuman = false,
            personality = "疑い深く質問が多い。誰かが黙っていたり話をそらすとすぐ追及するタイプ。",
            avatarColorIndex = 6
        ),
        Player(
            id = "ai_7",
            name = "グレース",
            isHuman = false,
            personality = "穏やかだが芯が強い。全体の流れを整理して冷静にまとめるタイプ。",
            avatarColorIndex = 7
        )
    )

    fun previewAiNames(totalPlayers: Int): List<String> {
        val aiCount = (totalPlayers.coerceIn(5, 8) - 1).coerceAtMost(AI_TEMPLATES.size)
        return AI_TEMPLATES.take(aiCount).map { it.name }
    }

    fun createPlayers(
        config: GameConfig = GameConfig(),
        random: Random = Random.Default
    ): List<Player> {
        val total = config.safeTotalPlayers
        val aiCount = (total - 1).coerceAtMost(AI_TEMPLATES.size)
        val human = Player(
            id = "human",
            name = "あなた",
            isHuman = true,
            personality = "プレイヤー",
            avatarColorIndex = 0
        )
        val basePlayers = listOf(human) + AI_TEMPLATES.take(aiCount)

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
        return createPlayers(GameConfig(totalPlayers = 5, werewolfCount = 1, seerCount = 0), random)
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

        // Prioritize AI explicitly mentioned in the most recent message (e.g., human asks "アリスどう思う？")
        if (!recentText.isNullOrBlank()) {
            val mentioned = candidates.filter { recentText.contains(it.name) }
            if (mentioned.isNotEmpty() && random.nextFloat() < 0.85f) {
                return mentioned.random(random)
            }
        }
        return candidates.random(random)
    }
}
