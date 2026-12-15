package com.example.xuper.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

data class ZicoTvChannel(
    val id: Int,
    val name: String,
    val group: String,
    val logoUrl: String? = null,
    val epgUrl: String? = null,
    val epgOnly: Boolean = false
)

data class ZicoTvStreamSource(
    val label: String,
    val url: String
)

data class ZicoTvTokenInfo(
    val channelId: Int,
    val channelName: String,
    val token: String,
    val streamUrl: String,
    val cdn: String,
    val ttlSeconds: Long,
    val expiresAtMillis: Long,
    val sources: List<ZicoTvStreamSource> = emptyList()
) {
    val isExpired: Boolean
        get() = System.currentTimeMillis() >= (expiresAtMillis - 120_000) // Renovar 2 min antes
}

class ZicoTvManager(private val context: Context) {

    companion object {
        private const val TAG = "ZicoTvManager"
        private val BASE_URLS = listOf("https://bp.zicotv.cc", "https://zicotvhd.xyz")
        private const val USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15"

        val CANALES_FIJOS = mapOf(
            1 to ZicoTvChannel(
                1,
                "DAZN LaLiga",
                "Fútbol",
                epgUrl = "https://www.dazn.com/es-ES/epg-fixture/2wtuigi6bdoqk0p5g9f620e6d/g4xuuh9i2y2b13yamobxm8men"
            ),
            2 to ZicoTvChannel(
                2,
                "DAZN 1",
                "Deportes",
                epgUrl = "https://www.dazn.com/es-ES/epg-fixture/2wtuigi6bdoqk0p5g9f620e6d/g4xuuh9i2y2b13yamobxm8men"
            ),
            3 to ZicoTvChannel(
                3,
                "DAZN 2",
                "Deportes",
                epgUrl = "https://www.dazn.com/es-ES/epg-fixture/315scyarmf6xmewbwnc28ryti/7kz6de1zs0wq13yx0rdsszp4t"
            ),
            4 to ZicoTvChannel(4, "LaLiga TV Bar", "Fútbol"),
            5 to ZicoTvChannel(5, "Movistar Liga de Campeones 3", "Fútbol"),
            6 to ZicoTvChannel(6, "Movistar Liga de Campeones", "Fútbol"),
            7 to ZicoTvChannel(7, "Movistar Liga de Campeones 4", "Fútbol"),
            8 to ZicoTvChannel(8, "Movistar Liga de Campeones 2", "Fútbol"),
            9 to ZicoTvChannel(9, "Movistar #Vamos", "Deportes"),
            10 to ZicoTvChannel(10, "ESPN Deportes", "Deportes"),
            11 to ZicoTvChannel(
                11,
                "DAZN F1",
                "Motor",
                epgUrl = "https://www.dazn.com/es-ES/epg-fixture/dh5fydcxhi4azr2umw5fo4d7b/ng4ei1s4tvvk182ndxjeaj08p"
            ),
            12 to ZicoTvChannel(
                12,
                "LaLiga TV Hypermotion",
                "Fútbol",
                epgUrl = "https://www.dazn.com/es-ES/epg-fixture/9m5b9w4d0tqwqu45vkrzj5if/1o8qrrfzjsf0r1gh6jmd74rbi2"
            ),
            13 to ZicoTvChannel(13, "Sky Sports Main Event", "Deportes"),
            14 to ZicoTvChannel(14, "Movistar Liga de Campeones 5", "Fútbol"),
            15 to ZicoTvChannel(15, "DAZN LaLiga 2", "Fútbol"),
            16 to ZicoTvChannel(16, "Sport TV 2", "Deportes"),
            17 to ZicoTvChannel(17, "Amazon Prime Video Spain", "Deportes"),
            18 to ZicoTvChannel(18, "Movistar Deportes 3", "Deportes"),
            19 to ZicoTvChannel(19, "Movistar Deportes", "Deportes"),
            20 to ZicoTvChannel(20, "Movistar Deportes 6", "Deportes"),
            21 to ZicoTvChannel(21, "UFC", "Combate"),
            22 to ZicoTvChannel(22, "LaLiga TV 2 por Movistar Plus", "Fútbol"),
            23 to ZicoTvChannel(23, "Eurosport 1 Spain", "Deportes"),
            24 to ZicoTvChannel(24, "LaLiga TV Hypermotion 2", "Fútbol"),
            25 to ZicoTvChannel(25, "NBA 1", "Baloncesto"),
            28 to ZicoTvChannel(28, "Movistar Plus+", "General"),
            32 to ZicoTvChannel(32, "Multichampions", "Fútbol"),
            34 to ZicoTvChannel(34, "DAZN 3 Spain", "Deportes"),
            35 to ZicoTvChannel(35, "Movistar Deportes 2", "Deportes"),
            36 to ZicoTvChannel(36, "Eurosport 2 Spain", "Deportes"),
            37 to ZicoTvChannel(37, "DAZN 4 Spain", "Deportes"),
            38 to ZicoTvChannel(38, "LaLiga TV Bar Aux", "Fútbol"),
            39 to ZicoTvChannel(39, "Movistar LaLiga 4", "Fútbol"),
            41 to ZicoTvChannel(41, "Movistar LaLiga 3", "Fútbol"),
            46 to ZicoTvChannel(46, "Movistar Liga de Campeones 8", "Fútbol"),
            47 to ZicoTvChannel(47, "Movistar Liga de Campeones 7", "Fútbol"),
            48 to ZicoTvChannel(48, "Movistar Liga de Campeones 6", "Fútbol"),
            101 to ZicoTvChannel(101, "Eurosport 1", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/alnsxrld2terkfh16p71pan0a/1kaqhtrr0kcl11563aff0431p8", epgOnly = true),
            102 to ZicoTvChannel(102, "Eurosport 2", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/53rj4oz4o9yzf85xba87vupps/1ga4f7hq0t8lu19ptfdbnne7v0", epgOnly = true),
            105 to ZicoTvChannel(105, "NFL Network", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/86wy4j1zq7l2vyyq3w6m96fdl/11cfwz95fsl161bmgx3yuk3z2e", epgOnly = true),
            107 to ZicoTvChannel(107, "FIBA TV", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/1l9qgemzk0lhe1xvs04dk1bxr7/aabd7nbrgwuw1cz4utgkd4bvu", epgOnly = true),
            108 to ZicoTvChannel(108, "Red Bull TV", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/57edcadqrcnal4gp0ckt4l9sx/1drhnrh91tkv1fwzqxaj1tbrc", epgOnly = true),
            109 to ZicoTvChannel(109, "Unbeaten", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/a1poanwe3ptn3f7y2s7scgaem/uzmhisztf6ek1k1d4wuu25qas", epgOnly = true),
            112 to ZicoTvChannel(112, "Primera Federación", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/1relkhujivv331gjhvz87nv2d1/1ih4or13ou3x41uwy4lhaa2mtf", epgOnly = true),
            113 to ZicoTvChannel(113, "Fox Footy", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/1s2p1xqn6hacn1rxbmdf4k0x4x/1x9sg48lwym6j1qc6f0kutzf5b", epgOnly = true),
            114 to ZicoTvChannel(114, "Fox League", "DAZN", epgUrl = "https://www.dazn.com/es-ES/epg-fixture/1r59nqtp4g2tx1fixi2a5vwuit/fwgsn8lxh8ep1nzmefzwpsrpo", epgOnly = true)
        )
    }

    private val cachedTokens = ConcurrentHashMap<Int, ZicoTvTokenInfo>()
    private val cachedChannels = ConcurrentHashMap<Int, ZicoTvChannel>()
    private var lastChannelsUpdateMillis: Long = 0
    @Volatile
    private var preferredBaseUrl: String = BASE_URLS.first()

    private val eventsClient by lazy {
        NetworkClient.clientWithTimeout(connectSeconds = 8, readSeconds = 8)
    }

    private val tokenClient by lazy {
        NetworkClient.clientWithTimeout(connectSeconds = 10, readSeconds = 10)
    }

    private fun orderedBaseUrls(): List<String> =
        listOf(preferredBaseUrl) + BASE_URLS.filter { it != preferredBaseUrl }

    suspend fun fetchChannels(forceRefresh: Boolean = false): List<ZicoTvChannel> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedChannels.isNotEmpty() && (now - lastChannelsUpdateMillis < 300_000)) {
            return@withContext cachedChannels.values.sortedBy { it.name }
        }

        val channels = ConcurrentHashMap<Int, ZicoTvChannel>()
        CANALES_FIJOS.forEach { (id, channel) ->
            channels[id] = channel
        }

        for (baseUrl in orderedBaseUrls()) {
            try {
                val request = Request.Builder()
                    .url("$baseUrl/api/v1/events")
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                    .build()

                eventsClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val responseStr = response.body.string()
                        val rootObj = JSONObject(responseStr)
                        val eventsArr = rootObj.optJSONArray("data")
                        if (eventsArr != null) {
                            for (i in 0 until eventsArr.length()) {
                                val ev = eventsArr.getJSONObject(i)
                                val sportCat = ev.optString("sport_category", "Eventos").lowercase().replaceFirstChar { it.uppercase() }
                                val title = ev.optString("title", "")
                                val sourcesArr = ev.optJSONArray("sources")
                                if (sourcesArr != null) {
                                    for (j in 0 until sourcesArr.length()) {
                                        val src = sourcesArr.getJSONObject(j)
                                        if (src.optString("source") == "own") {
                                            val cid = src.optInt("channel_id", -1)
                                            val cname = src.optString("name", "Canal $cid")
                                            if (cid > 0) {
                                                val fullName = if (title.isNotEmpty() && title != cname) "$cname - $title" else cname
                                                if (!channels.containsKey(cid)) {
                                                    channels[cid] = ZicoTvChannel(cid, fullName, sportCat)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        preferredBaseUrl = baseUrl
                        break
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "No se pudieron obtener eventos dinámicos de ZicoTV ($baseUrl): ${e.message}")
            }
        }

        cachedChannels.clear()
        cachedChannels.putAll(channels)
        lastChannelsUpdateMillis = now
        return@withContext cachedChannels.values.sortedBy { it.name }
    }

    /**
     * Obtiene el token HLS activo para un canal determinado.
     * Solicita siempre la duración de 3 horas (`{"native": true}`).
     */
    suspend fun getTokenForChannel(channelId: Int, forceRefresh: Boolean = false): ZicoTvTokenInfo = withContext(Dispatchers.IO) {
        val cached = cachedTokens[channelId]
        if (!forceRefresh && cached != null && !cached.isExpired) {
            return@withContext cached
        }

        var lastError: Exception? = null
        for (baseUrl in orderedBaseUrls()) {
            try {
                val tokenInfo = fetchTokenFromBaseUrl(baseUrl, channelId)
                preferredBaseUrl = baseUrl
                cachedTokens[channelId] = tokenInfo
                return@withContext tokenInfo
            } catch (e: Exception) {
                Log.w(TAG, "Fallo obteniendo token en $baseUrl para canal $channelId: ${e.message}")
                lastError = e
            }
        }
        throw lastError ?: Exception("No se pudo obtener token de ZicoTV para el canal $channelId")
    }

    private fun fetchTokenFromBaseUrl(baseUrl: String, channelId: Int): ZicoTvTokenInfo {
        val playerUrlStr = "$baseUrl/api/player/$channelId"
        val playerRequest = Request.Builder()
            .url(playerUrlStr)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .build()

        val html = tokenClient.newCall(playerRequest).execute().use { playerResp ->
            if (!playerResp.isSuccessful) {
                throw Exception("Canal $channelId no disponible en ZicoTV (HTTP ${playerResp.code})")
            }
            playerResp.body.string()
        }

        val renewPattern = Pattern.compile("var\\s+ZT_RENEW\\s*=\\s*(\\{.*?\\});")
        val matcher = renewPattern.matcher(html)
        if (!matcher.find()) {
            throw Exception("No se pudo extraer la firma ZT_RENEW para el canal $channelId")
        }

        val renewJsonStr = matcher.group(1) ?: throw Exception("Firma ZT_RENEW vacía")
        val renewObj = JSONObject(renewJsonStr)
        val renewPath = renewObj.optString("url", "")
        if (renewPath.isEmpty()) {
            throw Exception("Ruta de renovación inválida en ZicoTV")
        }

        // Enviar payload {"native": true} para solicitar token de 3 horas (10800s)
        val payload = JSONObject().apply { put("native", true) }.toString()
        val renewRequest = Request.Builder()
            .url("$baseUrl$renewPath")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", USER_AGENT)
            .header("Referer", playerUrlStr)
            .header("Origin", baseUrl)
            .header("Accept", "application/json")
            .build()

        val renewResponseStr = tokenClient.newCall(renewRequest).execute().use { renewResp ->
            val bodyStr = renewResp.body.string()
            if (!renewResp.isSuccessful) {
                throw Exception("Fallo al renovar token de ZicoTV (HTTP ${renewResp.code}): $bodyStr")
            }
            bodyStr
        }

        val responseObj = JSONObject(renewResponseStr)
        val sourcesArr = responseObj.optJSONArray("sources") ?: throw Exception("Sin fuentes activas para canal $channelId")

        val visibleSources = mutableListOf<ZicoTvStreamSource>()
        val hiddenSources = mutableListOf<ZicoTvStreamSource>()
        for (i in 0 until sourcesArr.length()) {
            val src = sourcesArr.getJSONObject(i)
            val locked = src.optBoolean("locked", false)
            val hidden = src.optBoolean("hidden", false)
            val urlStr = src.optString("url", "")
            val labelStr = src.optString("label", "CDN ${i + 1}").ifBlank { "CDN ${i + 1}" }
            if (!locked && urlStr.isNotEmpty()) {
                val entry = ZicoTvStreamSource(label = labelStr, url = urlStr)
                if (hidden) hiddenSources.add(entry) else visibleSources.add(entry)
            }
        }
        val availableSources = visibleSources + hiddenSources
        val primarySource = availableSources.firstOrNull()
            ?: throw Exception("Todas las fuentes del canal $channelId están bloqueadas o vacías")
        val chosenStreamUrl = primarySource.url
        val chosenCdn = primarySource.label

        val ttlSeconds = responseObj.optLong("ttl", 10800L) // 3 horas por defecto
        val expiresAtMillis = System.currentTimeMillis() + (ttlSeconds * 1000L)

        // Extraer token de la URL
        val tokenRegex = Regex("[?&]token=([^&]+)")
        val tokenMatch = tokenRegex.find(chosenStreamUrl)
        val tokenStr = tokenMatch?.groupValues?.get(1) ?: ""

        val channelName = CANALES_FIJOS[channelId]?.name ?: "Canal $channelId"

        val tokenInfo = ZicoTvTokenInfo(
            channelId = channelId,
            channelName = channelName,
            token = tokenStr,
            streamUrl = chosenStreamUrl,
            cdn = chosenCdn,
            ttlSeconds = ttlSeconds,
            expiresAtMillis = expiresAtMillis,
            sources = availableSources
        )

        Log.d(TAG, "Token ZicoTV (3h) generado para $channelName ($baseUrl): ttl=${ttlSeconds}s, url=$chosenStreamUrl")
        return tokenInfo
    }

    fun clearCache() {
        cachedTokens.clear()
        cachedChannels.clear()
        lastChannelsUpdateMillis = 0
    }
}
