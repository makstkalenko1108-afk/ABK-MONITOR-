package com.example.stream

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.nio.ByteBuffer

/**
 * Generates silent AAC-LC 44.1 kHz stereo frames without requiring RECORD_AUDIO permission.
 * Telegram's RTMPS ingest handles streams much more reliably when a valid audio track is present.
 */
class SilentAacEncoder(
    private val sampleRate: Int = 44_100,
    private val channelCount: Int = 2,
    private val bitrateBps: Int = 128_000
) {
    private val codecLock = Any()
    private var codec: MediaCodec? = null
    private var inputBufferInfo = MediaCodec.BufferInfo()
    private val pcmSilence = ByteArray(1024 * channelCount * 2) // 1024 samples * 2ch * 16-bit
    private var totalSamplesFed = 0L

    var audioSpecificConfig: ByteArray = FlvVideoCodecHelpers.DEFAULT_AAC_ASC_44100_STEREO
        private set

    fun start(): Boolean {
        synchronized(codecLock) {
            var encoder: MediaCodec? = null
            return runCatching {
                val format = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    sampleRate,
                    channelCount
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, pcmSilence.size * 2)
                }
                val created = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                encoder = created
                created.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                created.start()
                codec = created
                true
            }.getOrElse {
                runCatching { encoder?.release() }
                codec = null
                false
            }
        }
    }

    /**
     * Feeds one 1024-sample silent PCM frame and returns any ready raw AAC frames with relative ptsMs.
     */
    fun produceSilentFrames(onAscReady: (ByteArray) -> Unit, onFrameReady: (ByteArray, Long) -> Unit) {
        synchronized(codecLock) {
            val encoder = codec ?: return
            val inIndex = runCatching { encoder.dequeueInputBuffer(0L) }.getOrDefault(-1)
            if (inIndex >= 0) {
                val inputBuf: ByteBuffer? = runCatching { encoder.getInputBuffer(inIndex) }.getOrNull()
                if (inputBuf != null) {
                    inputBuf.clear()
                    val copyLen = minOf(pcmSilence.size, inputBuf.remaining())
                    inputBuf.put(pcmSilence, 0, copyLen)
                    val ptsUs = (totalSamplesFed * 1_000_000L) / sampleRate
                    totalSamplesFed += (copyLen / (channelCount * 2)).toLong()
                    runCatching {
                        encoder.queueInputBuffer(inIndex, 0, copyLen, ptsUs, 0)
                    }
                }
            }

            while (true) {
                val outIndex = runCatching { encoder.dequeueOutputBuffer(inputBufferInfo, 0L) }.getOrDefault(-1)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val fmt = runCatching { encoder.outputFormat }.getOrNull()
                        val csd0 = fmt?.getByteBuffer("csd-0")
                        if (csd0 != null && csd0.remaining() >= 2) {
                            val bytes = ByteArray(csd0.remaining())
                            csd0.duplicate().get(bytes)
                            audioSpecificConfig = bytes
                            onAscReady(bytes)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = runCatching { encoder.getOutputBuffer(outIndex) }.getOrNull()
                        if (outBuf != null && inputBufferInfo.size > 0) {
                            val isConfig = (inputBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            outBuf.position(inputBufferInfo.offset)
                            outBuf.limit(inputBufferInfo.offset + inputBufferInfo.size)
                            val bytes = ByteArray(inputBufferInfo.size)
                            outBuf.get(bytes)
                            if (isConfig) {
                                if (bytes.size >= 2) {
                                    audioSpecificConfig = bytes
                                    onAscReady(bytes)
                                }
                            } else {
                                onFrameReady(bytes, inputBufferInfo.presentationTimeUs / 1000L)
                            }
                        }
                        runCatching { encoder.releaseOutputBuffer(outIndex, false) }
                    }
                    else -> break
                }
            }
        }
    }

    fun release() {
        synchronized(codecLock) {
            val enc = codec ?: return
            codec = null
            runCatching { enc.stop() }
            runCatching { enc.release() }
        }
    }
}
