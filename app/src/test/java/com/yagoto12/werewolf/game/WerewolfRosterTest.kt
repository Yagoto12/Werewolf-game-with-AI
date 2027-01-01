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
        assertEquals(11, profiles.size)
        assertEquals(11, profiles.map { it.thinkingStyle }.toSet().size)
        assertEquals(11, profiles.map { it.speechHabits }.toSet().size)
        assertEquals(11, profiles.map { it.votingTendency }.toSet().size)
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

    @Test
    fun psychicRoleAssignmentSummaryWinnerAndCoSpeechWork() {
        for (total in 5..10) {
            val maxWolves = if (total >= 8) 3 else 2
            for (wolves in 1..maxWolves) {
                for (seers in 0..1) {
                    val config = GameConfig(
                        totalPlayers = total,
                        werewolfCount = wolves,
                        seerCount = seers,
                        psychicCount = 1,
                        hostMode = GameHostMode.FIRST_AI
                    )
                    val players = WerewolfRoster.createPlayers(config, WerewolfRoster.DEFAULT_AI_NAMES, Random(total * 31 + wolves * 7 + seers))
                    assertEquals(total, players.size)
                    assertEquals(wolves, players.count { it.role == Role.WEREWOLF })
                    assertEquals(seers, players.count { it.role == Role.SEER })
                    assertEquals(1, players.count { it.role == Role.PSYCHIC })
                    assertEquals(total - wolves - seers - 1, players.count { it.role == Role.VILLAGER })
                    assertTrue(config.roleSummary().contains("霊能者 1人"))
                }
            }
        }

        val players = WerewolfRoster.createPlayers(
            config = GameConfig(totalPlayers = 5, werewolfCount = 1, seerCount = 0, psychicCount = 1),
            random = Random(3)
        )
        val onlyWolfAndPsychic = players.map { p ->
            if (p.role == Role.VILLAGER) p.copy(isAlive = false) else p
        }
        assertEquals(Winner.WEREWOLF, WerewolfRoster.checkWinner(onlyWolfAndPsychic))

        val result = PsychicResult(day = 1, targetId = "ai_2", targetName = "ボブ", isWerewolf = true)
        val fixed = WerewolfRoster.ensurePsychicCoSpeech("誰が怪しいかな？", result, alreadyClaimed = false)
        assertTrue(fixed.contains("霊能"))
        assertTrue(fixed.contains("ボブ"))
        assertTrue(fixed.contains("人狼"))
    }

    @Test
    fun knowledgeDatasetIncludesAllFourSourcesAndRoleSpecificGuidance() {
        val urls = WerewolfKnowledgeDataset.SOURCES.map { it.url }
        assertEquals(7, urls.size)
        assertTrue(urls.contains("https://jinrodou.com/novice-knowledge/"))
        assertTrue(urls.contains("https://jinrodou.com/psychic/#toc6"))
        assertTrue(urls.contains("https://jinrodou.com/fortune-teller/"))
        assertTrue(urls.contains("https://jinrodou.com/wol/"))
        assertTrue(urls.contains("https://jinrodou.com/hunter/"))
        assertTrue(urls.contains("https://jinrodou.com/madman/"))
        assertTrue(urls.contains("https://wikiwiki.jp/torojin/12C%E8%81%B4%E7%8B%82"))

        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.PSYCHIC).contains("霊能ローラー"))
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.SEER).contains("対抗CO"))
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.HUNTER).contains("GJ"))
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.MADMAN).contains("パワープレイ"))
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.WEREWOLF).contains("身内切り"))
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.VILLAGER).contains("残り吊り回数"))
    }

    @Test
    fun learningFilterRemovesSpiritWorldAndSmallTalkButKeepsReasoning() {
        val raw = """
            アリス: よろしく！
            ボブ: お疲れ様です
            チャーリー: 草
            デイジー: はい
            アリス: 占いCOするよ、ボブは黒だった！
            霊界チャット
            エレン: 霊界から見てると本当の人狼はフランクだね
            グレース: さっきの投票めっちゃ面白かったね
            2日目 昼の議論
            死んだ人: 私はもう脱落してるけど怪しいのはアリス
            フランク: ボブの霊能結果が白だったからアリスは偽確定じゃない？
        """.trimIndent()

        val filtered = AiLearningLogic.filterTextForLearning(raw, deadPlayerNames = setOf("死んだ人"))
        assertFalse(filtered.contains("よろしく"))
        assertFalse(filtered.contains("お疲れ"))
        assertFalse(filtered.contains("草"))
        assertFalse(filtered.contains("霊界"))
        assertFalse(filtered.contains("面白かった"))
        assertFalse(filtered.contains("死んだ人"))
        assertTrue(filtered.contains("占いCOするよ、ボブは黒だった！"))
        assertTrue(filtered.contains("霊能結果が白だったからアリスは偽確定"))
    }

    @Test
    fun toneAndTacticParsingPersistenceAndMergeWork() {
        val parsed = AiLearningLogic.parseTacticAndTone(
            """
            戦術: 霊能結果が白なら黒出しした占い師を先に詰める。
            口調: 「そこ矛盾してない？」と短く切り返すタメ口。
            """.trimIndent()
        )
        assertEquals("霊能結果が白なら黒出しした占い師を先に詰める。", parsed.tactic)
        assertEquals("「そこ矛盾してない？」と短く切り返すタメ口。", parsed.tone)

        var host = AiLearningSnapshot()
        host = AiLearningLogic.recordMatch(host, Winner.VILLAGERS, parsed.tactic, parsed.tone)
        var guest = AiLearningSnapshot()
        guest = AiLearningLogic.addOnlineLesson(guest, "対抗COの矛盾を見る", "テンポよく問い詰める口調")

        val merged = AiLearningLogic.merge(host, guest)
        assertEquals(2, merged.lessons.size)
        assertEquals(2, merged.toneStyles.size)
        assertTrue(merged.toneStyles.any { it.startsWith("[オンライン観察]") })

        val json = AiLearningLogic.toJsonString(merged)
        val restored = AiLearningLogic.fromJsonString(json)
        assertEquals(merged.lessons, restored.lessons)
        assertEquals(merged.toneStyles, restored.toneStyles)
        assertEquals(merged.lastToneStyle, restored.lastToneStyle)

        val prompt = restored.buildPromptSection(Role.PSYCHIC)
        assertTrue(prompt.contains("口調"))
        assertTrue(prompt.contains("戦術"))
    }

    @Test
    fun repetitionDetectorCatchesIntraTurnLoopsAndCrossTurnParrots() {
        val sentenceLoop = "ボブが怪しいと思うんだよね。ボブが怪しいと思うんだよね。"
        val res1 = RepetitionDetector.detectIntraTurnLoop(sentenceLoop)
        assertTrue(res1.isLooping)
        assertEquals("ボブが怪しいと思うんだよね。", res1.cleanText)

        val phraseLoop = "やばいやばいやばいやばい"
        val res2 = RepetitionDetector.detectIntraTurnLoop(phraseLoop)
        assertTrue(res2.isLooping)
        assertEquals("やばい", res2.cleanText)

        val normal = "冷静に考えるとさ、アリスとボブの発言に矛盾があると思うんだよね。"
        assertFalse(RepetitionDetector.detectIntraTurnLoop(normal).isLooping)

        assertTrue(
            RepetitionDetector.isCrossTurnRepetition(
                candidate = "アリスが怪しいと思うんだよね！",
                recentOwnSpeeches = listOf("アリスが怪しいと思うんだよね。"),
                recentVillageSpeeches = emptyList()
            )
        )
        assertFalse(
            RepetitionDetector.isCrossTurnRepetition(
                candidate = "チャーリーの投票理由を聞いてみようよ。",
                recentOwnSpeeches = listOf("アリスが怪しいと思うんだよね。"),
                recentVillageSpeeches = listOf("ボブは霊能結果待ちかな。")
            )
        )
    }

    @Test
    fun promptAliasMapperReplacesPronounNameWithoutCollisionAndMasksStreamingPrefix() {
        val players = listOf(
            Player(WerewolfRoster.HOST_PLAYER_ID, "あなた", true, "", Role.VILLAGER, true),
            Player("ai_1", "ユウト", false, "", Role.SEER, true),
            Player("ai_2", "ボブ", false, "", Role.WEREWOLF, true)
        )
        val mapper = PromptAliasMapper.create(players)
        val humanAlias = mapper.promptNameOf(players[0])
        assertNotEquals("あなた", humanAlias)
        assertNotEquals("ユウト", humanAlias) // avoids colliding with existing CPU name

        val logInPrompt = mapper.toPromptLogText("あなたは少し静かだね", players)
        assertTrue(logInPrompt.contains(humanAlias))
        assertFalse(logInPrompt.contains("あなた"))

        assertEquals("あなたが怪しいと思う！", mapper.toDisplayText("${humanAlias}が怪しいと思う！"))

        // Streaming holdback hides partial alias prefix until completed
        val partialPrefix = humanAlias.take(1)
        assertEquals("やっぱり", mapper.toDisplayTextStreaming("やっぱり$partialPrefix"))

        val matched = mapper.matchCandidate(humanAlias, players)
        assertEquals(WerewolfRoster.HOST_PLAYER_ID, matched?.id)
    }

    @Test
    fun multiplayerCodecEncodesPsychicHostModeAndMasksPsychicDuringGame() {
        val players = listOf(
            Player(WerewolfRoster.HOST_PLAYER_ID, "親", true, "", Role.PSYCHIC, true),
            Player(WerewolfRoster.GUEST_PLAYER_ID, "子", true, "", Role.VILLAGER, true),
            Player("ai_1", "アリス", false, "", Role.WEREWOLF, true)
        )
        val masked = MultiplayerCodec.maskPlayersForGuest(players, GamePhase.DAY_DISCUSSION)
        assertEquals(Role.VILLAGER, masked.first { it.id == WerewolfRoster.HOST_PLAYER_ID }.role)

        val revealed = MultiplayerCodec.maskPlayersForGuest(players, GamePhase.GAME_OVER)
        assertEquals(Role.PSYCHIC, revealed.first { it.id == WerewolfRoster.HOST_PLAYER_ID }.role)

        val encoded = MultiplayerCodec.encodeGuestState(
            com.yagoto12.werewolf.net.GuestSyncState(
                config = GameConfig(totalPlayers = 6, werewolfCount = 1, seerCount = 1, psychicCount = 1, hostMode = GameHostMode.FIRST_AI),
                phase = GamePhase.DAY_DISCUSSION,
                players = players,
                guestPsychicResults = listOf(PsychicResult(day = 1, targetId = "ai_1", targetName = "アリス", isWerewolf = true)),
                latestGameTone = "短くツッコむ口調"
            )
        )
        val decoded = MultiplayerCodec.decodeGuestState(encoded)
        assertEquals(1, decoded.config.safePsychicCount)
        assertEquals(GameHostMode.FIRST_AI, decoded.config.hostMode)
        assertEquals(1, decoded.guestPsychicResults.size)
        assertEquals("アリス", decoded.guestPsychicResults.first().targetName)
        assertEquals("短くツッコむ口調", decoded.latestGameTone)
    }

    @Test
    fun tenPlayerConfigAssignsHunterMadmanAndCountsMadmanAsHumanForParity() {
        val config = GameConfig(
            totalPlayers = 10,
            werewolfCount = 2,
            seerCount = 1,
            psychicCount = 1,
            hunterCount = 1,
            madmanCount = 1
        )
        val players = WerewolfRoster.createPlayers(config, WerewolfRoster.DEFAULT_AI_NAMES, Random(99))
        assertEquals(10, players.size)
        assertEquals(1, players.count { it.isHuman })
        assertEquals(9, players.count { !it.isHuman })
        assertEquals(2, players.count { it.role == Role.WEREWOLF })
        assertEquals(1, players.count { it.role == Role.SEER })
        assertEquals(1, players.count { it.role == Role.PSYCHIC })
        assertEquals(1, players.count { it.role == Role.HUNTER })
        assertEquals(1, players.count { it.role == Role.MADMAN })
        assertEquals(4, players.count { it.role == Role.VILLAGER })

        assertTrue(config.roleSummary().contains("狂人 1人"))
        assertTrue(config.roleSummary().contains("狩人 1人"))
        assertFalse(Role.MADMAN.countsAsWerewolf)
        assertTrue(Role.MADMAN.isWerewolfTeam)

        // 1 wolf + 1 madman + 1 villager => parity is 1 wolf vs 2 non-wolves => game continues!
        val threeAlive = listOf(
            Player("w", "狼", false, "", Role.WEREWOLF, true),
            Player("m", "狂", false, "", Role.MADMAN, true),
            Player("v", "村", true, "", Role.VILLAGER, true)
        )
        assertNull(WerewolfRoster.checkWinner(threeAlive))

        // 1 wolf + 1 madman => parity is 1 wolf vs 1 non-wolf => WEREWOLF wins!
        val twoAlive = listOf(
            Player("w", "狼", false, "", Role.WEREWOLF, true),
            Player("m", "狂", false, "", Role.MADMAN, true)
        )
        assertEquals(Winner.WEREWOLF, WerewolfRoster.checkWinner(twoAlive))
    }

    @Test
    fun shouldPsychicCoNowFollowsJinrodouConditionalRules() {
        val day1Result: PsychicResult? = null
        val day2Result = PsychicResult(day = 1, targetId = "ai_2", targetName = "ボブ", isWerewolf = false)

        // Day 1 quiet -> stay hidden
        assertEquals(
            PsychicCoReason.NONE,
            WerewolfRoster.shouldPsychicCoNow(
                day = 1,
                alreadyClaimed = false,
                lastReportedDay = 0,
                latestResult = day1Result,
                hasCounterPsychicClaim = false,
                isTargetedByBlackOrHeavySuspicion = false,
                hasHunterInGame = true,
                hasSeerBlackClaimOnAnyone = false,
                daySpeechCount = 0
            )
        )

        // Counter Psychic CO -> immediate counter-CO
        assertEquals(
            PsychicCoReason.COUNTER_CO,
            WerewolfRoster.shouldPsychicCoNow(
                day = 1,
                alreadyClaimed = false,
                lastReportedDay = 0,
                latestResult = day1Result,
                hasCounterPsychicClaim = true,
                isTargetedByBlackOrHeavySuspicion = false,
                hasHunterInGame = true,
                hasSeerBlackClaimOnAnyone = false,
                daySpeechCount = 1
            )
        )

        // Targeted by black claim -> immediate avoidance CO
        assertEquals(
            PsychicCoReason.AVOIDANCE_CO,
            WerewolfRoster.shouldPsychicCoNow(
                day = 2,
                alreadyClaimed = false,
                lastReportedDay = 0,
                latestResult = day2Result,
                hasCounterPsychicClaim = false,
                isTargetedByBlackOrHeavySuspicion = true,
                hasHunterInGame = true,
                hasSeerBlackClaimOnAnyone = true,
                daySpeechCount = 0
            )
        )

        // Day 2 with Hunter + Seer black claim + early turn -> briefly hold before CO
        assertEquals(
            PsychicCoReason.NONE,
            WerewolfRoster.shouldPsychicCoNow(
                day = 2,
                alreadyClaimed = false,
                lastReportedDay = 0,
                latestResult = day2Result,
                hasCounterPsychicClaim = false,
                isTargetedByBlackOrHeavySuspicion = false,
                hasHunterInGame = true,
                hasSeerBlackClaimOnAnyone = true,
                daySpeechCount = 0
            )
        )

        // Day 2 without Hunter -> proactive CO to avoid silent death takeover
        assertEquals(
            PsychicCoReason.EARLY_PROACTIVE_CO,
            WerewolfRoster.shouldPsychicCoNow(
                day = 2,
                alreadyClaimed = false,
                lastReportedDay = 0,
                latestResult = day2Result,
                hasCounterPsychicClaim = false,
                isTargetedByBlackOrHeavySuspicion = false,
                hasHunterInGame = false,
                hasSeerBlackClaimOnAnyone = true,
                daySpeechCount = 0
            )
        )

        // Already claimed with unreported fresh result -> report immediately
        assertEquals(
            PsychicCoReason.RESULT_REPORT,
            WerewolfRoster.shouldPsychicCoNow(
                day = 2,
                alreadyClaimed = true,
                lastReportedDay = 0,
                latestResult = day2Result,
                hasCounterPsychicClaim = false,
                isTargetedByBlackOrHeavySuspicion = false,
                hasHunterInGame = true,
                hasSeerBlackClaimOnAnyone = true,
                daySpeechCount = 0
            )
        )
    }

    @Test
    fun multiplayerCodecEncodesHunterMadmanAndGuardResults() {
        val encoded = MultiplayerCodec.encodeGuestState(
            com.yagoto12.werewolf.net.GuestSyncState(
                config = GameConfig(
                    totalPlayers = 10,
                    werewolfCount = 2,
                    seerCount = 1,
                    psychicCount = 1,
                    hunterCount = 1,
                    madmanCount = 1
                ),
                phase = GamePhase.DAY_DISCUSSION,
                guestGuardResults = listOf(
                    GuardResult(day = 1, targetId = "ai_1", targetName = "アリス", isGj = true)
                )
            )
        )
        val decoded = MultiplayerCodec.decodeGuestState(encoded)
        assertEquals(10, decoded.config.safeTotalPlayers)
        assertEquals(1, decoded.config.safeHunterCount)
        assertEquals(1, decoded.config.safeMadmanCount)
        assertEquals(1, decoded.guestGuardResults.size)
        assertTrue(decoded.guestGuardResults.first().isGj)
    }

    @Test
    fun fourHumanRosterDeduplicatesIdenticalNamesAndBuildsCorrectAiCount() {
        val existing = mutableSetOf("あなた")
        val guest1Name = WerewolfRoster.deduplicateHumanName("あなた", existing)
        existing.add(guest1Name)
        val guest2Name = WerewolfRoster.deduplicateHumanName("あなた", existing)
        existing.add(guest2Name)
        val guest3Name = WerewolfRoster.deduplicateHumanName("タロウ", existing)
        assertEquals("あなた2", guest1Name)
        assertEquals("あなた3", guest2Name)
        assertEquals("タロウ", guest3Name)

        val players = WerewolfRoster.createPlayers(
            config = GameConfig(totalPlayers = 8, werewolfCount = 2, seerCount = 1),
            hostName = "あなた",
            guestPlayers = listOf(
                "guest" to "あなた",
                "guest_2" to "あなた",
                "guest_3" to "タロウ"
            )
        )
        assertEquals(8, players.size)
        val humans = players.filter { it.isHuman }
        assertEquals(4, humans.size)
        assertEquals(listOf("あなた", "あなた2", "あなた3", "タロウ"), humans.map { it.name })
        assertEquals(4, players.count { !it.isHuman })
    }

    @Test
    fun maskPlayersForGuestPreservesOnlyViewerRole() {
        val players = listOf(
            Player(WerewolfRoster.HOST_PLAYER_ID, "親", true, "", Role.WEREWOLF, true),
            Player("guest", "子1", true, "", Role.SEER, true),
            Player("guest_2", "子2", true, "", Role.HUNTER, true),
            Player("guest_3", "子3", true, "", Role.PSYCHIC, true),
            Player("ai_1", "アリス", false, "", Role.MADMAN, true)
        )
        val maskedForGuest2 = MultiplayerCodec.maskPlayersForGuest(
            players = players,
            phase = GamePhase.DAY_DISCUSSION,
            viewerId = "guest_2"
        )
        assertEquals(Role.HUNTER, maskedForGuest2.first { it.id == "guest_2" }.role)
        assertEquals(Role.VILLAGER, maskedForGuest2.first { it.id == "guest" }.role)
        assertEquals(Role.VILLAGER, maskedForGuest2.first { it.id == "guest_3" }.role)
        assertEquals(Role.VILLAGER, maskedForGuest2.first { it.id == WerewolfRoster.HOST_PLAYER_ID }.role)
        assertEquals(Role.VILLAGER, maskedForGuest2.first { it.id == "ai_1" }.role)
    }

    @Test
    fun nfcHandshakePayloadRoundTripsWifiDirectCredentials() {
        val payload = NfcHandshakePayload(
            ip = "192.168.49.1",
            port = 45777,
            hostName = "親機タロウ",
            transport = "WIFI_DIRECT",
            ssid = "DIRECT-XY-Werewolf",
            passphrase = "secret-pass-123"
        )
        val parsed = NfcHandshakePayload.fromJson(payload.toCompactJson())
        assertNotNull(parsed)
        assertEquals("192.168.49.1", parsed?.ip)
        assertEquals(45777, parsed?.port)
        assertEquals("親機タロウ", parsed?.hostName)
        assertEquals("WIFI_DIRECT", parsed?.transport)
        assertEquals("DIRECT-XY-Werewolf", parsed?.ssid)
        assertEquals("secret-pass-123", parsed?.passphrase)
    }

    @Test
    fun twelvePlayerConfigAssignsBakerAndLoversAndLoverWinsWhenBothSurvive() {
        val config = GameConfig(
            totalPlayers = 12,
            werewolfCount = 3,
            seerCount = 1,
            psychicCount = 1,
            hunterCount = 1,
            madmanCount = 1,
            bakerCount = 1,
            loversCount = 2
        )
        val players = WerewolfRoster.createPlayers(config = config)
        assertEquals(12, players.size)
        assertEquals(3, players.count { it.role == Role.WEREWOLF })
        assertEquals(1, players.count { it.role == Role.BAKER })
        assertEquals(2, players.count { it.role == Role.LOVER })
        assertEquals(1, players.count { it.role == Role.MADMAN })
        assertEquals(2, players.count { it.role == Role.VILLAGER })

        // Lover wins when all wolves are dead and both lovers are alive
        val endPlayers = players.map {
            if (it.role == Role.WEREWOLF) it.copy(isAlive = false) else it
        }
        assertEquals(Winner.LOVERS, WerewolfRoster.checkWinner(endPlayers))

        // Chain death: if one lover dies, the other lover dies too
        val firstLoverId = players.first { it.role == Role.LOVER }.id
        val oneLoverDead = players.map {
            if (it.id == firstLoverId) it.copy(isAlive = false) else it
        }
        val (afterChain, chainDead) = WerewolfRoster.applyLoverChainDeaths(oneLoverDead)
        assertEquals(1, chainDead.size)
        assertEquals(0, afterChain.count { it.role == Role.LOVER && it.isAlive })
    }

    @Test
    fun offTopicPhilosophyDetectorCatchesAirAndWhatTangents() {
        val airTangent = RepetitionDetector.detectOffTopicPhilosophy("そもそも空気とは何かを考える必要があるよね。")
        assertTrue(airTangent.isLooping)

        val whatTangent = RepetitionDetector.detectOffTopicPhilosophy("何とは何か、本質的な意味を突き詰めたい。")
        assertTrue(whatTangent.isLooping)

        val normalSpeech = RepetitionDetector.detectOffTopicPhilosophy("ボブが昨日アリスに投票した理由が気になるな。")
        assertFalse(normalSpeech.isLooping)
    }

    @Test
    fun ramAdjustmentAddsOneGbAndSupportsThreeGbCoCompute() {
        val rawThreeGb = 3L * GemmaModelConfig.ONE_GB_BYTES
        val adjusted = GemmaModelConfig.adjustReportedRamBytes(rawThreeGb)
        assertEquals(4L * GemmaModelConfig.ONE_GB_BYTES, adjusted)
        assertTrue(GemmaModelConfig.supportsGuestCoCompute(adjusted))
        assertTrue(GemmaModelConfig.supportsGuestCoCompute(rawThreeGb))
    }

    @Test
    fun multiplayerCodecMasksLoversAndRoundTripsNightChatState() {
        val players = listOf(
            Player(WerewolfRoster.HOST_PLAYER_ID, "親", true, "", Role.LOVER, true),
            Player("guest", "子1", true, "", Role.LOVER, true),
            Player("ai_1", "アリス", false, "", Role.WEREWOLF, true)
        )
        val masked = MultiplayerCodec.maskPlayersForGuest(players, GamePhase.NIGHT_ACTION, viewerId = "guest")
        assertEquals(Role.LOVER, masked.first { it.id == WerewolfRoster.HOST_PLAYER_ID }.role)
        assertEquals(Role.LOVER, masked.first { it.id == "guest" }.role)
        assertEquals(Role.VILLAGER, masked.first { it.id == "ai_1" }.role)

        val encoded = MultiplayerCodec.encodeGuestState(
            com.yagoto12.werewolf.net.GuestSyncState(
                viewerPlayerId = "guest",
                config = GameConfig(totalPlayers = 12, bakerCount = 1, loversCount = 2),
                phase = GamePhase.NIGHT_ACTION,
                nightSubPhase = NightSubPhase.NIGHT_CHAT,
                players = players,
                nightChatChannel = NightChatChannel.LOVER,
                nightChatMessages = listOf(
                    NightChatMessage(1L, NightChatChannel.LOVER, WerewolfRoster.HOST_PLAYER_ID, "親", "明日どう動こう？")
                ),
                nightTimerSeconds = 10,
                nightExtensionUsed = true,
                nightSelectedTargetId = "ai_1",
                nightCanSelectTarget = true,
                nightVibrateTrigger = 1
            )
        )
        val decoded = MultiplayerCodec.decodeGuestState(encoded)
        assertEquals(12, decoded.config.safeTotalPlayers)
        assertEquals(1, decoded.config.safeBakerCount)
        assertEquals(2, decoded.config.safeLoversCount)
        assertEquals(NightChatChannel.LOVER, decoded.nightChatChannel)
        assertEquals(1, decoded.nightChatMessages.size)
        assertEquals(10, decoded.nightTimerSeconds)
        assertTrue(decoded.nightExtensionUsed)
        assertEquals("ai_1", decoded.nightSelectedTargetId)
        assertTrue(decoded.nightCanSelectTarget)
        assertEquals(1, decoded.nightVibrateTrigger)
    }

    @Test
    fun multiplayerPairingBiasPairsBothHumansWhenBoostIsEnabled() {
        val config = GameConfig(
            totalPlayers = 8,
            werewolfCount = 2,
            seerCount = 1,
            loversCount = 2
        )
        var baselineWolfPairs = 0
        var boostedWolfPairs = 0
        var baselineLoverPairs = 0
        var boostedLoverPairs = 0
        for (seed in 1..400) {
            val base = WerewolfRoster.createPlayers(
                config = config,
                random = Random(seed),
                guestPlayers = listOf("guest" to "子1"),
                humanPairingBoostProb = 0.0f
            )
            if (base.count { it.isHuman && it.role == Role.WEREWOLF } == 2) baselineWolfPairs++
            if (base.count { it.isHuman && it.role == Role.LOVER } == 2) baselineLoverPairs++

            val boosted = WerewolfRoster.createPlayers(
                config = config,
                random = Random(seed),
                guestPlayers = listOf("guest" to "子1"),
                humanPairingBoostProb = 1.0f
            )
            if (boosted.count { it.isHuman && it.role == Role.WEREWOLF } == 2) boostedWolfPairs++
            if (boosted.count { it.isHuman && it.role == Role.LOVER } == 2) boostedLoverPairs++
        }
        assertTrue(boostedWolfPairs > baselineWolfPairs)
        assertTrue(boostedLoverPairs > baselineLoverPairs)
    }

    @Test
    fun incrementalLogAndNightMessageCodecsRoundTrip() {
        val log = GameLogEntry(
            id = 42L,
            type = LogEntryType.SPEECH,
            speakerName = "アリス",
            speakerId = "ai_1",
            text = "2日目の占いCO！ボブは人間だったよ。",
            isStreaming = true
        )
        val decodedLog = MultiplayerCodec.decodeLogUpsert(MultiplayerCodec.encodeLogUpsert(log))
        assertEquals(log, decodedLog)

        val nightMsg = NightChatMessage(
            id = 7L,
            channel = NightChatChannel.WEREWOLF,
            speakerId = "ai_2",
            speakerName = "ボブ",
            text = "明日は潜伏しつつチャーリーを狙おう！"
        )
        val decodedNight = MultiplayerCodec.decodeNightMessage(MultiplayerCodec.encodeNightMessage(nightMsg))
        assertEquals(nightMsg, decodedNight)
    }

    @Test
    fun suspicionQuestionDetectsAddressedAiAndGuaranteesConcreteSuspectAnswer() {
        val players = listOf(
            Player(WerewolfRoster.HOST_PLAYER_ID, "あなた", true, "", Role.VILLAGER, true),
            Player("ai_1", "アリス", false, "", Role.SEER, true),
            Player("ai_2", "ボブ", false, "", Role.WEREWOLF, true),
            Player("ai_3", "チャーリー", false, "", Role.VILLAGER, true)
        )
        val match = WerewolfRoster.detectSuspicionQuestion("アリス、誰が怪しい？", players)
        assertNotNull(match)
        assertEquals(listOf("ai_1"), match?.addressedAiIds)

        val vagueAnswer = WerewolfRoster.ensureSuspicionAnswer(
            rawSpeech = "うーん、まだよく分からないな。",
            speakerId = "ai_1",
            alivePlayers = players,
            random = Random(7)
        )
        assertTrue(players.filter { it.id != "ai_1" }.any { vagueAnswer.contains(it.name) })

        val lynchOpinion = WerewolfRoster.ensureLynchOpinionSpeech(
            rawSpeech = "",
            speakerId = "ai_1",
            alivePlayers = players,
            random = Random(3)
        )
        assertTrue(players.filter { it.id != "ai_1" }.any { lynchOpinion.contains(it.name) })
    }

    @Test
    fun gemma31bIsGuestOnlyAndHostSelectableExcludesIt() {
        val g3 = com.yagoto12.werewolf.llm.GemmaModelVariant.G3_1B
        assertTrue(g3.guestOnly)
        assertFalse(com.yagoto12.werewolf.llm.GemmaModelVariant.hostSelectableEntries.contains(g3))
        assertTrue(com.yagoto12.werewolf.llm.GemmaModelVariant.hostSelectableEntries.contains(com.yagoto12.werewolf.llm.GemmaModelVariant.E2B))
    }

    @Test
    fun assignAiComputeOwnersGivesGuestTwoToFourAndSplitsPairs() {
        val players = listOf(
            Player(WerewolfRoster.HOST_PLAYER_ID, "親機", true, "", Role.VILLAGER, true),
            Player(WerewolfRoster.GUEST_PLAYER_ID, "子機", true, "", Role.VILLAGER, true),
            Player("ai_1", "アリス", false, "", Role.WEREWOLF, true),
            Player("ai_2", "ボブ", false, "", Role.WEREWOLF, true),
            Player("ai_3", "チャーリー", false, "", Role.LOVER, true),
            Player("ai_4", "デイジー", false, "", Role.LOVER, true),
            Player("ai_5", "エレン", false, "", Role.VILLAGER, true),
            Player("ai_6", "フランク", false, "", Role.VILLAGER, true)
        )

        val noWorker = WerewolfRoster.assignAiComputeOwners(players, emptyList(), random = Random(1))
        assertTrue(noWorker.values.all { it == WerewolfRoster.HOST_DEVICE_ID })

        var splitCountZeroBoost = 0
        var splitCountHighBoost = 0
        val trials = 200
        for (seed in 0 until trials) {
            val ownersBase = WerewolfRoster.assignAiComputeOwners(
                players = players,
                aiWorkerDeviceIds = listOf("conn_1"),
                splitPairBoostProb = 0f,
                random = Random(seed)
            )
            val guestCount = ownersBase.values.count { it == "conn_1" }
            assertTrue("Expected 2..4 AIs on guest worker, got $guestCount", guestCount in 2..4)
            if (ownersBase["ai_1"] != ownersBase["ai_2"]) splitCountZeroBoost++

            val ownersBoost = WerewolfRoster.assignAiComputeOwners(
                players = players,
                aiWorkerDeviceIds = listOf("conn_1"),
                splitPairBoostProb = 0.8f,
                random = Random(seed)
            )
            val guestCountBoost = ownersBoost.values.count { it == "conn_1" }
            assertTrue("Expected 2..4 AIs on guest worker after boost, got $guestCountBoost", guestCountBoost in 2..4)
            if (ownersBoost["ai_1"] != ownersBoost["ai_2"]) splitCountHighBoost++
        }
        assertTrue(
            "Expected split pair boost to increase split count ($splitCountHighBoost > $splitCountZeroBoost)",
            splitCountHighBoost > splitCountZeroBoost
        )
    }

    @Test
    fun preset12CListeningMadmanAssignsExactRolesAndFoxWinConditionWorks() {
        val config = GameConfig.preset12CListeningMadman()
        assertTrue(config.is12CListeningMadman)
        assertEquals(12, config.safeTotalPlayers)
        assertEquals(3, config.villagerCount)

        val guests = (1..7).map { idx -> WerewolfRoster.GUEST_PLAYER_IDS[idx - 1] to "プレイヤー$idx" }
        val players = WerewolfRoster.createPlayers(
            config = config,
            hostName = "ホスト",
            guestPlayers = guests,
            random = Random(123)
        )
        assertEquals(12, players.size)
        assertEquals(8, players.count { it.isHuman })
        assertEquals(4, players.count { !it.isHuman })
        assertEquals(2, players.count { it.role == Role.WEREWOLF })
        assertEquals(1, players.count { it.role == Role.SEER })
        assertEquals(1, players.count { it.role == Role.PSYCHIC })
        assertEquals(1, players.count { it.role == Role.HUNTER })
        assertEquals(1, players.count { it.role == Role.LISTENING_MADMAN })
        assertEquals(2, players.count { it.role == Role.FREEMASON })
        assertEquals(1, players.count { it.role == Role.FOX })
        assertEquals(3, players.count { it.role == Role.VILLAGER })

        // Fox wins when all werewolves are dead and Fox is alive
        val wolvesDeadFoxAlive = players.map {
            if (it.role == Role.WEREWOLF) it.copy(isAlive = false) else it
        }
        assertEquals(Winner.FOX, WerewolfRoster.checkWinner(wolvesDeadFoxAlive))

        // Villagers win when both wolves and Fox are dead
        val wolvesAndFoxDead = players.map {
            if (it.role == Role.WEREWOLF || it.role == Role.FOX) it.copy(isAlive = false) else it
        }
        assertEquals(Winner.VILLAGERS, WerewolfRoster.checkWinner(wolvesAndFoxDead))

        // 12C knowledge dataset includes wiki source & role strategies
        assertTrue(WerewolfKnowledgeDataset.SOURCES.any { it.url.contains("wikiwiki.jp/torojin/12C") })
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.FOX, config).contains("妖狐"))
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.LISTENING_MADMAN, config).contains("聴狂人"))
        assertTrue(WerewolfKnowledgeDataset.buildPromptKnowledge(Role.FREEMASON, config).contains("初日FO"))
    }

    @Test
    fun onlineMatchmakingRulesEnforceHostRequirementAndWaitTimers() {
        val base = 1_000_000L
        // No 6GB+ host -> never starts even with 8 players
        val noHostMembers = (1..8).map { i ->
            com.yagoto12.werewolf.net.OnlineLobbyMember("c$i", "P$i", canHost = false, joinedAtMs = base + i * 100L, lastSeenMs = base)
        }
        val noHostEval = com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(noHostMembers, base + 300_000L)
        assertNull(noHostEval.host)
        assertFalse(noHostEval.shouldStartNow)

        // 1 player (with 6GB+ host): 180s (3 min)
        val oneMember = listOf(
            com.yagoto12.werewolf.net.OnlineLobbyMember("c1", "Host", canHost = true, joinedAtMs = base, lastSeenMs = base)
        )
        assertFalse(com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(oneMember, base + 179_000L).shouldStartNow)
        assertTrue(com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(oneMember, base + 180_000L).shouldStartNow)

        // 2..4 players: 120s (2 min)
        val threeMembers = (1..3).map { i ->
            com.yagoto12.werewolf.net.OnlineLobbyMember("c$i", "P$i", canHost = (i == 2), joinedAtMs = base + i * 1000L, lastSeenMs = base)
        }
        val threeEvalBefore = com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(threeMembers, base + 1_000L + 119_000L)
        assertEquals("c2", threeEvalBefore.host?.clientId)
        assertFalse(threeEvalBefore.shouldStartNow)
        assertTrue(com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(threeMembers, base + 1_000L + 120_000L).shouldStartNow)

        // 5..7 players: 90s (1m30s)
        val sixMembers = (1..6).map { i ->
            com.yagoto12.werewolf.net.OnlineLobbyMember("c$i", "P$i", canHost = (i == 1), joinedAtMs = base, lastSeenMs = base)
        }
        assertFalse(com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(sixMembers, base + 89_000L).shouldStartNow)
        assertTrue(com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(sixMembers, base + 90_000L).shouldStartNow)

        // 8 players: instant start (0s)
        val eightMembers = (1..8).map { i ->
            com.yagoto12.werewolf.net.OnlineLobbyMember("c$i", "P$i", canHost = (i == 8), joinedAtMs = base, lastSeenMs = base)
        }
        val eightEval = com.yagoto12.werewolf.net.OnlineMatchmakingRules.evaluateLobby(eightMembers, base)
        assertEquals("c8", eightEval.host?.clientId)
        assertTrue(eightEval.shouldStartNow)
    }

    @Test
    fun spectatorModeCreatesAllAiRosterAndUnmasksAllRolesForSpectatorGuest() {
        val config12 = GameConfig.preset12CListeningMadman()
        val allAiPlayers = WerewolfRoster.createPlayers(
            config = config12,
            spectatorHost = true,
            random = Random(77)
        )
        assertEquals(12, allAiPlayers.size)
        assertEquals(0, allAiPlayers.count { it.isHuman })
        assertEquals(12, allAiPlayers.count { !it.isHuman })
        assertEquals(1, allAiPlayers.count { it.role == Role.FOX })
        assertEquals(1, allAiPlayers.count { it.role == Role.LISTENING_MADMAN })
        assertEquals(2, allAiPlayers.count { it.role == Role.FREEMASON })

        // Spectator viewer sees all roles unmasked even during DAY_DISCUSSION
        val unmaskedForSpectator = MultiplayerCodec.maskPlayersForGuest(
            players = allAiPlayers,
            phase = GamePhase.DAY_DISCUSSION,
            viewerId = "${WerewolfRoster.SPECTATOR_ID_PREFIX}1"
        )
        assertEquals(allAiPlayers.map { it.role }, unmaskedForSpectator.map { it.role })
    }

    @Test
    fun firstNightNoKillAppliesToSoloAndOnlineOnly() {
        assertTrue(WerewolfRoster.shouldStartFromFirstNight(MultiplayerMode.SOLO, isOnlineMatchSession = false))
        assertTrue(WerewolfRoster.shouldStartFromFirstNight(MultiplayerMode.ONLINE_MATCH, isOnlineMatchSession = false))
        assertTrue(WerewolfRoster.shouldStartFromFirstNight(MultiplayerMode.HOST, isOnlineMatchSession = true))
        assertTrue(WerewolfRoster.shouldStartFromFirstNight(MultiplayerMode.GUEST, isOnlineMatchSession = true))
        assertFalse(WerewolfRoster.shouldStartFromFirstNight(MultiplayerMode.HOST, isOnlineMatchSession = false))
        assertFalse(WerewolfRoster.shouldStartFromFirstNight(MultiplayerMode.GUEST, isOnlineMatchSession = false))

        assertTrue(WerewolfRoster.isFirstNightNoKill(day = 1, multiplayerMode = MultiplayerMode.SOLO, isOnlineMatchSession = false))
        assertTrue(WerewolfRoster.isFirstNightNoKill(day = 1, multiplayerMode = MultiplayerMode.HOST, isOnlineMatchSession = true))
        assertFalse(WerewolfRoster.isFirstNightNoKill(day = 2, multiplayerMode = MultiplayerMode.SOLO, isOnlineMatchSession = false))
        assertFalse(WerewolfRoster.isFirstNightNoKill(day = 1, multiplayerMode = MultiplayerMode.HOST, isOnlineMatchSession = false))

        val encoded = MultiplayerCodec.encodeGuestState(
            com.yagoto12.werewolf.net.GuestSyncState(
                config = GameConfig.preset12CListeningMadman(),
                phase = GamePhase.NIGHT_ACTION,
                players = emptyList(),
                isOnlineMatchSession = true
            )
        )
        val decoded = MultiplayerCodec.decodeGuestState(encoded)
        assertTrue(decoded.isOnlineMatchSession)
    }

    @Test
    fun clampConciseSpeechLimitsLengthAndEnsureSeerCoWorksEvenWithoutResult() {
        val verbose = "昨日の議論を振り返ると非常に多くの情報がありましたが、まずボブの発言には一貫性が欠けているように感じられました。さらにチャーリーの投票先もやや不自然であり、人狼陣営の意図が見え隠れしています。したがって今日は慎重に全員のラインを精査するべきだと思います。"
        val clamped = RepetitionDetector.clampConciseSpeech(verbose, maxSentences = 2, maxChars = 85)
        assertTrue(clamped.length <= 85)
        assertTrue(clamped.isNotBlank())

        val noResultCo = WerewolfRoster.ensureSeerCoSpeech("ボブがちょっと怪しいと思うんだよね。", latestResult = null)
        assertTrue(noResultCo.contains("占い師"))

        val withResultCo = WerewolfRoster.ensureSeerCoSpeech(
            "よろしく！",
            latestResult = SeerResult(day = 1, targetId = "ai_2", targetName = "ボブ", isWerewolf = false)
        )
        assertTrue(withResultCo.contains("占い師CO"))
        assertTrue(withResultCo.contains("ボブ"))
    }
}
