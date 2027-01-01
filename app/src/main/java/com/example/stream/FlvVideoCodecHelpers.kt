package com.example.stream

import java.io.ByteArrayOutputStream

/**
 * Helpers to convert Android MediaCodec Annex-B H.264 output and AAC frames into FLV tag payloads.
 */
object FlvVideoCodecHelpers {

    // AAC-LC, 44.1 kHz, Stereo AudioSpecificConfig (2 bytes): 0x12 0x10
    val DEFAULT_AAC_ASC_44100_STEREO: ByteArray = byteArrayOf(0x12, 0x10)

    /**
     * Splits an Annex-B H.264 byte buffer into individual NAL units (without start codes).
     */
    fun splitAnnexBNalUnits(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): List<ByteArray> {
        val end = (offset + length).coerceAtMost(data.size)
        val result = ArrayList<ByteArray>(4)
        var i = offset
        var nalStart = -1

        while (i < end) {
            val startCodeLen = annexBStartCodeLength(data, i, end)
            if (startCodeLen > 0) {
                if (nalStart >= 0 && i > nalStart) {
                    val trimmed = trimTrailingZeros(data, nalStart, i)
                    if (trimmed.isNotEmpty()) result.add(trimmed)
                }
                i += startCodeLen
                nalStart = i
            } else {
                i++
            }
        }
        if (nalStart >= 0 && end > nalStart) {
            val trimmed = trimTrailingZeros(data, nalStart, end)
            if (trimmed.isNotEmpty()) result.add(trimmed)
        } else if (nalStart < 0 && end > offset) {
            // Already raw NAL unit without start code
            val raw = data.copyOfRange(offset, end)
            if (raw.isNotEmpty()) result.add(raw)
        }
        return result
    }

    private fun annexBStartCodeLength(data: ByteArray, index: Int, end: Int): Int {
        if (index + 3 <= end && data[index].toInt() == 0 && data[index + 1].toInt() == 0) {
            if (data[index + 2].toInt() == 1) return 3
            if (index + 4 <= end && data[index + 2].toInt() == 0 && data[index + 3].toInt() == 1) return 4
        }
        return 0
    }

    private fun trimTrailingZeros(data: ByteArray, start: Int, end: Int): ByteArray {
        var e = end
        while (e > start && data[e - 1].toInt() == 0) {
            e--
        }
        return if (e > start) data.copyOfRange(start, e) else ByteArray(0)
    }

    /**
     * Extracts SPS (NAL type 7) and PPS (NAL type 8) from MediaCodec csd-0/csd-1 or an Annex-B buffer.
     */
    fun extractSpsPps(vararg buffers: ByteArray?): Pair<ByteArray?, ByteArray?> {
        var sps: ByteArray? = null
        var pps: ByteArray? = null
        for (buf in buffers) {
            if (buf == null || buf.isEmpty()) continue
            val nals = splitAnnexBNalUnits(buf)
            for (nal in nals) {
                if (nal.isEmpty()) continue
                val nalType = nal[0].toInt() and 0x1F
                if (nalType == 7 && sps == null) sps = nal
                if (nalType == 8 && pps == null) pps = nal
            }
        }
        return sps to pps
    }

    /**
     * Builds an FLV AVC Sequence Header tag payload (0x17 0x00 0x00 0x00 0x00 + AVCDecoderConfigurationRecord).
     */
    fun buildAvcSequenceHeader(sps: ByteArray, pps: ByteArray): ByteArray {
        require(sps.size >= 4) { "SPS too short" }
        val out = ByteArrayOutputStream(16 + sps.size + pps.size)
        out.write(0x17) // keyframe + AVC (codecId = 7)
        out.write(0x00) // AVC sequence header
        out.write(0x00) // composition time offset (24-bit)
        out.write(0x00)
        out.write(0x00)

        // AVCDecoderConfigurationRecord
        out.write(0x01) // configurationVersion
        out.write(sps[1].toInt() and 0xFF) // AVCProfileIndication
        out.write(sps[2].toInt() and 0xFF) // profile_compatibility
        out.write(sps[3].toInt() and 0xFF) // AVCLevelIndication
        out.write(0xFF) // lengthSizeMinusOne = 3 (4-byte NAL length)

        // numOfSequenceParameterSets = 1 (0xE1)
        out.write(0xE1)
        out.write((sps.size shr 8) and 0xFF)
        out.write(sps.size and 0xFF)
        out.write(sps)

        // numOfPictureParameterSets = 1
        out.write(0x01)
        out.write((pps.size shr 8) and 0xFF)
        out.write(pps.size and 0xFF)
        out.write(pps)

        return out.toByteArray()
    }

    /**
     * Converts Annex-B H.264 encoded frame into an FLV AVC NALU payload (4-byte length-prefixed AVCC).
     * Returns null if buffer contains only SPS/PPS/AUD without slice data.
     */
    fun buildAvcVideoPacket(annexBFrame: ByteArray, offset: Int, length: Int, forceKeyFrame: Boolean = false): ByteArray? {
        val nals = splitAnnexBNalUnits(annexBFrame, offset, length)
        if (nals.isEmpty()) return null

        var hasSlice = false
        var isKey = forceKeyFrame
        var payloadSize = 5
        val filtered = ArrayList<ByteArray>(nals.size)

        for (nal in nals) {
            if (nal.isEmpty()) continue
            val nalType = nal[0].toInt() and 0x1F
            // Skip AUD (9), SPS (7), PPS (8) from regular video packet; SPS/PPS go in Sequence Header.
            if (nalType == 9 || nalType == 7 || nalType == 8) continue
            if (nalType == 5) isKey = true
            if (nalType == 1 || nalType == 5) hasSlice = true
            filtered.add(nal)
            payloadSize += 4 + nal.size
        }
        if (!hasSlice || filtered.isEmpty()) return null

        val out = ByteArrayOutputStream(payloadSize)
        out.write(if (isKey) 0x17 else 0x27) // frameType (1=key, 2=inter) + AVC (7)
        out.write(0x01) // AVC NALU
        out.write(0x00) // CTS
        out.write(0x00)
        out.write(0x00)

        for (nal in filtered) {
            val s = nal.size
            out.write((s shr 24) and 0xFF)
            out.write((s shr 16) and 0xFF)
            out.write((s shr 8) and 0xFF)
            out.write(s and 0xFF)
            out.write(nal)
        }
        return out.toByteArray()
    }

    /**
     * Builds an FLV AAC sequence header tag payload (0xAF 0x00 + AudioSpecificConfig).
     */
    fun buildAacSequenceHeader(asc: ByteArray = DEFAULT_AAC_ASC_44100_STEREO): ByteArray {
        val out = ByteArrayOutputStream(2 + asc.size)
        out.write(0xAF) // AAC, 44.1 kHz, 16-bit, stereo
        out.write(0x00) // sequence header
        out.write(asc)
        return out.toByteArray()
    }

    /**
     * Builds an FLV AAC raw frame tag payload (0xAF 0x01 + raw AAC frame).
     */
    fun buildAacRawPacket(rawAac: ByteArray, offset: Int = 0, length: Int = rawAac.size - offset): ByteArray {
        val out = ByteArrayOutputStream(2 + length)
        out.write(0xAF)
        out.write(0x01)
        out.write(rawAac, offset, length)
        return out.toByteArray()
    }
}
