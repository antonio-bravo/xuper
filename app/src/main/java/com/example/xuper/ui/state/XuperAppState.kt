package com.example.xuper.ui.state

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.xuper.XuperApplication
import com.example.xuper.data.AceStreamManager
import com.example.xuper.data.M3UListSerializer
import com.example.xuper.data.ZicoTvTokenInfo
import com.example.xuper.model.Channel
import com.example.xuper.model.M3UList
import com.example.xuper.ui.navigation.Navigator
import com.example.xuper.ui.navigation.XuperNavKey
import com.example.xuper.ui.navigation.rememberNavigationState
import com.example.xuper.ui.viewmodel.MainViewModel
import com.example.xuper.ui.viewmodel.MainViewModelFactory
import com.example.xuper.util.AppUpdateInfo
import com.example.xuper.util.UpdateManager
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class XuperAppState(
    private val context: Context,
    private val viewModel: MainViewModel,
    val navigator: Navigator
) {
    private val sharedPrefs: SharedPreferences = context.getSharedPreferences("xuper_prefs", Context.MODE_PRIVATE)

    var m3uLists by mutableStateOf(loadM3uLists(sharedPrefs))
        private set

    var showLanguageDialog by mutableStateOf(false)
    var selectedChannel by mutableStateOf<Channel?>(null)
    var recentChannels by mutableStateOf(loadRecentChannels(sharedPrefs))
        private set
    val lastWatchedChannel: Channel? get() = recentChannels.firstOrNull()

    var selectedSportsTab by mutableIntStateOf(sharedPrefs.getInt(KEY_SPORTS_TAB, 0))
        private set
    var isSingleColumn by mutableStateOf(sharedPrefs.getBoolean(KEY_SINGLE_COLUMN, true))
        private set

    var refreshTrigger by mutableIntStateOf(0)
        private set

    val filterFocusRequester = FocusRequester()

    val currentChannelsFlow = viewModel.filteredChannels
    val availableCategoriesFlow = viewModel.availableCategories
    val isLoadingFlow = viewModel.isLoading
    val errorMessageFlow = viewModel.errorMessage
    val favoriteChannelsFlow = viewModel.favoriteChannels
    val searchQueryFlow = viewModel.searchQuery
    val selectedCategoryFlow = viewModel.selectedCategory
    val selectedListNameFlow = viewModel.selectedListName

    var availableUpdate by mutableStateOf<AppUpdateInfo?>(null)
        private set
    var showUpdateDialog by mutableStateOf(false)

    init {
        if (viewModel.allChannels.value.isEmpty()) {
            viewModel.refreshChannels(m3uLists)
        }
    }

    suspend fun checkForUpdates() {
        val update = UpdateManager.checkForUpdates(context)
        availableUpdate = update
    }

    fun updateSportsTab(tab: Int) {
        selectedSportsTab = tab
        sharedPrefs.edit { putInt(KEY_SPORTS_TAB, tab) }
    }

    fun updateSingleColumn(singleColumn: Boolean) {
        isSingleColumn = singleColumn
        sharedPrefs.edit { putBoolean(KEY_SINGLE_COLUMN, singleColumn) }
    }

    fun saveLists(newList: List<M3UList>) {
        m3uLists = newList
        sharedPrefs.edit { putString("m3u_lists", M3UListSerializer.encodeListsToJson(newList)) }
        viewModel.refreshChannels(m3uLists)
    }

    fun toggleFavorite(channel: Channel) {
        viewModel.toggleFavorite(channel)
    }

    var fullScreenUrl by mutableStateOf<String?>(null)
        private set

    var activeChannelList by mutableStateOf<List<Channel>>(emptyList())
        private set

    var activeZicoTokenInfo by mutableStateOf<ZicoTvTokenInfo?>(null)
        private set

    fun playChannel(channel: Channel?) {
        selectedChannel = channel
    }

    fun playChannelFullScreen(channel: Channel?, channelList: List<Channel> = emptyList()) {
        val target = channel ?: selectedChannel
        if (target != null && target.url.isNotEmpty()) {
            activeZicoTokenInfo = null
            selectedChannel = target
            recentChannels = pushRecentChannel(recentChannels, target)
            sharedPrefs.edit { putString(KEY_RECENT_CHANNELS, encodeRecentChannels(recentChannels)) }
            if (channelList.isNotEmpty()) {
                activeChannelList = channelList
            }
            val aceManager = AceStreamManager(context)
            val formattedUrl = aceManager.getFormattedUrlForProxy(target.url, aceManager.getSelectedProxy())
            fullScreenUrl = formattedUrl
        }
    }

    fun clearRecentChannels() {
        recentChannels = emptyList()
        sharedPrefs.edit {
            remove(KEY_RECENT_CHANNELS)
            remove("last_watched_channel")
        }
    }

    fun playZicoChannelFullScreen(tokenInfo: ZicoTvTokenInfo) {
        activeChannelList = emptyList()
        selectedChannel = null
        activeZicoTokenInfo = tokenInfo
        fullScreenUrl = tokenInfo.streamUrl
    }

    fun playUrlFullScreen(url: String) {
        if (url.isNotEmpty()) {
            activeZicoTokenInfo = null
            activeChannelList = emptyList()
            val aceManager = AceStreamManager(context)
            val formattedUrl = aceManager.getFormattedUrlForProxy(url, aceManager.getSelectedProxy())
            fullScreenUrl = formattedUrl
        }
    }

    fun playAdjacentChannel(step: Int) {
        val list = activeChannelList
        val current = selectedChannel
        if (list.size <= 1 || current == null) return
        val currentIndex = list.indexOfFirst { it.url == current.url && it.name == current.name }
            .let { if (it >= 0) it else list.indexOfFirst { c -> c.name == current.name } }
        val baseIndex = if (currentIndex >= 0) currentIndex else 0
        val nextIndex = ((baseIndex + step) % list.size + list.size) % list.size
        playChannelFullScreen(list[nextIndex], list)
    }

    fun closeFullScreen() {
        fullScreenUrl = null
        selectedChannel = null
        activeChannelList = emptyList()
        activeZicoTokenInfo = null
    }

    fun triggerRefresh() {
        refreshTrigger++
        viewModel.refreshChannels(m3uLists)
    }

    fun setSearchQuery(query: String) = viewModel.setSearchQuery(query)
    fun setSelectedCategory(category: String) = viewModel.setSelectedCategory(category)
    fun setSelectedListName(listName: String) = viewModel.setSelectedListName(listName)
    val lastFocusedChannelKey: String? get() = viewModel.lastFocusedChannelKey
    val lastFocusedFavoriteKey: String? get() = viewModel.lastFocusedFavoriteKey
    fun setLastFocusedChannelKey(key: String) = viewModel.setLastFocusedChannelKey(key)
    fun setLastFocusedFavoriteKey(key: String) = viewModel.setLastFocusedFavoriteKey(key)

    companion object {
        const val MAX_RECENT_CHANNELS = 10
        private const val KEY_RECENT_CHANNELS = "recent_channels"
        private const val KEY_SINGLE_COLUMN = "is_single_column"
        private const val KEY_SPORTS_TAB = "selected_sports_tab"

        fun pushRecentChannel(history: List<Channel>, channel: Channel): List<Channel> {
            val filtered = history.filterNot { it.url == channel.url }
            return (listOf(channel) + filtered).take(MAX_RECENT_CHANNELS)
        }

        fun encodeRecentChannels(channels: List<Channel>): String {
            val arr = JSONArray()
            channels.take(MAX_RECENT_CHANNELS).forEach { ch ->
                arr.put(
                    JSONObject().apply {
                        put("name", ch.name)
                        put("url", ch.url)
                        put("logo", ch.logo ?: "")
                        put("category", ch.category)
                        put("sourceListName", ch.sourceListName)
                        put("isFavorite", ch.isFavorite)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeRecentChannels(raw: String?): List<Channel> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                val list = mutableListOf<Channel>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "")
                    if (url.isBlank()) continue
                    list.add(
                        Channel(
                            name = obj.optString("name", "Canal"),
                            url = url,
                            logo = obj.optString("logo", "").ifEmpty { null },
                            category = obj.optString("category", "Otros"),
                            sourceListName = obj.optString("sourceListName", ""),
                            isFavorite = obj.optBoolean("isFavorite", false)
                        )
                    )
                }
                list.take(MAX_RECENT_CHANNELS)
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun loadRecentChannels(sharedPrefs: SharedPreferences): List<Channel> {
            val rawList = sharedPrefs.getString(KEY_RECENT_CHANNELS, null)
            val decoded = decodeRecentChannels(rawList)
            if (decoded.isNotEmpty()) return decoded
            val legacy = loadLastWatchedChannel(sharedPrefs)
            return if (legacy != null) listOf(legacy) else emptyList()
        }

        fun loadLastWatchedChannel(sharedPrefs: SharedPreferences): Channel? {
            val raw = sharedPrefs.getString("last_watched_channel", null) ?: return null
            return try {
                val obj = JSONObject(raw)
                val url = obj.optString("url", "")
                if (url.isEmpty()) return null
                Channel(
                    name = obj.optString("name", "Canal"),
                    url = url,
                    logo = obj.optString("logo", "").ifEmpty { null },
                    category = obj.optString("category", "Otros"),
                    sourceListName = obj.optString("sourceListName", ""),
                    isFavorite = obj.optBoolean("isFavorite", false)
                )
            } catch (_: Exception) {
                null
            }
        }

        fun loadM3uLists(sharedPrefs: SharedPreferences): List<M3UList> {
            val saved = sharedPrefs.getString("m3u_lists", null)
            if (!saved.isNullOrEmpty()) {
                try {
                    return M3UListSerializer.decodeListsFromJson(saved)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            return getDefaultM3uLists()
        }

        private fun getDefaultM3uLists(): List<M3UList> = listOf(
            M3UList(id = UUID.randomUUID().toString(), name = "Arena4Viewer", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/arena4viewer.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "_ipfs_io", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/ipfs_io.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "TDT Channels", url = "https://www.tdtchannels.com/lists/tv.m3u8"),
            M3UList(id = UUID.randomUUID().toString(), name = "Lista Scraper Acestream", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_scraper_acestream_api.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "Lacasadel_TikiTaka", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lacasadel_tikitaka.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "BatmanStream", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/batmanstream.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "PirloTV", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/pirlotv.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "Rojadirecta", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/rojadirecta.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "SportP2P", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/sportp2p.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "VipRow", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/viprow.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "IPFS Hashes", url = "https://ipfs.io/ipns/k51qzi5uqu5di462t7j4vu4akwfhvtjhy88qbupktvoacqfqe9uforjvhyi4wr/hashes.json"),
            M3UList(id = UUID.randomUUID().toString(), name = "TvPremiumHD", url = "http://tvpremiumhd.club/tv.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "Cine & Series (IPTV-org)", url = "https://iptv-org.github.io/iptv/categories/movies.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "Documentales (IPTV-org)", url = "https://iptv-org.github.io/iptv/categories/documentary.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "Deportes (IPTV-org)", url = "https://iptv-org.github.io/iptv/categories/sports.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "Kids (IPTV-org)", url = "https://iptv-org.github.io/iptv/categories/kids.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "RBTV Futbol", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_rbtv_futbol.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "RBTV Futbol RAW", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_rbtv_futbol_raw.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "TV 247 US", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_tv247us.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "TV Now 247", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_tvnow247.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "Streamed", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_streamed.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "golxu", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_golxu.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "AK47 Sports", url = "https://raw.githubusercontent.com/antonio-bravo/m3u/refs/heads/main/lista_ak47sports.m3u"),
            M3UList(id = UUID.randomUUID().toString(), name = "ZicoTV", url = "http://125.125.125.125:8899/zico/playlist.m3u")
        )
    }
}

@Composable
fun rememberXuperAppState(
    viewModel: MainViewModel = viewModel(
        factory = MainViewModelFactory((LocalContext.current.applicationContext as XuperApplication).repository)
    )
): XuperAppState {
    val context = LocalContext.current
    val navState = rememberNavigationState(
        startRoute = XuperNavKey.Tv,
        topLevelRoutes = setOf(XuperNavKey.Tv, XuperNavKey.TvNow, XuperNavKey.DaddyLive, XuperNavKey.Sports, XuperNavKey.Favorites, XuperNavKey.Lists, XuperNavKey.Config)
    )
    val navigator = remember { Navigator(navState) }
    return remember(viewModel, navigator) {
        XuperAppState(context, viewModel, navigator)
    }
}
