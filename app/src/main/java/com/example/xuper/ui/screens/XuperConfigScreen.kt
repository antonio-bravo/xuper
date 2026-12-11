package com.example.xuper.ui.screens

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.example.xuper.ui.LanguageManager
import com.example.xuper.ui.stringResourceAI
import com.example.xuper.util.AppUpdateInfo
import com.example.xuper.util.UpdateManager
import kotlinx.coroutines.launch

@Composable
fun XuperConfigScreen(
    onOpenLanguageDialog: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    // Limpiar preferencias heredadas obsoletas del servidor API
    LaunchedEffect(Unit) {
        context.getSharedPreferences("XuperPrefs", Context.MODE_PRIVATE).edit { clear() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        @Suppress("DEPRECATION")
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            val tabs = listOf(
                Triple(0, stringResourceAI("acestream_proxies"), Icons.Default.Router),
                Triple(1, stringResourceAI("update_repo"), Icons.Default.Info)
            )
            tabs.forEach { (index, title, icon) ->
                var isTabFocused by remember { mutableStateOf(false) }
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) },
                    icon = { Icon(icon, contentDescription = null) },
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

        when (selectedTab) {
            0 -> AceStreamConfigScreen()
            1 -> AboutAndUpdateSection(onOpenLanguageDialog = onOpenLanguageDialog)
        }
    }
}

@Composable
private fun AboutAndUpdateSection(
    onOpenLanguageDialog: () -> Unit
) {
    val context = LocalContext.current
    val currentVersion = remember { UpdateManager.getCurrentVersionName(context) }
    val currentLang by LanguageManager.currentLanguage
    val downloadProgress by UpdateManager.downloadProgress.collectAsState()
    var isChecking by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var checkMessage by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Xuper TV", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))

        Text("v$currentVersion", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text("https://github.com/antonio-bravo/xuper", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Spacer(modifier = Modifier.height(20.dp))

        var isLangFocused by remember { mutableStateOf(false) }
        OutlinedButton(
            onClick = onOpenLanguageDialog,
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .onFocusChanged { isLangFocused = it.isFocused }
                .border(
                    width = if (isLangFocused) 3.dp else 0.dp,
                    color = if (isLangFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                    shape = ButtonDefaults.shape
                )
        ) {
            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("${stringResourceAI("language")}: ${currentLang.displayName}")
        }

        Spacer(modifier = Modifier.height(16.dp))

        var isCheckFocused by remember { mutableStateOf(false) }
        Button(
            onClick = {
                scope.launch {
                    isChecking = true
                    checkMessage = LanguageManager.getString("checking_updates")
                    val update = UpdateManager.checkForUpdates(context)
                    isChecking = false
                    if (update != null) {
                        updateInfo = update
                        checkMessage = null
                    } else {
                        checkMessage = "${LanguageManager.getString("up_to_date")} (v$currentVersion)"
                    }
                }
            },
            enabled = !isChecking,
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .onFocusChanged { isCheckFocused = it.isFocused }
                .border(
                    width = if (isCheckFocused) 3.dp else 0.dp,
                    color = if (isCheckFocused) com.example.xuper.ui.theme.FocusBorder else Color.Transparent,
                    shape = ButtonDefaults.shape
                ),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isCheckFocused) com.example.xuper.ui.theme.FocusBackground else MaterialTheme.colorScheme.primary,
                contentColor = if (isCheckFocused) Color.Black else Color.White
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isChecking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Text(if (isChecking) stringResourceAI("checking_updates") else stringResourceAI("check_updates"))
            }
        }

        if (downloadProgress.isDownloading) {
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier.fillMaxWidth(0.75f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (downloadProgress.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = downloadProgress.statusText.ifEmpty { "Descargando ${downloadProgress.progressPercent}%" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        checkMessage?.let { msg ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        updateInfo?.let { update ->
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(0.85f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${stringResourceAI("new_version_available")} (v${update.version})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(update.fileName, style = MaterialTheme.typography.bodySmall)
                    if (update.releaseNotes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { UpdateManager.downloadAndInstallApk(context, update) }) {
                            Text(stringResourceAI("download_install"))
                        }
                        OutlinedButton(onClick = { UpdateManager.openInBrowser(context, update.releaseNotesUrl) }) {
                            Text(stringResourceAI("view_github"))
                        }
                    }
                }
            }
        }
    }
}
