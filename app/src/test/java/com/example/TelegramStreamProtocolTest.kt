package com.example

import com.example.stream.Amf0Codec
import com.example.stream.EndpointParseResult
import com.example.stream.FlvVideoCodecHelpers
import com.example.stream.parseRtmpEndpoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class TelegramStreamProtocolTest {

    @Test
    fun parseRtmpEndpointParsesTelegramRtmpsUrlAndCleansWhitespace() {
        val result = parseRtmpEndpoint("  rtmps://dc4-1.rtmp.t.me/s/\n ", " 123456:sample_key_abc \r")
        assertTrue(result is EndpointParseResult.Valid)
        val ep = (result as EndpointParseResult.Valid).endpoint
        assertEquals("rtmps", ep.scheme)
        assertEquals("dc4-1.rtmp.t.me", ep.host)
        assertEquals(443, ep.port)
        assertEquals("s", ep.app)
        assertEquals("123456:sample_key_abc", ep.streamKey)
        assertEquals("rtmps://dc4-1.rtmp.t.me/s", ep.tcUrl)
        assertTrue(ep.isTls)
    }

    @Test
    fun parseRtmpEndpointRejectsBadSchemesAndEmptyInputs() {
        assertTrue(parseRtmpEndpoint("", "key") is EndpointParseResult.Invalid)
        assertTrue(parseRtmpEndpoint("rtmps://dc4-1.rtmp.t.me/s/", "   ") is EndpointParseResult.Invalid)
        assertTrue(parseRtmpEndpoint("https://example.com/s/", "key") is EndpointParseResult.Invalid)
    }

    @Test
    fun parseRtmpEndpointSupportsPlainRtmpAndCustomPort() {
        val result = parseRtmpEndpoint("rtmp://live.example.com:1936/app/sub", "mykey")
        assertTrue(result is EndpointParseResult.Valid)
        val ep = (result as EndpointParseResult.Valid).endpoint
        assertEquals(1936, ep.port)
        assertEquals("app/sub", ep.app)
        assertEquals("rtmp://live.example.com:1936/app/sub", ep.tcUrl)
        assertTrue(!ep.isTls)
    }

    @Test
    fun amf0CodecRoundTripsCommandAndStatusObject() {
        val out = ByteArrayOutputStream()
        Amf0Codec.writeString(out, "onStatus")
        Amf0Codec.writeNumber(out, 5.0)
        Amf0Codec.writeNull(out)
        Amf0Codec.writeObject(
            out,
            linkedMapOf(
                "level" to "status",
                "code" to "NetStream.Publish.Start",
                "ok" to true
            )
        )
        val decoded = Amf0Codec.decodeAll(out.toByteArray())
        assertEquals(4, decoded.size)
        assertEquals(Amf0Codec.AmfValue.StringVal("onStatus"), decoded[0])
        assertEquals(Amf0Codec.AmfValue.NumberVal(5.0), decoded[1])
        assertEquals(Amf0Codec.AmfValue.NullVal, decoded[2])
        val obj = decoded[3] as Amf0Codec.AmfValue.ObjectVal
        assertEquals(Amf0Codec.AmfValue.StringVal("NetStream.Publish.Start"), obj.properties["code"])
        assertEquals(Amf0Codec.AmfValue.BoolVal(true), obj.properties["ok"])
    }

    @Test
    fun flvHelpersBuildAvcSequenceHeaderAndConvertAnnexBToAvcc() {
        val sps = byteArrayOf(0x67, 0x42, 0xC0.toByte(), 0x1F, 0xDA.toByte())
        val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
        val idr = byteArrayOf(0x65, 0x88.toByte(), 0x84.toByte(), 0x01)
        val pFrame = byteArrayOf(0x41, 0x9A.toByte(), 0x22)

        val csd = byteArrayOf(0, 0, 0, 1) + sps + byteArrayOf(0, 0, 1) + pps
        val (extSps, extPps) = FlvVideoCodecHelpers.extractSpsPps(csd)
        assertArrayEquals(sps, extSps)
        assertArrayEquals(pps, extPps)

        val seq = FlvVideoCodecHelpers.buildAvcSequenceHeader(sps, pps)
        assertEquals(0x17, seq[0].toInt() and 0xFF)
        assertEquals(0x00, seq[1].toInt() and 0xFF)
        assertEquals(0x01, seq[5].toInt() and 0xFF) // configurationVersion
        assertEquals(0x42, seq[6].toInt() and 0xFF) // profile

        val idrAnnexB = byteArrayOf(0, 0, 0, 1) + sps + byteArrayOf(0, 0, 0, 1) + idr
        val idrPacket = FlvVideoCodecHelpers.buildAvcVideoPacket(idrAnnexB, 0, idrAnnexB.size)
        assertNotNull(idrPacket)
        assertEquals(0x17, idrPacket!![0].toInt() and 0xFF) // keyframe
        assertEquals(0x01, idrPacket[1].toInt() and 0xFF) // NALU
        assertEquals(idr.size, idrPacket[8].toInt() and 0xFF) // 4-byte BE length LSB

        val pAnnexB = byteArrayOf(0, 0, 1) + pFrame
        val pPacket = FlvVideoCodecHelpers.buildAvcVideoPacket(pAnnexB, 0, pAnnexB.size)
        assertNotNull(pPacket)
        assertEquals(0x27, pPacket!![0].toInt() and 0xFF) // inter frame

        // Config-only buffer returns null
        assertNull(FlvVideoCodecHelpers.buildAvcVideoPacket(csd, 0, csd.size))
    }

    @Test
    fun flvHelpersBuildValidAacSequenceAndRawPackets() {
        val seq = FlvVideoCodecHelpers.buildAacSequenceHeader()
        assertArrayEquals(byteArrayOf(0xAF.toByte(), 0x00, 0x12, 0x10), seq)
        val raw = FlvVideoCodecHelpers.buildAacRawPacket(byteArrayOf(0x21, 0x10, 0x04))
        assertArrayEquals(byteArrayOf(0xAF.toByte(), 0x01, 0x21, 0x10, 0x04), raw)
    }

    @Test
    fun parseRtmpEndpointSplitsCombinedUrlWhenKeyFieldIsEmpty() {
        val result = parseRtmpEndpoint("rtmps://dc4-1.rtmp.t.me/s/123456:fake_key_xyz", "")
        assertTrue(result is EndpointParseResult.Valid)
        val ep = (result as EndpointParseResult.Valid).endpoint
        assertEquals("s", ep.app)
        assertEquals("123456:fake_key_xyz", ep.streamKey)
        assertEquals("rtmps://dc4-1.rtmp.t.me/s", ep.tcUrl)
    }

    @Test
    fun splitAnnexBPreservesLegitimateTrailingZeroBytesInNalUnits() {
        val spsEndingZero = byteArrayOf(0x67, 0x42, 0xC0.toByte(), 0x1F, 0x00)
        val ppsEndingZero = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x00)
        val annexB = byteArrayOf(0, 0, 0, 1) + spsEndingZero + byteArrayOf(0, 0, 0, 1) + ppsEndingZero
        val nals = FlvVideoCodecHelpers.splitAnnexBNalUnits(annexB)
        assertEquals(2, nals.size)
        assertArrayEquals(spsEndingZero, nals[0])
        assertArrayEquals(ppsEndingZero, nals[1])
    }

    @Test
    fun rtmpClientCompletesHandshakeConnectCreateStreamPublishAgainstMockServer() {
        val server = java.net.ServerSocket(0)
        val port = server.localPort
        val receivedCommands = mutableListOf<String>()
        var gotVideoHeader = false
        var gotAudioHeader = false

        val serverThread = Thread {
            server.use { ss ->
                ss.accept().use { sock ->
                    val inp = java.io.BufferedInputStream(sock.getInputStream())
                    val out = java.io.BufferedOutputStream(sock.getOutputStream())
                    // C0 + C1
                    val c0 = inp.read()
                    assertEquals(3, c0)
                    val c1 = ByteArray(1536)
                    var read = 0
                    while (read < 1536) read += inp.read(c1, read, 1536 - read)
                    // Send S0 + S1 + S2
                    out.write(3)
                    out.write(c1)
                    out.write(c1)
                    out.flush()
                    // Read C2
                    read = 0
                    val c2 = ByteArray(1536)
                    while (read < 1536) read += inp.read(c2, read, 1536 - read)

                    // Minimal chunk reader for test (client sets chunk size 4096)
                    var chunkSize = 128
                    fun readChunkMsg(): Pair<Int, ByteArray>? {
                        val b0 = inp.read()
                        if (b0 < 0) return null
                        val fmt = (b0 shr 6) and 0x03
                        if (fmt != 0) return -1 to ByteArray(0)
                        val hdr = ByteArray(11)
                        var hr = 0
                        while (hr < 11) hr += inp.read(hdr, hr, 11 - hr)
                        val len = ((hdr[3].toInt() and 0xFF) shl 16) or
                            ((hdr[4].toInt() and 0xFF) shl 8) or (hdr[5].toInt() and 0xFF)
                        val typeId = hdr[6].toInt() and 0xFF
                        val payload = ByteArray(len)
                        var pr = 0
                        while (pr < len) {
                            if (pr > 0) inp.read() // fmt=3 continuation byte
                            val n = minOf(chunkSize, len - pr)
                            var cr = 0
                            while (cr < n) cr += inp.read(payload, pr + cr, n - cr)
                            pr += n
                        }
                        return typeId to payload
                    }

                    fun sendCmd(vararg values: Any?) {
                        val amf = ByteArrayOutputStream()
                        for (v in values) Amf0Codec.writeAny(amf, v)
                        val p = amf.toByteArray()
                        out.write(0x03) // csid=3 fmt=0
                        out.write(byteArrayOf(0, 0, 0))
                        out.write(byteArrayOf(((p.size shr 16) and 0xFF).toByte(), ((p.size shr 8) and 0xFF).toByte(), (p.size and 0xFF).toByte()))
                        out.write(20) // AMF0 command
                        out.write(byteArrayOf(0, 0, 0, 0))
                        out.write(p)
                        out.flush()
                    }

                    while (true) {
                        val pair = readChunkMsg() ?: break
                        val (typeId, payload) = pair
                        if (typeId == 1 && payload.size >= 4) {
                            chunkSize = ((payload[0].toInt() and 0x7F) shl 24) or
                                ((payload[1].toInt() and 0xFF) shl 16) or
                                ((payload[2].toInt() and 0xFF) shl 8) or
                                (payload[3].toInt() and 0xFF)
                        } else if (typeId == 20) {
                            val vals = Amf0Codec.decodeAll(payload)
                            val cmd = (vals.getOrNull(0) as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
                            receivedCommands.add(cmd)
                            when (cmd) {
                                "connect" -> sendCmd("_result", 1.0, mapOf("fmsVer" to "FMS/3,0,1,123"), mapOf("code" to "NetConnection.Connect.Success"))
                                "createStream" -> sendCmd("_result", 4.0, null, 1.0)
                                "publish" -> sendCmd("onStatus", 0.0, null, mapOf("level" to "status", "code" to "NetStream.Publish.Start"))
                            }
                        } else if (typeId == 9 && payload.size >= 2 && payload[0].toInt() == 0x17 && payload[1].toInt() == 0x00) {
                            gotVideoHeader = true
                        } else if (typeId == 8 && payload.size >= 2 && (payload[0].toInt() and 0xFF) == 0xAF && payload[1].toInt() == 0x00) {
                            gotAudioHeader = true
                            break
                        }
                    }
                }
            }
        }.apply { start() }

        val ep = (parseRtmpEndpoint("rtmp://127.0.0.1:$port/s/", "123456:test_key") as EndpointParseResult.Valid).endpoint
        val client = com.example.stream.RtmpTlsClient(ep, connectTimeoutMs = 3_000, readTimeoutMs = 3_000)
        client.connectAndPublish(720, 1280, 30, 2200, true)
        client.sendVideoPacket(
            FlvVideoCodecHelpers.buildAvcSequenceHeader(
                byteArrayOf(0x67, 0x42, 0xC0.toByte(), 0x1F, 0x00),
                byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x00)
            ),
            0L
        )
        client.sendAudioPacket(FlvVideoCodecHelpers.buildAacSequenceHeader(), 0L)
        serverThread.join(4_000L)
        client.close()

        assertTrue(receivedCommands.containsAll(listOf("connect", "createStream", "publish")))
        assertTrue("Expected AVC sequence header", gotVideoHeader)
        assertTrue("Expected AAC sequence header", gotAudioHeader)
    }

    @Test
    fun amf0DecodeAllSafelyHandlesOutOfBoundsLength() {
        val out = ByteArrayOutputStream()
        Amf0Codec.writeString(out, "ok")
        val bytes = out.toByteArray()
        val decoded = Amf0Codec.decodeAll(bytes, offset = 0, length = bytes.size + 100)
        assertEquals(listOf(Amf0Codec.AmfValue.StringVal("ok")), decoded)
        assertTrue(Amf0Codec.decodeAll(bytes, offset = bytes.size + 10, length = 5).isEmpty())
    }

    @Test
    fun rtmpClientHandlesServerSetChunkSizeAbove65536() {
        val server = java.net.ServerSocket(0)
        val port = server.localPort
        val serverThread = Thread {
            server.use { ss ->
                ss.accept().use { sock ->
                    val inp = java.io.BufferedInputStream(sock.getInputStream())
                    val out = java.io.BufferedOutputStream(sock.getOutputStream())
                    // C0 + C1
                    inp.read()
                    val c1 = ByteArray(1536)
                    var read = 0
                    while (read < 1536) read += inp.read(c1, read, 1536 - read)
                    out.write(3)
                    out.write(c1)
                    out.write(c1)
                    out.flush()
                    // C2
                    read = 0
                    val c2 = ByteArray(1536)
                    while (read < 1536) read += inp.read(c2, read, 1536 - read)

                    var chunkSize = 128
                    fun readMsg(): Pair<Int, ByteArray>? {
                        val b0 = inp.read()
                        if (b0 < 0) return null
                        val hdr = ByteArray(11)
                        var hr = 0
                        while (hr < 11) hr += inp.read(hdr, hr, 11 - hr)
                        val len = ((hdr[3].toInt() and 0xFF) shl 16) or
                            ((hdr[4].toInt() and 0xFF) shl 8) or (hdr[5].toInt() and 0xFF)
                        val typeId = hdr[6].toInt() and 0xFF
                        val payload = ByteArray(len)
                        var pr = 0
                        while (pr < len) {
                            if (pr > 0) inp.read()
                            val n = minOf(chunkSize, len - pr)
                            var cr = 0
                            while (cr < n) cr += inp.read(payload, pr + cr, n - cr)
                            pr += n
                        }
                        return typeId to payload
                    }

                    fun sendRaw(csid: Int, typeId: Int, p: ByteArray) {
                        out.write(csid and 0x3F)
                        out.write(byteArrayOf(0, 0, 0))
                        out.write(byteArrayOf(((p.size shr 16) and 0xFF).toByte(), ((p.size shr 8) and 0xFF).toByte(), (p.size and 0xFF).toByte()))
                        out.write(typeId)
                        out.write(byteArrayOf(0, 0, 0, 0))
                        out.write(p)
                        out.flush()
                    }

                    fun sendCmd(vararg values: Any?) {
                        val amf = ByteArrayOutputStream()
                        for (v in values) Amf0Codec.writeAny(amf, v)
                        sendRaw(3, 20, amf.toByteArray())
                    }

                    while (true) {
                        val (typeId, payload) = readMsg() ?: break
                        if (typeId == 1 && payload.size >= 4) {
                            chunkSize = ((payload[0].toInt() and 0x7F) shl 24) or
                                ((payload[1].toInt() and 0xFF) shl 16) or
                                ((payload[2].toInt() and 0xFF) shl 8) or
                                (payload[3].toInt() and 0xFF)
                        } else if (typeId == 20) {
                            val cmd = (Amf0Codec.decodeAll(payload).getOrNull(0) as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
                            when (cmd) {
                                "connect" -> {
                                    // Server switches chunk size to 131072 (> 65536) and sends a >128-byte _result in a single chunk
                                    sendRaw(2, 1, byteArrayOf(0x00, 0x02, 0x00, 0x00))
                                    sendCmd(
                                        "_result",
                                        1.0,
                                        mapOf("fmsVer" to "FMS/3,0,1,123", "capabilities" to 31.0),
                                        mapOf("level" to "status", "code" to "NetConnection.Connect.Success", "description" to "x".repeat(200))
                                    )
                                }
                                "createStream" -> sendCmd("_result", 4.0, null, 1.0)
                                "publish" -> {
                                    sendCmd("onStatus", 0.0, null, mapOf("level" to "status", "code" to "NetStream.Publish.Start"))
                                    break
                                }
                            }
                        }
                    }
                }
            }
        }.apply { start() }

        val ep = (parseRtmpEndpoint("rtmp://127.0.0.1:$port/s/", "123456:test_key") as EndpointParseResult.Valid).endpoint
        val client = com.example.stream.RtmpTlsClient(ep, connectTimeoutMs = 3_000, readTimeoutMs = 3_000)
        try {
            client.connectAndPublish(720, 1280, 30, 2200, true)
            assertTrue(client.isConnected)
        } finally {
            client.close(sendUnpublish = false)
            serverThread.join(4_000L)
        }
    }
}
