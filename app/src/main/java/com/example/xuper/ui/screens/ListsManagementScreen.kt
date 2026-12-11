package com.example.xuper.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.xuper.data.LocalListUploadServer
import com.example.xuper.data.M3UListSerializer
import com.example.xuper.data.QrUploadPayload
import com.example.xuper.model.M3UList
import com.example.xuper.ui.stringResourceAI
import com.example.xuper.util.QrCodeBox
import java.io.File
import java.net.URI
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListsManagementScreen(
    lists: List<M3UList>,
    onSaveLists: (List<M3UList>) -> Unit,
) {
    val context = LocalContext.current
    val currentLists by rememberUpdatedState(lists)
    var showDialog by remember { mutableStateOf<M3UList?>(null) }
    var listToEdit by remember { mutableStateOf<M3UList?>(null) }
    var showQrUploadDialog by remember { mutableStateOf(false) }

    var nameField by remember { mutableStateOf("") }
    var urlField by remember { mutableStateOf("") }

    // Importar archivo .m3u / .m3u8 local
    val importM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (content.isNullOrBlank()) {
                Toast.makeText(context, "El archivo seleccionado está vacío", Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            val displayName = resolveDisplayName(context, uri)
                .replace(Regex("\\.m3u8?$", RegexOption.IGNORE_CASE), "")
                .ifBlank { "Lista local" }
            val localFile = saveLocalM3uFile(context, content)
            val newList = M3UList(name = displayName, url = localFile.toURI().toString())
            onSaveLists(currentLists + newList)
            Toast.makeText(context, "Lista '$displayName' importada", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error al importar M3U: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    // Exportar backup JSON de todas las listas
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val json = M3UListSerializer.encodeListsToJson(currentLists)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
            Toast.makeText(context, "Listas exportadas correctamente", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error al exportar: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    // Importar backup JSON de listas
    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            val imported = raw?.let { M3UListSerializer.decodeListsFromJson(it) }.orEmpty()
            if (imported.isEmpty()) {
                Toast.makeText(context, "El archivo JSON no contiene listas válidas", Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            val merged = M3UListSerializer.mergeImportedLists(currentLists, imported)
            val addedCount = merged.size - currentLists.size
            onSaveLists(merged)
            Toast.makeText(context, "$addedCount lista(s) nueva(s) importada(s)", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error al importar JSON: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    Column(modifier = Modifier.padding(16.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Gestión de Listas M3U", style = MaterialTheme.typography.headlineMedium)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                var isAddFocused by remember { mutableStateOf(false) }
                val addScale by animateFloatAsState(if (isAddFocused) 1.08f else 1f, label = "addScale")
                Button(
                    onClick = {
                        listToEdit = null
                        nameField = ""
                        urlField = ""
                        showDialog = M3UList(name = "", url = "")
                    },
                    modifier = Modifier
                        .onFocusChanged { isAddFocused = it.isFocused }
                        .scale(addScale)
                        .border(
                            width = if (isAddFocused) 3.dp else 0.dp,
                            color = if (isAddFocused) Color.White else Color.Transparent,
                            shape = ButtonDefaults.shape
                        ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAddFocused) Color.White else MaterialTheme.colorScheme.primary,
                        contentColor = if (isAddFocused) Color.Black else Color.White
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Añadir")
                }

                OutlinedButton(onClick = { showQrUploadDialog = true }) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResourceAI("send_via_qr"))
                }

                OutlinedButton(
                    onClick = {
                        importM3uLauncher.launch(arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*"))
                    }
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResourceAI("import_m3u"))
                }

                OutlinedButton(
                    onClick = { exportJsonLauncher.launch("xuper_lists_backup.json") }
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResourceAI("export_lists"))
                }

                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResourceAI("import_lists"))
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(
                items = lists,
                key = { it.id }
            ) { list ->
                M3UListItemCard(
                    list = list,
                    onToggleEnabled = { isChecked ->
                        onSaveLists(
                            lists.map {
                                if (it.id == list.id) it.copy(enabled = isChecked) else it
                            }
                        )
                    },
                    onEdit = {
                        listToEdit = list
                        nameField = list.name
                        urlField = list.url
                        showDialog = list
                    },
                    onDelete = {
                        if (list.url.startsWith("file:", ignoreCase = true)) {
                            try {
                                File(URI(list.url)).delete()
                            } catch (_: Exception) {}
                        }
                        onSaveLists(lists.filter { it.id != list.id })
                    }
                )
            }
        }
    }

    if (showDialog != null) {
        AlertDialog(
            onDismissRequest = { showDialog = null },
            title = { Text(if (listToEdit == null) "Añadir Lista M3U" else "Editar Lista M3U") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    var isNameFocused by remember { mutableStateOf(false) }
                    val nameScale by animateFloatAsState(if (isNameFocused) 1.02f else 1f, label = "nameScale")
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { nameField = it },
                        label = { Text("Nombre") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isNameFocused = it.isFocused }
                            .scale(nameScale)
                            .border(
                                width = if (isNameFocused) 3.dp else 0.dp,
                                color = if (isNameFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = MaterialTheme.shapes.small
                            )
                    )

                    var isUrlFocused by remember { mutableStateOf(false) }
                    val urlScale by animateFloatAsState(if (isUrlFocused) 1.02f else 1f, label = "urlScale")
                    OutlinedTextField(
                        value = urlField,
                        onValueChange = { urlField = it },
                        label = { Text("URL") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isUrlFocused = it.isFocused }
                            .scale(urlScale)
                            .border(
                                width = if (isUrlFocused) 3.dp else 0.dp,
                                color = if (isUrlFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = MaterialTheme.shapes.small
                            )
                    )
                }
            },
            confirmButton = {
                var isConfirmFocused by remember { mutableStateOf(false) }
                val confirmScale by animateFloatAsState(if (isConfirmFocused) 1.08f else 1f, label = "confirmScale")
                Button(
                    onClick = {
                        if (nameField.isNotBlank() && urlField.isNotBlank()) {
                            if (listToEdit == null) {
                                onSaveLists(lists + M3UList(name = nameField.trim(), url = urlField.trim()))
                            } else {
                                onSaveLists(
                                    lists.map {
                                        if (it.id == listToEdit!!.id) it.copy(name = nameField.trim(), url = urlField.trim()) else it
                                    }
                                )
                            }
                            showDialog = null
                        }
                    },
                    modifier = Modifier
                        .onFocusChanged { isConfirmFocused = it.isFocused }
                        .scale(confirmScale)
                        .border(
                            width = if (isConfirmFocused) 3.dp else 0.dp,
                            color = if (isConfirmFocused) Color.White else Color.Transparent,
                            shape = ButtonDefaults.shape
                        ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConfirmFocused) Color.White else MaterialTheme.colorScheme.primary,
                        contentColor = if (isConfirmFocused) Color.Black else Color.White
                    )
                ) {
                    Text(if (listToEdit == null) "Añadir" else "Actualizar")
                }
            },
            dismissButton = {
                var isDismissFocused by remember { mutableStateOf(false) }
                val dismissScale by animateFloatAsState(if (isDismissFocused) 1.08f else 1f, label = "dismissScale")
                OutlinedButton(
                    onClick = { showDialog = null },
                    modifier = Modifier
                        .onFocusChanged { isDismissFocused = it.isFocused }
                        .scale(dismissScale)
                        .border(
                            width = if (isDismissFocused) 3.dp else 0.dp,
                            color = if (isDismissFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = ButtonDefaults.shape
                        ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isDismissFocused) Color.White else Color.Transparent,
                        contentColor = if (isDismissFocused) Color.Black else MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showQrUploadDialog) {
        QrListUploadDialog(
            onPayloadReceived = { payload ->
                when (payload) {
                    is QrUploadPayload.UrlList -> {
                        val merged = M3UListSerializer.mergeImportedLists(
                            currentLists,
                            listOf(M3UList(name = payload.name, url = payload.url))
                        )
                        onSaveLists(merged)
                    }
                    is QrUploadPayload.M3uFileContent -> {
                        val localFile = saveLocalM3uFile(context, payload.content)
                        val newItem = M3UList(name = payload.name, url = localFile.toURI().toString())
                        onSaveLists(currentLists + newItem)
                    }
                    is QrUploadPayload.BackupJson -> {
                        val merged = M3UListSerializer.mergeImportedLists(currentLists, payload.lists)
                        onSaveLists(merged)
                    }
                }
            },
            onDismiss = { showQrUploadDialog = false }
        )
    }
}

@Composable
private fun QrListUploadDialog(
    onPayloadReceived: (QrUploadPayload) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var session by remember { mutableStateOf<LocalListUploadServer.ServerSession?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var receivedSuccess by remember { mutableStateOf(false) }

    val latestOnPayload by rememberUpdatedState(onPayloadReceived)

    DisposableEffect(Unit) {
        val started = LocalListUploadServer.start(
            onPayloadReceived = { payload ->
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    latestOnPayload(payload)
                    receivedSuccess = true
                    statusMessage = when (payload) {
                        is QrUploadPayload.UrlList -> "Recibida lista: ${payload.name}"
                        is QrUploadPayload.M3uFileContent -> "Recibido archivo M3U: ${payload.name}"
                        is QrUploadPayload.BackupJson -> "Recibidas ${payload.lists.size} lista(s) JSON"
                    }
                    Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
                }
            },
            onError = { err ->
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    statusMessage = err
                }
            }
        )
        session = started
        onDispose {
            started?.stop()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResourceAI("qr_upload_title"), style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val activeSession = session
                if (activeSession == null) {
                    Text(
                        text = stringResourceAI("qr_no_network"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = stringResourceAI("qr_scan_instruction"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    QrCodeBox(
                        content = activeSession.url,
                        modifier = Modifier.size(200.dp)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = activeSession.url,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(10.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (receivedSuccess) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = com.example.xuper.ui.theme.Success,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        }
                        Text(
                            text = statusMessage ?: stringResourceAI("qr_waiting"),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (receivedSuccess) com.example.xuper.ui.theme.Success else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResourceAI("qr_stop_close"))
            }
        }
    )
}

private fun saveLocalM3uFile(context: Context, content: String): File {
    val dir = File(context.filesDir, "local_lists")
    if (!dir.exists()) dir.mkdirs()
    val localFile = File(dir, "${UUID.randomUUID()}.m3u")
    localFile.writeText(content)
    return localFile
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                val name = cursor.getString(idx)
                if (!name.isNullOrBlank()) return name
            }
        }
    }
    return uri.lastPathSegment ?: "lista.m3u"
}

@Composable
private fun M3UListItemCard(
    list: M3UList,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var isCardFocused by remember { mutableStateOf(false) }
    val cardScale by animateFloatAsState(if (isCardFocused) 1.02f else 1f, label = "cardScale")

    val containerColor by animateColorAsState(
        targetValue = when {
            isCardFocused -> MaterialTheme.colorScheme.primaryContainer
            list.enabled -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        label = "containerColor"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isCardFocused = it.isFocused }
            .scale(cardScale)
            .border(
                width = if (isCardFocused) 3.dp else 0.dp,
                color = if (isCardFocused) Color.White else Color.Transparent,
                shape = MaterialTheme.shapes.medium
            ),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isCardFocused) 8.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var isSwitchFocused by remember { mutableStateOf(false) }
            val switchScale by animateFloatAsState(if (isSwitchFocused) 1.2f else 1f, label = "switchScale")
            Box(
                modifier = Modifier
                    .onFocusChanged { isSwitchFocused = it.isFocused }
                    .scale(switchScale)
                    .border(
                        width = if (isSwitchFocused) 2.dp else 0.dp,
                        color = if (isSwitchFocused) Color.White else Color.Transparent,
                        shape = CircleShape
                    )
            ) {
                Switch(
                    checked = list.enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = list.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = list.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                var isEditFocused by remember { mutableStateOf(false) }
                val editScale by animateFloatAsState(if (isEditFocused) 1.2f else 1f, label = "editScale")
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .onFocusChanged { isEditFocused = it.isFocused }
                        .scale(editScale)
                        .border(
                            width = if (isEditFocused) 3.dp else 0.dp,
                            color = if (isEditFocused) Color.White else Color.Transparent,
                            shape = CircleShape
                        ),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isEditFocused) Color.White else Color.Transparent,
                        contentColor = if (isEditFocused) Color.Black else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar")
                }

                var isDeleteFocused by remember { mutableStateOf(false) }
                val deleteScale by animateFloatAsState(if (isDeleteFocused) 1.2f else 1f, label = "deleteScale")
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .onFocusChanged { isDeleteFocused = it.isFocused }
                        .scale(deleteScale)
                        .border(
                            width = if (isDeleteFocused) 3.dp else 0.dp,
                            color = if (isDeleteFocused) Color.Red else Color.Transparent,
                            shape = CircleShape
                        ),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isDeleteFocused) Color.Red else Color.Transparent,
                        contentColor = if (isDeleteFocused) Color.White else Color.Red
                    )
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Borrar")
                }
            }
        }
    }
}
