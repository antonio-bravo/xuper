package com.example.xuper.data

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

data class TvNowChannel(
    val id: String,
    val name: String,
    val logo: String = "",
    val group: String = "General"
)

object TvNow247Deobfuscator {
    private const val TAG = "TvNowDeobfuscator"

    fun encodeToken(channelId: String, ts: Long = System.currentTimeMillis()): String {
        val json = """{"channelId":"$channelId","ts":$ts}"""
        val encoded = Base64.encodeToString(json.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return encoded.trimEnd('=')
    }

    fun deobfuscateSegment(data: ByteArray): ByteArray {
        if (data.isEmpty()) return data

        // 1. Ya es flujo MPEG-TS directo (sync byte 0x47)
        if (data[0] == 0x47.toByte()) {
            return data
        }

        // 2. Formato WebP (RIFF....WEBP) con payload MPEG-TS en chunk EXIF
        if (data.size >= 16 &&
            data[0] == 'R'.code.toByte() &&
            data[1] == 'I'.code.toByte() &&
            data[2] == 'F'.code.toByte() &&
            data[3] == 'F'.code.toByte() &&
            containsAscii(data, 0, 16, "WEBP")
        ) {
            try {
                val exifIdx = indexOfAscii(data, "EXIF")
                if (exifIdx != -1 && data.size >= exifIdx + 8) {
                    val chunkSize = ByteBuffer.wrap(data, exifIdx + 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int
                    val start = exifIdx + 8
                    val end = minOf(data.size, start + maxOf(0, chunkSize))
                    if (end > start) {
                        val payload = data.copyOfRange(start, end)
                        if (isGzip(payload)) {
                            decompressGzip(payload)?.let { return it }
                        }
                        if (payload.isNotEmpty() && payload[0] == 0x47.toByte()) {
                            return payload
                        }
                        val syncPos = indexOfByte(payload, 0x47.toByte(), minOf(64, payload.size))
                        if (syncPos in 0 until 64) {
                            return payload.copyOfRange(syncPos, payload.size)
                        }
                        return payload
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error desofuscando segmento WEBP/EXIF: ${e.message}")
            }
        }

        // 3. Fallback GZIP directo
        if (isGzip(data)) {
            decompressGzip(data)?.let { return it }
        }

        return data
    }

    private fun isGzip(data: ByteArray): Boolean {
        return data.size >= 3 &&
            data[0] == 0x1F.toByte() &&
            data[1] == 0x8B.toByte() &&
            data[2] == 0x08.toByte()
    }

    private fun decompressGzip(data: ByteArray): ByteArray? {
        return try {
            GZIPInputStream(ByteArrayInputStream(data)).use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    private fun containsAscii(data: ByteArray, from: Int, to: Int, needle: String): Boolean {
        val target = needle.toByteArray(StandardCharsets.US_ASCII)
        val limit = minOf(to, data.size) - target.size
        for (i in from..limit) {
            var match = true
            for (j in target.indices) {
                if (data[i + j] != target[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }

    private fun indexOfAscii(data: ByteArray, needle: String): Int {
        val target = needle.toByteArray(StandardCharsets.US_ASCII)
        val limit = data.size - target.size
        for (i in 0..limit) {
            var match = true
            for (j in target.indices) {
                if (data[i + j] != target[j]) {
                    match = false
                    break
                }
            }
            if (match) return i
        }
        return -1
    }

    private fun indexOfByte(data: ByteArray, target: Byte, maxLen: Int): Int {
        for (i in 0 until minOf(maxLen, data.size)) {
            if (data[i] == target) return i
        }
        return -1
    }
}

class TvNow247LocalProxy {
    companion object {
        private const val TAG = "TvNowLocalProxy"
        private const val MAX_CACHE_ITEMS = 16
        private const val WINDOW_MAX_SEGMENTS = 12
        private const val DEFAULT_BUFFER_OFFSET = 16.0
        private const val PLAYLIST_MIN_REFRESH_MS = 1200L
        private const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15"
        private val CANDIDATE_DOMAINS = listOf("tvnow247.top", "tvnow247.today")

        private fun canonicalSegmentKey(rawUrl: String): String {
            val noQuery = rawUrl.substringBefore('?')
            val schemeIdx = noQuery.indexOf("://")
            return if (schemeIdx >= 0) {
                val pathIdx = noQuery.indexOf('/', schemeIdx + 3)
                if (pathIdx >= 0) noQuery.substring(pathIdx) else noQuery
            } else {
                noQuery
            }
        }
    }

    private data class SegmentItem(
        val seq: Int,
        val inf: String,
        val rawUrl: String,
        val pathKey: String = canonicalSegmentKey(rawUrl)
    )

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null
    private var prefetchExecutor: ExecutorService? = null
    @Volatile
    var port: Int = 0
        private set

    @Volatile
    private var activeDomain: String = "tvnow247.top"

    private val fastPlaylistClient = NetworkClient.clientWithTimeout(5, 6)
    private val segmentClient = NetworkClient.clientWithTimeout(6, 10)

    private val segmentCache = object : LinkedHashMap<String, ByteArray>(MAX_CACHE_ITEMS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean {
            return size > MAX_CACHE_ITEMS
        }
    }
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<ByteArray>>()

    private val windows = ConcurrentHashMap<String, List<SegmentItem>>()
    private val lastSeqAssigned = ConcurrentHashMap<String, Int>()
    private val lastUpdated = ConcurrentHashMap<String, Long>()
    private val lastRenderedM3u8 = ConcurrentHashMap<String, String>()

    fun ensureStarted(): Int {
        if (running.get() && port > 0) return port
        synchronized(this) {
            if (running.get() && port > 0) return port
            val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            port = socket.localPort
            running.set(true)
            val pool = Executors.newFixedThreadPool(8)
            executor = pool
            prefetchExecutor = Executors.newFixedThreadPool(3)
            pool.execute {
                while (running.get()) {
                    try {
                        val client = socket.accept()
                        pool.execute {
                            try {
                                handleClient(client)
                            } catch (t: Throwable) {
                                Log.w(TAG, "Client handler error: ${t.message}")
                            }
                        }
                    } catch (_: SocketException) {
                        break
                    } catch (e: Exception) {
                        Log.e(TAG, "Accept error: ${e.message}")
                    }
                }
            }
            Log.d(TAG, "Proxy local TVNow247 iniciado en 127.0.0.1:$port")
            return port
        }
    }

    fun getPlaylistUrl(channelId: String, offsetSeconds: Double = DEFAULT_BUFFER_OFFSET): String {
        val localPort = ensureStarted()
        return "http://127.0.0.1:$localPort/live/$channelId.m3u8?offset=$offsetSeconds"
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 15000
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val fullTarget = parts[1]

            var rangeHeader: String? = null
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    if (key == "range") rangeHeader = value
                }
            }

            val qIdx = fullTarget.indexOf('?')
            val path = if (qIdx >= 0) fullTarget.substring(0, qIdx) else fullTarget
            val query = if (qIdx >= 0) parseQuery(fullTarget.substring(qIdx + 1)) else emptyMap()

            when {
                path.startsWith("/live/") && path.endsWith(".m3u8") -> {
                    val channelId = path.removePrefix("/live/").removeSuffix(".m3u8")
                    val offset = query["offset"]?.toDoubleOrNull() ?: DEFAULT_BUFFER_OFFSET
                    servePlaylist(output, method, channelId, offset)
                }
                path == "/segment" -> {
                    val rawUrl = query["b64"]?.let { decodeBase64Url(it) }
                        ?: query["url"]
                        ?: ""
                    if (rawUrl.isEmpty()) {
                        writeResponse(output, 400, "text/plain", "Missing segment url".toByteArray(), method == "HEAD")
                    } else {
                        serveSegment(output, method, rawUrl, rangeHeader)
                    }
                }
                else -> {
                    writeResponse(output, 404, "text/plain", "Not Found".toByteArray(), method == "HEAD")
                }
            }
        }
    }

    private fun servePlaylist(
        output: java.io.OutputStream,
        method: String,
        channelId: String,
        offset: Double
    ) {
        val now = System.currentTimeMillis()
        val lastT = lastUpdated[channelId] ?: 0L
        val recentCached = lastRenderedM3u8[channelId]
        if (recentCached != null && (now - lastT) < PLAYLIST_MIN_REFRESH_MS) {
            writeResponse(
                output,
                200,
                "application/vnd.apple.mpegurl",
                recentCached.toByteArray(StandardCharsets.UTF_8),
                method == "HEAD"
            )
            return
        }

        val playlistText = fetchUpstreamPlaylist(channelId)
        if (playlistText == null) {
            val cached = getCachedM3u8(channelId)
            if (cached != null) {
                writeResponse(
                    output,
                    200,
                    "application/vnd.apple.mpegurl",
                    cached.toByteArray(StandardCharsets.UTF_8),
                    method == "HEAD"
                )
                return
            }
            writeResponse(
                output,
                502,
                "text/plain",
                "Upstream unavailable".toByteArray(StandardCharsets.UTF_8),
                method == "HEAD"
            )
            return
        }

        val (mediaSeq, targetDur, incoming) = parsePlaylistBody(playlistText)
        val baseUrl = "http://127.0.0.1:$port"
        val rendered = processAndExtend(channelId, mediaSeq, targetDur, incoming, baseUrl, offset)

        // Precarga predictiva en segundo plano (máximo 2 segmentos siguientes)
        if (incoming.isNotEmpty()) {
            incoming.takeLast(3).forEach { (_, url) ->
                if (!hasCachedSegment(url)) {
                    prefetchExecutor?.execute {
                        try {
                            fetchAndDeobfuscateSegment(url)
                        } catch (_: Throwable) {}
                    }
                }
            }
        }

        writeResponse(
            output,
            200,
            "application/vnd.apple.mpegurl",
            rendered.toByteArray(StandardCharsets.UTF_8),
            method == "HEAD"
        )
    }

    private fun serveSegment(
        output: java.io.OutputStream,
        method: String,
        rawUrl: String,
        rangeHeader: String?
    ) {
        val tsBytes = try {
            fetchAndDeobfuscateSegment(rawUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Error obteniendo segmento: ${e.message}")
            writeResponse(output, 502, "text/plain", "Segment error".toByteArray(), method == "HEAD")
            return
        }

        val totalLen = tsBytes.size
        if (rangeHeader != null && rangeHeader.startsWith("bytes=") && totalLen > 0) {
            val rangeSpec = rangeHeader.removePrefix("bytes=").split(",")[0].trim()
            val dashIdx = rangeSpec.indexOf('-')
            if (dashIdx >= 0) {
                val startStr = rangeSpec.substring(0, dashIdx)
                val endStr = rangeSpec.substring(dashIdx + 1)
                val start = if (startStr.isEmpty()) maxOf(0, totalLen - (endStr.toIntOrNull() ?: 0)) else (startStr.toIntOrNull() ?: 0)
                val end = if (endStr.isEmpty()) totalLen - 1 else minOf(totalLen - 1, endStr.toIntOrNull() ?: (totalLen - 1))
                if (start <= end && start < totalLen) {
                    val slice = tsBytes.copyOfRange(start, end + 1)
                    val extra = mapOf(
                        "Content-Range" to "bytes $start-$end/$totalLen",
                        "Accept-Ranges" to "bytes",
                        "Cache-Control" to "public, max-age=86400, immutable"
                    )
                    writeResponse(output, 206, "video/mp2t", slice, method == "HEAD", extra)
                    return
                }
            }
        }

        val extra = mapOf(
            "Accept-Ranges" to "bytes",
            "Cache-Control" to "public, max-age=86400, immutable"
        )
        writeResponse(output, 200, "video/mp2t", tsBytes, method == "HEAD", extra)
    }

    private fun fetchUpstreamPlaylist(channelId: String): String? {
        val token = TvNow247Deobfuscator.encodeToken(channelId)
        val domains = buildList {
            add(activeDomain)
            CANDIDATE_DOMAINS.forEach { if (it !in this) add(it) }
        }
        for (domain in domains) {
            val url = "https://$domain/api/proxy/playlist?token=$token"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", "https://$domain/")
                .build()
            try {
                fastPlaylistClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (body.contains("#EXTM3U") && (resp.code == 200 || resp.code == 503)) {
                        activeDomain = domain
                        return body
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun hasCachedSegment(url: String): Boolean {
        synchronized(segmentCache) {
            return segmentCache.containsKey(url)
        }
    }

    private fun fetchAndDeobfuscateSegment(rawUrl: String): ByteArray {
        synchronized(segmentCache) {
            segmentCache[rawUrl]?.let { return it }
        }

        val createdFuture = CompletableFuture<ByteArray>()
        val existingFuture = inFlight.putIfAbsent(rawUrl, createdFuture)
        if (existingFuture != null) {
            return existingFuture.get()
        }

        try {
            var lastErr: Exception? = null
            var rawBytes: ByteArray? = null
            for (attempt in 0 until 3) {
                try {
                    val req = Request.Builder()
                        .url(rawUrl)
                        .header("User-Agent", USER_AGENT)
                        .build()
                    segmentClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            rawBytes = resp.body?.bytes()
                        } else {
                            lastErr = RuntimeException("HTTP ${resp.code}")
                        }
                    }
                    if (rawBytes != null) break
                } catch (e: Exception) {
                    lastErr = e
                }
                if (attempt < 2) Thread.sleep(150)
            }

            val bytes = rawBytes ?: throw (lastErr ?: RuntimeException("Empty segment"))
            val tsBytes = TvNow247Deobfuscator.deobfuscateSegment(bytes)
            synchronized(segmentCache) {
                segmentCache[rawUrl] = tsBytes
            }
            createdFuture.complete(tsBytes)
            return tsBytes
        } catch (e: Exception) {
            createdFuture.completeExceptionally(e)
            throw e
        } finally {
            inFlight.remove(rawUrl, createdFuture)
        }
    }

    private fun parsePlaylistBody(text: String): Triple<Int, Int, List<Pair<String, String>>> {
        var mediaSeq = 0
        var targetDur = 6
        val segments = mutableListOf<Pair<String, String>>()
        var currentInf: String? = null

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSeq = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
                line.startsWith("#EXT-X-TARGETDURATION:") -> {
                    targetDur = line.substringAfter(":").trim().toIntOrNull() ?: 6
                }
                line.startsWith("#EXTINF:") -> {
                    currentInf = line
                }
                !line.startsWith("#") -> {
                    val inf = currentInf ?: "#EXTINF:$targetDur.0,"
                    segments.add(inf to line)
                    currentInf = null
                }
            }
        }
        return Triple(mediaSeq, targetDur, segments)
    }

    private fun getCachedM3u8(channelId: String): String? {
        val cached = lastRenderedM3u8[channelId] ?: return null
        val updated = lastUpdated[channelId] ?: 0L
        return if (System.currentTimeMillis() - updated < 300_000L) cached else null
    }

    @Synchronized
    private fun processAndExtend(
        channelId: String,
        mediaSeq: Int,
        targetDur: Int,
        incoming: List<Pair<String, String>>,
        baseUrl: String,
        bufferOffset: Double
    ): String {
        val now = System.currentTimeMillis()
        val lastT = lastUpdated[channelId] ?: 0L
        lastUpdated[channelId] = now

        val maxInactivityMs = maxOf(60_000L, targetDur * 6_000L)
        if (lastT > 0L && (now - lastT) > maxInactivityMs) {
            windows.remove(channelId)
            lastSeqAssigned.remove(channelId)
        }

        var existing = windows[channelId].orEmpty()
        if (existing.isNotEmpty()) {
            val existingKeys = existing.map { it.pathKey }.toSet()
            val incomingKeys = incoming.map { canonicalSegmentKey(it.second) }.toSet()
            if (existingKeys.intersect(incomingKeys).isEmpty()) {
                existing = emptyList()
                windows.remove(channelId)
            }
        }

        if (existing.isEmpty()) {
            val prevSeq = lastSeqAssigned[channelId]
            var currSeq = if (prevSeq != null && prevSeq >= mediaSeq) prevSeq + 1 else mediaSeq
            val newWindow = incoming.map { (inf, url) ->
                SegmentItem(seq = currSeq++, inf = inf, rawUrl = url)
            }
            windows[channelId] = newWindow
            lastSeqAssigned[channelId] = currSeq - 1
        } else {
            val existingKeys = existing.map { it.pathKey }.toMutableSet()
            var lastSeq = lastSeqAssigned[channelId] ?: existing.last().seq
            val updatedList = existing.toMutableList()

            for ((inf, url) in incoming) {
                val key = canonicalSegmentKey(url)
                if (key !in existingKeys) {
                    lastSeq++
                    updatedList.add(SegmentItem(seq = lastSeq, inf = inf, rawUrl = url))
                    existingKeys.add(key)
                }
            }
            lastSeqAssigned[channelId] = lastSeq
            windows[channelId] = if (updatedList.size > WINDOW_MAX_SEGMENTS) {
                updatedList.takeLast(WINDOW_MAX_SEGMENTS)
            } else {
                updatedList
            }
        }

        val contiguous = windows[channelId].orEmpty()
        val startSeq = contiguous.firstOrNull()?.seq ?: mediaSeq

        var maxSegDur = targetDur
        for (item in contiguous) {
            val durStr = item.inf.substringAfter(":", "").substringBefore(",").trim()
            val durFloat = durStr.toDoubleOrNull()
            if (durFloat != null) {
                maxSegDur = maxOf(maxSegDur, (durFloat + 0.999).toInt())
            }
        }

        val lines = mutableListOf(
            "#EXTM3U",
            "#EXT-X-VERSION:3",
            "#EXT-X-TARGETDURATION:$maxSegDur",
            "#EXT-X-MEDIA-SEQUENCE:$startSeq",
            "#EXT-X-INDEPENDENT-SEGMENTS"
        )
        if (bufferOffset != 0.0 && contiguous.size >= 2) {
            val offsetVal = -kotlin.math.abs(bufferOffset)
            lines.add(String.format(java.util.Locale.US, "#EXT-X-START:TIME-OFFSET=%.1f,PRECISE=NO", offsetVal))
        }
        for (item in contiguous) {
            val b64 = Base64.encodeToString(
                item.rawUrl.toByteArray(StandardCharsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            lines.add(item.inf)
            lines.add("$baseUrl/segment?b64=$b64")
        }

        val rendered = lines.joinToString("\n") + "\n"
        lastRenderedM3u8[channelId] = rendered
        return rendered
    }

    private fun decodeBase64Url(b64: String): String? {
        return try {
            val decoded = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP)
            String(decoded, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (pair in query.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[key] = value
            }
        }
        return map
    }

    private fun readLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        var b = input.read()
        if (b == -1) return null
        while (b != -1 && b != '\n'.code) {
            if (b != '\r'.code) baos.write(b)
            b = input.read()
        }
        if (b == -1 && baos.size() == 0) throw EOFException()
        return baos.toString(StandardCharsets.UTF_8.name())
    }

    private fun writeResponse(
        output: java.io.OutputStream,
        statusCode: Int,
        contentType: String,
        body: ByteArray,
        headOnly: Boolean,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val statusText = when (statusCode) {
            200 -> "OK"
            206 -> "Partial Content"
            400 -> "Bad Request"
            404 -> "Not Found"
            else -> "Bad Gateway"
        }
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $statusCode $statusText\r\n")
        sb.append("Content-Type: $contentType\r\n")
        sb.append("Content-Length: ${body.size}\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Connection: close\r\n")
        for ((k, v) in extraHeaders) {
            sb.append("$k: $v\r\n")
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        if (!headOnly && body.isNotEmpty()) {
            output.write(body)
        }
        output.flush()
    }
}

object TvNow247Manager {
    private const val TAG = "TvNow247Manager"
    private const val PREFS_NAME = "tvnow247_prefs"
    private const val KEY_CHANNELS_JSON = "channels_json"
    private const val KEY_LAST_FETCH = "last_fetch_ms"
    private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L // 6 horas
    private const val USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15"
    private val BASE_SITES = listOf("https://tvnow247.top", "https://tvnow247.today")

    val localProxy = TvNow247LocalProxy()

    suspend fun fetchChannels(context: Context, forceRefresh: Boolean = false): List<TvNowChannel> =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val cachedJson = prefs.getString(KEY_CHANNELS_JSON, null)
            val lastFetch = prefs.getLong(KEY_LAST_FETCH, 0L)
            val isCacheFresh = !cachedJson.isNullOrEmpty() && (System.currentTimeMillis() - lastFetch) < CACHE_TTL_MS

            if (!forceRefresh && isCacheFresh) {
                val decoded = decodeChannels(cachedJson!!)
                if (decoded.isNotEmpty()) return@withContext decoded
            }

            val client = NetworkClient.clientWithTimeout(8, 10)
            val jsRegex = Regex("""assets/(?:channels|main)-[a-zA-Z0-9_-]+\.js""")
            val itemRegex = Regex("""\{[^{}]*?channel_id:[^{}]*?\}""")
            val nameRegex = Regex("""channel_name:\s*"([^"]+)"""")
            val idRegex = Regex("""channel_id:\s*"([^"]+)"""")
            val logoRegex = Regex("""logoUrl:\s*"([^"]+)"""")
            val groupRegex = Regex("""country:\s*"([^"]+)"""")

            for (site in BASE_SITES) {
                try {
                    val req = Request.Builder().url(site).header("User-Agent", USER_AGENT).build()
                    val html = client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string() else null
                    } ?: continue

                    val jsPaths = jsRegex.findAll(html).map { it.value }.distinct().toList()
                    for (path in jsPaths) {
                        val jsUrl = "$site/${path.trimStart('/')}"
                        val jsReq = Request.Builder().url(jsUrl).header("User-Agent", USER_AGENT).build()
                        val jsBody = client.newCall(jsReq).execute().use { resp ->
                            if (resp.isSuccessful) resp.body?.string() else null
                        } ?: continue

                        if (!jsBody.contains("channel_name")) continue

                        val list = mutableListOf<TvNowChannel>()
                        for (match in itemRegex.findAll(jsBody)) {
                            val block = match.value
                            val name = nameRegex.find(block)?.groupValues?.get(1)?.trim() ?: continue
                            val id = idRegex.find(block)?.groupValues?.get(1)?.trim() ?: continue
                            val logo = logoRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
                            val group = groupRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty().ifEmpty { "General" }
                            list.add(TvNowChannel(id = id, name = name, logo = logo, group = group))
                        }

                        if (list.isNotEmpty()) {
                            prefs.edit {
                                putString(KEY_CHANNELS_JSON, encodeChannels(list))
                                putLong(KEY_LAST_FETCH, System.currentTimeMillis())
                            }
                            Log.d(TAG, "Cargados ${list.size} canales TVNow247 desde $site")
                            return@withContext list
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Error cargando canales desde $site: ${e.message}")
                }
            }

            // Fallback a caché si falló la red
            if (!cachedJson.isNullOrEmpty()) {
                val decoded = decodeChannels(cachedJson)
                if (decoded.isNotEmpty()) return@withContext decoded
            }
            emptyList()
        }

    fun getPlayableUrl(channelId: String): String {
        return localProxy.getPlaylistUrl(channelId)
    }

    private fun encodeChannels(channels: List<TvNowChannel>): String {
        val arr = JSONArray()
        for (ch in channels) {
            arr.put(
                JSONObject().apply {
                    put("id", ch.id)
                    put("name", ch.name)
                    put("logo", ch.logo)
                    put("group", ch.group)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeChannels(json: String): List<TvNowChannel> {
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        TvNowChannel(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            logo = obj.optString("logo", ""),
                            group = obj.optString("group", "General")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
