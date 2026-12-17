package com.example.xuper.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import com.example.xuper.ui.components.rememberAdaptiveLayoutConfig
import com.example.xuper.ui.components.ResponsivePlayer
import com.example.xuper.ui.components.LoadingIndicator
import com.example.xuper.ui.components.EmptyState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.xuper.model.Channel
import com.example.xuper.model.M3UList
import com.example.xuper.ui.LanguageManager
import com.example.xuper.ui.stringResourceAI
import com.example.xuper.ui.components.ChannelList
import com.example.xuper.ui.components.UniversalPlayer

import com.example.xuper.util.PlayerUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainTvScreen(
    channels: List<Channel>,
    availableCategories: List<String>,
    selectedChannel: Channel?,
    isLoading: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedCategory: String,
    onCategoryChange: (String) -> Unit,
    selectedListName: String,
    onListNameChange: (String) -> Unit,
    m3uLists: List<M3UList>,
    onToggleFavorite: (Channel) -> Unit,
    onChannelSelected: (Channel?) -> Unit,
    onFullScreen: () -> Unit,
    filterFocusRequester: FocusRequester,
    onRefreshM3U: () -> Unit,
    isSingleColumn: Boolean,
    onToggleSingleColumn: () -> Unit = {},
    availableUpdate: com.example.xuper.util.AppUpdateInfo? = null,
    onOpenUpdateDialog: () -> Unit = {},
    lastFocusedChannelKey: String? = null,
    onChannelFocused: (String) -> Unit = {},
    recentChannels: List<Channel> = emptyList(),
    onClearRecentHistory: (() -> Unit)? = null
) {
    var showPlayerDialog by remember { mutableStateOf<Channel?>(null) }
    var pendingChannelPeers by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val layoutConfig = rememberAdaptiveLayoutConfig()
    val aceStreamManager = remember { com.example.xuper.data.AceStreamManager(context) }

    LaunchedEffect(showPlayerDialog) {
        val channel = showPlayerDialog
        if (channel != null && PlayerUtils.isAceStreamUrl(channel.url)) {
            pendingChannelPeers = null
            val stats = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                kotlinx.coroutines.withTimeoutOrNull(5000) {
                    try {
                        aceStreamManager.getStreamStats(channel.url)
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            if (showPlayerDialog == channel) {
                pendingChannelPeers = stats?.peers
            }
        } else {
            pendingChannelPeers = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (selectedChannel != null) {
            ResponsivePlayer(
                url = selectedChannel.url,
                onFullScreen = onFullScreen,
                onClose = { onChannelSelected(null) }
            )
        } else if (isLoading && channels.isNotEmpty()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Banner de Actualización Disponible (si existe una nueva versión)
        if (availableUpdate != null) {
            var isUpdateBtnFocused by remember { mutableStateOf(false) }
            val updateScale by animateFloatAsState(if (isUpdateBtnFocused) 1.03f else 1f, label = "updateScale")
            Surface(
                onClick = onOpenUpdateDialog,
                shape = MaterialTheme.shapes.small,
                color = if (isUpdateBtnFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (isUpdateBtnFocused) Color.Black else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .onFocusChanged { isUpdateBtnFocused = it.isFocused }
                    .scale(updateScale)
                    .border(
                        width = if (isUpdateBtnFocused) 2.dp else 0.dp,
                        color = if (isUpdateBtnFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                        shape = MaterialTheme.shapes.small
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "🚀 ¡Nueva versión disponible (v${availableUpdate.version})!",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "ACTUALIZAR >",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (recentChannels.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResourceAI("recent_channels"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (onClearRecentHistory != null) {
                        TextButton(
                            onClick = onClearRecentHistory,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text(
                                text = stringResourceAI("clear_history"),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(recentChannels.size, key = { idx -> "${recentChannels[idx].url}|${recentChannels[idx].name}|$idx" }) { idx ->
                        val recent = recentChannels[idx]
                        var isRecentFocused by remember { mutableStateOf(false) }
                        var recentLongPressHandled by remember { mutableStateOf(false) }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isRecentFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                            contentColor = if (isRecentFocused) Color.Black else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .onFocusChanged { isRecentFocused = it.isFocused }
                                .border(
                                    width = if (isRecentFocused) 2.dp else 0.dp,
                                    color = if (isRecentFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                    shape = MaterialTheme.shapes.small
                                )
                                .onPreviewKeyEvent { keyEvent ->
                                    val native = keyEvent.nativeKeyEvent
                                    val isSelectKey = native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                                        native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                                        native.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                                    when {
                                        keyEvent.type == KeyEventType.KeyDown && native.keyCode == android.view.KeyEvent.KEYCODE_MENU -> {
                                            onChannelFocused(recent.url + recent.name)
                                            showPlayerDialog = recent
                                            true
                                        }
                                        keyEvent.type == KeyEventType.KeyDown && isSelectKey -> {
                                            if (native.isLongPress || native.repeatCount >= 2) {
                                                if (!recentLongPressHandled) {
                                                    recentLongPressHandled = true
                                                    onChannelFocused(recent.url + recent.name)
                                                    showPlayerDialog = recent
                                                }
                                                true
                                            } else {
                                                false
                                            }
                                        }
                                        keyEvent.type == KeyEventType.KeyUp && isSelectKey && recentLongPressHandled -> {
                                            recentLongPressHandled = false
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .combinedClickable(
                                    onClick = {
                                        onChannelFocused(recent.url + recent.name)
                                        showPlayerDialog = recent
                                    },
                                    onLongClick = {
                                        onChannelFocused(recent.url + recent.name)
                                        showPlayerDialog = recent
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isRecentFocused) Color.Black else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = recent.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.widthIn(max = 180.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Buscador colapsable bajo demanda en móvil (mismo patrón que Deportes)
        var isMobileSearchOpen by remember { mutableStateOf(false) }
        val mobileSearchFocusRequester = remember { FocusRequester() }
        LaunchedEffect(isMobileSearchOpen) {
            if (isMobileSearchOpen) {
                kotlinx.coroutines.delay(60)
                try {
                    mobileSearchFocusRequester.requestFocus()
                } catch (_: Exception) {}
            }
        }

        if (layoutConfig.isCompact) {
            androidx.compose.animation.AnimatedVisibility(visible = isMobileSearchOpen || searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .focusRequester(mobileSearchFocusRequester),
                    placeholder = { Text(stringResourceAI("search_placeholder"), style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                onSearchChange("")
                                isMobileSearchOpen = false
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar", modifier = Modifier.size(16.dp))
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Barra única compacta de filtros: Selector de Lista + Chips de Categorías
        val allListsLabel = stringResourceAI("all_lists")
        val listSources = remember(m3uLists, allListsLabel) {
            listOf(com.example.xuper.data.ChannelRepository.ALL_LISTS to allListsLabel) +
                m3uLists.filter { it.enabled }.map { it.name to it.name }
        }
        val selectedListLabel = remember(listSources, selectedListName, allListsLabel) {
            listSources.find { it.first == selectedListName }?.second ?: allListsLabel
        }
        var showListDropdown by remember { mutableStateOf(false) }

        val allCategoriesLabel = stringResourceAI("all_categories")
        val categories = remember(availableCategories, allCategoriesLabel) {
            listOf(com.example.xuper.data.ChannelRepository.ALL_CATEGORIES to allCategoriesLabel) +
                availableCategories.map { it to it }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                var isListBtnFocused by remember { mutableStateOf(false) }
                val listBtnScale by animateFloatAsState(if (isListBtnFocused) 1.06f else 1f, label = "listBtnScale")
                FilterChip(
                    selected = selectedListName != com.example.xuper.data.ChannelRepository.ALL_LISTS,
                    onClick = { showListDropdown = true },
                    leadingIcon = {
                        Icon(
                            Icons.AutoMirrored.Filled.List,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Default.ArrowDropDown,
                            contentDescription = "Seleccionar lista",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(selectedListLabel, maxLines = 1) },
                    modifier = Modifier
                        .focusRequester(filterFocusRequester)
                        .onFocusChanged { isListBtnFocused = it.isFocused }
                        .scale(listBtnScale)
                        .border(
                            width = if (isListBtnFocused) 3.dp else 0.dp,
                            color = if (isListBtnFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = MaterialTheme.shapes.small
                        ),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = com.example.xuper.ui.theme.SelectionIndicator,
                        selectedLabelColor = Color.Black,
                        containerColor = if (isListBtnFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = if (isListBtnFocused) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                DropdownMenu(
                    expanded = showListDropdown,
                    onDismissRequest = { showListDropdown = false }
                ) {
                    listSources.forEach { (listKey, listLabel) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = listLabel,
                                    fontWeight = if (selectedListName == listKey) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedListName == listKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onListNameChange(listKey)
                                showListDropdown = false
                            },
                            leadingIcon = if (selectedListName == listKey) {
                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null
                        )
                    }
                }
            }

            LazyRow(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(categories.size, key = { categories[it].first }) { index ->
                    val (categoryKey, categoryLabel) = categories[index]
                    var isFocused by remember { mutableStateOf(value = false) }
                    val catScale by animateFloatAsState(if (isFocused) 1.08f else 1f, label = "catScale")
                    FilterChip(
                        selected = selectedCategory == categoryKey,
                        onClick = { onCategoryChange(categoryKey) },
                        label = { Text(categoryLabel) },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .onFocusChanged { isFocused = it.isFocused }
                            .scale(catScale)
                            .border(
                                width = if (isFocused) 3.dp else 0.dp,
                                color = if (isFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                shape = MaterialTheme.shapes.small
                            ),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = com.example.xuper.ui.theme.SelectionIndicator,
                            selectedLabelColor = Color.Black,
                            containerColor = if (isFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = if (isFocused) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            if (layoutConfig.isCompact) {
                IconButton(
                    onClick = { isMobileSearchOpen = !isMobileSearchOpen },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isMobileSearchOpen) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "Buscar",
                        tint = if (isMobileSearchOpen || searchQuery.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRefreshM3U, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refrescar Listas", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onToggleSingleColumn, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isSingleColumn) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                        contentDescription = "Cambiar vista",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefreshM3U,
            modifier = Modifier.weight(1f)
        ) {
            ChannelList(
                channels = channels,
                onChannelSelected = {
                    onChannelFocused(it.url + it.name)
                    showPlayerDialog = it
                },
                onChannelLongClick = {
                    onChannelFocused(it.url + it.name)
                    showPlayerDialog = it
                },
                onToggleFavorite = onToggleFavorite,
                isSingleColumn = isSingleColumn,
                isLoading = isLoading && channels.isEmpty(),
                lastFocusedKey = lastFocusedChannelKey,
                isDialogOpen = showPlayerDialog != null,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    showPlayerDialog?.let { channel ->
        com.example.xuper.ui.components.ChannelPlaybackDialog(
            title = channel.name,
            url = channel.url,
            subtitle = if (channel.category != "Otros") "${stringResourceAI("category")}: ${channel.category}" else null,
            peersCount = pendingChannelPeers,
            isFavorite = channel.isFavorite,
            onToggleFavorite = { onToggleFavorite(channel) },
            onPlayInternal = { formattedUrl ->
                onChannelSelected(channel.copy(url = formattedUrl))
            },
            onDismiss = { showPlayerDialog = null }
        )
    }
}
