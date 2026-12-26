package com.mena97villalobos.theframer.tv

import android.content.Context
import android.net.wifi.WifiManager
import com.mena97villalobos.theframer.tv.protocol.SSDP_ADDRESS
import com.mena97villalobos.theframer.tv.protocol.SSDP_PORT
import com.mena97villalobos.theframer.tv.protocol.isSsdpAnswer
import com.mena97villalobos.theframer.tv.protocol.ssdpSearchMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

private const val SEARCH_MILLIS = 3_000L
private const val RECEIVE_SLICE_MILLIS = 250
private const val RECEIVE_BUFFER_BYTES = 2_048
private const val LOCK_TAG = "theframer-ssdp"

/**
 * SSDP M-SEARCH for `urn:samsung.com:device:RemoteControlReceiver:1` (MX 2), listening for 3 s under a multicast
 * lock. Returns the addresses the answers came from, de-duplicated, in the order they answered. Never runs in tests.
 */
internal suspend fun discoverSamsungTvs(context: Context): List<String> = withContext(Dispatchers.IO) {
    val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
    val lock = wifi?.createMulticastLock(LOCK_TAG)?.apply {
        setReferenceCounted(false)
        acquire()
    }
    try {
        DatagramSocket().use { socket ->
            socket.soTimeout = RECEIVE_SLICE_MILLIS
            val message = ssdpSearchMessage().encodeToByteArray()
            val group = InetAddress.getByName(SSDP_ADDRESS)
            // UDP can drop the first datagram; a second one costs nothing.
            repeat(2) { socket.send(DatagramPacket(message, message.size, group, SSDP_PORT)) }
            val hosts = LinkedHashSet<String>()
            val buffer = ByteArray(RECEIVE_BUFFER_BYTES)
            val deadline = System.currentTimeMillis() + SEARCH_MILLIS
            while (System.currentTimeMillis() < deadline) {
                ensureActive()
                val packet = DatagramPacket(buffer, buffer.size)
                val received = try {
                    socket.receive(packet)
                    true
                } catch (_: SocketTimeoutException) {
                    false
                }
                if (received && isSsdpAnswer(packet.data.decodeToString(0, packet.length))) {
                    packet.address?.hostAddress?.let(hosts::add)
                }
            }
            hosts.toList()
        }
    } finally {
        lock?.release()
    }
}
