package com.example.xuper.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.xuper.data.ZicoTvChannel
import com.example.xuper.data.ZicoTvTokenInfo
import com.example.xuper.ui.components.rememberAdaptiveLayoutConfig
import com.example.xuper.ui.stringResourceAI
import com.example.xuper.ui.viewmodel.ZicoTvViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZicoTvScreen(
    viewModel: ZicoTvViewModel = viewModel(),
    onPlayFullScreen: ((String) -> Unit)? = null,
    onPlayZicoChannel: ((ZicoTvTokenInfo) -> Unit)? = null,
    isSingleColumn: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layoutConfig = rememberAdaptiveLayoutConfig()

    val channels by viewModel.channels.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val lastFetchTimeStr by viewModel.lastFetchTimeString.collectAsState()

    var selectedChannelForToken by remember { mutableStateOf<ZicoTvChannel?>(null) }
    var generatedTokenInfo by remember { mutableStateOf<ZicoTvTokenInfo?>(null) }
    var isGeneratingToken by remember { mutableStateOf(false) }

    val categories = remember(channels) {
        buildZicoCategories(channels)
    }

    val filteredChannels = remember(channels, selectedCategory, searchQuery) {
        val trimmedQuery = searchQuery.trim()
        val numericQuery = trimmedQuery.removePrefix("#")
        channels.filter { channel ->
            val matchesCategory = matchesZicoCategory(channel, selectedCategory)
            val matchesSearch = trimmedQuery.isEmpty() ||
                channel.name.contains(trimmedQuery, ignoreCase = true) ||
                (numericQuery.isNotEmpty() && channel.id.toString().contains(numericQuery, ignoreCase = true)) ||
                "#${channel.id}".contains(trimmedQuery, ignoreCase = true)
            matchesCategory && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        // Cabecera ZicoTV
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ZicoTV 🔑",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "⏱️ Token 3h Auto-Renew",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }

                if (lastFetchTimeStr.isNotEmpty()) {
                    Text(
                        text = "Refrescado: $lastFetchTimeStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }

                var isIconRefreshFocused by remember { mutableStateOf(false) }
                val iconRefreshScale by animateFloatAsState(if (isIconRefreshFocused) 1.15f else 1f, label = "iconRefreshScale")
                IconButton(
                    onClick = { viewModel.loadChannels(forceRefresh = true) },
                    modifier = Modifier
                        .onFocusChanged { isIconRefreshFocused = it.isFocused }
                        .scale(iconRefreshScale)
                        .border(
                            width = if (isIconRefreshFocused) 3.dp else 0.dp,
                            color = if (isIconRefreshFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = CircleShape
                        ),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isIconRefreshFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isIconRefreshFocused) Color.Black else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refrescar Canales")
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Categorías horizontal scroll (el buscador vive en la cabecera de Deportes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val isSelected = selectedCategory == cat
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(if (isFocused) 1.05f else 1f, label = "catScale")

                Surface(
                    selected = isSelected,
                    onClick = { viewModel.setSelectedCategory(cat) },
                    modifier = Modifier
                        .onFocusChanged { isFocused = it.isFocused }
                        .scale(scale)
                        .border(
                            width = if (isFocused) 3.dp else 0.dp,
                            color = if (isFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = MaterialTheme.shapes.small
                        ),
                    shape = MaterialTheme.shapes.small,
                    color = if (isSelected) com.example.xuper.ui.theme.SelectionIndicator else if (isFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = cat,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { viewModel.loadChannels(forceRefresh = true) },
            modifier = Modifier.weight(1f)
        ) {
        if (isLoading && filteredChannels.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (errorMessage != null && filteredChannels.isEmpty()) {
            com.example.xuper.ui.components.EnhancedErrorState(
                message = errorMessage!!,
                onRetry = { viewModel.loadChannels(forceRefresh = true) }
            )
        } else {
            val gridColumns = if (isSingleColumn) 1 else if (layoutConfig.isCompact) 1 else layoutConfig.gridColumns
            val gridState = rememberLazyGridState()
            val restoreFocusRequester = remember { FocusRequester() }
            val lastFocusedId = viewModel.lastFocusedChannelId

            LaunchedEffect(selectedChannelForToken) {
                if (selectedChannelForToken == null && lastFocusedId != null) {
                    val idx = filteredChannels.indexOfFirst { it.id == lastFocusedId }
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
                contentPadding = PaddingValues(bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(layoutConfig.itemSpacing),
                verticalArrangement = Arrangement.spacedBy(layoutConfig.itemSpacing),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredChannels, key = { it.id }) { channel ->
                    ZicoTvChannelCard(
                        channel = channel,
                        modifier = if (channel.id == lastFocusedId) Modifier.focusRequester(restoreFocusRequester) else Modifier,
                        onClick = {
                            viewModel.setLastFocusedChannelId(channel.id)
                            if (channel.epgOnly) {
                                channel.epgUrl?.let { epgUrl ->
                                    context.startActivity(Intent(Intent.ACTION_VIEW, epgUrl.toUri()))
                                }
                                return@ZicoTvChannelCard
                            }
                            selectedChannelForToken = channel
                            scope.launch {
                                isGeneratingToken = true
                                try {
                                    val tokenInfo = viewModel.getStreamToken(channel.id)
                                    generatedTokenInfo = tokenInfo
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Error generando token: ${e.message}", Toast.LENGTH_SHORT).show()
                                    selectedChannelForToken = null
                                } finally {
                                    isGeneratingToken = false
                                }
                            }
                        },
                        onLongClick = channel.epgUrl?.let { epgUrl ->
                            {
                                val intent = Intent(Intent.ACTION_VIEW, epgUrl.toUri())
                                context.startActivity(intent)
                            }
                        }
                    )
                }
            }
        }
        }
    }

    // Diálogo de Token y Reproducción
    selectedChannelForToken?.let { channel ->
        var selectedCdnIndex by remember(generatedTokenInfo) { mutableIntStateOf(0) }
        val activeInfo = generatedTokenInfo?.let { info ->
            val src = info.sources.getOrNull(selectedCdnIndex)
            if (src != null) info.copy(streamUrl = src.url, cdn = src.label) else info
        }

        AlertDialog(
            onDismissRequest = {
                selectedChannelForToken = null
                generatedTokenInfo = null
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(channel.name, style = MaterialTheme.typography.titleLarge)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Canal #${channel.id} • Categoría: ${channel.group}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)

                    if (isGeneratingToken) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Extrayendo token HLS nativo de 3 horas...", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else activeInfo?.let { info ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                val timeFormat = remember { java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()) }
                                Text("✓ Token 3H Activo (${info.cdn})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(4.dp))
                                Text("Duración: ${info.ttlSeconds / 3600}h (${info.ttlSeconds}s)", style = MaterialTheme.typography.labelSmall)
                                Text("Caduca: ${timeFormat.format(java.util.Date(info.expiresAtMillis))}", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                        }

                        if (info.sources.size > 1) {
                            Text(
                                "Servidor / CDN (${info.sources.size} disponibles):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                info.sources.forEachIndexed { idx, source ->
                                    val isCdnSelected = idx == selectedCdnIndex
                                    var isCdnFocused by remember { mutableStateOf(false) }
                                    Surface(
                                        selected = isCdnSelected,
                                        onClick = { selectedCdnIndex = idx },
                                        shape = MaterialTheme.shapes.small,
                                        color = when {
                                            isCdnSelected -> com.example.xuper.ui.theme.SelectionIndicator
                                            isCdnFocused -> com.example.xuper.ui.theme.FocusBackground
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        modifier = Modifier
                                            .onFocusChanged { isCdnFocused = it.isFocused }
                                            .border(
                                                width = if (isCdnFocused) 2.dp else 0.dp,
                                                color = if (isCdnFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                                shape = MaterialTheme.shapes.small
                                            )
                                    ) {
                                        Text(
                                            text = source.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCdnSelected || isCdnFocused) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            confirmButton = {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeInfo?.let { info ->
                        // Botón: Reproductor Interno
                        var isIntFocused by remember { mutableStateOf(false) }
                        val intScale by animateFloatAsState(if (isIntFocused) 1.03f else 1f, label = "intScale")
                        Button(
                            onClick = {
                                selectedChannelForToken = null
                                generatedTokenInfo = null
                                if (onPlayZicoChannel != null) {
                                    onPlayZicoChannel(info)
                                } else {
                                    onPlayFullScreen?.invoke(info.streamUrl)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isIntFocused = it.isFocused }
                                .scale(intScale)
                                .border(
                                    width = if (isIntFocused) 3.dp else 0.dp,
                                    color = if (isIntFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                    shape = ButtonDefaults.shape
                                ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isIntFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.primary,
                                contentColor = if (isIntFocused) Color.Black else Color.White
                            )
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResourceAI("internal_player"), style = MaterialTheme.typography.titleMedium)
                        }

                        // Botón: Reproductor Externo
                        var isExtFocused by remember { mutableStateOf(false) }
                        val extScale by animateFloatAsState(if (isExtFocused) 1.03f else 1f, label = "extScale")
                        Button(
                            onClick = {
                                com.example.xuper.util.PlayerUtils.openInExternalPlayer(
                                    context = context,
                                    url = info.streamUrl,
                                    title = channel.name
                                )
                                selectedChannelForToken = null
                                generatedTokenInfo = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isExtFocused = it.isFocused }
                                .scale(extScale)
                                .border(
                                    width = if (isExtFocused) 3.dp else 0.dp,
                                    color = if (isExtFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                    shape = ButtonDefaults.shape
                                ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isExtFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (isExtFocused) Color.Black else Color.White
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResourceAI("external_player"), style = MaterialTheme.typography.titleMedium)
                        }

                        // Botón: Copiar URL
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = android.content.ClipData.newPlainText("ZicoTV Stream URL", info.streamUrl)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "URL de emisión HLS copiada al portapapeles", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Copiar URL HLS Directa", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    selectedChannelForToken = null
                    generatedTokenInfo = null
                }) {
                    Text(stringResourceAI("cancel"))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ZicoTvChannelCard(
    channel: ZicoTvChannel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    var longPressHandled by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = androidx.compose.animation.core.tween(150),
        label = "zicoCardScale"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .scale(scale)
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val isSelectKey = native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                    native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                    native.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                when {
                    keyEvent.type == KeyEventType.KeyDown && native.keyCode == android.view.KeyEvent.KEYCODE_MENU -> {
                        (onLongClick ?: onClick).invoke()
                        true
                    }
                    keyEvent.type == KeyEventType.KeyDown && isSelectKey -> {
                        if (native.isLongPress || native.repeatCount >= 2) {
                            if (!longPressHandled) {
                                longPressHandled = true
                                (onLongClick ?: onClick).invoke()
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
                onClick = onClick,
                onLongClick = { (onLongClick ?: onClick).invoke() }
            )
            .border(
                width = if (isFocused) 3.dp else 0.dp,
                color = if (isFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                shape = MaterialTheme.shapes.medium
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused) 8.dp else 2.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 52.dp)
                    .heightIn(min = 46.dp)
                    .background(
                        color = if (isFocused) Color.Black.copy(alpha = 0.15f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        shape = MaterialTheme.shapes.small
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "#${channel.id}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    color = if (isFocused) Color.Black else MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isFocused) Color.Black else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                repeatDelayMillis = 800,
                                initialDelayMillis = 400
                            )
                    )
                }

                Spacer(Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f),
                        contentColor = MaterialTheme.colorScheme.secondary
                    ) {
                        Text(
                            text = channel.group,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }

                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "⏱️ 3h Auto-Renew",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = if (isFocused) Color.Black else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp).padding(start = 4.dp)
            )
        }
    }
}

internal fun buildZicoCategories(channels: List<ZicoTvChannel>): List<String> {
    val priority = listOf("DAZN", "La Liga", "Liga de Campeones")
    val cats = channels.map { it.group }
        .distinct()
        .filter { group -> priority.none { it.equals(group, ignoreCase = true) } }
        .sorted()
    return listOf("Todos") + priority + cats
}

internal fun matchesZicoCategory(channel: ZicoTvChannel, selectedCategory: String): Boolean =
    when (selectedCategory) {
        "Todos" -> true
        "DAZN" -> channel.group.equals("DAZN", ignoreCase = true) ||
            channel.name.contains("dazn", ignoreCase = true)
        "La Liga" -> channel.group.equals("La Liga", ignoreCase = true) ||
            channel.name.contains("laliga", ignoreCase = true) ||
            channel.name.contains("la liga", ignoreCase = true)
        "Liga de Campeones" -> channel.group.equals("Liga de Campeones", ignoreCase = true) ||
            channel.name.contains("liga de campeones", ignoreCase = true) ||
            channel.name.contains("champions", ignoreCase = true)
        else -> channel.group == selectedCategory
    }
