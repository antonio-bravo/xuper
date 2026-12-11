package com.example.xuper.data

import com.example.xuper.model.M3UList
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

sealed class QrUploadPayload {
    data class UrlList(val name: String, val url: String) : QrUploadPayload()
    data class M3uFileContent(val name: String, val content: String) : QrUploadPayload()
    data class BackupJson(val lists: List<M3UList>) : QrUploadPayload()
}

data class ParsedHttpRequest(
    val method: String,
    val path: String,
    val queryParams: Map<String, String>,
    val contentLength: Int
)

object LocalListUploadServer {
    private const val MAX_BODY_BYTES = 4 * 1024 * 1024

    class ServerSession(
        private val serverSocket: ServerSocket,
        val ipAddress: String,
        val port: Int,
        val token: String
    ) {
        private val closed = AtomicBoolean(false)
        val url: String get() = "http://$ipAddress:$port/?token=$token"

        fun stop() {
            if (closed.compareAndSet(false, true)) {
                try {
                    serverSocket.close()
                } catch (_: Exception) {}
            }
        }
    }

    fun detectLanIpAddress(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                if (name.startsWith("tun") || name.startsWith("tap") || name.startsWith("ppp") || name.startsWith("rmnet") || name.startsWith("dummy")) {
                    continue
                }
                val priority = when {
                    name.startsWith("wlan") || name.startsWith("wifi") -> 0
                    name.startsWith("eth") -> 1
                    else -> 2
                }
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        candidates.add(priority to host)
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        } catch (_: Exception) {
            null
        }
    }

    fun parseHttpRequestHeader(headerLines: List<String>): ParsedHttpRequest? {
        val requestLine = headerLines.firstOrNull()?.trim().orEmpty()
        if (requestLine.isEmpty()) return null
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null

        val method = parts[0].uppercase()
        val rawTarget = parts[1]
        val qIdx = rawTarget.indexOf('?')
        val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
        val queryString = if (qIdx >= 0 && qIdx + 1 < rawTarget.length) rawTarget.substring(qIdx + 1) else ""

        val queryParams = mutableMapOf<String, String>()
        if (queryString.isNotEmpty()) {
            queryString.split("&").forEach { pair ->
                val eqIdx = pair.indexOf('=')
                if (eqIdx > 0) {
                    val key = decodeQueryComponent(pair.substring(0, eqIdx))
                    val value = decodeQueryComponent(pair.substring(eqIdx + 1))
                    queryParams[key] = value
                } else if (pair.isNotEmpty()) {
                    queryParams[decodeQueryComponent(pair)] = ""
                }
            }
        }

        var contentLength = 0
        for (line in headerLines.drop(1)) {
            val colonIdx = line.indexOf(':')
            if (colonIdx > 0) {
                val headerName = line.substring(0, colonIdx).trim()
                if (headerName.equals("Content-Length", ignoreCase = true)) {
                    contentLength = line.substring(colonIdx + 1).trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
                }
            }
        }

        return ParsedHttpRequest(
            method = method,
            path = path,
            queryParams = queryParams,
            contentLength = contentLength
        )
    }

    private fun decodeQueryComponent(value: String): String {
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }

    fun parseUploadJson(jsonStr: String): Result<QrUploadPayload> {
        return try {
            val root = JSONObject(jsonStr.trim())
            val mode = root.optString("mode", "").trim().lowercase()
            val name = root.optString("name", "").trim()

            when (mode) {
                "url" -> {
                    val url = root.optString("url", "").trim()
                    if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                        return Result.failure(IllegalArgumentException("URL inválida: debe comenzar por http:// o https://"))
                    }
                    val finalName = name.ifEmpty { "Lista móvil" }
                    Result.success(QrUploadPayload.UrlList(name = finalName, url = url))
                }
                "m3u" -> {
                    val content = root.optString("content", "").trim()
                    if (content.isEmpty()) {
                        return Result.failure(IllegalArgumentException("El archivo M3U está vacío"))
                    }
                    val finalName = name.ifEmpty { "Lista local QR" }
                    Result.success(QrUploadPayload.M3uFileContent(name = finalName, content = content))
                }
                "json" -> {
                    val content = root.optString("content", "").trim()
                    val decoded = M3UListSerializer.decodeListsFromJson(content)
                    if (decoded.isEmpty()) {
                        return Result.failure(IllegalArgumentException("El JSON no contiene listas válidas"))
                    }
                    Result.success(QrUploadPayload.BackupJson(lists = decoded))
                }
                else -> Result.failure(IllegalArgumentException("Modo de subida no soportado"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun start(
        onPayloadReceived: (QrUploadPayload) -> Unit,
        onError: (String) -> Unit = {}
    ): ServerSession? {
        val ip = detectLanIpAddress() ?: return null
        val token = UUID.randomUUID().toString().replace("-", "").take(12)
        val serverSocket = try {
            ServerSocket(0)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "No se pudo abrir el puerto local")
            return null
        }

        val session = ServerSession(
            serverSocket = serverSocket,
            ipAddress = ip,
            port = serverSocket.localPort,
            token = token
        )

        thread(name = "XuperQrUploadServer", isDaemon = true) {
            while (!serverSocket.isClosed) {
                try {
                    val socket = serverSocket.accept()
                    thread(name = "XuperQrUploadClient", isDaemon = true) {
                        handleClient(socket, token, onPayloadReceived)
                    }
                } catch (_: SocketException) {
                    break
                } catch (e: Exception) {
                    if (!serverSocket.isClosed) {
                        onError(e.localizedMessage ?: "Error en servidor QR")
                    }
                }
            }
        }

        return session
    }

    private fun handleClient(
        socket: Socket,
        expectedToken: String,
        onPayloadReceived: (QrUploadPayload) -> Unit
    ) {
        socket.use { client ->
            client.soTimeout = 15_000
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()

            val headerLines = readHeaderLines(input) ?: return
            val parsed = parseHttpRequestHeader(headerLines) ?: run {
                writeResponse(output, 400, "Bad Request", "text/plain; charset=utf-8", "Bad Request")
                return
            }

            if (parsed.queryParams["token"] != expectedToken) {
                writeResponse(output, 403, "Forbidden", "text/plain; charset=utf-8", "Token inválido")
                return
            }

            when {
                parsed.method == "GET" && parsed.path == "/" -> {
                    writeResponse(
                        output,
                        200,
                        "OK",
                        "text/html; charset=utf-8",
                        buildUploadHtmlPage(expectedToken)
                    )
                }
                parsed.method == "POST" && parsed.path == "/upload" -> {
                    if (parsed.contentLength <= 0 || parsed.contentLength > MAX_BODY_BYTES) {
                        writeResponse(
                            output,
                            413,
                            "Payload Too Large",
                            "application/json; charset=utf-8",
                            """{"ok":false,"error":"Tamaño inválido o superior a 4MB"}"""
                        )
                        return
                    }

                    val bodyBytes = readFixedBytes(input, parsed.contentLength)
                    val bodyStr = String(bodyBytes, StandardCharsets.UTF_8)
                    val result = parseUploadJson(bodyStr)
                    result.onSuccess { payload ->
                        onPayloadReceived(payload)
                        writeResponse(
                            output,
                            200,
                            "OK",
                            "application/json; charset=utf-8",
                            """{"ok":true}"""
                        )
                    }.onFailure { err ->
                        val safeMsg = (err.message ?: "Error al procesar la lista")
                            .replace("\"", "'")
                        writeResponse(
                            output,
                            400,
                            "Bad Request",
                            "application/json; charset=utf-8",
                            """{"ok":false,"error":"$safeMsg"}"""
                        )
                    }
                }
                else -> {
                    writeResponse(output, 404, "Not Found", "text/plain; charset=utf-8", "Not Found")
                }
            }
        }
    }

    private fun readHeaderLines(input: BufferedInputStream): List<String>? {
        val lines = mutableListOf<String>()
        while (true) {
            val line = readLineCrLf(input) ?: return if (lines.isEmpty()) null else lines
            if (line.isEmpty()) break
            lines.add(line)
            if (lines.size > 64) break
        }
        return if (lines.isEmpty()) null else lines
    }

    private fun readLineCrLf(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString("UTF-8")
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                baos.write(b)
                if (baos.size() > 8192) break
            }
        }
        return baos.toString("UTF-8")
    }

    private fun readFixedBytes(input: BufferedInputStream, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read == -1) throw EOFException("Fin inesperado del cuerpo HTTP")
            offset += read
        }
        return buffer
    }

    private fun writeResponse(
        output: java.io.OutputStream,
        statusCode: Int,
        statusText: String,
        contentType: String,
        body: String
    ) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        output.write(headers)
        output.write(bodyBytes)
        output.flush()
    }

    internal fun buildUploadHtmlPage(token: String): String {
        val safeToken = token.replace("\"", "")
        return """
<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Xuper TV · Enviar Lista</title>
  <style>
    body { font-family: system-ui, -apple-system, sans-serif; background: #0f1116; color: #f1f5f9; margin: 0; padding: 20px; }
    .card { max-width: 480px; margin: 0 auto; background: #1a1f29; border-radius: 14px; padding: 20px; box-shadow: 0 10px 30px rgba(0,0,0,0.4); }
    h1 { font-size: 1.25rem; margin: 0 0 6px; color: #38bdf8; }
    p.sub { font-size: 0.9rem; color: #94a3b8; margin: 0 0 18px; }
    label { display: block; font-size: 0.85rem; margin: 12px 0 6px; color: #cbd5e1; }
    input[type=text], input[type=url], input[type=file] { width: 100%; box-sizing: border-box; padding: 11px; border-radius: 8px; border: 1px solid #334155; background: #0f172a; color: #f8fafc; font-size: 0.95rem; }
    button { width: 100%; margin-top: 14px; padding: 12px; border: 0; border-radius: 8px; background: #0284c7; color: #fff; font-weight: 700; font-size: 0.95rem; cursor: pointer; }
    button:active { opacity: 0.85; }
    .divider { height: 1px; background: #2d3748; margin: 22px 0; }
    #status { margin-top: 16px; padding: 10px 12px; border-radius: 8px; display: none; font-size: 0.9rem; }
    .ok { display: block !important; background: #064e3b; color: #a7f3d0; }
    .err { display: block !important; background: #7f1d1d; color: #fecaca; }
  </style>
</head>
<body>
  <div class="card">
    <h1>Enviar lista a Xuper TV</h1>
    <p class="sub">Pega una URL M3U/JSON o selecciona un archivo desde tu móvil.</p>

    <label for="listName">Nombre de la lista</label>
    <input id="listName" type="text" placeholder="Ej. Mi Lista TDT" />

    <label for="listUrl">URL de la lista (http/https)</label>
    <input id="listUrl" type="url" placeholder="https://ejemplo.com/lista.m3u8" />
    <button type="button" onclick="sendUrl()">Enviar URL a la TV</button>

    <div class="divider"></div>

    <label for="fileInput">O sube un archivo (.m3u, .m3u8, .json)</label>
    <input id="fileInput" type="file" accept=".m3u,.m3u8,.json,text/plain,application/json" />
    <button type="button" onclick="sendFile()">Subir Archivo a la TV</button>

    <div id="status"></div>
  </div>

  <script>
    const TOKEN = "$safeToken";
    function showStatus(msg, isError) {
      const el = document.getElementById("status");
      el.textContent = msg;
      el.className = isError ? "err" : "ok";
    }

    async function postPayload(payload) {
      try {
        const res = await fetch("/upload?token=" + encodeURIComponent(TOKEN), {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload)
        });
        const data = await res.json();
        if (res.ok && data.ok) {
          showStatus("Lista enviada correctamente a la TV.", false);
        } else {
          showStatus(data.error || "Error al enviar la lista.", true);
        }
      } catch (e) {
        showStatus("No se pudo conectar con la TV.", true);
      }
    }

    function sendUrl() {
      const name = document.getElementById("listName").value.trim();
      const url = document.getElementById("listUrl").value.trim();
      if (!url) {
        showStatus("Introduce una URL válida.", true);
        return;
      }
      postPayload({ mode: "url", name: name, url: url });
    }

    function sendFile() {
      const fileInput = document.getElementById("fileInput");
      const file = fileInput.files && fileInput.files[0];
      if (!file) {
        showStatus("Selecciona un archivo primero.", true);
        return;
      }
      const reader = new FileReader();
      reader.onload = function(evt) {
        const content = String(evt.target.result || "");
        const customName = document.getElementById("listName").value.trim();
        const fallbackName = file.name.replace(/\.(m3u8?|json)${'$'}/i, "");
        const isJsonBackup = file.name.toLowerCase().endsWith(".json") && content.trim().startsWith("[");
        if (isJsonBackup) {
          postPayload({ mode: "json", name: customName || fallbackName, content: content });
        } else {
          postPayload({ mode: "m3u", name: customName || fallbackName, content: content });
        }
      };
      reader.readAsText(file);
    }
  </script>
</body>
</html>
        """.trimIndent()
    }
}
