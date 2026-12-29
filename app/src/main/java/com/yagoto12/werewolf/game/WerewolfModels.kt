package com.yagoto12.werewolf.game

enum class Role(val displayName: String, val description: String) {
    WEREWOLF(
        displayName = "人狼",
        description = "村人に紛れ込み、夜に村人を襲撃します。人狼が最後まで生き残れば勝利です。"
    ),
    VILLAGER(
        displayName = "村人",
        description = "議論と投票で人狼を見つけ出し、追放すれば村人陣営の勝利です。"
    )
}

enum class GamePhase {
    START,
    ROLE_REVEAL,
    DAY_DISCUSSION,
    DAY_VOTE,
    NIGHT_ACTION,
    GAME_OVER
}

enum class Winner(val title: String, val subtitle: String) {
    VILLAGERS(
        title = "村人陣営の勝利！",
        subtitle = "人狼を追放し、村に平和が戻りました。"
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

enum class LogEntryType {
    SYSTEM,
    SPEECH,
    VOTE,
    ELIMINATION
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
    fun createPlayersWithRandomWerewolf(random: kotlin.random.Random = kotlin.random.Random.Default): List<Player> {
        val basePlayers = listOf(
            Player(
                id = "human",
                name = "あなた",
                isHuman = true,
                personality = "プレイヤー",
                avatarColorIndex = 0
            ),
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
                personality = "慎重で観察力が高い。周囲の反応をよく見ているタイプ。",
                avatarColorIndex = 3
            ),
            Player(
                id = "ai_4",
                name = "デイジー",
                isHuman = false,
                personality = "丁寧で協調的だが、怪しい相手にはしっかり質問するタイプ。",
                avatarColorIndex = 4
            )
        )
        val werewolfIndex = random.nextInt(basePlayers.size)
        return basePlayers.mapIndexed { index, player ->
            player.copy(role = if (index == werewolfIndex) Role.WEREWOLF else Role.VILLAGER)
        }
    }

    fun checkWinner(players: List<Player>): Winner? {
        val aliveWerewolves = players.count { it.isAlive && it.role == Role.WEREWOLF }
        val aliveVillagers = players.count { it.isAlive && it.role == Role.VILLAGER }
        return when {
            aliveWerewolves == 0 -> Winner.VILLAGERS
            aliveWerewolves >= aliveVillagers -> Winner.WEREWOLF
            else -> null
        }
    }
}
