package com.example.xuper.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.xuper.model.Channel

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelCard(
    channel: Channel,
    onChannelSelected: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    onChannelLongClick: ((Channel) -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    var longPressHandled by remember { mutableStateOf(false) }
    val layoutConfig = rememberAdaptiveLayoutConfig()
    val isFavorite = channel.isFavorite
    val isAceStream = remember(channel.url) {
        com.example.xuper.util.PlayerUtils.isAceStreamUrl(channel.url)
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = androidx.compose.animation.core.tween(150),
        label = "cardScale"
    )

    val elevation by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (isFocused) 12.dp else 2.dp,
        animationSpec = androidx.compose.animation.core.tween(150),
        label = "cardElevation"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .scale(scale)
            .border(
                width = if (isFocused) 3.dp else 0.dp,
                color = if (isFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                shape = MaterialTheme.shapes.medium,
            )
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val isSelectKey = native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                    native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                    native.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER

                when {
                    keyEvent.type == KeyEventType.KeyDown && native.keyCode == android.view.KeyEvent.KEYCODE_MENU -> {
                        onChannelLongClick?.invoke(channel) ?: onToggleFavorite(channel)
                        true
                    }
                    keyEvent.type == KeyEventType.KeyDown && isSelectKey -> {
                        if (native.isLongPress || native.repeatCount >= 2) {
                            if (!longPressHandled) {
                                longPressHandled = true
                                onChannelLongClick?.invoke(channel) ?: onToggleFavorite(channel)
                            }
                            true
                        } else {
                            false
                        }
                    }
                    keyEvent.type == KeyEventType.KeyUp && isSelectKey && longPressHandled -> {
                        longPressHandled = false
                        true
                    }
                    else -> false
                }
            }
            .combinedClickable(
                onClick = { onChannelSelected(channel) },
                onLongClick = { onChannelLongClick?.invoke(channel) ?: onToggleFavorite(channel) },
            ),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isFocused -> com.example.xuper.ui.theme.FocusBackground
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = elevation),
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(Color.Black.copy(alpha = 0.3f), shape = MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                if (channel.logo != null) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = null,
                        modifier = Modifier.size(42.dp),
                    )
                } else {
                    Text(
                        text = channel.name.take(1),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isFocused) Color.Black else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                repeatDelayMillis = 1200
                            )
                    )
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = if (isAceStream) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f),
                        contentColor = if (isAceStream) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    ) {
                        Text(
                            text = if (isAceStream) "⚡ AceStream" else "📺 IPTV",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                if (channel.category.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = channel.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFocused) Color.DarkGray else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            repeatDelayMillis = 2000
                        )
                    )
                }
            }
            if (layoutConfig.isTvMode) {
                // En Android TV: icono visual para mantener un único foco por tarjeta (OK largo alterna favorito)
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = when {
                        isFavorite -> Color.Red
                        isFocused -> Color.Black
                        else -> Color.Gray
                    },
                    modifier = Modifier.padding(8.dp).size(24.dp),
                )
            } else {
                var isFavFocused by remember { mutableStateOf(false) }
                val favScale by animateFloatAsState(if (isFavFocused) 1.2f else 1f, label = "favBtnScale")
                IconButton(
                    onClick = { onToggleFavorite(channel) },
                    modifier = Modifier
                        .onFocusChanged { isFavFocused = it.isFocused }
                        .scale(favScale)
                        .background(
                            color = if (isFavFocused) com.example.xuper.ui.theme.FocusBackground else Color.Transparent,
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                        .border(
                            width = if (isFavFocused) 2.dp else 0.dp,
                            color = if (isFavFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = when {
                            isFavorite -> Color.Red
                            isFavFocused -> Color.Black
                            else -> Color.Gray
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelList(
    channels: List<Channel>,
    onChannelSelected: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    onChannelLongClick: ((Channel) -> Unit)? = null,
    isSingleColumn: Boolean = true,
    isLoading: Boolean = false,
    lastFocusedKey: String? = null,
    isDialogOpen: Boolean = false
) {
    if (isLoading) {
        ChannelListSkeleton()
        return
    }

    val layoutConfig = rememberAdaptiveLayoutConfig()
    val gridColumns = if (isSingleColumn) 1 else layoutConfig.gridColumns
    val restoreFocusRequester = remember { FocusRequester() }

    if (gridColumns == 1) {
        val listState = rememberLazyListState()
        LaunchedEffect(isDialogOpen) {
            if (!isDialogOpen && lastFocusedKey != null) {
                val idx = channels.indexOfFirst { (it.url + it.name) == lastFocusedKey }
                if (idx >= 0) {
                    val isVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == idx }
                    if (!isVisible) {
                        listState.scrollToItem(idx)
                    }
                    kotlinx.coroutines.delay(80)
                    try {
                        restoreFocusRequester.requestFocus()
                    } catch (_: Exception) {}
                }
            }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(layoutConfig.contentPadding),
            verticalArrangement = Arrangement.spacedBy(layoutConfig.itemSpacing),
            modifier = modifier,
        ) {
            itemsIndexed(
                items = channels,
                key = { index, ch ->
                    if (ch.id != 0) "db_${ch.id}"
                    else "${ch.sourceListName}|${ch.category}|${ch.url}|${ch.name}|$index"
                }
            ) { _, channel ->
                val itemKey = channel.url + channel.name
                ChannelCard(
                    channel = channel,
                    onChannelSelected = onChannelSelected,
                    onToggleFavorite = onToggleFavorite,
                    onChannelLongClick = onChannelLongClick,
                    modifier = if (itemKey == lastFocusedKey) Modifier.focusRequester(restoreFocusRequester) else Modifier
                )
            }
        }
    } else {
        val gridState = rememberLazyGridState()
        LaunchedEffect(isDialogOpen) {
            if (!isDialogOpen && lastFocusedKey != null) {
                val idx = channels.indexOfFirst { (it.url + it.name) == lastFocusedKey }
                if (idx >= 0) {
                    val isVisible = gridState.layoutInfo.visibleItemsInfo.any { it.index == idx }
                    if (!isVisible) {
                        gridState.scrollToItem(idx)
                    }
                    kotlinx.coroutines.delay(80)
                    try {
                        restoreFocusRequester.requestFocus()
                    } catch (_: Exception) {}
                }
            }
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(gridColumns),
            contentPadding = PaddingValues(layoutConfig.contentPadding),
            horizontalArrangement = Arrangement.spacedBy(layoutConfig.itemSpacing),
            verticalArrangement = Arrangement.spacedBy(layoutConfig.itemSpacing),
            modifier = modifier,
        ) {
            itemsIndexed(
                items = channels,
                key = { index, ch ->
                    if (ch.id != 0) "db_${ch.id}"
                    else "${ch.sourceListName}|${ch.category}|${ch.url}|${ch.name}|$index"
                }
            ) { _, channel ->
                val itemKey = channel.url + channel.name
                ChannelCard(
                    channel = channel,
                    onChannelSelected = onChannelSelected,
                    onToggleFavorite = onToggleFavorite,
                    onChannelLongClick = onChannelLongClick,
                    modifier = if (itemKey == lastFocusedKey) Modifier.focusRequester(restoreFocusRequester) else Modifier
                )
            }
        }
    }
}
