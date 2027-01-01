package com.yagoto12.werewolf.net

import com.yagoto12.werewolf.game.AiLearningLogic
import com.yagoto12.werewolf.game.AiLearningSnapshot
import com.yagoto12.werewolf.game.GameConfig
import com.yagoto12.werewolf.game.GameHostMode
import com.yagoto12.werewolf.game.GameLogEntry
import com.yagoto12.werewolf.game.GamePhase
import com.yagoto12.werewolf.game.GuardResult
import com.yagoto12.werewolf.game.LogEntryType
import com.yagoto12.werewolf.game.NightChatChannel
import com.yagoto12.werewolf.game.NightChatMessage
import com.yagoto12.werewolf.game.NightSubPhase
import com.yagoto12.werewolf.game.Player
import com.yagoto12.werewolf.game.PsychicResult
import com.yagoto12.werewolf.game.Role
import com.yagoto12.werewolf.game.SeerResult
import com.yagoto12.werewolf.game.WerewolfRoster
import com.yagoto12.werewolf.game.Winner
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class GuestSyncState(
    val viewerPlayerId: String = WerewolfRoster.GUEST_PLAYER_ID,
    val config: GameConfig = GameConfig(),
    val phase: GamePhase = GamePhase.START,
    val nightSubPhase: NightSubPhase = NightSubPhase.NONE,
    val day: Int = 1,
    val players: List<Player> = emptyList(),
    val logs: List<GameLogEntry> = emptyList(),
    val guestSeerResults: List<SeerResult> = emptyList(),
    val guestPsychicResults: List<PsychicResult> = emptyList(),
    val guestGuardResults: List<GuardResult> = emptyList(),
    val isAiThinking: Boolean = false,
    val activeSpeakerName: String? = null,
    val guestHasVoted: Boolean = false,
    val isAutoChatEnabled: Boolean = true,
    val winner: Winner? = null,
    val isLearning: Boolean = false,
    val latestGameLesson: String? = null,
    val latestGameTone: String? = null,
    val mergedLearning: AiLearningSnapshot = AiLearningSnapshot(),
    val nightChatChannel: NightChatChannel? = null,
    val nightChatMessages: List<NightChatMessage> = emptyList(),
    val nightTimerSeconds: Int = 0,
    val nightExtensionUsed: Boolean = false,
    val nightSelectedTargetId: String? = null,
    val nightCanSelectTarget: Boolean = false,
    val nightVibrateTrigger: Int = 0,
    val isSpectator: Boolean = false,
    val isOnlineMatchSession: Boolean = false
)

object MultiplayerCodec {

    fun encodeEnvelope(type: String, payload: JSONObject): String {
        return JSONObject().apply {
            put("type", type)
            put("payload", payload)
        }.toString()
    }

    fun decodeEnvelope(line: String): Pair<String, JSONObject>? {
        return try {
            val obj = JSONObject(line)
            val type = obj.optString("type")
            val payload = obj.optJSONObject("payload") ?: JSONObject()
            if (type.isEmpty()) null else type to payload
        } catch (_: Exception) {
            null
        }
    }

    fun encodeLogUpsert(entry: GameLogEntry): JSONObject {
        return JSONObject().apply {
            put("id", entry.id)
            put("type", entry.type.name)
            put("speakerName", entry.speakerName ?: "")
            put("speakerId", entry.speakerId ?: "")
            put("text", entry.text)
            put("isStreaming", entry.isStreaming)
        }
    }

    fun decodeLogUpsert(obj: JSONObject): GameLogEntry {
        return GameLogEntry(
            id = obj.optLong("id", 0L),
            type = runCatching { LogEntryType.valueOf(obj.optString("type")) }
                .getOrDefault(LogEntryType.SYSTEM),
            speakerName = obj.optString("speakerName").takeIf { it.isNotBlank() },
            speakerId = obj.optString("speakerId").takeIf { it.isNotBlank() },
            text = obj.optString("text"),
            isStreaming = obj.optBoolean("isStreaming", false)
        )
    }

    fun encodeNightMessage(msg: NightChatMessage): JSONObject {
        return JSONObject().apply {
            put("id", msg.id)
            put("channel", msg.channel.name)
            put("speakerId", msg.speakerId)
            put("speakerName", msg.speakerName)
            put("text", msg.text)
        }
    }

    fun decodeNightMessage(obj: JSONObject): NightChatMessage {
        val channel = runCatching { NightChatChannel.valueOf(obj.optString("channel")) }
            .getOrDefault(NightChatChannel.WEREWOLF)
        return NightChatMessage(
            id = obj.optLong("id", 0L),
            channel = channel,
            speakerId = obj.optString("speakerId"),
            speakerName = obj.optString("speakerName"),
            text = obj.optString("text")
        )
    }

    /**
     * Masks secret roles when sending state to a Guest so the Guest cannot peek at
     * other players' roles before GAME_OVER. Spectators, fellow werewolves, fellow lovers,
     * and fellow freemasons see each other.
     */
    fun maskPlayersForGuest(
        players: List<Player>,
        phase: GamePhase,
        viewerId: String = WerewolfRoster.GUEST_PLAYER_ID
    ): List<Player> {
        if (phase == GamePhase.GAME_OVER || viewerId.startsWith(WerewolfRoster.SPECTATOR_ID_PREFIX)) {
            return players
        }
        val guestRole = players.firstOrNull { it.id == viewerId }?.role
        val guestIsWolf = guestRole == Role.WEREWOLF
        val guestIsLover = guestRole == Role.LOVER
        val guestIsFreemason = guestRole == Role.FREEMASON
        return players.map { p ->
            when {
                p.id == viewerId -> p
                guestIsWolf && p.role == Role.WEREWOLF -> p
                guestIsLover && p.role == Role.LOVER -> p
                guestIsFreemason && p.role == Role.FREEMASON -> p
                else -> p.copy(role = Role.VILLAGER)
            }
        }
    }

    fun encodeGuestState(state: GuestSyncState): JSONObject {
        val maskedPlayers = maskPlayersForGuest(state.players, state.phase, state.viewerPlayerId)
        return JSONObject().apply {
            put("viewerPlayerId", state.viewerPlayerId)
            put("isSpectator", state.isSpectator || state.viewerPlayerId.startsWith(WerewolfRoster.SPECTATOR_ID_PREFIX))
            put("isOnlineMatchSession", state.isOnlineMatchSession)
            put("totalPlayers", state.config.safeTotalPlayers)
            put("werewolfCount", state.config.safeWerewolfCount)
            put("seerCount", state.config.safeSeerCount)
            put("psychicCount", state.config.safePsychicCount)
            put("hunterCount", state.config.safeHunterCount)
            put("madmanCount", state.config.safeMadmanCount)
            put("listeningMadmanCount", state.config.safeListeningMadmanCount)
            put("freemasonCount", state.config.safeFreemasonCount)
            put("foxCount", state.config.safeFoxCount)
            put("bakerCount", state.config.safeBakerCount)
            put("loversCount", state.config.safeLoversCount)
            put("hostMode", state.config.hostMode.name)
            put("phase", state.phase.name)
            put("nightSubPhase", state.nightSubPhase.name)
            put("day", state.day)
            put("isAiThinking", state.isAiThinking)
            put("activeSpeakerName", state.activeSpeakerName ?: "")
            put("guestHasVoted", state.guestHasVoted)
            put("isAutoChatEnabled", state.isAutoChatEnabled)
            put("winner", state.winner?.name ?: "")
            put("isLearning", state.isLearning)
            put("latestGameLesson", state.latestGameLesson ?: "")
            put("latestGameTone", state.latestGameTone ?: "")
            put("mergedLearning", AiLearningLogic.toJsonString(state.mergedLearning))
            put("nightChatChannel", state.nightChatChannel?.name ?: "")
            put("nightTimerSeconds", state.nightTimerSeconds)
            put("nightExtensionUsed", state.nightExtensionUsed)
            put("nightSelectedTargetId", state.nightSelectedTargetId ?: "")
            put("nightCanSelectTarget", state.nightCanSelectTarget)
            put("nightVibrateTrigger", state.nightVibrateTrigger)

            put("nightChatMessages", JSONArray().apply {
                state.nightChatMessages.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("channel", m.channel.name)
                        put("speakerId", m.speakerId)
                        put("speakerName", m.speakerName)
                        put("text", m.text)
                    })
                }
            })

            put("players", JSONArray().apply {
                maskedPlayers.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("isHuman", p.isHuman)
                        put("role", p.role.name)
                        put("isAlive", p.isAlive)
                        put("colorIdx", p.avatarColorIndex)
                    })
                }
            })

            put("logs", JSONArray().apply {
                state.logs.forEach { entry ->
                    put(JSONObject().apply {
                        put("id", entry.id)
                        put("type", entry.type.name)
                        put("speakerName", entry.speakerName ?: "")
                        put("speakerId", entry.speakerId ?: "")
                        put("text", entry.text)
                        put("isStreaming", entry.isStreaming)
                    })
                }
            })

            put("guestSeerResults", JSONArray().apply {
                state.guestSeerResults.forEach { r ->
                    put(JSONObject().apply {
                        put("day", r.day)
                        put("targetId", r.targetId)
                        put("targetName", r.targetName)
                        put("isWerewolf", r.isWerewolf)
                    })
                }
            })

            put("guestPsychicResults", JSONArray().apply {
                state.guestPsychicResults.forEach { r ->
                    put(JSONObject().apply {
                        put("day", r.day)
                        put("targetId", r.targetId)
                        put("targetName", r.targetName)
                        put("isWerewolf", r.isWerewolf)
                    })
                }
            })

            put("guestGuardResults", JSONArray().apply {
                state.guestGuardResults.forEach { r ->
                    put(JSONObject().apply {
                        put("day", r.day)
                        put("targetId", r.targetId)
                        put("targetName", r.targetName)
                        put("isGj", r.isGj)
                    })
                }
            })
        }
    }

    fun decodeGuestState(obj: JSONObject): GuestSyncState {
        val viewerPlayerId = obj.optString("viewerPlayerId").ifBlank { WerewolfRoster.GUEST_PLAYER_ID }
        val hostMode = runCatching { GameHostMode.valueOf(obj.optString("hostMode")) }
            .getOrDefault(GameHostMode.PARENT_DEVICE)
        val config = GameConfig(
            totalPlayers = obj.optInt("totalPlayers", 5),
            werewolfCount = obj.optInt("werewolfCount", 1),
            seerCount = obj.optInt("seerCount", 1),
            psychicCount = obj.optInt("psychicCount", 0),
            hunterCount = obj.optInt("hunterCount", 0),
            madmanCount = obj.optInt("madmanCount", 0),
            listeningMadmanCount = obj.optInt("listeningMadmanCount", 0),
            freemasonCount = obj.optInt("freemasonCount", 0),
            foxCount = obj.optInt("foxCount", 0),
            bakerCount = obj.optInt("bakerCount", 0),
            loversCount = obj.optInt("loversCount", 0),
            hostMode = hostMode
        )
        val phase = runCatching { GamePhase.valueOf(obj.optString("phase")) }
            .getOrDefault(GamePhase.START)
        val nightSubPhase = runCatching { NightSubPhase.valueOf(obj.optString("nightSubPhase")) }
            .getOrDefault(NightSubPhase.NONE)
        val winner = obj.optString("winner").takeIf { it.isNotBlank() }?.let {
            runCatching { Winner.valueOf(it) }.getOrNull()
        }
        val nightChatChannel = obj.optString("nightChatChannel").takeIf { it.isNotBlank() }?.let {
            runCatching { NightChatChannel.valueOf(it) }.getOrNull()
        }

        val nightChatArr = obj.optJSONArray("nightChatMessages") ?: JSONArray()
        val nightChatMessages = buildList {
            for (i in 0 until nightChatArr.length()) {
                val m = nightChatArr.optJSONObject(i) ?: continue
                val channel = runCatching { NightChatChannel.valueOf(m.optString("channel")) }
                    .getOrDefault(NightChatChannel.WEREWOLF)
                add(
                    NightChatMessage(
                        id = m.optLong("id", i.toLong()),
                        channel = channel,
                        speakerId = m.optString("speakerId"),
                        speakerName = m.optString("speakerName"),
                        text = m.optString("text")
                    )
                )
            }
        }

        val playersArr = obj.optJSONArray("players") ?: JSONArray()
        val players = buildList {
            for (i in 0 until playersArr.length()) {
                val p = playersArr.optJSONObject(i) ?: continue
                add(
                    Player(
                        id = p.optString("id"),
                        name = p.optString("name"),
                        isHuman = p.optBoolean("isHuman", false),
                        personality = "",
                        role = runCatching { Role.valueOf(p.optString("role")) }.getOrDefault(Role.VILLAGER),
                        isAlive = p.optBoolean("isAlive", true),
                        avatarColorIndex = p.optInt("colorIdx", 0)
                    )
                )
            }
        }

        val logsArr = obj.optJSONArray("logs") ?: JSONArray()
        val logs = buildList {
            for (i in 0 until logsArr.length()) {
                val e = logsArr.optJSONObject(i) ?: continue
                add(
                    GameLogEntry(
                        id = e.optLong("id", i.toLong()),
                        type = runCatching { LogEntryType.valueOf(e.optString("type")) }
                            .getOrDefault(LogEntryType.SYSTEM),
                        speakerName = e.optString("speakerName").takeIf { it.isNotBlank() },
                        speakerId = e.optString("speakerId").takeIf { it.isNotBlank() },
                        text = e.optString("text"),
                        isStreaming = e.optBoolean("isStreaming", false)
                    )
                )
            }
        }

        val seerArr = obj.optJSONArray("guestSeerResults") ?: JSONArray()
        val seerResults = buildList {
            for (i in 0 until seerArr.length()) {
                val r = seerArr.optJSONObject(i) ?: continue
                add(
                    SeerResult(
                        day = r.optInt("day", 1),
                        targetId = r.optString("targetId"),
                        targetName = r.optString("targetName"),
                        isWerewolf = r.optBoolean("isWerewolf", false)
                    )
                )
            }
        }

        val psychicArr = obj.optJSONArray("guestPsychicResults") ?: JSONArray()
        val psychicResults = buildList {
            for (i in 0 until psychicArr.length()) {
                val r = psychicArr.optJSONObject(i) ?: continue
                add(
                    PsychicResult(
                        day = r.optInt("day", 1),
                        targetId = r.optString("targetId"),
                        targetName = r.optString("targetName"),
                        isWerewolf = r.optBoolean("isWerewolf", false)
                    )
                )
            }
        }

        val guardArr = obj.optJSONArray("guestGuardResults") ?: JSONArray()
        val guardResults = buildList {
            for (i in 0 until guardArr.length()) {
                val r = guardArr.optJSONObject(i) ?: continue
                add(
                    GuardResult(
                        day = r.optInt("day", 1),
                        targetId = r.optString("targetId"),
                        targetName = r.optString("targetName"),
                        isGj = r.optBoolean("isGj", false)
                    )
                )
            }
        }

        return GuestSyncState(
            viewerPlayerId = viewerPlayerId,
            config = config,
            phase = phase,
            nightSubPhase = nightSubPhase,
            day = obj.optInt("day", 1),
            players = players,
            logs = logs,
            guestSeerResults = seerResults,
            guestPsychicResults = psychicResults,
            guestGuardResults = guardResults,
            isAiThinking = obj.optBoolean("isAiThinking", false),
            activeSpeakerName = obj.optString("activeSpeakerName").takeIf { it.isNotBlank() },
            guestHasVoted = obj.optBoolean("guestHasVoted", false),
            isAutoChatEnabled = obj.optBoolean("isAutoChatEnabled", true),
            winner = winner,
            isLearning = obj.optBoolean("isLearning", false),
            latestGameLesson = obj.optString("latestGameLesson").takeIf { it.isNotBlank() },
            latestGameTone = obj.optString("latestGameTone").takeIf { it.isNotBlank() },
            mergedLearning = AiLearningLogic.fromJsonString(obj.optString("mergedLearning")),
            nightChatChannel = nightChatChannel,
            nightChatMessages = nightChatMessages,
            nightTimerSeconds = obj.optInt("nightTimerSeconds", 0),
            nightExtensionUsed = obj.optBoolean("nightExtensionUsed", false),
            nightSelectedTargetId = obj.optString("nightSelectedTargetId").takeIf { it.isNotBlank() },
            nightCanSelectTarget = obj.optBoolean("nightCanSelectTarget", false),
            nightVibrateTrigger = obj.optInt("nightVibrateTrigger", 0),
            isSpectator = obj.optBoolean("isSpectator", viewerPlayerId.startsWith(WerewolfRoster.SPECTATOR_ID_PREFIX)),
            isOnlineMatchSession = obj.optBoolean("isOnlineMatchSession", false)
        )
    }
}

interface HostTransport {
    fun sendToClient(clientId: String, type: String, payload: JSONObject = JSONObject())
    fun broadcast(type: String, payload: JSONObject = JSONObject())
    fun close()
}

interface GuestTransport {
    fun send(type: String, payload: JSONObject = JSONObject())
    fun close()
}

class HostServer(
    private val maxClients: Int = WerewolfRoster.MAX_HUMAN_PLAYERS - 1,
    private val onClientConnected: (clientId: String) -> Unit,
    private val onMessage: (clientId: String, type: String, payload: JSONObject) -> Unit,
    private val onClientDisconnected: (clientId: String, reason: String) -> Unit
) : HostTransport {
    private data class ClientSession(
        val id: String,
        val socket: Socket,
        val writer: BufferedWriter
    )

    private val running = AtomicBoolean(false)
    private val sendExecutor = Executors.newSingleThreadExecutor()
    private val clients = java.util.concurrent.ConcurrentHashMap<String, ClientSession>()
    private val connSeq = java.util.concurrent.atomic.AtomicInteger(1)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    val connectedCount: Int
        get() = clients.size

    val isAnyClientConnected: Boolean
        get() = clients.isNotEmpty()

    fun start(preferredPort: Int = DEFAULT_PORT): Int {
        close()
        val server = try {
            ServerSocket(preferredPort)
        } catch (_: Exception) {
            ServerSocket(0)
        }
        serverSocket = server
        running.set(true)
        acceptThread = Thread {
            try {
                while (running.get()) {
                    val socket = server.accept()
                    if (!running.get()) {
                        runCatching { socket.close() }
                        break
                    }
                    socket.tcpNoDelay = true
                    val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                    if (clients.size >= maxClients) {
                        runCatching {
                            writer.write(
                                MultiplayerCodec.encodeEnvelope(
                                    "FULL",
                                    JSONObject().put("reason", "満員です（最大4人まで接続できます）")
                                )
                            )
                            writer.newLine()
                            writer.flush()
                            socket.close()
                        }
                        continue
                    }

                    val clientId = "conn_${connSeq.getAndIncrement()}"
                    val session = ClientSession(clientId, socket, writer)
                    clients[clientId] = session
                    onClientConnected(clientId)

                    Thread {
                        try {
                            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                            while (running.get()) {
                                val line = reader.readLine() ?: break
                                val envelope = MultiplayerCodec.decodeEnvelope(line) ?: continue
                                onMessage(clientId, envelope.first, envelope.second)
                            }
                            if (running.get() && clients.remove(clientId) != null) {
                                onClientDisconnected(clientId, "子機との接続が切れました。")
                            }
                        } catch (e: Exception) {
                            if (running.get() && clients.remove(clientId) != null) {
                                onClientDisconnected(clientId, "通信エラー: ${e.message ?: "切断"}")
                            }
                        } finally {
                            runCatching { socket.close() }
                        }
                    }.apply {
                        isDaemon = true
                        start()
                    }
                }
            } catch (_: Exception) {
                // Server socket closed
            }
        }.apply {
            isDaemon = true
            start()
        }
        return server.localPort
    }

    override fun sendToClient(clientId: String, type: String, payload: JSONObject) {
        val session = clients[clientId] ?: return
        val line = MultiplayerCodec.encodeEnvelope(type, payload)
        sendExecutor.execute {
            try {
                session.writer.apply {
                    write(line)
                    newLine()
                    flush()
                }
            } catch (_: Exception) {
                if (running.get() && clients.remove(clientId) != null) {
                    runCatching { session.socket.close() }
                    onClientDisconnected(clientId, "送信に失敗しました。")
                }
            }
        }
    }

    override fun broadcast(type: String, payload: JSONObject) {
        val snapshot = clients.keys.toList()
        snapshot.forEach { clientId ->
            sendToClient(clientId, type, payload)
        }
    }

    override fun close() {
        running.set(false)
        clients.values.forEach { runCatching { it.socket.close() } }
        clients.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    companion object {
        const val DEFAULT_PORT = 45777
    }
}

class GuestClient(
    private val onConnected: () -> Unit,
    private val onMessage: (type: String, payload: JSONObject) -> Unit,
    private val onDisconnected: (reason: String) -> Unit
) : GuestTransport {
    private val running = AtomicBoolean(false)
    private val sendExecutor = Executors.newSingleThreadExecutor()
    private var socket: Socket? = null
    private var writer: BufferedWriter? = null
    private var readThread: Thread? = null

    val isConnected: Boolean
        get() = socket?.isConnected == true && socket?.isClosed == false

    fun connect(ip: String, port: Int) {
        close()
        running.set(true)
        readThread = Thread {
            try {
                val s = Socket()
                s.connect(InetSocketAddress(ip, port), 5000)
                s.tcpNoDelay = true
                socket = s
                writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                onConnected()

                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                while (running.get()) {
                    val line = reader.readLine() ?: break
                    val envelope = MultiplayerCodec.decodeEnvelope(line) ?: continue
                    onMessage(envelope.first, envelope.second)
                }
                if (running.get()) {
                    onDisconnected("親機との接続が切れました。")
                }
            } catch (e: Exception) {
                if (running.get()) {
                    onDisconnected("親機に接続できませんでした: ${e.message ?: "不明なエラー"}")
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    override fun send(type: String, payload: JSONObject) {
        val line = MultiplayerCodec.encodeEnvelope(type, payload)
        sendExecutor.execute {
            try {
                writer?.apply {
                    write(line)
                    newLine()
                    flush()
                }
            } catch (_: Exception) {
                if (running.get()) {
                    onDisconnected("送信に失敗しました。")
                }
            }
        }
    }

    override fun close() {
        running.set(false)
        runCatching { socket?.close() }
        socket = null
        writer = null
    }
}
