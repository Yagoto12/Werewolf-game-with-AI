package com.yagoto12.werewolf.net

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat

data class WifiDirectPeer(
    val deviceName: String,
    val deviceAddress: String
)

/**
 * Manages Android Wi-Fi Direct (Wi-Fi P2P) group creation on Host (supporting up to 3 Guests)
 * and peer discovery / group joining on Guest devices.
 */
class WifiDirectManager(
    context: Context,
    private val onHostGroupReady: (ip: String, ssid: String, passphrase: String) -> Unit,
    private val onPeersUpdated: (List<WifiDirectPeer>) -> Unit,
    private val onGuestConnectedToGroupOwner: (groupOwnerIp: String) -> Unit,
    private val onStatusMessage: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val manager: WifiP2pManager? =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false
    private var isHostRole = false
    private var isGuestRole = false
    private var hostGroupReadyNotified = false
    private var guestGroupConnectedNotified = false

    val isSupported: Boolean
        get() = manager != null

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    val mgr = manager ?: return
                    val ch = channel ?: return
                    if (isGuestRole) {
                        mgr.requestPeers(ch) { peerList ->
                            val peers = peerList.deviceList.map { dev ->
                                WifiDirectPeer(
                                    deviceName = dev.deviceName.ifBlank { dev.deviceAddress },
                                    deviceAddress = dev.deviceAddress
                                )
                            }
                            onPeersUpdated(peers)
                        }
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val mgr = manager ?: return
                    val ch = channel ?: return
                    mgr.requestConnectionInfo(ch) { info ->
                        if (info == null || !info.groupFormed) return@requestConnectionInfo
                        val ownerIp = info.groupOwnerAddress?.hostAddress ?: return@requestConnectionInfo
                        if (isHostRole && info.isGroupOwner) {
                            requestHostGroupDetails(ownerIp)
                        } else if (isGuestRole && !info.isGroupOwner && !guestGroupConnectedNotified) {
                            guestGroupConnectedNotified = true
                            onGuestConnectedToGroupOwner(ownerIp)
                        }
                    }
                }

                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED
                    )
                    if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED && (isHostRole || isGuestRole)) {
                        onError("Wi-FiがOFFになっています。Wi-FiをONにしてからWi-Fi Directを使ってね。")
                    }
                }
            }
        }
    }

    private fun ensureInitialized(): Boolean {
        val mgr = manager ?: return false
        if (channel == null) {
            channel = mgr.initialize(appContext, Looper.getMainLooper(), null)
        }
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
        return channel != null
    }

    @SuppressLint("MissingPermission")
    fun startHostGroup() {
        if (!ensureInitialized()) {
            onError("この端末はWi-Fi Directに対応していません。")
            return
        }
        val mgr = manager ?: return
        val ch = channel ?: return
        isHostRole = true
        isGuestRole = false
        hostGroupReadyNotified = false
        guestGroupConnectedNotified = false
        onStatusMessage("Wi-Fi Directグループを作成中...")

        // Remove any stale group first, then create a fresh group for up to 3 guests
        mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                createHostGroupInternal(mgr, ch)
            }

            override fun onFailure(reason: Int) {
                createHostGroupInternal(mgr, ch)
            }
        })
    }

    @SuppressLint("MissingPermission")
    private fun createHostGroupInternal(mgr: WifiP2pManager, ch: WifiP2pManager.Channel) {
        mgr.createGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                mgr.requestConnectionInfo(ch) { info ->
                    val ownerIp = info?.groupOwnerAddress?.hostAddress ?: "192.168.49.1"
                    requestHostGroupDetails(ownerIp)
                }
            }

            override fun onFailure(reason: Int) {
                onError("Wi-Fi Directグループ作成に失敗しました (コード: $reason)。Wi-FiがONか確認してね。")
            }
        })
    }

    @SuppressLint("MissingPermission")
    private fun requestHostGroupDetails(ownerIp: String) {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.requestGroupInfo(ch) { group ->
            if (!hostGroupReadyNotified) {
                hostGroupReadyNotified = true
                val ssid = group?.networkName.orEmpty()
                val pass = group?.passphrase.orEmpty()
                onHostGroupReady(ownerIp, ssid, pass)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startGuestDiscovery() {
        if (!ensureInitialized()) {
            onError("この端末はWi-Fi Directに対応していません。")
            return
        }
        val mgr = manager ?: return
        val ch = channel ?: return
        isHostRole = false
        isGuestRole = true
        guestGroupConnectedNotified = false
        onStatusMessage("Wi-Fi Directで親機を探しています…（NFCタッチでも接続できます）")

        mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                // Peers will arrive via WIFI_P2P_PEERS_CHANGED_ACTION
            }

            override fun onFailure(reason: Int) {
                onStatusMessage("周辺端末の検索を開始できませんでした (コード: $reason)。NFCタッチで接続できます。")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(deviceAddress: String) {
        if (!ensureInitialized()) return
        val mgr = manager ?: return
        val ch = channel ?: return
        guestGroupConnectedNotified = false
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
            groupOwnerIntent = 0
        }
        onStatusMessage("Wi-Fi Directで親機に接続中...")
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                // Connection info will arrive via WIFI_P2P_CONNECTION_CHANGED_ACTION
            }

            override fun onFailure(reason: Int) {
                onError("Wi-Fi Direct接続に失敗しました (コード: $reason)")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectWithCredentials(ssid: String, passphrase: String, fallbackIp: String) {
        if (!ensureInitialized()) return
        val mgr = manager ?: return
        val ch = channel ?: return
        guestGroupConnectedNotified = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val config = WifiP2pConfig.Builder()
                .setNetworkName(ssid)
                .setPassphrase(passphrase)
                .build()
            onStatusMessage("Wi-Fi Directグループ（$ssid）へ自動接続中...")
            mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    // Connection info will arrive via WIFI_P2P_CONNECTION_CHANGED_ACTION
                }

                override fun onFailure(reason: Int) {
                    onError("Wi-Fi Directグループ接続に失敗しました (コード: $reason)。周辺端末一覧から親機を選んでみてね。")
                }
            })
        } else {
            onGuestConnectedToGroupOwner(fallbackIp)
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        isHostRole = false
        isGuestRole = false
        hostGroupReadyNotified = false
        guestGroupConnectedNotified = false
        val mgr = manager
        val ch = channel
        if (mgr != null && ch != null) {
            runCatching { mgr.stopPeerDiscovery(ch, null) }
            runCatching { mgr.removeGroup(ch, null) }
        }
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
    }
}
