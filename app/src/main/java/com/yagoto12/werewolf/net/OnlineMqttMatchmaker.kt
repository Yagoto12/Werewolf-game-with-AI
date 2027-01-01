package com.yagoto12.werewolf.net

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class OnlineLobbyMember(
    val clientId: String,
    val name: String,
    val canHost: Boolean,
    val joinedAtMs: Long,
    val lastSeenMs: Long
)

data class OnlineLobbyEvaluation(
    val members: List<OnlineLobbyMember>,
    val host: OnlineLobbyMember?,
    val earliestJoinedAtMs: Long,
    val elapsedSeconds: Int,
    val targetWaitSeconds: Int,
    val remainingSeconds: Int,
    val shouldStartNow: Boolean
)

/**
 * Pure matchmaking rules for 5G/LTE 12C聴狂 online lobby:
 * 1. At least one 6GB+ device (canHost == true) is required; host is elected from 6GB+ devices.
 * 2. Force-start timing (no 30s floor):
 *    - 8 humans -> immediate start (0s)
 *    - 5..7 humans -> 90s (1m30s)
 *    - 2..4 humans -> 120s (2m)
 *    - 1 human -> 180s (3m)
 */
object OnlineMatchmakingRules {
    const val MAX_ONLINE_HUMANS = 8
    const val STALE_TIMEOUT_MS = 12_000L

    fun electHost(members: List<OnlineLobbyMember>): OnlineLobbyMember? {
        return members
            .filter { it.canHost }
            .minWithOrNull(compareBy<OnlineLobbyMember> { it.joinedAtMs }.thenBy { it.clientId })
    }

    fun computeForceStartWaitSeconds(memberCount: Int): Int {
        return when {
            memberCount >= MAX_ONLINE_HUMANS -> 0
            memberCount >= 5 -> 90
            memberCount >= 2 -> 120
            else -> 180
        }
    }

    fun evaluateLobby(
        members: List<OnlineLobbyMember>,
        nowMs: Long
    ): OnlineLobbyEvaluation {
        val sorted = members
            .sortedWith(compareBy<OnlineLobbyMember> { it.joinedAtMs }.thenBy { it.clientId })
            .take(MAX_ONLINE_HUMANS)
        if (sorted.isEmpty()) {
            return OnlineLobbyEvaluation(
                members = emptyList(),
                host = null,
                earliestJoinedAtMs = nowMs,
                elapsedSeconds = 0,
                targetWaitSeconds = 180,
                remainingSeconds = 180,
                shouldStartNow = false
            )
        }
        val host = electHost(sorted)
        val earliest = sorted.minOf { it.joinedAtMs }
        val elapsedSec = ((nowMs - earliest).coerceAtLeast(0L) / 1000L).toInt()
        val targetSec = computeForceStartWaitSeconds(sorted.size)
        val remainingSec = (targetSec - elapsedSec).coerceAtLeast(0)
        val shouldStart = host != null && (sorted.size >= MAX_ONLINE_HUMANS || elapsedSec >= targetSec)
        return OnlineLobbyEvaluation(
            members = sorted,
            host = host,
            earliestJoinedAtMs = earliest,
            elapsedSeconds = elapsedSec,
            targetWaitSeconds = targetSec,
            remainingSeconds = remainingSec,
            shouldStartNow = shouldStart
        )
    }
}

/**
 * Serverless 5G/LTE online matchmaker & relay using public MQTT brokers over TLS/TCP.
 * Works across carrier CGNAT (docomo / au / SoftBank / Rakuten 5G & LTE) and Wi-Fi.
 */
class OnlineMqttMatchmaker(
    private val playerName: String,
    private val canHost: Boolean,
    private val onLobbyUpdate: (OnlineLobbyEvaluation) -> Unit,
    private val onMatchedAsHost: (
        roomId: String,
        expectedGuestClientIds: List<String>,
        transport: HostTransport
    ) -> Unit,
    private val onMatchedAsGuest: (
        roomId: String,
        hostClientId: String,
        myClientId: String,
        transport: GuestTransport
    ) -> Unit,
    private val onHostIncoming: (clientId: String, type: String, payload: JSONObject) -> Unit,
    private val onGuestIncoming: (type: String, payload: JSONObject) -> Unit,
    private val onStatusMessage: (String) -> Unit,
    private val onDisconnected: (String) -> Unit
) {
    private val clientId = "ww_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    private val joinedAtMs = System.currentTimeMillis()
    private val active = AtomicBoolean(false)
    private val matched = AtomicBoolean(false)
    private val members = ConcurrentHashMap<String, OnlineLobbyMember>()
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    @Volatile
    private var mqttClient: MqttClient? = null

    @Volatile
    private var activeRoomId: String? = null

    @Volatile
    private var isRoomHost: Boolean = false

    fun start() {
        if (!active.compareAndSet(false, true)) return
        ioExecutor.execute {
            connectToFirstAvailableBroker()
        }
    }

    private fun connectToFirstAvailableBroker() {
        onStatusMessage("5G/LTE オンラインロビーへ接続中...")
        var connectedClient: MqttClient? = null
        var lastError: String? = null

        for (brokerUri in BROKER_URIS) {
            if (!active.get()) return
            try {
                val client = MqttClient(brokerUri, clientId, MemoryPersistence())
                val options = MqttConnectOptions().apply {
                    isCleanSession = true
                    connectionTimeout = 8
                    keepAliveInterval = 20
                    isAutomaticReconnect = true
                }
                client.setCallback(object : MqttCallback {
                    override fun connectionLost(cause: Throwable?) {
                        if (active.get()) {
                            onStatusMessage("オンライン接続を再接続中...")
                        }
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        if (!active.get() || topic == null || message == null) return
                        val text = String(message.payload, Charsets.UTF_8)
                        handleMqttMessage(topic, text)
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
                })
                client.connect(options)
                client.subscribe(LOBBY_TOPIC, 0)
                connectedClient = client
                break
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
            }
        }

        if (connectedClient == null) {
            active.set(false)
            onDisconnected("オンラインロビーに接続できませんでした: ${lastError ?: "通信エラー"}")
            return
        }

        mqttClient = connectedClient
        val now = System.currentTimeMillis()
        members[clientId] = OnlineLobbyMember(
            clientId = clientId,
            name = playerName,
            canHost = canHost,
            joinedAtMs = joinedAtMs,
            lastSeenMs = now
        )
        publishLobbyHeartbeat()
        onStatusMessage("5G/LTE 野良マッチング待機中（12C聴狂・最大8人）")

        scheduler.scheduleWithFixedDelay(
            {
                if (!active.get() || matched.get()) return@scheduleWithFixedDelay
                runCatching { tickLobby() }
            },
            0L,
            1000L,
            TimeUnit.MILLISECONDS
        )
    }

    private fun tickLobby() {
        val now = System.currentTimeMillis()
        members[clientId] = OnlineLobbyMember(
            clientId = clientId,
            name = playerName,
            canHost = canHost,
            joinedAtMs = joinedAtMs,
            lastSeenMs = now
        )
        // Prune stale peers
        val cutoff = now - OnlineMatchmakingRules.STALE_TIMEOUT_MS
        members.entries.removeIf { it.key != clientId && it.value.lastSeenMs < cutoff }

        // Heartbeat every ~2 seconds
        if ((now / 1000L) % 2L == 0L) {
            publishLobbyHeartbeat()
        }

        val eval = OnlineMatchmakingRules.evaluateLobby(members.values.toList(), now)
        onLobbyUpdate(eval)

        if (eval.shouldStartNow && eval.host?.clientId == clientId) {
            if (matched.compareAndSet(false, true)) {
                val roomId = "r_${UUID.randomUUID().toString().replace("-", "").take(10)}"
                val memberIds = eval.members.map { it.clientId }
                enterRoomAsHost(roomId, memberIds)
            }
        }
    }

    private fun publishLobbyHeartbeat() {
        val payload = JSONObject().apply {
            put("action", "HEARTBEAT")
            put("clientId", clientId)
            put("name", playerName)
            put("canHost", canHost)
            put("joinedAtMs", joinedAtMs)
        }
        publishRaw(LOBBY_TOPIC, payload.toString())
    }

    private fun handleMqttMessage(topic: String, body: String) {
        if (topic == LOBBY_TOPIC) {
            handleLobbyMessage(body)
            return
        }
        val roomId = activeRoomId ?: return
        val roomPrefix = "$ROOM_TOPIC_PREFIX$roomId/"
        if (!topic.startsWith(roomPrefix)) return
        val sub = topic.removePrefix(roomPrefix)
        val envelope = MultiplayerCodec.decodeEnvelope(body) ?: return

        if (isRoomHost && sub.startsWith("c2h/")) {
            val senderClientId = sub.removePrefix("c2h/")
            if (senderClientId.isNotBlank() && senderClientId != clientId) {
                onHostIncoming(senderClientId, envelope.first, envelope.second)
            }
        } else if (!isRoomHost && (sub == "h2c/$clientId" || sub == "h2c/all")) {
            onGuestIncoming(envelope.first, envelope.second)
        }
    }

    private fun handleLobbyMessage(body: String) {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return
        val action = obj.optString("action")
        val senderId = obj.optString("clientId")
        if (senderId.isBlank()) return

        when (action) {
            "HEARTBEAT" -> {
                if (matched.get()) return
                val now = System.currentTimeMillis()
                val existing = members[senderId]
                val joined = obj.optLong("joinedAtMs", now).coerceAtMost(now)
                members[senderId] = OnlineLobbyMember(
                    clientId = senderId,
                    name = obj.optString("name", "プレイヤー"),
                    canHost = obj.optBoolean("canHost", false),
                    joinedAtMs = existing?.joinedAtMs?.coerceAtMost(joined) ?: joined,
                    lastSeenMs = now
                )
            }

            "LEAVE" -> {
                members.remove(senderId)
            }

            "MATCH_START" -> {
                if (matched.get()) return
                val roomId = obj.optString("roomId")
                val hostId = obj.optString("hostClientId")
                val arr = obj.optJSONArray("memberClientIds") ?: return
                val memberIds = buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i)
                        if (id.isNotBlank()) add(id)
                    }
                }
                if (roomId.isBlank() || hostId.isBlank() || clientId !in memberIds) return
                if (hostId == clientId) return
                if (matched.compareAndSet(false, true)) {
                    enterRoomAsGuest(roomId, hostId)
                }
            }
        }
    }

    private fun enterRoomAsHost(roomId: String, memberIds: List<String>) {
        activeRoomId = roomId
        isRoomHost = true
        val client = mqttClient ?: return
        ioExecutor.execute {
            runCatching {
                client.unsubscribe(LOBBY_TOPIC)
                client.subscribe("$ROOM_TOPIC_PREFIX$roomId/c2h/+", 1)
            }
            val startMsg = JSONObject().apply {
                put("action", "MATCH_START")
                put("roomId", roomId)
                put("hostClientId", clientId)
                put("memberClientIds", JSONArray().apply { memberIds.forEach { put(it) } })
            }
            // Publish twice for reliability over mobile networks
            publishRaw(LOBBY_TOPIC, startMsg.toString(), qos = 1)

            val guestIds = memberIds.filter { it != clientId }
            val transport = object : HostTransport {
                override fun sendToClient(clientId: String, type: String, payload: JSONObject) {
                    val encoded = MultiplayerCodec.encodeEnvelope(type, payload)
                    publishRaw("$ROOM_TOPIC_PREFIX$roomId/h2c/$clientId", encoded, qos = 1)
                }

                override fun broadcast(type: String, payload: JSONObject) {
                    val encoded = MultiplayerCodec.encodeEnvelope(type, payload)
                    publishRaw("$ROOM_TOPIC_PREFIX$roomId/h2c/all", encoded, qos = 1)
                }

                override fun close() {
                    this@OnlineMqttMatchmaker.close()
                }
            }
            onMatchedAsHost(roomId, guestIds, transport)
        }
    }

    private fun enterRoomAsGuest(roomId: String, hostClientId: String) {
        activeRoomId = roomId
        isRoomHost = false
        val client = mqttClient ?: return
        ioExecutor.execute {
            runCatching {
                client.unsubscribe(LOBBY_TOPIC)
                client.subscribe("$ROOM_TOPIC_PREFIX$roomId/h2c/$clientId", 1)
                client.subscribe("$ROOM_TOPIC_PREFIX$roomId/h2c/all", 1)
            }
            val transport = object : GuestTransport {
                override fun send(type: String, payload: JSONObject) {
                    val encoded = MultiplayerCodec.encodeEnvelope(type, payload)
                    publishRaw("$ROOM_TOPIC_PREFIX$roomId/c2h/$clientId", encoded, qos = 1)
                }

                override fun close() {
                    this@OnlineMqttMatchmaker.close()
                }
            }
            onMatchedAsGuest(roomId, hostClientId, clientId, transport)
        }
    }

    private fun publishRaw(topic: String, text: String, qos: Int = 0) {
        ioExecutor.execute {
            try {
                val client = mqttClient ?: return@execute
                if (!client.isConnected) return@execute
                val msg = MqttMessage(text.toByteArray(Charsets.UTF_8)).apply {
                    this.qos = qos
                    isRetained = false
                }
                client.publish(topic, msg)
            } catch (_: Exception) {
                // Ignore transient send errors
            }
        }
    }

    fun close() {
        if (!active.compareAndSet(true, false)) return
        val wasMatched = matched.get()
        scheduler.shutdownNow()
        ioExecutor.execute {
            try {
                val client = mqttClient
                if (client != null && client.isConnected) {
                    if (!wasMatched) {
                        val leave = JSONObject().apply {
                            put("action", "LEAVE")
                            put("clientId", clientId)
                        }
                        runCatching {
                            client.publish(LOBBY_TOPIC, MqttMessage(leave.toString().toByteArray(Charsets.UTF_8)))
                        }
                    }
                    runCatching { client.disconnect(1000L) }
                }
                runCatching { client?.close() }
            } finally {
                mqttClient = null
            }
        }
    }

    companion object {
        private val BROKER_URIS = listOf(
            "ssl://broker.hivemq.com:8883",
            "ssl://broker.emqx.io:8883",
            "tcp://broker.hivemq.com:1883"
        )
        private const val LOBBY_TOPIC = "yagoto12/werewolf_ai/v1/12c_match/lobby"
        private const val ROOM_TOPIC_PREFIX = "yagoto12/werewolf_ai/v1/12c_match/room/"
    }
}
