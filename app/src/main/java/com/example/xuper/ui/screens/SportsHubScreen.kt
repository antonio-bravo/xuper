package com.example.xuper.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.xuper.data.ZicoTvTokenInfo
import com.example.xuper.ui.viewmodel.Ak47SportsViewModel
import com.example.xuper.ui.viewmodel.ArenaViewModel
import com.example.xuper.ui.viewmodel.ZicoTvViewModel
import kotlinx.coroutines.delay

@Composable
fun SportsHubScreen(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    arenaViewModel: ArenaViewModel,
    ak47SportsViewModel: Ak47SportsViewModel,
    zicoTvViewModel: ZicoTvViewModel,
    searchQuery: String,
    isSingleColumn: Boolean,
    onPlayFullScreen: (String) -> Unit,
    onPlayZicoChannel: (ZicoTvTokenInfo) -> Unit
) {
    var sportsSearchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            delay(60)
            try {
                searchFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    BackHandler(enabled = isSearchOpen) {
        isSearchOpen = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    @Suppress("DEPRECATION")
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    ) {
                        val tabs = listOf(
                            Triple(0, "Arena", Icons.Default.SportsSoccer),
                            Triple(1, "AK47Sports", Icons.Default.LiveTv),
                            Triple(2, "ZicoTV", Icons.Default.VpnKey)
                        )
                        tabs.forEach { (index, title, icon) ->
                            var isTabFocused by remember { mutableStateOf(false) }
                            Tab(
                                selected = selectedTab == index,
                                onClick = { onSelectTab(index) },
                                text = { Text(title, maxLines = 1) },
                                icon = { Icon(icon, contentDescription = title) },
                                modifier = Modifier
                                    .onFocusChanged { isTabFocused = it.isFocused }
                                    .border(
                                        width = if (isTabFocused) 2.dp else 0.dp,
                                        color = if (isTabFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                        shape = MaterialTheme.shapes.small
                                    )
                            )
                        }
                    }

                    var isSearchBtnFocused by remember { mutableStateOf(false) }
                    val hasActiveQuery = sportsSearchQuery.isNotEmpty()
                    IconButton(
                        onClick = {
                            if (isSearchOpen && sportsSearchQuery.isEmpty()) {
                                isSearchOpen = false
                            } else {
                                isSearchOpen = !isSearchOpen
                            }
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .onFocusChanged { isSearchBtnFocused = it.isFocused }
                            .background(
                                color = when {
                                    isSearchBtnFocused -> com.example.xuper.ui.theme.FocusBackground
                                    hasActiveQuery || isSearchOpen -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    else -> Color.Transparent
                                },
                                shape = CircleShape
                            )
                            .border(
                                width = if (isSearchBtnFocused) 2.dp else 0.dp,
                                color = if (isSearchBtnFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Buscar en Deportes",
                            tint = when {
                                isSearchBtnFocused -> Color.Black
                                hasActiveQuery || isSearchOpen -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                AnimatedVisibility(visible = isSearchOpen || sportsSearchQuery.isNotEmpty()) {
                    var isFieldFocused by remember { mutableStateOf(false) }
                    OutlinedTextField(
                        value = sportsSearchQuery,
                        onValueChange = { sportsSearchQuery = it },
                        placeholder = {
                            Text(
                                "Buscar partido, equipo, canal o #número...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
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
                                    sportsSearchQuery = ""
                                    isSearchOpen = false
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Cerrar búsqueda", modifier = Modifier.size(16.dp))
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .focusRequester(searchFocusRequester)
                            .onFocusChanged { isFieldFocused = it.isFocused }
                            .border(
                                width = if (isFieldFocused) 2.dp else 0.dp,
                                color = if (isFieldFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                                shape = MaterialTheme.shapes.small
                            )
                    )
                }
            }
        }

        val clearSportsSearch: () -> Unit = {
            sportsSearchQuery = ""
            isSearchOpen = false
        }

        when (selectedTab) {
            0 -> ArenaScreen(
                viewModel = arenaViewModel,
                searchQuery = sportsSearchQuery,
                onClearSearch = clearSportsSearch,
                onPlayFullScreen = onPlayFullScreen
            )
            1 -> {
                LaunchedEffect(sportsSearchQuery) {
                    ak47SportsViewModel.setSearchQuery(sportsSearchQuery)
                }
                Ak47SportsScreen(
                    viewModel = ak47SportsViewModel,
                    onPlayFullScreen = onPlayFullScreen,
                    onClearSearch = clearSportsSearch,
                    isSingleColumn = isSingleColumn
                )
            }
            2 -> {
                LaunchedEffect(sportsSearchQuery) {
                    zicoTvViewModel.setSearchQuery(sportsSearchQuery)
                }
                ZicoTvScreen(
                    viewModel = zicoTvViewModel,
                    onPlayFullScreen = onPlayFullScreen,
                    onPlayZicoChannel = onPlayZicoChannel,
                    isSingleColumn = isSingleColumn
                )
            }
        }
    }
}
