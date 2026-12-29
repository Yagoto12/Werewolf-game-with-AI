package com.yagoto12.werewolf.game

import org.junit.Assert.assertEquals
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
    fun werewolfSelectionIsRandomAcrossRuns() {
        val chosenIds = (0 until 50).map { seed ->
            WerewolfRoster.createPlayersWithRandomWerewolf(Random(seed))
                .first { it.role == Role.WEREWOLF }.id
        }.toSet()
        assertTrue("Expected multiple distinct players to be chosen as werewolf", chosenIds.size >= 3)
    }

    @Test
    fun checkWinnerRules() {
        val players = WerewolfRoster.createPlayersWithRandomWerewolf(Random(1))
        assertNull(WerewolfRoster.checkWinner(players))

        val werewolfDead = players.map {
            if (it.role == Role.WEREWOLF) it.copy(isAlive = false) else it
        }
        assertEquals(Winner.VILLAGERS, WerewolfRoster.checkWinner(werewolfDead))

        // 1 werewolf + 1 villager alive -> werewolf wins
        val villagers = players.filter { it.role == Role.VILLAGER }
        val oneVillagerLeft = players.map { p ->
            if (p.role == Role.VILLAGER && p.id != villagers.first().id) p.copy(isAlive = false) else p
        }
        assertEquals(Winner.WEREWOLF, WerewolfRoster.checkWinner(oneVillagerLeft))
    }
}
