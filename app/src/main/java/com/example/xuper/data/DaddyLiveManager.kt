package com.example.xuper.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import java.net.URLEncoder
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class DaddyLiveItem(
    val id: String,
    val name: String,
    val url: String,
    val group: String,
    val isLiveEvent: Boolean = false
)

object DaddyLiveManager {
    private const val TAG = "DaddyLiveManager"
    private const val PREFS_NAME = "daddylive_prefs"
    private const val KEY_CACHE_JSON = "items_json_v2"
    private const val KEY_LAST_FETCH = "last_fetch_ms"
    private const val CACHE_TTL_MS = 30 * 60 * 1000L // 30 minutos
    private const val GITHUB_FALLBACK_M3U =
        "https://raw.githubusercontent.com/antonio-bravo/m3u/main/lista_daddylive.m3u"

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val DLHD_DOMAINS = listOf(
        "https://daddylive.li",
        "https://daddylive.at",
        "https://daddylive.app",
        "https://daddylive.mov"
    )

    suspend fun fetchItems(context: Context, forceRefresh: Boolean = false): List<DaddyLiveItem> =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val cachedJson = prefs.getString(KEY_CACHE_JSON, null)
            val lastFetch = prefs.getLong(KEY_LAST_FETCH, 0L)
            val isCacheFresh = !cachedJson.isNullOrEmpty() && (System.currentTimeMillis() - lastFetch) < CACHE_TTL_MS

            if (!forceRefresh && isCacheFresh) {
                val decoded = decodeItems(cachedJson!!)
                if (decoded.isNotEmpty()) return@withContext decoded
            }

            val items = mutableListOf<DaddyLiveItem>()
            val seenUrls = HashSet<String>()

            val activeDomain = findActiveDomain()
            if (activeDomain != null) {
                extractLiveEvents(activeDomain, items, seenUrls)
                extract247Channels(activeDomain, items, seenUrls)
            }

            // Fallback a lista M3U en GitHub si no se pudo obtener nada de los mirrors
            if (items.isEmpty()) {
                fetchGithubFallback(items, seenUrls)
            }

            if (items.isNotEmpty()) {
                prefs.edit {
                    putString(KEY_CACHE_JSON, encodeItems(items))
                    putLong(KEY_LAST_FETCH, System.currentTimeMillis())
                }
                Log.d(TAG, "Cargados ${items.size} elementos de DaddyLive")
                return@withContext items
            }

            if (!cachedJson.isNullOrEmpty()) {
                val decoded = decodeItems(cachedJson)
                if (decoded.isNotEmpty()) return@withContext decoded
            }
            emptyList()
        }

    private fun findActiveDomain(): String? {
        val probeClient = NetworkClient.clientWithTimeout(5, 5)
        for (domain in DLHD_DOMAINS) {
            try {
                val req = Request.Builder()
                    .url("$domain/channel")
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "*/*")
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) {
                        Log.d(TAG, "Mirror DaddyLive activo: $domain")
                        return domain
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun fetchJsonString(url: String, timeoutSec: Long = 12): String? {
        val client = NetworkClient.clientWithTimeout(timeoutSec, timeoutSec)
        val idx = url.indexOf('/', url.indexOf("://") + 3)
        val origin = if (idx > 0) url.substring(0, idx) else url
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", "$origin/channel")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                var raw = resp.body.string().trim().replace("\ufeff", "")
                if (raw.isEmpty()) return null
                raw = raw.replace(Regex(",\\s*([\\]}])"), "$1")
                raw
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error descargando $url: ${e.message}")
            null
        }
    }

    private fun fetchText(url: String, timeoutSec: Long = 12): String? {
        val client = NetworkClient.clientWithTimeout(timeoutSec, timeoutSec)
        val idx = url.indexOf('/', url.indexOf("://") + 3)
        val origin = if (idx > 0) url.substring(0, idx) else url
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", "$origin/channel")
            .header("X-Requested-With", "fetch")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body.string()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error descargando texto $url: ${e.message}")
            null
        }
    }

    fun slugifyChannel(name: String): String {
        val normalized = Normalizer.normalize(name, Normalizer.Form.NFKD)
        val ascii = normalized.replace(Regex("[^\\p{ASCII}]"), "")
        return ascii
            .replace(Regex("[^A-Za-z0-9-]+"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
    }

    private fun extract247Channels(
        baseDomain: String,
        out: MutableList<DaddyLiveItem>,
        seenUrls: MutableSet<String>
    ) {
        try {
            val channelPageUrl = "$baseDomain/channel"
            val channelHtml = fetchText(channelPageUrl, 15) ?: return
            val tokenMatch = Regex("""var\s+CHJ\s*=\s*"([^"]+)"""").find(channelHtml)
            val listsMatch = Regex("""var\s+enabledLists\s*=\s*(\[[^\]]+\])""").find(channelHtml)
            if (tokenMatch == null || listsMatch == null) {
                Log.w(TAG, "No se encontró el token CHJ o enabledLists en $channelPageUrl")
                return
            }

            val token = tokenMatch.groupValues[1]
            val listIds = JSONArray(listsMatch.groupValues[1])

            for (idx in 0 until listIds.length()) {
                val listId = listIds.optString(idx).trim()
                if (listId.isEmpty()) continue
                val dataUrl = "$baseDomain/channel?action=chdata" +
                    "&l=${URLEncoder.encode(listId, "UTF-8")}" +
                    "&t=${URLEncoder.encode(token, "UTF-8")}"
                val raw = fetchJsonString(dataUrl, 12) ?: continue
                try {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name").trim()
                        val channelId = slugifyChannel(name)
                        if (name.isEmpty() || channelId.isEmpty()) continue
                        val streamUrl = "$baseDomain/player/embed.php?id=${URLEncoder.encode(channelId, "UTF-8")}"
                        if (!seenUrls.add(streamUrl)) continue
                        out.add(
                            DaddyLiveItem(
                                id = "dlhd_${out.size + 1}",
                                name = name,
                                url = streamUrl,
                                group = classifyChannel(name),
                                isLiveEvent = false
                            )
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Error parseando chdata ($listId): ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error en catálogo dinámico DaddyLive: ${e.message}")
        }
    }

    private fun extractLiveEvents(
        baseDomain: String,
        out: MutableList<DaddyLiveItem>,
        seenUrls: MutableSet<String>
    ) {
        // tv1.json: Agenda por categorías
        fetchJsonString("$baseDomain/player/tv1.json", 8)?.let { raw ->
            try {
                val root = JSONObject(raw)
                val dateKeys = root.keys()
                while (dateKeys.hasNext()) {
                    val catList = root.optJSONArray(dateKeys.next()) ?: continue
                    for (i in 0 until catList.length()) {
                        val catItem = catList.optJSONObject(i) ?: continue
                        val rawCat = catItem.optString("Category", "Deportes")
                            .replace("⚽", "")
                            .replace("🏏", "")
                            .replace("🏈", "")
                            .replace("🏎️", "")
                            .replace("🏒", "")
                            .trim()
                        val group = if (rawCat.isNotEmpty()) "Eventos En Vivo - $rawCat" else "Eventos En Vivo"
                        val events = catItem.optJSONArray("events") ?: continue
                        for (j in 0 until events.length()) {
                            val ev = events.optJSONObject(j) ?: continue
                            val evTime = ev.optString("time", "").trim()
                            val evTitle = ev.optString("event", "Evento en Vivo").trim()
                            val channels = ev.optJSONArray("channels") ?: continue
                            for (k in 0 until channels.length()) {
                                val ch = channels.optJSONObject(k) ?: continue
                                val chName = ch.optString("channel_name", "Link 1").trim()
                                val url = ch.optString("embed_1")
                                    .ifBlank { ch.optString("embed_2") }
                                    .ifBlank { ch.optString("embed_3") }
                                    .trim()
                                if (url.isEmpty() || !seenUrls.add(url)) continue
                                val prefix = if (evTime.isNotEmpty()) "[$evTime] " else ""
                                out.add(
                                    DaddyLiveItem(
                                        id = "event_${out.size + 1}",
                                        name = "$prefix$evTitle ($chName)",
                                        url = url,
                                        group = group,
                                        isLiveEvent = true
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error parseando tv1.json: ${e.message}")
            }
        }

        // tv2.json: Eventos populares
        fetchJsonString("$baseDomain/player/tv2.json", 8)?.let { raw ->
            try {
                val root = JSONObject(raw)
                val pop = root.optJSONObject("Popular Live (by viewers)")
                val popEvents = pop?.optJSONArray("Live Events") ?: return@let
                for (i in 0 until popEvents.length()) {
                    val ev = popEvents.optJSONObject(i) ?: continue
                    val evTitle = ev.optString("event", "Evento Popular").trim()
                    val channels = ev.optJSONArray("channels") ?: continue
                    for (j in 0 until channels.length()) {
                        val ch = channels.optJSONObject(j) ?: continue
                        val keys = ch.keys().asSequence().filter { it.startsWith("embed_") }.sorted().toList()
                        for (k in keys) {
                            val url = ch.optString(k).trim()
                            if (url.isEmpty() || !seenUrls.add(url)) continue
                            out.add(
                                DaddyLiveItem(
                                    id = "pop_${out.size + 1}",
                                    name = "🔥 [TOP LIVE] $evTitle (${k.replace("embed_", "Opción ")})",
                                    url = url,
                                    group = "Eventos En Vivo - Destacados",
                                    isLiveEvent = true
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error parseando tv2.json: ${e.message}")
            }
        }
    }

    private fun fetchGithubFallback(out: MutableList<DaddyLiveItem>, seenUrls: MutableSet<String>) {
        try {
            val client = NetworkClient.clientWithTimeout(10, 12)
            val req = Request.Builder().url(GITHUB_FALLBACK_M3U).build()
            val body = client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body.string() else null
            } ?: return
            val parsed = M3UParser.parse(body, listName = "DaddyLive")
            for (ch in parsed) {
                if (ch.url.isNotEmpty() && seenUrls.add(ch.url)) {
                    out.add(
                        DaddyLiveItem(
                            id = "gh_${out.size + 1}",
                            name = ch.name,
                            url = ch.url,
                            group = ch.category.ifBlank { classifyChannel(ch.name) },
                            isLiveEvent = ch.category.contains("Evento", ignoreCase = true)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error en fallback GitHub DaddyLive: ${e.message}")
        }
    }

    fun classifyChannel(name: String): String {
        val n = name.lowercase()
        val sports = listOf(
            "sport", "espn", "dazn", "movistar liga", "movistar deportes", "laliga",
            "tnt sport", "bein", "premier sport", "nba", "nfl", "mlb", "nhl", "ufc",
            "f1", "formula 1", "motogp", "golf", "tennis", "eurosport", "fight",
            "wwe", "boxing", "supersport", "racing", "redzone", "fox sport"
        )
        if (sports.any { it in n }) return "Deportes"

        val es = listOf(
            "antena 3", "telecinco", "la 1", "la 2", "cuatro", "la sexta", "tve",
            "canal sur", "tv3", "aragon tv", "telemadrid", "caracol", "rcn",
            "azteca", "las estrellas", "telefe", "eltrece", "chilevision", "mega",
            "america tv", "latin america", "argentina", "colombia", "mexico", "chile", "spain"
        )
        if (es.any { it in n }) return "España & Latam"

        val usUk = listOf(
            "abc", "cbs", "nbc", "fox", "cw", "pbs", "hbo", "cinemax", "amc",
            "tnt", "tbs", "usa network", "discovery", "history", "animal planet",
            "bravo", "fx", "syfy", "comedy central", "paramount", "cnn", "msnbc", "bbc"
        )
        if (usUk.any { it in n }) return "USA & UK Networks"

        if ("news" in n || "noticias" in n) return "Noticias"
        if (listOf("movie", "cinema", "film", "cine", "series", "action").any { it in n }) return "Cine & Series"
        if (listOf("music", "mtv", "radio").any { it in n }) return "Música"

        return "General"
    }

    private fun encodeItems(items: List<DaddyLiveItem>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("url", item.url)
                    put("group", item.group)
                    put("isLiveEvent", item.isLiveEvent)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeItems(json: String): List<DaddyLiveItem> {
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        DaddyLiveItem(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            url = obj.optString("url"),
                            group = obj.optString("group", "General"),
                            isLiveEvent = obj.optBoolean("isLiveEvent", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
