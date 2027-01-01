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
}
