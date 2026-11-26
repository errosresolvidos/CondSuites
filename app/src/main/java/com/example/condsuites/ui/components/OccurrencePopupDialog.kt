package com.example.condsuites.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.condsuites.data.dao.AppDao
import com.example.condsuites.data.model.*
import com.example.condsuites.service.FirestoreSyncManager
import com.example.condsuites.service.NotificationUtils.sendFcmPushNotification
import com.example.condsuites.service.sync.OccurrenceSyncScheduler
import com.example.condsuites.utils.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

import kotlinx.coroutines.withContext

@Composable
fun OccurrencePopupDialog(
    occWithMsgsSummary: OccurrenceWithMessagesSummary,
    occNumber: Long,
    currentUser: UserEntity,
    dao: AppDao,
    context: android.content.Context,
    scope: CoroutineScope,
    isDarkTheme: Boolean,
    users: List<UserEntity>,
    onDismiss: () -> Unit,
    onNavigateToOccurrence: (Long) -> Unit
) {
    var fullOccWithMsgs by remember { mutableStateOf<OccurrenceWithMessages?>(null) }
    LaunchedEffect(occWithMsgsSummary) {
        fullOccWithMsgs = withContext(Dispatchers.IO) {
            dao.getOccurrenceWithMessagesById(occWithMsgsSummary.occurrence.id)
        }
    }

    val displayItem = fullOccWithMsgs
    if (displayItem != null) {
        OccurrencePopupDialog(
            occWithMsgs = displayItem,
            occNumber = occNumber,
            currentUser = currentUser,
            dao = dao,
            context = context,
            scope = scope,
            isDarkTheme = isDarkTheme,
            users = users,
            onDismiss = onDismiss,
            onNavigateToOccurrence = onNavigateToOccurrence
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Carregando ocorrência...") },
            text = { CircularProgressIndicator() },
            confirmButton = {}
        )
    }
}

@Composable
fun OccurrencePopupDialog(
    occWithMsgs: OccurrenceWithMessages,
    occNumber: Long,
    currentUser: UserEntity,
    dao: AppDao,
    context: android.content.Context,
    scope: CoroutineScope,
    isDarkTheme: Boolean,
    users: List<UserEntity>,
    onDismiss: () -> Unit,
    onNavigateToOccurrence: (Long) -> Unit
) {
    val occ = occWithMsgs.occurrence
    val messages = occWithMsgs.messages.sortedBy { it.message.id }
    val userRoleMap = remember(users) { users.associate { it.username.lowercase() to it.role } }

    var replyText by remember { mutableStateOf("") }
    val selectedUris = remember { mutableStateListOf<Uri>() }
    var isUploading by remember { mutableStateOf(false) }
    var isCouncilOnly by remember { mutableStateOf(false) }
    var isSindicoOnly by remember { mutableStateOf(false) }

    var isRecordingAudio by remember { mutableStateOf(false) }
    var recordingSeconds by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val audioRecorder = remember(context) { AudioRecorderHelper(context) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            audioRecorder.startRecording(
                onSuccess = {
                    isRecordingAudio = true
                    recordingSeconds = 0
                },
                onError = {
                    android.widget.Toast.makeText(context, "Erro ao iniciar gravação de áudio", android.widget.Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            android.widget.Toast.makeText(context, "Permissão de microfone negada", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(isRecordingAudio) {
        if (isRecordingAudio) {
            recordingSeconds = 0
            while (isRecordingAudio) {
                kotlinx.coroutines.delay(1000)
                recordingSeconds++
            }
        }
    }

    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    var capturedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val photoFile = remember(context) { File(context.cacheDir, "camera_photo_${System.currentTimeMillis()}.jpg") }
    val photoUri = remember(photoFile) {
        try {
            FileProvider.getUriForFile(context, "${context.packageName}.provider", photoFile)
        } catch (_: Exception) {
            Uri.fromFile(photoFile)
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            capturedPhotoUri = photoUri
        }
    }

    if (capturedPhotoUri != null) {
        CameraPreviewCaptionDialog(
            photoUri = capturedPhotoUri!!,
            onDismiss = { capturedPhotoUri = null },
            onSend = { caption, photoUriToSend ->
                capturedPhotoUri = null
                sendPopupReply(
                    caption, isCouncilOnly, isSindicoOnly, listOf(photoUriToSend),
                    occ, currentUser, dao, context, scope,
                    onClear = { replyText = ""; selectedUris.clear() }
                )
            }
        )
    }

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        selectedUris.addAll(uris)
    }

    val canReply = occ.status != "FINALIZADA" && occ.status != "ARQUIVADA" && currentUser.role != "Porteiro" && (currentUser.role != "Zelador" || occ.type == "GERAL")

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(1f)
                .fillMaxHeight()
                .padding(8.dp)
                .imePadding(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(4.dp)) {
                                Text("Nº $occNumber", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            if (occ.isUrgent) {
                                Surface(color = Color.Red, shape = RoundedCornerShape(4.dp)) {
                                    Text("URGENTE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(occ.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Unidade: ${occ.apartment} • Status: ${occ.status}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Spacer(Modifier.height(8.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onNavigateToOccurrence(occ.id)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Para editar, acesse Ocorrências", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(messages.size) {
                    if (messages.isNotEmpty()) {
                        listState.animateScrollToItem(messages.size - 1)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.message.id }) { msgWithAtt ->
                        val msg = msgWithAtt.message
                        val canSee = canUserSeeMessage(msg, currentUser)
                        if (canSee) {
                            val role = userRoleMap[msg.senderUsername.lowercase()] ?: ""
                            ChatBubble(
                                text = msg.text,
                                author = msg.senderUsername,
                                date = msg.date,
                                isFromMe = msg.senderUsername.equals(currentUser.username, ignoreCase = true),
                                currentUser = currentUser,
                                onToggleVote = { _, _ -> },
                                role = role,
                                isConfidential = msg.isCouncilOnly,
                                isSindicoOnly = msg.isSindicoOnly,
                                isBudget = msg.isBudget,
                                attachments = msgWithAtt.attachments,
                                reads = msgWithAtt.reads
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (canReply) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                    ) {
                        if (isRecordingAudio) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, Color.Red.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth().height(56.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .background(Color.Red, CircleShape)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        val minutes = recordingSeconds / 60
                                        val seconds = recordingSeconds % 60
                                        Text(
                                            text = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Red
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = "Gravando áudio...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                audioRecorder.cancelRecording()
                                                isRecordingAudio = false
                                                recordingSeconds = 0
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Cancelar Gravação",
                                                tint = Color.Red
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                val recordedFile = audioRecorder.stopRecording()
                                                isRecordingAudio = false
                                                recordingSeconds = 0
                                                if (recordedFile != null && recordedFile.exists()) {
                                                    val audioUri = Uri.fromFile(recordedFile)
                                                    sendPopupReply(
                                                        "", isCouncilOnly, isSindicoOnly, listOf(audioUri),
                                                        occ, currentUser, dao, context, scope,
                                                        onClear = {
                                                            replyText = ""
                                                            selectedUris.clear()
                                                        }
                                                    )
                                                } else {
                                                    android.widget.Toast.makeText(context, "Gravação muito curta ou vazia", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Send,
                                                contentDescription = "Enviar Áudio",
                                                tint = Color(0xFF25D366)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = replyText,
                                    onValueChange = { replyText = it },
                                    placeholder = { Text("Responder...") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(focusRequester),
                                    minLines = 1,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(24.dp),
                                    trailingIcon = {
                                        if (replyText.isBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(end = 4.dp)
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        try {
                                                            cameraLauncher.launch(photoUri)
                                                        } catch (e: Exception) {
                                                            e.printStackTrace()
                                                        }
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.CameraAlt, contentDescription = "Tirar Foto", tint = MaterialTheme.colorScheme.primary)
                                                }
                                                IconButton(
                                                    onClick = { fileLauncher.launch("*/*") },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.AttachFile, contentDescription = "Anexar arquivo", tint = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                )

                                val isTypingOrHasAttachments = replyText.isNotBlank() || selectedUris.isNotEmpty()

                                IconButton(
                                    onClick = {
                                        if (isTypingOrHasAttachments) {
                                            val hasMedia = selectedUris.any {
                                                val fName = getFileName(context, it)
                                                isImageFile(fName, it.toString()) || isPdfFile(fName, it.toString())
                                            }
                                            if (hasMedia) {
                                                isUploading = true
                                            }
                                            val urisToSend = selectedUris.toList()
                                            sendPopupReply(
                                                replyText, isCouncilOnly, isSindicoOnly, urisToSend,
                                                occ, currentUser, dao, context, scope,
                                                onClear = {
                                                    replyText = ""
                                                    selectedUris.clear()
                                                }
                                            )
                                            if (hasMedia) {
                                                scope.launch {
                                                    kotlinx.coroutines.delay(2500)
                                                    isUploading = false
                                                }
                                            }
                                        } else {
                                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                                audioRecorder.startRecording(
                                                    onSuccess = {
                                                        isRecordingAudio = true
                                                        recordingSeconds = 0
                                                    },
                                                    onError = {
                                                        android.widget.Toast.makeText(context, "Erro ao iniciar gravação de áudio", android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                            } else {
                                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(40.dp),
                                    enabled = !isUploading
                                ) {
                                    Icon(
                                        imageVector = if (isTypingOrHasAttachments) Icons.Default.Send else Icons.Default.Mic,
                                        contentDescription = if (isTypingOrHasAttachments) "Enviar" else "Gravar Áudio",
                                        tint = if (isTypingOrHasAttachments) MaterialTheme.colorScheme.primary else Color(0xFF075E54)
                                    )
                                }
                            }
                        }

                        if (currentUser.role == "Síndico" || currentUser.role == "ADMIN" || (currentUser.role == "Conselheiro Fiscal" && occ.type == "CONSELHO")) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (currentUser.role == "Síndico" || currentUser.role == "ADMIN") {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = isCouncilOnly, onCheckedChange = { isCouncilOnly = it; if(it) isSindicoOnly = false })
                                        Text("Apenas Conselho", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                if (currentUser.role == "Conselheiro Fiscal" || currentUser.role == "ADMIN") {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = isSindicoOnly, onCheckedChange = { isSindicoOnly = it; if(it) isCouncilOnly = false })
                                        Text("Apenas Síndico", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }

                        SelectedAttachmentsPreview(
                            selectedUris = selectedUris,
                            onRemoveUri = { uri -> selectedUris.remove(uri) },
                            isUploading = isUploading
                        )

                        if (isUploading) {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp))
                        }
                    }
                } else {
                    Text(
                        "Esta ocorrência está finalizada ou arquivada. Não é possível enviar novas mensagens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp)
                    )
                }
            }
        }
    }
}

fun sendPopupReply(
    text: String,
    isCouncilOnly: Boolean,
    isSindicoOnly: Boolean,
    uris: List<Uri>,
    occ: OccurrenceEntity,
    currentUser: UserEntity,
    dao: AppDao,
    context: android.content.Context,
    scope: CoroutineScope,
    onClear: () -> Unit
) {
    if (text.isNotBlank() || uris.isNotEmpty()) {
        scope.launch(Dispatchers.IO) {
            val msgId = System.currentTimeMillis()
            val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
            val msg = OccurrenceMessageEntity(
                id = msgId,
                occurrenceId = occ.id,
                senderUsername = currentUser.username,
                text = text.ifBlank { "Anexo enviado" },
                date = dateStr,
                isCouncilOnly = isCouncilOnly,
                isSindicoOnly = isSindicoOnly,
                syncStatus = SyncStatus.PENDING_UPDATE.name
            )
            dao.insertOccurrenceMessageReplace(msg)
            FirestoreSyncManager.syncOccurrenceMessage(msg)
            OccurrenceSyncScheduler.scheduleSync(context)

            val parentOcc = dao.getOccurrenceEntityById(occ.id)
            if (parentOcc != null) {
                parentOcc.syncStatus = SyncStatus.PENDING_UPDATE.name
                dao.updateOccurrence(parentOcc)
                FirestoreSyncManager.syncOccurrence(parentOcc)
                OccurrenceSyncScheduler.scheduleSync(context)
            }

            val readEntity = OccurrenceMessageReadEntity(
                id = generateReadEntityId(msgId, currentUser.username),
                messageId = msgId,
                username = currentUser.username,
                timestamp = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_UPDATE.name
            )
            dao.insertOccurrenceMessageRead(readEntity)
            FirestoreSyncManager.syncOccurrenceMessageRead(readEntity)

            sendFcmPushNotification(
                context = context,
                dao = dao,
                title = "Nova mensagem em Ocorrências",
                body = "${occ.title} - ${currentUser.username}: ${text.ifBlank { "Anexo enviado" }}",
                senderUsername = currentUser.username,
                occurrenceId = occ.id
            )

            for ((index, uri) in uris.withIndex()) {
                val fileName = getFileName(context, uri)
                val attId = System.currentTimeMillis() + index + 1
                val localAtt = OccurrenceAttachmentEntity(
                    id = attId,
                    messageId = msgId,
                    occurrenceId = occ.id,
                    fileName = fileName,
                    filePath = uri.toString(),
                    syncStatus = SyncStatus.PENDING_UPDATE.name
                )
                dao.insertAttachmentReplace(localAtt)

                scope.launch(Dispatchers.IO) {
                    val downloadUrl = suspendCancellableCoroutine<String?> { continuation ->
                        uploadImageToCloudinary(context, uri) { path ->
                            if (continuation.isActive) {
                                continuation.resume(path)
                            }
                        }
                    }

                    if (downloadUrl != null) {
                        val syncedAtt = localAtt.copy(
                            filePath = downloadUrl,
                            syncStatus = SyncStatus.SYNCED.name
                        )
                        dao.insertAttachmentReplace(syncedAtt)
                        FirestoreSyncManager.syncAttachment(syncedAtt)

                        val currentMsg = dao.getOccurrenceMessageById(msgId)
                        if (currentMsg != null) {
                            val updatedText = if (currentMsg.text.isBlank() || currentMsg.text == "Anexo enviado") {
                                downloadUrl
                            } else if (!currentMsg.text.contains(downloadUrl)) {
                                "${currentMsg.text}\n$downloadUrl"
                            } else {
                                currentMsg.text
                            }
                            if (updatedText != currentMsg.text) {
                                val updatedMsg = currentMsg.copy(text = updatedText, syncStatus = SyncStatus.SYNCED.name)
                                dao.updateOccurrenceMessage(updatedMsg)
                                FirestoreSyncManager.syncOccurrenceMessage(updatedMsg)
                            }
                        }

                        OccurrenceSyncScheduler.scheduleSync(context)
                    } else {
                        AppErrorHandler.showError("Falha no upload do anexo '$fileName' para o Cloudinary.")
                    }
                }
            }
        }
        onClear()
    }
}
