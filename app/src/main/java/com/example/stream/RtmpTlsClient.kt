package com.example.stream

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Lightweight pure-Kotlin RTMP 1.0 / RTMPS (TLS) publisher client compatible with Telegram Live Streams.
 */
class RtmpTlsClient(
    private val endpoint: RtmpEndpoint,
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 12_000,
    private val onLog: (String) -> Unit = {}
) {
    companion object {
        private const val RTMP_VERSION = 0x03
        private const val HANDSHAKE_SIZE = 1536

        private const val CSID_PROTOCOL = 2
        private const val CSID_COMMAND = 3
        private const val CSID_VIDEO = 4
        private const val CSID_AUDIO = 5

        private const val MSG_SET_CHUNK_SIZE = 1
        private const val MSG_ABORT = 2
        private const val MSG_ACK = 3
        private const val MSG_USER_CONTROL = 4
        private const val MSG_WINDOW_ACK_SIZE = 5
        private const val MSG_SET_PEER_BANDWIDTH = 6
        private const val MSG_AUDIO = 8
        private const val MSG_VIDEO = 9
        private const val MSG_DATA_AMF0 = 18
        private const val MSG_COMMAND_AMF0 = 20

        private const val OUT_CHUNK_SIZE = 4096
        private const val DEFAULT_CHUNK_SIZE = 128

        /**
         * Performs a fast RTMPS connect + publish probe without capturing the screen.
         * Returns Pair(success, maskedDiagnosticLines). Never logs the secret stream key.
         */
        fun probePublish(endpoint: RtmpEndpoint): Pair<Boolean, List<String>> {
            val logs = ArrayList<String>(10)
            val keyHint = if (endpoint.streamKey.length > 6) {
                "${endpoint.streamKey.take(4)}*** (${endpoint.streamKey.length} симв.)"
            } else {
                "*** (${endpoint.streamKey.length} симв.)"
            }
            logs.add("URL: ${endpoint.tcUrl} | ключ: $keyHint")
            var client: RtmpTlsClient? = null
            return try {
                client = RtmpTlsClient(endpoint, connectTimeoutMs = 10_000, readTimeoutMs = 10_000) {
                    logs.add(it)
                }
                client.connectAndPublish(
                    width = 720,
                    height = 1280,
                    fps = 30,
                    videoBitrateKbps = 2200,
                    includeAudio = true
                )
                logs.add("УСПІХ: сервер Telegram прийняв підключення!")
                true to logs
            } catch (e: Throwable) {
                logs.add("ПОМИЛКА: ${e.javaClass.simpleName}: ${e.message ?: "невідома помилка"}")
                false to logs
            } finally {
                runCatching { client?.close() }
            }
        }
    }

    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null

    private val writeLock = Any()
    private val closed = AtomicBoolean(false)
    private val bytesSentCounter = AtomicLong(0L)

    private var inChunkSize = DEFAULT_CHUNK_SIZE
    private var windowAckSize = 0
    private var totalBytesRead = 0L
    private var lastAckSent = 0L
    private var messageStreamId = 1
    private var readerThread: Thread? = null

    @Volatile
    var lastFatalError: String? = null
        private set

    @Volatile
    private var readerClosed = false

    private class ChunkState {
        var timestamp: Int = 0
        var timestampDelta: Int = 0
        var msgLength: Int = 0
        var msgTypeId: Int = 0
        var msgStreamId: Int = 0
        var hasExtendedTs: Boolean = false
        val buffer: ByteArrayOutputStream = ByteArrayOutputStream()
    }

    private val chunkStates = HashMap<Int, ChunkState>()

    val totalBytesSent: Long
        get() = bytesSentCounter.get()

    val isConnected: Boolean
        get() = !closed.get() && !readerClosed && lastFatalError == null &&
            socket?.isConnected == true && socket?.isClosed == false

    fun connectAndPublish(
        width: Int,
        height: Int,
        fps: Int,
        videoBitrateKbps: Int,
        includeAudio: Boolean
    ) {
        onLog("TLS → ${endpoint.host}:${endpoint.port} (${if (endpoint.isTls) "RTMPS" else "RTMP"})")
        val rawSocket = openSocket()
        socket = rawSocket
        input = BufferedInputStream(rawSocket.getInputStream(), 16 * 1024)
        output = BufferedOutputStream(rawSocket.getOutputStream(), 32 * 1024)
        onLog("TLS OK")

        performHandshake()
        onLog("Handshake OK")
        sendSetChunkSize(OUT_CHUNK_SIZE)

        // 1. connect (FFmpeg/OBS-compatible fields)
        sendCommand(
            name = "connect",
            txnId = 1.0,
            commandObj = linkedMapOf(
                "app" to endpoint.app,
                "type" to "nonprivate",
                "flashVer" to "FMLE/3.0 (compatible; FMSc/1.0)",
                "tcUrl" to endpoint.tcUrl,
                "fpad" to false,
                "capabilities" to 15.0,
                "audioCodecs" to 3191.0,
                "videoCodecs" to 252.0,
                "videoFunction" to 1.0,
                "objectEncoding" to 0.0
            ),
            extraArgs = emptyList(),
            streamId = 0
        )
        awaitCommandResult(expectedTxnId = 1.0, stepName = "connect")
        onLog("connect OK (app=${endpoint.app})")

        // 2. releaseStream / FCPublish (best-effort compatibility with FMLE/OBS servers)
        sendCommand("releaseStream", 2.0, null, listOf(endpoint.streamKey), streamId = 0)
        sendCommand("FCPublish", 3.0, null, listOf(endpoint.streamKey), streamId = 0)

        // 3. createStream
        sendCommand("createStream", 4.0, null, emptyList(), streamId = 0)
        val createResult = awaitCommandResult(expectedTxnId = 4.0, stepName = "createStream")
        val streamIdDouble = (createResult.getOrNull(3) as? Amf0Codec.AmfValue.NumberVal)?.value
        if (streamIdDouble != null && streamIdDouble.isFinite() && streamIdDouble >= 1.0) {
            messageStreamId = streamIdDouble.toInt()
        }
        onLog("createStream OK (id=$messageStreamId)")

        // 4. publish
        sendCommand(
            name = "publish",
            txnId = 5.0,
            commandObj = null,
            extraArgs = listOf(endpoint.streamKey, "live"),
            streamId = messageStreamId
        )
        awaitPublishStart()
        onLog("publish OK (NetStream.Publish.Start)")

        // 5. @setDataFrame / onMetaData
        sendOnMetaData(
            width = width,
            height = height,
            fps = fps,
            videoBitrateKbps = videoBitrateKbps,
            includeAudio = includeAudio
        )

        // 6. Start dedicated reader thread so TLS keepalives (PingRequest/Ack) are always answered.
        // Never rely on SSLSocket/BufferedInputStream.available(), which returns 0 for unread TLS records.
        startKeepaliveReader()
    }

    private fun startKeepaliveReader() {
        val inp = input ?: return
        val t = Thread({
            while (!closed.get()) {
                try {
                    val msg = readMessage(inp)
                    if (msg == null) {
                        if (!closed.get()) {
                            lastFatalError = "Сервер Telegram закрив з'єднання"
                            readerClosed = true
                        }
                        break
                    }
                    if (!handleProtocolControlIfNeeded(msg) && msg.msgTypeId == MSG_COMMAND_AMF0) {
                        val values = runCatching { Amf0Codec.decodeAll(msg.payload) }.getOrDefault(emptyList())
                        val cmdName = (values.getOrNull(0) as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
                        if (cmdName == "onStatus" || cmdName == "_error") {
                            val info = values.getOrNull(3) as? Amf0Codec.AmfValue.ObjectVal
                            val level = (info?.properties?.get("level") as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
                            if (cmdName == "_error" || level.equals("error", ignoreCase = true)) {
                                val desc = extractStatusDescription(info) ?: "Сервер зупинив трансляцію"
                                lastFatalError = desc
                                readerClosed = true
                                break
                            }
                        }
                    }
                } catch (_: java.net.SocketTimeoutException) {
                    // Normal idle timeout while server has nothing to send; stay alive.
                    continue
                } catch (e: IOException) {
                    if (!closed.get()) {
                        lastFatalError = e.message?.takeIf { it.isNotBlank() } ?: "Розрив з'єднання з сервером"
                        readerClosed = true
                    }
                    break
                } catch (_: Throwable) {
                    break
                }
            }
        }, "abk_rtmp_reader").apply {
            isDaemon = true
            start()
        }
        readerThread = t
    }

    /**
     * Kept as a no-op since the dedicated reader thread continuously handles TLS keepalives.
     */
    fun drainIncomingKeepalives() {
        // Handled asynchronously by abk_rtmp_reader thread.
    }

    fun sendVideoPacket(payload: ByteArray, timestampMs: Long) {
        sendChunkedMessage(
            csid = CSID_VIDEO,
            msgTypeId = MSG_VIDEO,
            msgStreamId = messageStreamId,
            timestampMs = timestampMs.coerceAtLeast(0L),
            payload = payload
        )
    }

    fun sendAudioPacket(payload: ByteArray, timestampMs: Long) {
        sendChunkedMessage(
            csid = CSID_AUDIO,
            msgTypeId = MSG_AUDIO,
            msgStreamId = messageStreamId,
            timestampMs = timestampMs.coerceAtLeast(0L),
            payload = payload
        )
    }

    fun close(sendUnpublish: Boolean = true) {
        if (!closed.compareAndSet(false, true)) return
        try {
            if (sendUnpublish && socket?.isClosed == false) {
                runCatching {
                    sendCommand("FCUnpublish", 6.0, null, listOf(endpoint.streamKey), streamId = 0)
                    sendCommand("deleteStream", 7.0, null, listOf(messageStreamId.toDouble()), streamId = 0)
                }
            }
        } finally {
            readerClosed = true
            runCatching { output?.close() }
            runCatching { input?.close() }
            runCatching { socket?.close() }
            runCatching { readerThread?.interrupt() }
            readerThread = null
            output = null
            input = null
            socket = null
        }
    }

    private fun openSocket(): Socket {
        val sock: Socket
        if (endpoint.isTls) {
            val base = SSLSocketFactory.getDefault().createSocket() as SSLSocket
            base.soTimeout = readTimeoutMs
            base.tcpNoDelay = true
            base.sendBufferSize = 128 * 1024
            base.receiveBufferSize = 32 * 1024
            val params = base.sslParameters
            params.serverNames = listOf(SNIHostName(endpoint.host))
            base.sslParameters = params
            base.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMs)
            base.startHandshake()
            sock = base
        } else {
            val plain = Socket()
            plain.soTimeout = readTimeoutMs
            plain.tcpNoDelay = true
            plain.sendBufferSize = 128 * 1024
            plain.receiveBufferSize = 32 * 1024
            plain.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMs)
            sock = plain
        }
        return sock
    }

    private fun performHandshake() {
        val inp = input ?: throw IOException("Input stream closed")
        val out = output ?: throw IOException("Output stream closed")

        val c1 = ByteArray(HANDSHAKE_SIZE)
        SecureRandom().nextBytes(c1)
        // Timestamp = 0, Zero = 0
        for (i in 0 until 8) c1[i] = 0

        synchronized(writeLock) {
            out.write(RTMP_VERSION)
            out.write(c1)
            out.flush()
            bytesSentCounter.addAndGet((1 + HANDSHAKE_SIZE).toLong())
        }

        val s0 = inp.read()
        if (s0 < 0) throw EOFException("Сервер закрив з'єднання під час рукостискання")
        if (s0 != RTMP_VERSION) {
            throw IOException("Непідтримувана версія RTMP: $s0")
        }
        totalBytesRead += 1

        val s1 = readFully(inp, HANDSHAKE_SIZE)
        totalBytesRead += HANDSHAKE_SIZE

        // Echo S1 as C2 immediately (compatible with both pipelined and sequential RTMP servers)
        val c2 = s1.copyOf()
        synchronized(writeLock) {
            out.write(c2)
            out.flush()
            bytesSentCounter.addAndGet(HANDSHAKE_SIZE.toLong())
        }

        readFully(inp, HANDSHAKE_SIZE) // S2
        totalBytesRead += HANDSHAKE_SIZE
    }

    private fun sendSetChunkSize(chunkSize: Int) {
        val payload = byteArrayOf(
            ((chunkSize shr 24) and 0x7F).toByte(),
            ((chunkSize shr 16) and 0xFF).toByte(),
            ((chunkSize shr 8) and 0xFF).toByte(),
            (chunkSize and 0xFF).toByte()
        )
        sendChunkedMessage(CSID_PROTOCOL, MSG_SET_CHUNK_SIZE, 0, 0L, payload)
    }

    private fun sendAck(seqBytes: Long) {
        val v = seqBytes.toInt()
        val payload = byteArrayOf(
            ((v shr 24) and 0xFF).toByte(),
            ((v shr 16) and 0xFF).toByte(),
            ((v shr 8) and 0xFF).toByte(),
            (v and 0xFF).toByte()
        )
        sendChunkedMessage(CSID_PROTOCOL, MSG_ACK, 0, 0L, payload)
    }

    private fun sendPingResponse(pingTimestampBytes: ByteArray) {
        val payload = ByteArray(6)
        payload[0] = 0x00
        payload[1] = 0x07 // PingResponse
        System.arraycopy(pingTimestampBytes, 0, payload, 2, minOf(4, pingTimestampBytes.size))
        sendChunkedMessage(CSID_PROTOCOL, MSG_USER_CONTROL, 0, 0L, payload)
    }

    private fun sendCommand(
        name: String,
        txnId: Double,
        commandObj: Map<String, Any?>?,
        extraArgs: List<Any?>,
        streamId: Int
    ) {
        val amf = ByteArrayOutputStream(128)
        Amf0Codec.writeString(amf, name)
        Amf0Codec.writeNumber(amf, txnId)
        if (commandObj != null) {
            Amf0Codec.writeObject(amf, commandObj)
        } else {
            Amf0Codec.writeNull(amf)
        }
        for (arg in extraArgs) {
            Amf0Codec.writeAny(amf, arg)
        }
        sendChunkedMessage(
            csid = CSID_COMMAND,
            msgTypeId = MSG_COMMAND_AMF0,
            msgStreamId = streamId,
            timestampMs = 0L,
            payload = amf.toByteArray()
        )
    }

    private fun sendOnMetaData(
        width: Int,
        height: Int,
        fps: Int,
        videoBitrateKbps: Int,
        includeAudio: Boolean
    ) {
        val amf = ByteArrayOutputStream(256)
        Amf0Codec.writeString(amf, "@setDataFrame")
        Amf0Codec.writeString(amf, "onMetaData")
        val meta = linkedMapOf<String, Any?>(
            "width" to width.toDouble(),
            "height" to height.toDouble(),
            "videodatarate" to videoBitrateKbps.toDouble(),
            "framerate" to fps.toDouble(),
            "videocodecid" to 7.0,
            "encoder" to "ABK_MONITOR"
        )
        if (includeAudio) {
            meta["audiocodecid"] = 10.0
            meta["audiosamplerate"] = 44100.0
            meta["audiosamplesize"] = 16.0
            meta["audiodatarate"] = 128.0
            meta["stereo"] = true
        }
        Amf0Codec.writeEcmaArray(amf, meta)
        sendChunkedMessage(
            csid = CSID_VIDEO,
            msgTypeId = MSG_DATA_AMF0,
            msgStreamId = messageStreamId,
            timestampMs = 0L,
            payload = amf.toByteArray()
        )
    }

    private fun sendChunkedMessage(
        csid: Int,
        msgTypeId: Int,
        msgStreamId: Int,
        timestampMs: Long,
        payload: ByteArray
    ) {
        val out = output ?: throw IOException("Output stream closed")
        if (closed.get()) throw IOException("RTMP client closed")

        val tsLong = timestampMs.coerceAtLeast(0L)
        val ts = (tsLong and 0xFFFFFFFFL).toInt()
        val useExtTs = tsLong >= 0x00FFFFFFL
        val headerTs = if (useExtTs) 0x00FFFFFF else ts
        val len = payload.size

        synchronized(writeLock) {
            // fmt = 0 basic header (csid 2..63 fits in 1 byte)
            out.write(csid and 0x3F)
            // 3-byte timestamp
            out.write((headerTs shr 16) and 0xFF)
            out.write((headerTs shr 8) and 0xFF)
            out.write(headerTs and 0xFF)
            // 3-byte message length
            out.write((len shr 16) and 0xFF)
            out.write((len shr 8) and 0xFF)
            out.write(len and 0xFF)
            // 1-byte message type ID
            out.write(msgTypeId and 0xFF)
            // 4-byte message stream ID (LITTLE ENDIAN!)
            out.write(msgStreamId and 0xFF)
            out.write((msgStreamId shr 8) and 0xFF)
            out.write((msgStreamId shr 16) and 0xFF)
            out.write((msgStreamId shr 24) and 0xFF)
            if (useExtTs) {
                writeExtendedTimestamp(out, ts)
            }

            var sent = 0
            while (sent < len) {
                val chunk = minOf(OUT_CHUNK_SIZE, len - sent)
                if (sent > 0) {
                    // fmt = 3 continuation chunk
                    out.write(0xC0 or (csid and 0x3F))
                    if (useExtTs) {
                        writeExtendedTimestamp(out, ts)
                    }
                }
                out.write(payload, sent, chunk)
                sent += chunk
            }
            out.flush()
            bytesSentCounter.addAndGet((12 + len).toLong())
        }
    }

    private fun writeExtendedTimestamp(out: OutputStream, ts: Int) {
        out.write((ts shr 24) and 0xFF)
        out.write((ts shr 16) and 0xFF)
        out.write((ts shr 8) and 0xFF)
        out.write(ts and 0xFF)
    }

    private data class IncomingMessage(
        val msgTypeId: Int,
        val msgStreamId: Int,
        val timestamp: Int,
        val payload: ByteArray
    )

    private fun awaitCommandResult(expectedTxnId: Double, stepName: String): List<Amf0Codec.AmfValue> {
        val inp = input ?: throw IOException("Input stream closed")
        val deadline = System.currentTimeMillis() + readTimeoutMs
        while (System.currentTimeMillis() < deadline) {
            val msg = readMessage(inp) ?: throw EOFException("З'єднання закрито під час $stepName")
            if (handleProtocolControlIfNeeded(msg)) continue
            if (msg.msgTypeId != MSG_COMMAND_AMF0) continue

            val values = Amf0Codec.decodeAll(msg.payload)
            val cmdName = (values.getOrNull(0) as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
            val txnId = (values.getOrNull(1) as? Amf0Codec.AmfValue.NumberVal)?.value ?: Double.NaN

            if (cmdName == "_result" && kotlin.math.abs(txnId - expectedTxnId) < 0.001) {
                return values
            }
            if (cmdName == "_error" && kotlin.math.abs(txnId - expectedTxnId) < 0.001) {
                val desc = extractStatusDescription(values.getOrNull(3)) ?: "Помилка команди $stepName"
                throw IOException(desc)
            }
        }
        throw IOException("Тайм-аут очікування відповіді $stepName від сервера")
    }

    private fun awaitPublishStart() {
        val inp = input ?: throw IOException("Input stream closed")
        val deadline = System.currentTimeMillis() + readTimeoutMs
        while (System.currentTimeMillis() < deadline) {
            val msg = readMessage(inp) ?: throw EOFException("З'єднання закрито під час publish")
            if (handleProtocolControlIfNeeded(msg)) continue
            if (msg.msgTypeId != MSG_COMMAND_AMF0) continue

            val values = Amf0Codec.decodeAll(msg.payload)
            val cmdName = (values.getOrNull(0) as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
            if (cmdName == "onStatus") {
                val info = values.getOrNull(3) as? Amf0Codec.AmfValue.ObjectVal
                val code = (info?.properties?.get("code") as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
                val level = (info?.properties?.get("level") as? Amf0Codec.AmfValue.StringVal)?.value.orEmpty()
                val desc = (info?.properties?.get("description") as? Amf0Codec.AmfValue.StringVal)?.value
                onLog("onStatus: $level $code${desc?.let { " ($it)" } ?: ""}")
                if (code.contains("Publish.Start", ignoreCase = true) || code == "NetStream.Publish.Start") {
                    return
                }
                if (level.equals("error", ignoreCase = true)) {
                    throw IOException(desc?.takeIf { it.isNotBlank() } ?: "Сервер відхилив ключ трансляції ($code)")
                }
            } else if (cmdName == "_error") {
                val desc = extractStatusDescription(values.getOrNull(3)) ?: "Сервер відхилив трансляцію"
                onLog("_error: $desc")
                throw IOException(desc)
            } else if (cmdName.isNotEmpty()) {
                onLog("srv cmd: $cmdName")
            }
        }
        throw IOException("Сервер не підтвердив старт трансляції")
    }

    private fun extractStatusDescription(value: Amf0Codec.AmfValue?): String? {
        val obj = value as? Amf0Codec.AmfValue.ObjectVal ?: return null
        val desc = (obj.properties["description"] as? Amf0Codec.AmfValue.StringVal)?.value
        val code = (obj.properties["code"] as? Amf0Codec.AmfValue.StringVal)?.value
        return desc?.takeIf { it.isNotBlank() } ?: code?.takeIf { it.isNotBlank() }
    }

    private fun handleProtocolControlIfNeeded(msg: IncomingMessage): Boolean {
        when (msg.msgTypeId) {
            MSG_SET_CHUNK_SIZE -> {
                if (msg.payload.size >= 4) {
                    val next = ((msg.payload[0].toInt() and 0x7F) shl 24) or
                        ((msg.payload[1].toInt() and 0xFF) shl 16) or
                        ((msg.payload[2].toInt() and 0xFF) shl 8) or
                        (msg.payload[3].toInt() and 0xFF)
                    if (next in 1..16_777_216) inChunkSize = next
                }
                return true
            }
            MSG_ABORT -> {
                if (msg.payload.size >= 4) {
                    val abortedCsid = ((msg.payload[0].toInt() and 0xFF) shl 24) or
                        ((msg.payload[1].toInt() and 0xFF) shl 16) or
                        ((msg.payload[2].toInt() and 0xFF) shl 8) or
                        (msg.payload[3].toInt() and 0xFF)
                    chunkStates[abortedCsid]?.buffer?.reset()
                }
                return true
            }
            MSG_WINDOW_ACK_SIZE -> {
                if (msg.payload.size >= 4) {
                    windowAckSize = ((msg.payload[0].toInt() and 0xFF) shl 24) or
                        ((msg.payload[1].toInt() and 0xFF) shl 16) or
                        ((msg.payload[2].toInt() and 0xFF) shl 8) or
                        (msg.payload[3].toInt() and 0xFF)
                }
                return true
            }
            MSG_SET_PEER_BANDWIDTH, MSG_ACK -> return true
            MSG_USER_CONTROL -> {
                if (msg.payload.size >= 6) {
                    val eventType = ((msg.payload[0].toInt() and 0xFF) shl 8) or
                        (msg.payload[1].toInt() and 0xFF)
                    if (eventType == 6) {
                        // PingRequest -> send PingResponse immediately
                        val tsBytes = msg.payload.copyOfRange(2, 6)
                        sendPingResponse(tsBytes)
                    }
                }
                return true
            }
            else -> return false
        }
    }

    private fun readMessage(inp: InputStream): IncomingMessage? {
        while (true) {
            val first = inp.read()
            if (first < 0) return null
            totalBytesRead += 1
            val fmt = (first shr 6) and 0x03
            var csid = first and 0x3F
            if (csid == 0) {
                val b = inp.read()
                if (b < 0) return null
                totalBytesRead += 1
                csid = 64 + b
            } else if (csid == 1) {
                val b1 = inp.read()
                val b2 = inp.read()
                if (b1 < 0 || b2 < 0) return null
                totalBytesRead += 2
                csid = 64 + b1 + b2 * 256
            }

            val st = chunkStates.getOrPut(csid) { ChunkState() }
            when (fmt) {
                0 -> {
                    val hdr = readFully(inp, 11)
                    totalBytesRead += 11
                    val rawTs = readU24(hdr, 0)
                    st.msgLength = readU24(hdr, 3)
                    st.msgTypeId = hdr[6].toInt() and 0xFF
                    st.msgStreamId = (hdr[7].toInt() and 0xFF) or
                        ((hdr[8].toInt() and 0xFF) shl 8) or
                        ((hdr[9].toInt() and 0xFF) shl 16) or
                        ((hdr[10].toInt() and 0xFF) shl 24)
                    st.hasExtendedTs = rawTs == 0xFFFFFF
                    st.timestamp = if (st.hasExtendedTs) readI32(inp) else rawTs
                    st.timestampDelta = 0
                    st.buffer.reset()
                }
                1 -> {
                    val hdr = readFully(inp, 7)
                    totalBytesRead += 7
                    val rawDelta = readU24(hdr, 0)
                    st.msgLength = readU24(hdr, 3)
                    st.msgTypeId = hdr[6].toInt() and 0xFF
                    st.hasExtendedTs = rawDelta == 0xFFFFFF
                    val delta = if (st.hasExtendedTs) readI32(inp) else rawDelta
                    st.timestampDelta = delta
                    st.timestamp += delta
                    st.buffer.reset()
                }
                2 -> {
                    val hdr = readFully(inp, 3)
                    totalBytesRead += 3
                    val rawDelta = readU24(hdr, 0)
                    st.hasExtendedTs = rawDelta == 0xFFFFFF
                    val delta = if (st.hasExtendedTs) readI32(inp) else rawDelta
                    st.timestampDelta = delta
                    st.timestamp += delta
                    st.buffer.reset()
                }
                3 -> {
                    if (st.hasExtendedTs) {
                        val ext = readI32(inp)
                        if (st.buffer.size() == 0) {
                            st.timestamp = ext
                        }
                    } else if (st.buffer.size() == 0) {
                        st.timestamp += st.timestampDelta
                    }
                }
            }

            val remaining = st.msgLength - st.buffer.size()
            if (remaining > 0) {
                val toRead = minOf(remaining, inChunkSize)
                val chunk = readFully(inp, toRead)
                totalBytesRead += toRead
                st.buffer.write(chunk)
            }

            if (windowAckSize > 0 && totalBytesRead - lastAckSent >= windowAckSize) {
                lastAckSent = totalBytesRead
                runCatching { sendAck(totalBytesRead) }
            }

            if (st.buffer.size() >= st.msgLength) {
                val complete = IncomingMessage(
                    msgTypeId = st.msgTypeId,
                    msgStreamId = st.msgStreamId,
                    timestamp = st.timestamp,
                    payload = st.buffer.toByteArray()
                )
                st.buffer.reset()
                return complete
            }
        }
    }

    private fun readU24(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xFF) shl 16) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            (buf[offset + 2].toInt() and 0xFF)
    }

    private fun readI32(inp: InputStream): Int {
        val b = readFully(inp, 4)
        totalBytesRead += 4
        return ((b[0].toInt() and 0xFF) shl 24) or
            ((b[1].toInt() and 0xFF) shl 16) or
            ((b[2].toInt() and 0xFF) shl 8) or
            (b[3].toInt() and 0xFF)
    }

    private fun readFully(inp: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = inp.read(buf, offset, count - offset)
            if (read < 0) throw EOFException("Несподіваний кінець потоку RTMP")
            offset += read
        }
        return buf
    }
}
