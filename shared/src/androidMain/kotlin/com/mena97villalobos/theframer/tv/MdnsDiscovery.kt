package com.mena97villalobos.theframer.tv

import android.content.Context
import android.net.wifi.WifiManager
import com.mena97villalobos.theframer.tv.protocol.MDNS_ADDRESS
import com.mena97villalobos.theframer.tv.protocol.MDNS_PORT
import com.mena97villalobos.theframer.tv.protocol.isMdnsAnswerFor
import com.mena97villalobos.theframer.tv.protocol.mdnsPtrQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException

private const val SEARCH_MILLIS = 3_000L
private const val RECEIVE_SLICE_MILLIS = 250
private const val RECEIVE_BUFFER_BYTES = 9_000
private const val LOCK_TAG = "theframer-mdns"

/**
 * Bonjour query for `_samsungmsf._tcp.local`, listening on port 5353 for 3 s under a multicast lock. Returns the
 * addresses of the hosts that answered. It does not resolve the service: a 2026 Frame names its host
 * `uuid:<id>.local`, which Android's NsdManager never resolved, while the answer's sender is the TV itself.
 */
internal suspend fun discoverSamsungTvsMdns(context: Context): List<String> = withContext(Dispatchers.IO) {
    val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
    val lock = wifi?.createMulticastLock(LOCK_TAG)?.apply {
        setReferenceCounted(false)
        acquire()
    }
    try {
        MulticastSocket(null).use { socket ->
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(MDNS_PORT))
            socket.soTimeout = RECEIVE_SLICE_MILLIS
            val group = InetAddress.getByName(MDNS_ADDRESS)
            socket.joinGroup(InetSocketAddress(group, MDNS_PORT), null)
            val query = mdnsPtrQuery()
            repeat(2) { socket.send(DatagramPacket(query, query.size, group, MDNS_PORT)) }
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
                if (received && isMdnsAnswerFor(packet.data, packet.length)) {
                    packet.address?.hostAddress?.let(hosts::add)
                }
            }
            hosts.toList()
        }
    } finally {
        lock?.release()
    }
}
