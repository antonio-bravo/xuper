package com.example.xuper.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.example.xuper.ui.AppLanguage
import com.example.xuper.ui.navigation.XuperNavKey
import com.example.xuper.ui.stringResourceAI
import com.example.xuper.util.AppUpdateInfo
import com.example.xuper.util.UpdateManager

@Composable
fun TvSidePanel(
    currentRoute: NavKey,
    onNavigate: (NavKey) -> Unit,
    onRefresh: () -> Unit,
    isSingleColumn: Boolean,
    onToggleView: () -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    availableUpdate: AppUpdateInfo? = null,
    onOpenUpdateDialog: () -> Unit = {}
) {
    val context = LocalContext.current
    var isPanelFocused by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    val searchFieldFocusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    val isExpanded = isPanelFocused || isSearchExpanded || searchQuery.isNotEmpty()
    val panelWidth by animateDpAsState(
        targetValue = if (isExpanded) 200.dp else 72.dp,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "panelWidth"
    )

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            kotlinx.coroutines.delay(50)
            try {
                searchFieldFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(panelWidth)
            .onFocusChanged { isPanelFocused = it.hasFocus },
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isExpanded) 0.96f else 0.85f),
        tonalElevation = 6.dp,
        shadowElevation = if (isExpanded) 12.dp else 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 12.dp, horizontal = 8.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = isExpanded) {
                Text(
                    "XUPER TV",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
                )
            }

            if (!isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
            }

            val navItems = listOf(
                Triple(XuperNavKey.Tv, Icons.Default.Tv, stringResourceAI("tv")),
                Triple(XuperNavKey.TvNow, Icons.Default.LiveTv, "TVNow247"),
                Triple(XuperNavKey.DaddyLive, Icons.Default.SatelliteAlt, "DaddyLive"),
                Triple(XuperNavKey.Sports, Icons.Default.SportsSoccer, stringResourceAI("sports")),
                Triple(XuperNavKey.Favorites, Icons.Default.Favorite, stringResourceAI("favorites")),
                Triple(XuperNavKey.Lists, Icons.AutoMirrored.Filled.List, stringResourceAI("lists")),
                Triple(XuperNavKey.Config, Icons.Default.Settings, stringResourceAI("settings"))
            )

            navItems.forEach { (route, icon, label) ->
                val isSelected = currentRoute == route
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(if (isFocused) 1.1f else 1f, label = "navFocus")

                Surface(
                    onClick = { onNavigate(route) },
                    shape = MaterialTheme.shapes.small,
                    color = if (isFocused) com.example.xuper.ui.theme.FocusBackground else if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    contentColor = if (isFocused) Color.Black else if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .onFocusChanged {
                            isFocused = it.isFocused
                            if (it.hasFocus) isPanelFocused = true
                        }
                        .scale(scale)
                        .border(
                            width = if (isFocused) 2.dp else 0.dp,
                            color = if (isFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = MaterialTheme.shapes.small
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (isExpanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
                    ) {
                        Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
                        if (isExpanded) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp))

            if (availableUpdate != null) {
                var isUpdateFocused by remember { mutableStateOf(false) }
                val updateScale by animateFloatAsState(if (isUpdateFocused) 1.1f else 1f, label = "updateFocus")

                Surface(
                    onClick = onOpenUpdateDialog,
                    shape = MaterialTheme.shapes.small,
                    color = if (isUpdateFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (isUpdateFocused) Color.Black else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .onFocusChanged {
                            isUpdateFocused = it.isFocused
                            if (it.hasFocus) isPanelFocused = true
                        }
                        .scale(updateScale)
                        .border(
                            width = if (isUpdateFocused) 2.dp else 0.dp,
                            color = if (isUpdateFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = MaterialTheme.shapes.small
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (isExpanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = "Actualizar App", modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                        if (isExpanded) {
                            Text("Actualizar (v${availableUpdate.version})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            var isRefreshFocused by remember { mutableStateOf(false) }
            val refreshScale by animateFloatAsState(if (isRefreshFocused) 1.1f else 1f, label = "refreshFocus")
            Surface(
                onClick = onRefresh,
                shape = MaterialTheme.shapes.small,
                color = if (isRefreshFocused) com.example.xuper.ui.theme.FocusBackground else Color.Transparent,
                contentColor = if (isRefreshFocused) Color.Black else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .onFocusChanged {
                        isRefreshFocused = it.isFocused
                        if (it.hasFocus) isPanelFocused = true
                    }
                    .scale(refreshScale)
                    .border(
                        width = if (isRefreshFocused) 2.dp else 0.dp,
                        color = if (isRefreshFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                        shape = MaterialTheme.shapes.small
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isExpanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refrescar", modifier = Modifier.size(22.dp))
                    if (isExpanded) {
                        Text(stringResourceAI("refresh"), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                }
            }

            var isViewFocused by remember { mutableStateOf(false) }
            val viewScale by animateFloatAsState(if (isViewFocused) 1.1f else 1f, label = "viewFocus")
            Surface(
                onClick = onToggleView,
                shape = MaterialTheme.shapes.small,
                color = if (isViewFocused) com.example.xuper.ui.theme.FocusBackground else Color.Transparent,
                contentColor = if (isViewFocused) Color.Black else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .onFocusChanged {
                        isViewFocused = it.isFocused
                        if (it.hasFocus) isPanelFocused = true
                    }
                    .scale(viewScale)
                    .border(
                        width = if (isViewFocused) 2.dp else 0.dp,
                        color = if (isViewFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                        shape = MaterialTheme.shapes.small
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isExpanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isSingleColumn) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                        contentDescription = "Cambiar vista",
                        modifier = Modifier.size(22.dp)
                    )
                    if (isExpanded) {
                        Text(if (isSingleColumn) "Cuadrícula" else "Lista", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isExpanded && (isSearchExpanded || searchQuery.isNotEmpty())) {
                var isSearchFieldFocused by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        onSearchChange(it)
                        if (currentRoute != XuperNavKey.Tv) {
                            onNavigate(XuperNavKey.Tv)
                        }
                    },
                    placeholder = { Text(stringResourceAI("search"), style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "Buscar",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                onSearchChange("")
                                isSearchExpanded = false
                            },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar búsqueda", modifier = Modifier.size(16.dp))
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFieldFocusRequester)
                        .onFocusChanged {
                            isSearchFieldFocused = it.isFocused
                            if (it.hasFocus) isPanelFocused = true
                        }
                        .border(
                            width = if (isSearchFieldFocused) 2.dp else 0.dp,
                            color = if (isSearchFieldFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = MaterialTheme.shapes.small
                        )
                )
            } else {
                var isSearchBtnFocused by remember { mutableStateOf(false) }
                val searchBtnScale by animateFloatAsState(if (isSearchBtnFocused) 1.1f else 1f, label = "searchFocus")

                Surface(
                    onClick = {
                        isSearchExpanded = true
                        if (currentRoute != XuperNavKey.Tv) {
                            onNavigate(XuperNavKey.Tv)
                        }
                    },
                    shape = MaterialTheme.shapes.small,
                    color = if (isSearchBtnFocused) com.example.xuper.ui.theme.FocusBackground else Color.Transparent,
                    contentColor = if (isSearchBtnFocused) Color.Black else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFieldFocusRequester)
                        .onFocusChanged {
                            isSearchBtnFocused = it.isFocused
                            if (it.hasFocus) isPanelFocused = true
                        }
                        .scale(searchBtnScale)
                        .border(
                            width = if (isSearchBtnFocused) 2.dp else 0.dp,
                            color = if (isSearchBtnFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                            shape = MaterialTheme.shapes.small
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (isExpanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Buscar", modifier = Modifier.size(22.dp))
                        if (isExpanded) {
                            Text(stringResourceAI("search"), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                    }
                }
            }

            val currentAppVersion = remember { UpdateManager.getCurrentVersionName(context) }
            Spacer(modifier = Modifier.height(6.dp))
            if (isExpanded) {
                Text(
                    text = "v$currentAppVersion",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                )
            } else {
                Text(
                    text = "v${currentAppVersion.take(4)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
fun LanguageSelectionDialog(onDismiss: () -> Unit, onLanguageSelected: (AppLanguage) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResourceAI("language")) },
        text = {
            Column {
                AppLanguage.entries.forEach { lang ->
                    TextButton(
                        onClick = { onLanguageSelected(lang) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(lang.displayName)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResourceAI("cancel")) }
        }
    )
}

@Composable
fun FullScreenPlayer(
    url: String,
    channelTitle: String? = null,
    isInPipMode: Boolean = false,
    onPreviousChannel: (() -> Unit)? = null,
    onNextChannel: (() -> Unit)? = null,
    onRefreshStreamUrl: (suspend () -> String?)? = null,
    autoRefreshBeforeExpiryMs: Long? = null,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.nativeKeyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_CHANNEL_UP,
                        android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> {
                            onNextChannel?.invoke()
                            onNextChannel != null
                        }
                        android.view.KeyEvent.KEYCODE_CHANNEL_DOWN,
                        android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                            onPreviousChannel?.invoke()
                            onPreviousChannel != null
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        UniversalPlayer(
            url = url,
            modifier = Modifier.fillMaxSize(),
            channelTitle = channelTitle,
            isInPipMode = isInPipMode,
            onPreviousChannel = onPreviousChannel,
            onNextChannel = onNextChannel,
            onRefreshStreamUrl = onRefreshStreamUrl,
            autoRefreshBeforeExpiryMs = autoRefreshBeforeExpiryMs,
            onFullScreen = null,
            registerBackHandler = true,
            onCloseFullScreen = onClose
        )
    }
}

@Composable
fun UpdateConfirmationDialog(
    updateInfo: AppUpdateInfo,
    onDismiss: () -> Unit,
    onConfirmInstall: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Actualización Disponible (v${updateInfo.version})", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Se ha encontrado una nueva versión de Xuper publicada en GitHub.\n\n¿Deseas descargar e instalar la versión ${updateInfo.fileName}?",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (updateInfo.releaseNotes.isNotBlank()) {
                    HorizontalDivider()
                    Text(
                        text = updateInfo.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirmInstall) {
                Text(stringResourceAI("download_install"))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenBrowser) {
                    Text(stringResourceAI("view_github"))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResourceAI("cancel"))
                }
            }
        }
    )
}
