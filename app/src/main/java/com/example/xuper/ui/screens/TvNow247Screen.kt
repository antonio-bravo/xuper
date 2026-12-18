package com.example.xuper.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.xuper.data.TvNow247Manager
import com.example.xuper.data.TvNowChannel
import com.example.xuper.ui.components.ChannelPlaybackDialog
import com.example.xuper.ui.components.EmptyState
import com.example.xuper.ui.components.ErrorState
import com.example.xuper.ui.components.LoadingIndicator
import com.example.xuper.ui.components.rememberAdaptiveLayoutConfig
import com.example.xuper.ui.viewmodel.TvNow247ViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvNow247Screen(
    viewModel: TvNow247ViewModel = viewModel(),
    isSingleColumn: Boolean = false,
    onPlayFullScreen: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val layoutConfig = rememberAdaptiveLayoutConfig()
    val channels by viewModel.channels.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val selectedGroup by viewModel.selectedGroup.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val lastFetchTimeStr by viewModel.lastFetchTimeString.collectAsState()

    var isSearchOpen by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var pendingDialog by remember { mutableStateOf<Pair<TvNowChannel, String>?>(null) }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            kotlinx.coroutines.delay(60)
            try {
                searchFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val groups = remember(channels) {
        val counts = channels.groupingBy { it.group }.eachCount()
        listOf("Todos") + counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
    }

    val filteredChannels = remember(channels, selectedGroup, searchQuery) {
        val q = searchQuery.trim()
        channels.filter { ch ->
            val matchesGroup = selectedGroup == "Todos" || ch.group.equals(selectedGroup, ignoreCase = true)
            val matchesSearch = q.isEmpty() ||
                ch.name.contains(q, ignoreCase = true) ||
                ch.group.contains(q, ignoreCase = true) ||
                ch.id.contains(q, ignoreCase = true)
            matchesGroup && matchesSearch
        }
    }

    val openChannelDialog: (TvNowChannel) -> Unit = { channel ->
        scope.launch {
            val localUrl = withContext(Dispatchers.IO) {
                TvNow247Manager.getPlayableUrl(channel.id)
            }
            pendingDialog = channel to localUrl
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = if (layoutConfig.isCompact) 8.dp else 16.dp, vertical = 8.dp)
    ) {
        // Cabecera
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.LiveTv,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "TVNow247",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (channels.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "${filteredChannels.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (lastFetchTimeStr.isNotEmpty() && !layoutConfig.isCompact) {
                    Text(
                        text = "Refrescado: $lastFetchTimeStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                var isSearchBtnFocused by remember { mutableStateOf(false) }
                val searchBtnScale by animateFloatAsState(if (isSearchBtnFocused) 1.12f else 1f, label = "tvnowSearchScale")
                IconButton(
                    onClick = {
                        if (isSearchOpen && searchQuery.isNotEmpty()) {
                            viewModel.setSearchQuery("")
                        }
                        isSearchOpen = !isSearchOpen
                    },
                    modifier = Modifier
                        .onFocusChanged { isSearchBtnFocused = it.isFocused }
                        .scale(searchBtnScale)
                        .border(
                            width = if (isSearchBtnFocused) 3.dp else 0.dp,
                            color = if (isSearchBtnFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = CircleShape
                        ),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isSearchBtnFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isSearchBtnFocused) Color.Black else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = if (isSearchOpen) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "Buscar"
                    )
                }

                var isRefreshFocused by remember { mutableStateOf(false) }
                val refreshScale by animateFloatAsState(if (isRefreshFocused) 1.12f else 1f, label = "tvnowRefreshScale")
                IconButton(
                    onClick = { viewModel.loadChannels(forceRefresh = true) },
                    modifier = Modifier
                        .onFocusChanged { isRefreshFocused = it.isFocused }
                        .scale(refreshScale)
                        .border(
                            width = if (isRefreshFocused) 3.dp else 0.dp,
                            color = if (isRefreshFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = CircleShape
                        ),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isRefreshFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isRefreshFocused) Color.Black else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Actualizar")
                }
            }
        }

        AnimatedVisibility(visible = isSearchOpen || searchQuery.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .focusRequester(searchFocusRequester),
                placeholder = { Text("Buscar canal o país en TVNow247...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar")
                        }
                    }
                },
                singleLine = true
            )
        }

        // Chips de grupos / países
        if (groups.size > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(groups.size, key = { groups[it] }) { idx ->
                    val grp = groups[idx]
                    var isChipFocused by remember { mutableStateOf(false) }
                    val chipScale by animateFloatAsState(if (isChipFocused) 1.06f else 1f, label = "tvnowChip")
                    FilterChip(
                        selected = selectedGroup == grp,
                        onClick = { viewModel.setSelectedGroup(grp) },
                        label = { Text(grp, maxLines = 1) },
                        modifier = Modifier
                            .onFocusChanged { isChipFocused = it.isFocused }
                            .scale(chipScale)
                            .border(
                                width = if (isChipFocused) 2.dp else 0.dp,
                                color = if (isChipFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                shape = MaterialTheme.shapes.small
                            ),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = com.example.xuper.ui.theme.SelectionIndicator,
                            selectedLabelColor = Color.Black,
                            containerColor = if (isChipFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = if (isChipFocused) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { viewModel.loadChannels(forceRefresh = true) },
            modifier = Modifier.weight(1f)
        ) {
            when {
                isLoading && channels.isEmpty() -> {
                    LoadingIndicator(message = "Cargando catálogo de TVNow247...")
                }
                errorMessage != null && channels.isEmpty() -> {
                    ErrorState(errorMessage!!) {
                        viewModel.loadChannels(forceRefresh = true)
                    }
                }
                filteredChannels.isEmpty() -> {
                    EmptyState(
                        message = "No hay canales de TVNow247 que coincidan con tu filtro."
                    )
                }
                else -> {
                    val columns = if (isSingleColumn || layoutConfig.isCompact) 1 else layoutConfig.gridColumns
                    val gridState = rememberLazyGridState()
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredChannels, key = { "${it.id}|${it.name}" }) { channel ->
                            TvNowChannelCard(
                                channel = channel,
                                onClick = { openChannelDialog(channel) }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDialog?.let { (channel, localUrl) ->
        ChannelPlaybackDialog(
            title = channel.name,
            url = localUrl,
            subtitle = "TVNow247 • ${channel.group} (#${channel.id})",
            onPlayInternal = { formattedUrl ->
                onPlayFullScreen(formattedUrl)
            },
            onDismiss = { pendingDialog = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvNowChannelCard(
    channel: TvNowChannel,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) 1.03f else 1f, label = "tvnowCardScale")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .scale(scale)
            .border(
                width = if (isFocused) 3.dp else 0.dp,
                color = if (isFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                shape = MaterialTheme.shapes.medium
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused) 8.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.25f), shape = MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center
            ) {
                if (channel.logo.isNotEmpty()) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = null,
                        modifier = Modifier.size(38.dp)
                    )
                } else {
                    Text(
                        text = channel.name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isFocused) Color.Black else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 1200)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${channel.group} • #${channel.id}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFocused) Color.DarkGray else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Reproducir",
                tint = if (isFocused) Color.Black else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
