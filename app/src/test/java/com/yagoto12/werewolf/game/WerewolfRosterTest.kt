package com.yagoto12.werewolf.game

import com.yagoto12.werewolf.llm.DeviceRamTier
import com.yagoto12.werewolf.llm.GemmaModelConfig
import com.yagoto12.werewolf.net.MultiplayerCodec
import com.yagoto12.werewolf.net.NfcHandshakePayload
import com.yagoto12.werewolf.net.WerewolfNfcProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
    fun twoPlayerRosterCreatesHostGuestAndRemainingAi() {
        val config = GameConfig(totalPlayers = 6, werewolfCount = 2, seerCount = 1)
        val players = WerewolfRoster.createPlayers(
            config = config,
            customAiNames = WerewolfRoster.DEFAULT_AI_NAMES,
            random = Random(12),
            includeGuest = true,
            hostName = "親タロウ",
            guestName = "子ハナコ"
        )
        assertEquals(6, players.size)
        assertEquals(2, players.count { it.isHuman })
        assertEquals(4, players.count { !it.isHuman })
        assertEquals("親タロウ", players.first { it.id == WerewolfRoster.HOST_PLAYER_ID }.name)
        assertEquals("子ハナコ", players.first { it.id == WerewolfRoster.GUEST_PLAYER_ID }.name)
        assertEquals(2, players.count { it.role == Role.WEREWOLF })
        assertEquals(1, players.count { it.role == Role.SEER })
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
    fun learningLogicMergesBothPlayersAndAddsOnlineLessons() {
        val initialPrompt = AiLearningSnapshot().buildPromptSection()
        assertTrue(initialPrompt.contains("2日目の朝"))
        assertTrue(initialPrompt.contains("占い師"))
        assertTrue(initialPrompt.contains("嘘"))

        var host = AiLearningSnapshot()
        host = AiLearningLogic.recordMatch(host, Winner.VILLAGERS, "親機の教訓A")
        host = AiLearningLogic.addOnlineLesson(host, "占いCOは早い方が強い")

        var guest = AiLearningSnapshot()
        guest = AiLearningLogic.recordMatch(guest, Winner.WEREWOLF, "子機の教訓B")

        val merged = AiLearningLogic.merge(host, guest)
        assertEquals(2, merged.totalGames)
        assertEquals(1, merged.villagerWins)
        assertEquals(1, merged.werewolfWins)
        assertTrue(merged.lessons.any { it.contains("親機の教訓A") })
        assertTrue(merged.lessons.any { it.contains("子機の教訓B") })
        assertTrue(merged.lessons.any { it.startsWith("[オンライン観察]") })
    }

    @Test
    fun ramTierDetectsGuestOnlyE2BAndE4B() {
        assertEquals(DeviceRamTier.GUEST_ONLY, GemmaModelConfig.getRamTier(4_000_000_000L))
        assertFalse(GemmaModelConfig.supportsAnyModel(4_000_000_000L))

        assertEquals(DeviceRamTier.E2B_ONLY, GemmaModelConfig.getRamTier(8_000_000_000L))
        assertTrue(GemmaModelConfig.supportsAnyModel(8_000_000_000L))
        assertFalse(GemmaModelConfig.supportsE4B(8_000_000_000L))

        assertEquals(DeviceRamTier.E4B_SUPPORTED, GemmaModelConfig.getRamTier(11_500_000_000L))
        assertTrue(GemmaModelConfig.supportsE4B(11_500_000_000L))
        assertTrue(GemmaModelConfig.supportsE4B(16_000_000_000L))
    }

    @Test
    fun nfcProtocolAndGuestMaskingWork() {
        val select = WerewolfNfcProtocol.buildSelectApdu()
        assertTrue(WerewolfNfcProtocol.isSelectAidCommand(select))

        val payload = NfcHandshakePayload(ip = "192.168.1.42", port = 45678, hostName = "タロウ")
        val manual = NfcHandshakePayload.parseManualAddress("192.168.1.42:45678")
        assertNotNull(manual)
        assertEquals("192.168.1.42", manual?.ip)
        assertEquals(45678, manual?.port)
        assertEquals("192.168.1.42:45678", payload.toAddressString())

        val players = listOf(
            Player(WerewolfRoster.HOST_PLAYER_ID, "親", true, "", Role.WEREWOLF, true),
            Player(WerewolfRoster.GUEST_PLAYER_ID, "子", true, "", Role.VILLAGER, true),
            Player("ai_1", "アリス", false, "", Role.SEER, true)
        )
        val maskedDuringGame = MultiplayerCodec.maskPlayersForGuest(players, GamePhase.DAY_DISCUSSION)
        assertEquals(Role.VILLAGER, maskedDuringGame.first { it.id == WerewolfRoster.HOST_PLAYER_ID }.role)
        assertEquals(Role.VILLAGER, maskedDuringGame.first { it.id == "ai_1" }.role)

        val revealedAtEnd = MultiplayerCodec.maskPlayersForGuest(players, GamePhase.GAME_OVER)
        assertEquals(Role.WEREWOLF, revealedAtEnd.first { it.id == WerewolfRoster.HOST_PLAYER_ID }.role)
        assertEquals(Role.SEER, revealedAtEnd.first { it.id == "ai_1" }.role)
    }

    @Test
    fun allSevenAiPlayersHaveDistinctThinkingProfiles() {
        val profiles = WerewolfRoster.AI_TEMPLATES.map { it.thinkingProfile }
        assertEquals(7, profiles.size)
        assertEquals(7, profiles.map { it.thinkingStyle }.toSet().size)
        assertEquals(7, profiles.map { it.speechHabits }.toSet().size)
        assertEquals(7, profiles.map { it.votingTendency }.toSet().size)
    }

    @Test
    fun ensureSeerCoSpeechAlwaysIncludesSeerRoleAndResult() {
        val wolfResult = SeerResult(day = 1, targetId = "ai_2", targetName = "ボブ", isWerewolf = true)
        val vagueReply = "ボブがちょっと怪しいと思うんだよね。"
        val fixed = WerewolfRoster.ensureSeerCoSpeech(vagueReply, wolfResult)
        assertTrue(fixed.contains("占い師"))
        assertTrue(fixed.contains("ボブ"))
        assertTrue(fixed.contains("人狼"))

        val alreadyExplicit = "実は占い師だよ！ボブを占ったら人狼だった！"
        assertEquals(alreadyExplicit, WerewolfRoster.ensureSeerCoSpeech(alreadyExplicit, wolfResult))
    }
}
