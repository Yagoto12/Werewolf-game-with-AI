package com.yagoto12.werewolf.game

import com.yagoto12.werewolf.llm.GemmaModelConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WerewolfRosterTest {

    @Test
    fun rosterHasOneHumanFourAiOneWerewolfFourVillagers() {
        val players = WerewolfRoster.createPlayersWithRandomWerewolf(Random(42))
        assertEquals(5, players.size)
        assertEquals(1, players.count { it.isHuman })
        assertEquals(4, players.count { !it.isHuman })
        assertEquals(1, players.count { it.role == Role.WEREWOLF })
        assertEquals(4, players.count { it.role == Role.VILLAGER })
        assertTrue(players.all { it.isAlive })
    }

    @Test
    fun customConfigAssignsCorrectRolesFor5To8Players() {
        for (total in 5..8) {
            for (wolves in 1..2) {
                for (seers in 0..1) {
                    val config = GameConfig(totalPlayers = total, werewolfCount = wolves, seerCount = seers)
                    val players = WerewolfRoster.createPlayers(config, WerewolfRoster.DEFAULT_AI_NAMES, Random(total * 10 + wolves * 3 + seers))
                    assertEquals(total, players.size)
                    assertEquals(1, players.count { it.isHuman })
                    assertEquals(total - 1, players.count { !it.isHuman })
                    assertEquals(wolves, players.count { it.role == Role.WEREWOLF })
                    assertEquals(seers, players.count { it.role == Role.SEER })
                    assertEquals(total - wolves - seers, players.count { it.role == Role.VILLAGER })
                }
            }
        }
    }

    @Test
    fun customCpuNamesAreAppliedAndBlankFallsBackToDefault() {
        val custom = listOf("たろう", "", "はなこ", "けんじ")
        val players = WerewolfRoster.createPlayers(
            config = GameConfig(totalPlayers = 5, werewolfCount = 1, seerCount = 1),
            customAiNames = custom,
            random = Random(9)
        )
        val aiNames = players.filter { !it.isHuman }.map { it.name }
        assertEquals(listOf("たろう", "ボブ", "はなこ", "けんじ"), aiNames)
    }

    @Test
    fun werewolfSelectionIsRandomAcrossRuns() {
        val chosenIds = (0 until 50).map { seed ->
            WerewolfRoster.createPlayersWithRandomWerewolf(Random(seed))
                .first { it.role == Role.WEREWOLF }.id
        }.toSet()
        assertTrue("Expected multiple distinct players to be chosen as werewolf", chosenIds.size >= 3)
    }

    @Test
    fun checkWinnerCountsSeerAsVillageTeam() {
        val config = GameConfig(totalPlayers = 5, werewolfCount = 1, seerCount = 1)
        val players = WerewolfRoster.createPlayers(config, WerewolfRoster.DEFAULT_AI_NAMES, Random(7))
        assertNull(WerewolfRoster.checkWinner(players))

        val werewolfDead = players.map {
            if (it.role == Role.WEREWOLF) it.copy(isAlive = false) else it
        }
        assertEquals(Winner.VILLAGERS, WerewolfRoster.checkWinner(werewolfDead))

        val seer = players.first { it.role == Role.SEER }
        val onlyWolfAndSeer = players.map { p ->
            if (p.role == Role.VILLAGER) p.copy(isAlive = false) else p
        }
        assertEquals(Winner.WEREWOLF, WerewolfRoster.checkWinner(onlyWolfAndSeer))

        val firstVillager = players.first { it.role == Role.VILLAGER }
        val threeAlive = players.map { p ->
            if (p.role == Role.VILLAGER && p.id != firstVillager.id && p.id != seer.id) p.copy(isAlive = false) else p
        }
        assertNull(WerewolfRoster.checkWinner(threeAlive))
    }

    @Test
    fun pickNextSpeakerAvoidsRepeatingLastSpeakerAndPrefersMentioned() {
        val ais = WerewolfRoster.AI_TEMPLATES.take(4)
        val next = WerewolfRoster.pickNextSpeaker(
            aliveAis = ais,
            lastSpeakerId = "ai_1",
            recentText = null,
            random = Random(3)
        )
        assertNotEquals("ai_1", next?.id)

        val mentionedPickCount = (0 until 40).count { seed ->
            WerewolfRoster.pickNextSpeaker(
                aliveAis = ais,
                lastSpeakerId = "human",
                recentText = "チャーリーはどう思う？",
                random = Random(seed)
            )?.name == "チャーリー"
        }
        assertTrue("Expected mentioned AI to be prioritized, got $mentionedPickCount/40", mentionedPickCount >= 25)
    }

    @Test
    fun speechPacingUses1To3SecondsNormallyAndTighterGapForInterjections() {
        val ai = WerewolfRoster.AI_TEMPLATES.first()
        var normalCount = 0
        var quickCount = 0
        for (seed in 0 until 100) {
            val pacing = WerewolfRoster.computeNextSpeechPacing(
                recentText = "みんな怪しいところある？アリスどう思う？",
                nextSpeaker = ai,
                random = Random(seed)
            )
            if (pacing.isQuickInterjection) {
                assertTrue("Quick delay out of range: ${pacing.delayMs}", pacing.delayMs in 300L..800L)
                quickCount++
            } else {
                assertTrue("Normal delay out of range: ${pacing.delayMs}", pacing.delayMs in 1000L..3000L)
                normalCount++
            }
        }
        assertTrue("Expected both normal and quick pacing samples", normalCount > 0 && quickCount > 0)
    }

    @Test
    fun learningLogicIncludesInitialSeerAndBluffTacticsEvenAtZeroGames() {
        val initialPrompt = AiLearningSnapshot().buildPromptSection()
        assertTrue(initialPrompt.contains("2日目の朝"))
        assertTrue(initialPrompt.contains("占い師"))
        assertTrue(initialPrompt.contains("嘘"))

        var snapshot = AiLearningSnapshot()
        for (i in 1..8) {
            val winner = if (i % 2 == 0) Winner.VILLAGERS else Winner.WEREWOLF
            snapshot = AiLearningLogic.recordMatch(snapshot, winner, "教訓 $i")
        }
        assertEquals(8, snapshot.totalGames)
        assertEquals(4, snapshot.villagerWins)
        assertEquals(4, snapshot.werewolfWins)
        assertEquals(AiLearningLogic.MAX_LESSONS, snapshot.lessons.size)
        assertEquals("教訓 8", snapshot.lessons.first())
        assertTrue(snapshot.buildPromptSection().contains("累計8戦"))
    }

    @Test
    fun ramDetectionUnlocksE4BAt12GbClassOnly() {
        assertFalse(GemmaModelConfig.supportsE4B(8_000_000_000L))
        assertTrue(GemmaModelConfig.supportsE4B(11_500_000_000L))
        assertTrue(GemmaModelConfig.supportsE4B(16_000_000_000L))
    }
}
