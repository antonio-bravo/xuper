package com.example.xuper

import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.example.xuper.ui.LanguageManager
import com.example.xuper.ui.components.ErrorState
import com.example.xuper.ui.components.FullScreenPlayer
import com.example.xuper.ui.components.LanguageSelectionDialog
import com.example.xuper.ui.components.TvSidePanel
import com.example.xuper.ui.components.UpdateConfirmationDialog
import com.example.xuper.ui.components.rememberAdaptiveLayoutConfig
import com.example.xuper.ui.navigation.XuperNavKey
import com.example.xuper.ui.navigation.toEntries
import com.example.xuper.ui.screens.DaddyLiveScreen
import com.example.xuper.ui.screens.FavoritesScreen
import com.example.xuper.ui.screens.ListsManagementScreen
import com.example.xuper.ui.screens.MainTvScreen
import com.example.xuper.ui.screens.SportsHubScreen
import com.example.xuper.ui.screens.TvNow247Screen
import com.example.xuper.ui.screens.XuperConfigScreen
import com.example.xuper.ui.state.rememberXuperAppState
import com.example.xuper.ui.stringResourceAI
import com.example.xuper.ui.theme.XuperTheme
import com.example.xuper.ui.viewmodel.Ak47SportsViewModel
import com.example.xuper.ui.viewmodel.ArenaViewModel
import com.example.xuper.ui.viewmodel.DaddyLiveViewModel
import com.example.xuper.ui.viewmodel.TvNow247ViewModel
import com.example.xuper.ui.viewmodel.ZicoTvViewModel
import com.example.xuper.util.UpdateManager

class MainActivity : ComponentActivity() {
    internal var isPlaybackActiveForPip: Boolean = false
    private var isInPipModeState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LanguageManager.init(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            isInPipModeState = isInPictureInPictureMode
            addOnPictureInPictureModeChangedListener(
                Consumer<PictureInPictureModeChangedInfo> { info ->
                    isInPipModeState = info.isInPictureInPictureMode
                }
            )
        }
        setContent {
            XuperTheme {
                XuperApp(isInPipMode = isInPipModeState)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        UpdateManager.checkPendingInstall(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            isInPipModeState = isInPictureInPictureMode
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val uiModeManager = getSystemService(UI_MODE_SERVICE) as? UiModeManager
        val isTvDevice = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        if (!isTvDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isPlaybackActiveForPip && !isInPictureInPictureMode) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XuperApp(isInPipMode: Boolean = false) {
    val context = LocalContext.current
    val appState = rememberXuperAppState()
    val arenaViewModel: ArenaViewModel = viewModel()
    val zicoTvViewModel: ZicoTvViewModel = viewModel()
    val ak47SportsViewModel: Ak47SportsViewModel = viewModel()
    val tvNow247ViewModel: TvNow247ViewModel = viewModel()
    val daddyLiveViewModel: DaddyLiveViewModel = viewModel()
    val layoutConfig = rememberAdaptiveLayoutConfig()

    val currentChannels by appState.currentChannelsFlow.collectAsState()
    val availableCategories by appState.availableCategoriesFlow.collectAsState()
    val isLoading by appState.isLoadingFlow.collectAsState()
    val errorMessage by appState.errorMessageFlow.collectAsState()
    val favoriteChannels by appState.favoriteChannelsFlow.collectAsState()

    val searchQuery by appState.searchQueryFlow.collectAsState()
    val selectedCategory by appState.selectedCategoryFlow.collectAsState()
    val selectedListName by appState.selectedListNameFlow.collectAsState()

    LaunchedEffect(Unit) {
        appState.checkForUpdates()
    }

    @Suppress("UNCHECKED_CAST")
    val entryProvider = entryProvider {
        entry<XuperNavKey.Tv> { _ ->
            if (errorMessage != null && currentChannels.isEmpty()) {
                ErrorState(errorMessage!!) {
                    appState.triggerRefresh()
                    arenaViewModel.loadData(autoScan = true, forceRefresh = true)
                }
            } else {
                MainTvScreen(
                    channels = currentChannels,
                    availableCategories = availableCategories,
                    selectedChannel = appState.selectedChannel,
                    isLoading = isLoading,
                    searchQuery = searchQuery.orEmpty(),
                    onSearchChange = { appState.setSearchQuery(it) },
                    selectedCategory = selectedCategory.orEmpty(),
                    onCategoryChange = { appState.setSelectedCategory(it) },
                    selectedListName = selectedListName.orEmpty(),
                    onListNameChange = { appState.setSelectedListName(it) },
                    m3uLists = appState.m3uLists,
                    onToggleFavorite = { appState.toggleFavorite(it) },
                    onChannelSelected = { channel -> appState.playChannelFullScreen(channel, currentChannels) },
                    onFullScreen = { appState.playChannelFullScreen(appState.selectedChannel) },
                    filterFocusRequester = appState.filterFocusRequester,
                    onRefreshM3U = { appState.triggerRefresh() },
                    isSingleColumn = appState.isSingleColumn,
                    onToggleSingleColumn = { appState.updateSingleColumn(!appState.isSingleColumn) },
                    availableUpdate = appState.availableUpdate,
                    onOpenUpdateDialog = { appState.showUpdateDialog = true },
                    lastFocusedChannelKey = appState.lastFocusedChannelKey,
                    onChannelFocused = { appState.setLastFocusedChannelKey(it) },
                    recentChannels = appState.recentChannels,
                    onClearRecentHistory = { appState.clearRecentChannels() }
                )
            }
        }
        entry<XuperNavKey.TvNow> { _ ->
            TvNow247Screen(
                viewModel = tvNow247ViewModel,
                isSingleColumn = appState.isSingleColumn,
                onPlayFullScreen = { url -> appState.playUrlFullScreen(url) }
            )
        }
        entry<XuperNavKey.DaddyLive> { _ ->
            DaddyLiveScreen(
                viewModel = daddyLiveViewModel,
                isSingleColumn = appState.isSingleColumn,
                onPlayFullScreen = { url -> appState.playUrlFullScreen(url) }
            )
        }
        entry<XuperNavKey.Favorites> { _ ->
            FavoritesScreen(
                channels = favoriteChannels,
                onToggleFavorite = { appState.toggleFavorite(it) },
                onChannelSelected = { channel -> appState.playChannelFullScreen(channel, favoriteChannels) },
                isSingleColumn = appState.isSingleColumn,
                lastFocusedChannelKey = appState.lastFocusedFavoriteKey,
                onChannelFocused = { appState.setLastFocusedFavoriteKey(it) },
                onExploreChannels = { appState.navigator.navigate(XuperNavKey.Tv) }
            )
        }
        entry<XuperNavKey.Sports> { _ ->
            SportsHubScreen(
                selectedTab = appState.selectedSportsTab,
                onSelectTab = { appState.updateSportsTab(it) },
                arenaViewModel = arenaViewModel,
                ak47SportsViewModel = ak47SportsViewModel,
                zicoTvViewModel = zicoTvViewModel,
                searchQuery = searchQuery.orEmpty(),
                isSingleColumn = appState.isSingleColumn,
                onPlayFullScreen = { url -> appState.playUrlFullScreen(url) },
                onPlayZicoChannel = { tokenInfo -> appState.playZicoChannelFullScreen(tokenInfo) }
            )
        }
        entry<XuperNavKey.Lists> { _ ->
            ListsManagementScreen(
                lists = appState.m3uLists,
                onSaveLists = { appState.saveLists(it) }
            )
        }
        entry<XuperNavKey.Config> { _ ->
            XuperConfigScreen(
                onOpenLanguageDialog = { appState.showLanguageDialog = true }
            )
        }
        entry<XuperNavKey.Player> { key ->
            FullScreenPlayer(
                url = key.url,
                isInPipMode = isInPipMode,
                onClose = { appState.navigator.goBack() }
            )
        }
    }

    val isPlayerActive = appState.fullScreenUrl != null

    SideEffect {
        (context as? MainActivity)?.isPlaybackActiveForPip = isPlayerActive || appState.selectedChannel != null
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, isInPipMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isInPipMode && appState.fullScreenUrl != null) {
                appState.closeFullScreen()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var showExitDialog by remember { mutableStateOf(false) }
    BackHandler(enabled = !isPlayerActive && appState.navigator.state.topLevelRoute == XuperNavKey.Tv && !showExitDialog) {
        showExitDialog = true
    }

    DisposableEffect(isPlayerActive) {
        if (isPlayerActive && context is ComponentActivity) {
            val window = context.window
            val insetsController = WindowInsetsControllerCompat(window, window.decorView)
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            onDispose {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            onDispose { }
        }
    }

    if (isPlayerActive && appState.fullScreenUrl != null) {
        val canZap = appState.activeChannelList.size > 1
        val zicoInfo = appState.activeZicoTokenInfo
        val refreshBeforeExpiryMs = zicoInfo?.let { ((it.ttlSeconds - 900L).coerceAtLeast(60L)) * 1000L }
        FullScreenPlayer(
            url = appState.fullScreenUrl!!,
            channelTitle = appState.selectedChannel?.name ?: zicoInfo?.channelName,
            isInPipMode = isInPipMode,
            onPreviousChannel = if (canZap) ({ appState.playAdjacentChannel(-1) }) else null,
            onNextChannel = if (canZap) ({ appState.playAdjacentChannel(1) }) else null,
            onRefreshStreamUrl = zicoInfo?.let { info ->
                suspend {
                    val currentIdx = info.sources.indexOfFirst { it.url == appState.fullScreenUrl }
                    if (currentIdx >= 0 && currentIdx + 1 < info.sources.size && !info.isExpired) {
                        val nextSource = info.sources[currentIdx + 1]
                        val switched = info.copy(streamUrl = nextSource.url, cdn = nextSource.label)
                        appState.playZicoChannelFullScreen(switched)
                        switched.streamUrl
                    } else {
                        val refreshed = zicoTvViewModel.getStreamToken(info.channelId, forceRefresh = true)
                        appState.playZicoChannelFullScreen(refreshed)
                        refreshed.streamUrl
                    }
                }
            },
            autoRefreshBeforeExpiryMs = refreshBeforeExpiryMs,
            onClose = { appState.closeFullScreen() }
        )
    } else if (layoutConfig.isCompact) {
        val currentRoute = appState.navigator.state.topLevelRoute

        Scaffold(
            bottomBar = {
                NavigationBar {
                    val navItems = listOf(
                        Triple(XuperNavKey.Tv, Icons.Default.Tv, stringResourceAI("tv")),
                        Triple(XuperNavKey.TvNow, Icons.Default.LiveTv, "TVNow"),
                        Triple(XuperNavKey.DaddyLive, Icons.Default.SatelliteAlt, "DLHD"),
                        Triple(XuperNavKey.Sports, Icons.Default.SportsSoccer, stringResourceAI("sports")),
                        Triple(XuperNavKey.Favorites, Icons.Default.Favorite, stringResourceAI("favorites")),
                        Triple(XuperNavKey.Lists, Icons.AutoMirrored.Filled.List, stringResourceAI("lists")),
                        Triple(XuperNavKey.Config, Icons.Default.Settings, stringResourceAI("settings"))
                    )

                    navItems.forEach { (route, icon, label) ->
                        NavigationBarItem(
                            selected = currentRoute == route,
                            onClick = { appState.navigator.navigate(route) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavDisplay(
                    entries = appState.navigator.state.toEntries(@Suppress("UNCHECKED_CAST") (entryProvider as (NavKey) -> NavEntry<NavKey>)),
                    onBack = { appState.navigator.goBack() }
                )
            }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 72.dp)
            ) {
                NavDisplay(
                    entries = appState.navigator.state.toEntries(@Suppress("UNCHECKED_CAST") (entryProvider as (NavKey) -> NavEntry<NavKey>)),
                    onBack = { appState.navigator.goBack() }
                )
            }
            TvSidePanel(
                currentRoute = appState.navigator.state.topLevelRoute,
                onNavigate = { appState.navigator.navigate(it) },
                onRefresh = { appState.triggerRefresh() },
                isSingleColumn = appState.isSingleColumn,
                onToggleView = { appState.updateSingleColumn(!appState.isSingleColumn) },
                searchQuery = searchQuery.orEmpty(),
                onSearchChange = { appState.setSearchQuery(it) },
                modifier = Modifier.align(Alignment.CenterStart),
                availableUpdate = appState.availableUpdate,
                onOpenUpdateDialog = { appState.showUpdateDialog = true }
            )
        }
    }

    if (appState.showLanguageDialog) {
        LanguageSelectionDialog(
            onDismiss = { appState.showLanguageDialog = false },
            onLanguageSelected = { lang ->
                LanguageManager.setLanguage(context, lang)
                appState.showLanguageDialog = false
            }
        )
    }

    if (appState.showUpdateDialog && appState.availableUpdate != null) {
        UpdateConfirmationDialog(
            updateInfo = appState.availableUpdate!!,
            onDismiss = { appState.showUpdateDialog = false },
            onConfirmInstall = {
                UpdateManager.downloadAndInstallApk(context, appState.availableUpdate!!)
                appState.showUpdateDialog = false
            },
            onOpenBrowser = {
                UpdateManager.openInBrowser(context, appState.availableUpdate!!.releaseNotesUrl)
            }
        )
    }

    if (showExitDialog) {
        val cancelFocusRequester = remember { FocusRequester() }
        var isCancelFocused by remember { mutableStateOf(false) }
        var isConfirmFocused by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(80)
            try {
                cancelFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }

        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("¿Salir de Xuper?") },
            text = { Text("Se cerrará la aplicación y se limpiará la lista de últimos canales.") },
            confirmButton = {
                Button(
                    onClick = {
                        appState.closeFullScreen()
                        appState.clearRecentChannels()
                        showExitDialog = false
                        (context as? ComponentActivity)?.finishAndRemoveTask()
                    },
                    modifier = Modifier
                        .onFocusChanged { isConfirmFocused = it.isFocused }
                        .border(
                            width = if (isConfirmFocused) 3.dp else 0.dp,
                            color = if (isConfirmFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = ButtonDefaults.shape
                        ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConfirmFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.error,
                        contentColor = if (isConfirmFocused) Color.Black else MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Salir")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showExitDialog = false },
                    modifier = Modifier
                        .focusRequester(cancelFocusRequester)
                        .onFocusChanged { isCancelFocused = it.isFocused }
                        .border(
                            width = if (isCancelFocused) 3.dp else 0.dp,
                            color = if (isCancelFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = ButtonDefaults.shape
                        ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isCancelFocused) com.example.xuper.ui.theme.FocusBackground else Color.Transparent,
                        contentColor = if (isCancelFocused) Color.Black else MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}
