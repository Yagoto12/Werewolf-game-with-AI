package com.yagoto12.werewolf.net

import android.nfc.Tag
import android.nfc.cardemulation.HostApduService
import android.nfc.tech.IsoDep
import android.os.Bundle
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface

object WerewolfNfcProtocol {
    // Custom AID: F0 + ASCII("WEREWOLF") = 9 bytes
    val AID_BYTES = byteArrayOf(
        0xF0.toByte(),
        0x57, 0x45, 0x52, 0x45, 0x57, 0x4F, 0x4C, 0x46
    )

    val STATUS_OK = byteArrayOf(0x90.toByte(), 0x00.toByte())
    val STATUS_NOT_READY = byteArrayOf(0x69.toByte(), 0x85.toByte())
    val STATUS_UNKNOWN = byteArrayOf(0x6F.toByte(), 0x00.toByte())

    fun buildSelectApdu(): ByteArray {
        val header = byteArrayOf(
            0x00.toByte(),
            0xA4.toByte(),
            0x04.toByte(),
            0x00.toByte(),
            AID_BYTES.size.toByte()
        )
        return header + AID_BYTES
    }

    fun isSelectAidCommand(apdu: ByteArray?): Boolean {
        if (apdu == null || apdu.size < 5 + AID_BYTES.size) return false
        if (apdu[0] != 0x00.toByte() || apdu[1] != 0xA4.toByte()) return false
        val len = apdu[4].toInt() and 0xFF
        if (len != AID_BYTES.size || apdu.size < 5 + len) return false
        for (i in AID_BYTES.indices) {
            if (apdu[5 + i] != AID_BYTES[i]) return false
        }
        return true
    }

    fun hasOkStatus(response: ByteArray?): Boolean {
        if (response == null || response.size < 2) return false
        return response[response.size - 2] == STATUS_OK[0] &&
            response[response.size - 1] == STATUS_OK[1]
    }
}

data class NfcHandshakePayload(
    val ip: String,
    val port: Int,
    val hostName: String,
    val transport: String = "WIFI_LAN",
    val ssid: String? = null,
    val passphrase: String? = null
) {
    fun toCompactJson(): String {
        return JSONObject().apply {
            put("i", ip)
            put("p", port)
            put("n", hostName.take(12))
            put("t", transport)
            if (!ssid.isNullOrBlank()) put("s", ssid)
            if (!passphrase.isNullOrBlank()) put("k", passphrase)
        }.toString()
    }

    fun toAddressString(): String = "$ip:$port"

    companion object {
        fun fromJson(raw: String): NfcHandshakePayload? {
            return try {
                val obj = JSONObject(raw)
                val ip = obj.optString("i").trim()
                val port = obj.optInt("p", -1)
                val name = obj.optString("n").trim().ifEmpty { "親機" }
                val transport = obj.optString("t").trim().ifEmpty { "WIFI_LAN" }
                val ssid = obj.optString("s").takeIf { it.isNotBlank() }
                val passphrase = obj.optString("k").takeIf { it.isNotBlank() }
                if (ip.isEmpty() || port !in 1..65535) {
                    null
                } else {
                    NfcHandshakePayload(
                        ip = ip,
                        port = port,
                        hostName = name,
                        transport = transport,
                        ssid = ssid,
                        passphrase = passphrase
                    )
                }
            } catch (_: Exception) {
                null
            }
        }

        fun parseManualAddress(input: String): NfcHandshakePayload? {
            val cleaned = input.trim()
            val idx = cleaned.lastIndexOf(':')
            if (idx <= 0 || idx >= cleaned.lastIndex) return null
            val ip = cleaned.substring(0, idx).trim()
            val port = cleaned.substring(idx + 1).trim().toIntOrNull() ?: return null
            if (ip.isEmpty() || port !in 1..65535) return null
            return NfcHandshakePayload(ip = ip, port = port, hostName = "親機")
        }
    }
}

class WerewolfHceService : HostApduService() {

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (!WerewolfNfcProtocol.isSelectAidCommand(commandApdu)) {
            return WerewolfNfcProtocol.STATUS_UNKNOWN
        }
        val payload = currentPayloadJson ?: return WerewolfNfcProtocol.STATUS_NOT_READY
        val bytes = payload.toByteArray(Charsets.UTF_8)
        return bytes + WerewolfNfcProtocol.STATUS_OK
    }

    override fun onDeactivated(reason: Int) {
        // No persistent state required
    }

    companion object {
        @Volatile
        var currentPayloadJson: String? = null
    }
}

object NfcReaderHelper {
    fun readHostPayload(tag: Tag): NfcHandshakePayload? {
        val isoDep = IsoDep.get(tag) ?: return null
        return try {
            isoDep.connect()
            isoDep.timeout = 2500
            val response = isoDep.transceive(WerewolfNfcProtocol.buildSelectApdu())
            if (!WerewolfNfcProtocol.hasOkStatus(response)) return null
            val body = response.copyOf(response.size - 2)
            NfcHandshakePayload.fromJson(body.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        } finally {
            runCatching { isoDep.close() }
        }
    }
}

object NetworkUtils {
    fun getLocalIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            val candidates = mutableListOf<String>()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        // Prefer wlan/ap interfaces first
                        if (iface.name.contains("wlan", ignoreCase = true) ||
                            iface.name.contains("ap", ignoreCase = true)
                        ) {
                            return host
                        }
                        candidates.add(host)
                    }
                }
            }
            candidates.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }
}
