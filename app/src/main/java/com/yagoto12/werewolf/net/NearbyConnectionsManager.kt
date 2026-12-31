package com.yagoto12.werewolf.net

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.yagoto12.werewolf.game.WerewolfRoster
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class NearbyPeer(
    val endpointId: String,
    val endpointName: String
)

/**
 * Google Nearby Connections transport (P2P_STAR) for up to 4 players
 * (1 Host + up to 3 Guests) without needing a Wi-Fi router or IP setup.
 */
class NearbyHostTransport(
    context: Context,
    private val maxClients: Int = WerewolfRoster.MAX_HUMAN_PLAYERS - 1,
    private val onClientConnected: (clientId: String) -> Unit,
    private val onMessage: (clientId: String, type: String, payload: JSONObject) -> Unit,
    private val onClientDisconnected: (clientId: String, reason: String) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onError: (String) -> Unit
) : HostTransport {

    private val client: ConnectionsClient = Nearby.getConnectionsClient(context.applicationContext)
    private val connectedEndpoints = ConcurrentHashMap.newKeySet<String>()
    private var advertising = false

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val line = String(bytes, Charsets.UTF_8)
            val envelope = MultiplayerCodec.decodeEnvelope(line) ?: return
            onMessage(endpointId, envelope.first, envelope.second)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            // Byte payloads arrive completely in onPayloadReceived.
        }
    }

    private val lifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (connectedEndpoints.size >= maxClients) {
                client.rejectConnection(endpointId)
                return
            }
            client.acceptConnection(endpointId, payloadCallback)
                .addOnFailureListener { e ->
                    onError("Nearby接続の受け入れに失敗: ${e.message ?: "不明なエラー"}")
                }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connectedEndpoints.add(endpointId)
                    onClientConnected(endpointId)
                }

                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    onStatus("接続が拒否されました。")
                }

                else -> {
                    onError("Nearby接続エラー (code=${result.status.statusCode})")
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (connectedEndpoints.remove(endpointId)) {
                onClientDisconnected(endpointId, "子機とのNearby接続が切れました。")
            }
        }
    }

    fun startAdvertising(endpointName: String) {
        stopAdvertising()
        val options = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .build()
        client.startAdvertising(endpointName, SERVICE_ID, lifecycleCallback, options)
            .addOnSuccessListener {
                advertising = true
                onStatus("Nearby Connectionsで待機中！（最大4人）子機から「$endpointName」を選んでね")
            }
            .addOnFailureListener { e ->
                advertising = false
                onError("Nearby待機の開始に失敗しました: ${e.message ?: "不明なエラー"}")
            }
    }

    private fun stopAdvertising() {
        if (advertising) {
            runCatching { client.stopAdvertising() }
            advertising = false
        }
    }

    override fun sendToClient(clientId: String, type: String, payload: JSONObject) {
        if (!connectedEndpoints.contains(clientId)) return
        val bytes = MultiplayerCodec.encodeEnvelope(type, payload).toByteArray(Charsets.UTF_8)
        client.sendPayload(clientId, Payload.fromBytes(bytes))
            .addOnFailureListener { e ->
                if (connectedEndpoints.remove(clientId)) {
                    runCatching { client.disconnectFromEndpoint(clientId) }
                    onClientDisconnected(clientId, "Nearby送信に失敗: ${e.message ?: "切断"}")
                }
            }
    }

    override fun broadcast(type: String, payload: JSONObject) {
        val targets = connectedEndpoints.toList()
        if (targets.isEmpty()) return
        val bytes = MultiplayerCodec.encodeEnvelope(type, payload).toByteArray(Charsets.UTF_8)
        val nearbyPayload = Payload.fromBytes(bytes)
        client.sendPayload(targets, nearbyPayload)
            .addOnFailureListener { e ->
                onError("Nearby一斉送信に失敗: ${e.message ?: "不明なエラー"}")
            }
    }

    override fun close() {
        stopAdvertising()
        connectedEndpoints.clear()
        runCatching { client.stopAllEndpoints() }
    }

    companion object {
        const val SERVICE_ID = "com.yagoto12.werewolf.nearby"
        val STRATEGY: Strategy = Strategy.P2P_STAR
    }
}

class NearbyGuestTransport(
    context: Context,
    private val onPeersChanged: (List<NearbyPeer>) -> Unit,
    private val onConnected: (hostEndpointName: String) -> Unit,
    private val onMessage: (type: String, payload: JSONObject) -> Unit,
    private val onDisconnected: (reason: String) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onError: (String) -> Unit
) : GuestTransport {

    private val client: ConnectionsClient = Nearby.getConnectionsClient(context.applicationContext)
    private val discoveredPeers = ConcurrentHashMap<String, NearbyPeer>()
    private var discovering = false
    private var connectedHostEndpointId: String? = null
    private var pendingHostName: String = "親機"
    private var targetEndpointNameForAutoConnect: String? = null

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val line = String(bytes, Charsets.UTF_8)
            val envelope = MultiplayerCodec.decodeEnvelope(line) ?: return
            onMessage(envelope.first, envelope.second)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            // Byte payloads arrive completely in onPayloadReceived.
        }
    }

    private val lifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            pendingHostName = info.endpointName.ifBlank { pendingHostName }
            onStatus("「$pendingHostName」と認証中...")
            client.acceptConnection(endpointId, payloadCallback)
                .addOnFailureListener { e ->
                    onError("Nearby接続の受け入れに失敗: ${e.message ?: "不明なエラー"}")
                }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connectedHostEndpointId = endpointId
                    stopDiscovery()
                    onConnected(pendingHostName)
                }

                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    onDisconnected("親機から接続が拒否されました（満員の可能性があります）。")
                }

                else -> {
                    onDisconnected("親機とのNearby接続に失敗しました (code=${result.status.statusCode})")
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (connectedHostEndpointId == endpointId) {
                connectedHostEndpointId = null
                onDisconnected("親機とのNearby接続が切れました。")
            }
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val peer = NearbyPeer(
                endpointId = endpointId,
                endpointName = info.endpointName.ifBlank { "親機" }
            )
            discoveredPeers[endpointId] = peer
            onPeersChanged(discoveredPeers.values.toList())

            val autoTarget = targetEndpointNameForAutoConnect
            if (!autoTarget.isNullOrBlank() &&
                connectedHostEndpointId == null &&
                peer.endpointName == autoTarget
            ) {
                targetEndpointNameForAutoConnect = null
                connectToPeer(peer, localEndpointName = pendingGuestName)
            }
        }

        override fun onEndpointLost(endpointId: String) {
            discoveredPeers.remove(endpointId)
            onPeersChanged(discoveredPeers.values.toList())
        }
    }

    private var pendingGuestName: String = "ゲスト"

    fun startDiscovery(localGuestName: String, autoConnectEndpointName: String? = null) {
        pendingGuestName = localGuestName.ifBlank { "ゲスト" }
        targetEndpointNameForAutoConnect = autoConnectEndpointName
        stopDiscovery()
        discoveredPeers.clear()
        onPeersChanged(emptyList())

        val options = DiscoveryOptions.Builder()
            .setStrategy(NearbyHostTransport.STRATEGY)
            .build()
        client.startDiscovery(NearbyHostTransport.SERVICE_ID, discoveryCallback, options)
            .addOnSuccessListener {
                discovering = true
                onStatus("近くの親機をNearby Connectionsで検索中...")
            }
            .addOnFailureListener { e ->
                discovering = false
                onError("Nearby検索の開始に失敗しました: ${e.message ?: "不明なエラー"}")
            }
    }

    fun connectToPeer(peer: NearbyPeer, localEndpointName: String) {
        pendingGuestName = localEndpointName.ifBlank { "ゲスト" }
        pendingHostName = peer.endpointName
        onStatus("「${peer.endpointName}」に接続中...")
        client.requestConnection(pendingGuestName, peer.endpointId, lifecycleCallback)
            .addOnFailureListener { e ->
                onError("「${peer.endpointName}」への接続リクエストに失敗: ${e.message ?: "不明なエラー"}")
            }
    }

    private fun stopDiscovery() {
        if (discovering) {
            runCatching { client.stopDiscovery() }
            discovering = false
        }
    }

    override fun send(type: String, payload: JSONObject) {
        val hostId = connectedHostEndpointId ?: return
        val bytes = MultiplayerCodec.encodeEnvelope(type, payload).toByteArray(Charsets.UTF_8)
        client.sendPayload(hostId, Payload.fromBytes(bytes))
            .addOnFailureListener { e ->
                connectedHostEndpointId = null
                onDisconnected("Nearby送信に失敗: ${e.message ?: "切断"}")
            }
    }

    override fun close() {
        stopDiscovery()
        connectedHostEndpointId = null
        discoveredPeers.clear()
        runCatching { client.stopAllEndpoints() }
    }
}
