package com.mena97villalobos.theframer.tv.protocol

internal const val MDNS_ADDRESS = "224.0.0.251"
internal const val MDNS_PORT = 5353

/** The Bonjour service a Samsung TV advertises for its local API (port 8001). */
internal const val SAMSUNG_MDNS_SERVICE = "_samsungmsf._tcp.local"

private const val HEADER_BYTES = 12
private const val TYPE_PTR = 12
private const val CLASS_IN = 1
private const val FLAG_RESPONSE = 0x80
private const val BYTE_MASK = 0xFF
private const val BITS_PER_BYTE = 8
private const val ANSWER_COUNT_OFFSET = 6
private const val ADDITIONAL_COUNT_OFFSET = 10
private const val QUESTION_COUNT_LOW_BYTE = 5

/** A one-question mDNS query: PTR [service], class IN, multicast response. */
internal fun mdnsPtrQuery(service: String = SAMSUNG_MDNS_SERVICE): ByteArray {
    val question = encodeName(service) + uint16(TYPE_PTR) + uint16(CLASS_IN)
    // ID 0, flags 0, one question, no answers.
    val header = ByteArray(HEADER_BYTES).also { it[QUESTION_COUNT_LOW_BYTE] = 1 }
    return header + question
}

/**
 * True when [packet] is an mDNS response with at least one record and mentions the first label of [service].
 * The sender of such a packet is the TV, so its address is the TV's.
 */
internal fun isMdnsAnswerFor(
    packet: ByteArray,
    length: Int = packet.size,
    service: String = SAMSUNG_MDNS_SERVICE,
): Boolean {
    if (length < HEADER_BYTES) return false
    val isResponse = (packet[2].toInt() and FLAG_RESPONSE) != 0
    val records = readUint16(packet, ANSWER_COUNT_OFFSET) + readUint16(packet, ADDITIONAL_COUNT_OFFSET)
    // Name compression only shares suffixes, so the first label is always written out in full.
    val label = encodeLabel(service.substringBefore('.'))
    return isResponse && records > 0 && packet.copyOf(length).containsSequence(label)
}

private fun encodeName(name: String): ByteArray =
    name.split('.').filter { it.isNotEmpty() }.fold(ByteArray(0)) { acc, part -> acc + encodeLabel(part) } +
        byteArrayOf(0)

private fun encodeLabel(label: String): ByteArray {
    val bytes = label.encodeToByteArray()
    return byteArrayOf(bytes.size.toByte()) + bytes
}

private fun uint16(value: Int): ByteArray =
    byteArrayOf((value shr BITS_PER_BYTE).toByte(), (value and BYTE_MASK).toByte())

private fun readUint16(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and BYTE_MASK) shl BITS_PER_BYTE) or (bytes[offset + 1].toInt() and BYTE_MASK)

private fun ByteArray.containsSequence(needle: ByteArray): Boolean =
    (0..size - needle.size).any { start -> needle.indices.all { this[start + it] == needle[it] } }
