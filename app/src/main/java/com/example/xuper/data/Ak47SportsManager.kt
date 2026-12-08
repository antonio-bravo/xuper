package com.example.xuper.data

import android.content.Context
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class Ak47Stream(
    val name: String,
    val channelName: String,
    val url: String,
    val logo: String = "",
    val group: String = "",
    val licenseKey: String? = null
)

data class Ak47Event(
    val id: String,
    val title: String,
    val channelName: String = "",
    val group: String,
    val logo: String = "",
    val isSpanishEvent: Boolean = false,
    val isMatchEvent: Boolean = false,
    val streams: List<Ak47Stream> = emptyList()
) {
    val broadcastingChannelsText: String
        get() = if (channelName.isNotEmpty()) channelName else streams.map { it.channelName }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
}

class Ak47SportsManager(private val context: Context) {

    companion object {
        private const val TAG = "Ak47SportsManager"
        private const val FIREBASE_KEY = "AIzaSyCOhPo6X5o8517oC_tFtH_L8ka3ElacTu0"
        private const val FIREBASE_CONFIG_URL = "https://firebaseremoteconfig.googleapis.com/v1/projects/ak47-sports/namespaces/firebase:fetch?key=$FIREBASE_KEY"
        private const val FALLBACK_SERVER = "https://holex99.pages.dev/"

        private val KEY_BYTES = "l9K5bT5xC1wP7pK1".toByteArray(Charsets.UTF_8)
        private val IV_BYTES = "k5K4nN7oU8hL6l19".toByteArray(Charsets.UTF_8)

        private val SPANISH_TEAMS_PATTERNS = listOf(
            "\\breal\\s+madrid\\b", "\\br\\.?\\s*madrid\\b", "\\batl[eé]tico(?:\\s+de)?\\s+madrid\\b", "\\batleti\\b",
            "\\bbar[cç]a\\b", "\\bfc\\s+barcelona\\b", "\\bbarcelona\\b", "\\bsevil+a(?:\\s+fc)?\\b",
            "\\b(?:real\\s+)?betis(?:\\s+balompi[eé])?\\b", "\\breal\\s+sociedad\\b", "\\bvillar+eal(?:\\s+cf)?\\b",
            "\\bvalencia(?:\\s+cf|\\s+basket)?\\b", "\\bathletic(?:\\s+club|\\s+bilbao)?\\b", "\\bgirona(?:\\s+fc|\\s+basket)?\\b",
            "\\bcelta(?:\\s+de\\s+vigo|\\s+vigo)?\\b", "\\b(?:ca\\s+)?osasuna\\b", "\\brayo(?:\\s+val+ecano)?\\b",
            "\\b(?:rcd\\s+)?mallorca\\b", "\\b(?:deportivo\\s+)?alav[eé]s\\b", "\\bgetafe(?:\\s+cf)?\\b",
            "\\b(?:rcd\\s+)?espanyol\\b", "\\b(?:ud\\s+)?las\\s+palmas\\b", "\\b(?:cd\\s+)?legan[eé]s\\b",
            "\\b(?:real\\s+)?val+adolid\\b", "\\blevante(?:\\s+ud)?\\b", "\\b(?:real\\s+)?zaragoza\\b",
            "\\bracing(?:\\s+de)?\\s+santander\\b", "\\b(?:racing(?:\\s+de)?\\s+)?ferrol\\b",
            "\\b(?:real\\s+)?sporting(?:\\s+de)?\\s+gij[oó]n\\b", "\\breal\\s+sporting\\b", "\\b(?:real\\s+)?oviedo\\b",
            "\\belche(?:\\s+cf)?\\b", "\\b(?:sd\\s+)?eibar\\b", "\\b(?:ud\\s+)?almer[ií]a\\b", "\\bgranada(?:\\s+cf|\\s+baloncesto)?\\b",
            "\\bc[aá]diz(?:\\s+cf)?\\b", "\\burgos(?:\\s+cf)?\\b", "\\balbacete(?:\\s+balompi[eé])?\\b", "\\bcastell[oó]n\\b",
            "\\bm[aá]laga(?:\\s+cf)?\\b", "(?<!central\\s)\\bc[oó]rdoba(?:\\s+cf)?\\b", "\\bdeportivo(?:\\s+de)?\\s+la\\s+coru[ñn]a\\b",
            "\\bdepor\\b", "\\b(?:fc\\s+)?cartagena\\b", "\\b(?:cd\\s+)?tenerife\\b", "\\b(?:cd\\s+)?eldense\\b",
            "\\b(?:cd\\s+)?mirand[eé]s\\b", "\\b(?:sd\\s+)?huesca\\b", "\\bponferradina\\b", "\\bcultural\\s+leonesa\\b",
            "\\bn[aà]stic(?:\\s+de\\s+tarragona)?\\b", "\\bgimn[aá]stic\\b", "\\brecreativo(?:\\s+de\\s+huelva)?\\b",
            "\\breal\\s+murcia\\b", "\\bucam\\s+murcia\\b", "\\bunionistas\\b", "\\bzamora\\s+cf\\b", "\\bbarakaldo\\b",
            "\\bsestao\\s+river\\b", "\\balcoyano\\b", "\\bh[eé]rcules(?:\\s+cf)?\\b", "\\bsabadell\\b", "\\bad\\s+ceuta\\b",
            "\\bbaskonia\\b", "\\bunicaja(?:\\s+m[aá]laga)?\\b", "\\bjoventut(?:\\s+badalona)?\\b", "\\bla\\s+laguna\\s+tenerife\\b",
            "\\blenovo\\s+tenerife\\b", "\\bgran\\s+canaria(?:\\s+cb)?\\b", "\\b(?:baxi\\s+)?manresa\\b", "\\bbilbao\\s+basket\\b",
            "\\bbreog[aá]n\\b", "\\bmorabanc\\s+andorra\\b", "\\bfor[cç]a\\s+lleida\\b", "\\bhiopos\\s+lleida\\b",
            "\\bleyma\\s+coru[ñn]a\\b", "\\bestudiantes(?:\\s+madrid|\\s+baloncesto)?\\b", "\\bpalencia\\s+baloncesto\\b",
            "\\bbidasoa(?:\\s+ir[uú]n)?\\b", "\\bademar\\s+le[oó]n\\b", "\\bpalma\\s+futsal\\b", "\\belpozo\\s+murcia\\b",
            "\\bmovistar\\s+inter\\b", "\\binter\\s+movistar\\b", "\\bja[eé]n\\s+para[ií]so\\b", "\\bjimbee\\s+cartagena\\b",
            "\\bespa[ñn]a\\b", "\\bspain\\b", "\\bselecci[oó]n\\s+espa[ñn]ola\\b"
        )

        private val RE_SPANISH_TEAMS = Regex(SPANISH_TEAMS_PATTERNS.joinToString("|") { "(?:$it)" }, RegexOption.IGNORE_CASE)
        private val RE_EVENT_SEPARATORS = Regex("\\b(?:vs\\.?|v|against|-|—|:)\\b|[-—:]", RegexOption.IGNORE_CASE)

        fun isSpanishTeamEvent(title: String): Boolean {
            if (title.isEmpty()) return false
            return RE_SPANISH_TEAMS.containsMatchIn(title)
        }

        fun isGenericOptionLabel(name: String): Boolean {
            if (name.isEmpty()) return true
            val clean = name.trim().lowercase()
            return clean.matches(Regex("""^(opci[oó]n|option|server|servidor|link|enlace|stream|hd|sd|\d+)(\s*\d+)?$"""))
        }

        fun normalizeCategoryName(rawCategory: String): String {
            val clean = rawCategory.trim().lowercase()
            return when {
                clean.contains("football") || clean.contains("fútbol") || clean.contains("soccer") -> "⚽ Fútbol"
                clean.contains("boxing") || clean.contains("boxeo") -> "🥊 Boxeo"
                clean.contains("basket") || clean.contains("baloncesto") || clean.contains("nba") -> "🏀 Baloncesto"
                clean.contains("motor") || clean.contains("f1") || clean.contains("motogp") -> "🏎️ Motor"
                clean.contains("ufc") || clean.contains("mma") || clean.contains("combat") || clean.contains("lucha") -> "🥊 Combate"
                clean.contains("tennis") || clean.contains("tenis") -> "🎾 Tenis"
                else -> rawCategory.trim()
            }
        }
    }

    private var activeBaseServer: String? = null
    private val cachedEvents = ConcurrentHashMap<String, Ak47Event>()
    private var lastFetchTimeMillis: Long = 0
    @Volatile
    private var lastErrorDetail: String? = null

    private val dohBootstrapClient: OkHttpClient by lazy {
        NetworkClient.defaultClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val resilientDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val systemResult = try {
                Dns.SYSTEM.lookup(hostname)
            } catch (_: UnknownHostException) {
                emptyList()
            }
            val validSystem = systemResult.filter { !it.isAnyLocalAddress && !it.isLoopbackAddress }
            if (validSystem.isNotEmpty()) {
                return validSystem
            }
            val dohIps = resolveViaDoh(hostname)
            if (dohIps.isNotEmpty()) {
                return dohIps
            }
            if (systemResult.isNotEmpty()) return systemResult
            throw UnknownHostException("Unable to resolve $hostname")
        }
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val endpoints = listOf(
            "https://1.1.1.1/dns-query?name=$hostname&type=A",
            "https://dns.google/resolve?name=$hostname&type=A"
        )
        for (url in endpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                dohBootstrapClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val json = JSONObject(resp.body.string())
                    val answers = json.optJSONArray("Answer") ?: continue
                    val ips = mutableListOf<InetAddress>()
                    for (i in 0 until answers.length()) {
                        val ans = answers.optJSONObject(i) ?: continue
                        if (ans.optInt("type") == 1) {
                            val data = ans.optString("data", "").trim()
                            if (data.isNotEmpty()) {
                                ips.add(InetAddress.getByName(data))
                            }
                        }
                    }
                    if (ips.isNotEmpty()) return ips
                }
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    private val httpClient by lazy {
        NetworkClient.defaultClient.newBuilder()
            .dns(resilientDns)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun getBaseServer(forceRefresh: Boolean = false): String = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            activeBaseServer?.let { return@withContext it }
        }

        try {
            val payload = JSONObject().apply {
                put("appId", "1:987682933046:android:b0d2f52255416b34cb0b97")
                put("appInstanceId", "12345678901234567890123456789012")
            }.toString()

            val request = Request.Builder()
                .url(FIREBASE_CONFIG_URL)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 11; Pixel 5 Build/RD2A.210905.003)")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val responseText = response.body?.string().orEmpty()
                    val jsonObj = JSONObject(responseText)
                    val entries = jsonObj.optJSONObject("entries")
                    var apiUrl = entries?.optString("api_url", "")
                    if (!apiUrl.isNullOrEmpty()) {
                        if (!apiUrl.endsWith("/")) apiUrl += "/"
                        Log.d(TAG, "Firebase Remote Config devolvió el servidor activo: $apiUrl")
                        activeBaseServer = apiUrl
                        return@withContext apiUrl
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error al consultar Firebase Remote Config: ${e.message}")
        }

        // Do not cache FALLBACK_SERVER in activeBaseServer so subsequent refreshes retry Firebase
        return@withContext FALLBACK_SERVER
    }

    private fun decryptAesCbc(base64Text: String): String? {
        return try {
            val cleanText = base64Text.trim()
            if (cleanText.isEmpty()) return null

            val cipherTextBytes = Base64.decode(cleanText, Base64.DEFAULT)
            val secretKeySpec = SecretKeySpec(KEY_BYTES, "AES")
            val ivSpec = IvParameterSpec(IV_BYTES)

            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, ivSpec)

            val decryptedBytes = cipher.doFinal(cipherTextBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Error al desencriptar AES: ${e.message}")
            null
        }
    }

    private suspend fun fetchAndDecryptJson(fullUrlStr: String): JSONArray? = withContext(Dispatchers.IO) {
        val targetUrlStr = if (!fullUrlStr.contains("?p=")) "$fullUrlStr?p=1" else fullUrlStr
        try {
            val request = Request.Builder()
                .url(targetUrlStr)
                .header("User-Agent", "okhttp/4.9.0")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val encryptedText = response.body.string()
                    val decryptedJsonStr = decryptAesCbc(encryptedText)
                    if (!decryptedJsonStr.isNullOrEmpty()) {
                        return@withContext JSONArray(decryptedJsonStr)
                    } else {
                        lastErrorDetail = "Fallo al desencriptar respuesta de $targetUrlStr"
                    }
                } else {
                    lastErrorDetail = "HTTP ${response.code} en $targetUrlStr"
                }
            }
        } catch (e: Exception) {
            lastErrorDetail = "${e.javaClass.simpleName}: ${e.message}"
            Log.w(TAG, "Error al descargar o desencriptar $targetUrlStr: ${e.message}")
        }
        return@withContext null
    }

    suspend fun fetchEvents(forceRefresh: Boolean = false): List<Ak47Event> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedEvents.isNotEmpty() && (now - lastFetchTimeMillis < 300_000)) {
            return@withContext cachedEvents.values.sortedByDescending { it.isSpanishEvent }
        }

        val baseServer = getBaseServer(forceRefresh)
        val endpoints = listOf("sports.txt", "categories.txt")
        val rawStreams = ConcurrentHashMap<String, MutableList<Ak47Stream>>()
        val eventMetadata = ConcurrentHashMap<String, Triple<String, String, String>>() // Key -> Triple(Group, Logo, ChannelName)
        val sportsEventsKeys = ConcurrentHashMap.newKeySet<String>()
        val requestSemaphore = Semaphore(20)
        var anyEndpointLoaded = false

        coroutineScope {
            val endpointJobs = endpoints.map { ep ->
                async {
                    val catUrl = baseServer + ep
                    val categoriesArr = requestSemaphore.withPermit { fetchAndDecryptJson(catUrl) } ?: return@async
                    anyEndpointLoaded = true
                    val catJobs = (0 until categoriesArr.length()).map { i ->
                        async {
                            val item = categoriesArr.optJSONObject(i) ?: return@async
                            val catStr = item.optString("cat", "")
                            if (catStr.isEmpty()) return@async

                            try {
                                val catObj = JSONObject(catStr)
                                if (!catObj.optBoolean("visible", true)) return@async

                                val catName = catObj.optString("name", "AK47Sports").trim()
                                val catType = catObj.optString("type", "")
                                val catApi = catObj.optString("api", "")

                                if (catType == "custom" && catApi.isNotEmpty()) {
                                    val chanUrl = baseServer + catApi
                                    val chanList = requestSemaphore.withPermit { fetchAndDecryptJson(chanUrl) } ?: return@async
                                    val channelJobs = (0 until chanList.length()).map { j ->
                                        async {
                                            val chItem = chanList.optJSONObject(j) ?: return@async
                                            val chStr = chItem.optString("channel", "")
                                            if (chStr.isEmpty()) return@async

                                            val chObj = JSONObject(chStr)
                                            if (!chObj.optBoolean("visible", true)) return@async

                                            val chName = chObj.optString("name", "Canal").trim()
                                            val chLogo = chObj.optString("logo", "")
                                            val chLinks = chObj.optString("links", "")

                                            if (chLinks.isNotEmpty()) {
                                                val proUrl = baseServer + chLinks
                                                val proData = requestSemaphore.withPermit { fetchAndDecryptJson(proUrl) } ?: return@async
                                                for (k in 0 until proData.length()) {
                                                    val streamObj = proData.optJSONObject(k) ?: continue
                                                    val sName = streamObj.optString("name", "").trim()
                                                    val sLink = streamObj.optString("link", "").trim()
                                                    val sApi = streamObj.optString("api", "").trim()

                                                    if (sLink.isNotEmpty()) {
                                                        val isSpecificEvent = !isGenericOptionLabel(sName)
                                                        val eventKey = if (isSpecificEvent) sName else chName
                                                        val streamChannelName = if (isSpecificEvent) chName else catName
                                                        val optionLabel = if (isSpecificEvent) chName else (if (sName.isNotEmpty()) sName else "Opción ${k + 1}")
                                                        val streamDisplayName = "$streamChannelName ($optionLabel)"
                                                        val normalizedGroup = normalizeCategoryName(catName)
                                                        val licenseKey = if (sApi.isNotEmpty() && sApi.contains(":")) sApi else null

                                                        val stream = Ak47Stream(
                                                            name = streamDisplayName,
                                                            channelName = streamChannelName,
                                                            url = sLink,
                                                            logo = chLogo,
                                                            group = normalizedGroup,
                                                            licenseKey = licenseKey
                                                        )

                                                        if (ep == "sports.txt" || isSpecificEvent) {
                                                            sportsEventsKeys.add(eventKey)
                                                        }
                                                        eventMetadata.putIfAbsent(eventKey, Triple(normalizedGroup, chLogo, streamChannelName))
                                                        rawStreams.computeIfAbsent(eventKey) { mutableListOf() }.let { list ->
                                                            synchronized(list) {
                                                                list.add(stream)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    channelJobs.awaitAll()
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Error procesando categoría AK47Sports: ${e.message}")
                            }
                        }
                    }
                    catJobs.awaitAll()
                }
            }
            endpointJobs.awaitAll()
        }

        if (!anyEndpointLoaded && rawStreams.isEmpty()) {
            val detail = lastErrorDetail?.let { " ($it)" } ?: ""
            throw IOException("No se pudo conectar con el servidor de AK47Sports [$baseServer]$detail")
        }

        val eventsList = mutableListOf<Ak47Event>()
        rawStreams.forEach { (eventTitle, streamsList) ->
            val meta = eventMetadata[eventTitle] ?: Triple("AK47Sports", "", "")
            val isSpanish = isSpanishTeamEvent(eventTitle)
            val isFromSportsFile = sportsEventsKeys.contains(eventTitle)
            val isMatch = isFromSportsFile || RE_EVENT_SEPARATORS.containsMatchIn(eventTitle) || isSpanish || meta.first.contains("event", ignoreCase = true) || meta.first.contains("sports", ignoreCase = true)
            val uniqueStreams = streamsList.distinctBy { it.url }

            eventsList.add(
                Ak47Event(
                    id = eventTitle.hashCode().toString(),
                    title = eventTitle,
                    channelName = meta.third,
                    group = meta.first,
                    logo = meta.second,
                    isSpanishEvent = isSpanish,
                    isMatchEvent = isMatch,
                    streams = uniqueStreams
                )
            )
        }

        val sortedEvents = eventsList.sortedWith(
            compareByDescending<Ak47Event> { it.isSpanishEvent }
                .thenBy { it.group }
                .thenBy { it.title }
        )

        cachedEvents.clear()
        sortedEvents.forEach { cachedEvents[it.id] = it }
        lastFetchTimeMillis = now

        Log.d(TAG, "Extracción de AK47Sports completada: ${sortedEvents.size} eventos agrupados (${sortedEvents.count { it.isSpanishEvent }} de equipos españoles)")
        return@withContext sortedEvents
    }

    fun clearCache() {
        cachedEvents.clear()
        lastFetchTimeMillis = 0
    }
}
