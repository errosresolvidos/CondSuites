package com.example.condsuites.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.condsuites.data.dao.AppDao
import com.example.condsuites.data.model.OccurrenceAttachmentEntity
import com.example.condsuites.data.model.OccurrenceEntity
import com.example.condsuites.data.model.OccurrenceMessageEntity
import com.example.condsuites.data.model.OccurrenceMessageReadEntity
import com.example.condsuites.data.model.OccurrenceWithMessages
import com.example.condsuites.data.model.OccurrenceWithMessagesSummary
import com.example.condsuites.data.model.SyncStatus
import com.example.condsuites.data.model.UserEntity
import com.example.condsuites.data.model.canUserSeeMessage
import com.example.condsuites.data.model.canUserSeeOccurrence
import com.example.condsuites.data.model.generateReadEntityId
import com.example.condsuites.data.model.isMessageUnreadForUser
import com.example.condsuites.data.model.getOccurrenceLastActivityMillis
import com.example.condsuites.data.model.getOccurrenceLastActivityMillisFromReads
import com.example.condsuites.service.FirestoreSyncManager
import com.example.condsuites.service.NotificationUtils.sendFcmPushNotification
import com.example.condsuites.service.sync.OccurrenceSyncScheduler
import com.example.condsuites.ui.components.CameraPreviewCaptionDialog
import com.example.condsuites.ui.components.ChatBubble
import com.example.condsuites.ui.components.ClickableUrlText
import com.example.condsuites.ui.components.OccurrencePopupDialog
import com.example.condsuites.ui.components.SummaryCard
import com.example.condsuites.ui.navigation.Screen
import com.example.condsuites.utils.AppErrorHandler
import com.example.condsuites.utils.fileUriToBase64
import com.example.condsuites.utils.formatMessagePreview
import com.example.condsuites.utils.getFileName
import com.example.condsuites.utils.isImageFile
import com.example.condsuites.utils.isPdfFile
import com.example.condsuites.utils.isVideoFile
import com.example.condsuites.utils.testCloudinaryConnection
import com.example.condsuites.utils.uploadImageToCloudinary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    dao: AppDao,
    currentUser: UserEntity,
    scope: CoroutineScope,
    onNavigate: (Screen) -> Unit,
    onNavigateToOccurrence: (Long) -> Unit = {}
) {
    val occurrences by dao.getAllOccurrencesSummary().collectAsState(initial = emptyList())
    val users by dao.getAllUsersFlow().collectAsState(initial = emptyList())
    var showAddOccurrenceDialog by remember { mutableStateOf(false) }
    var isTestingCloudinary by remember { mutableStateOf(false) }
    var testResultDialog by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val allOccsSortedById = remember(occurrences) { occurrences.sortedBy { it.occurrence.id } }

    val filteredOccurrences = occurrences.filter { 
        canUserSeeOccurrence(it.occurrence, currentUser)
    }.sortedWith(
        compareBy<OccurrenceWithMessagesSummary> { item ->
            val hasUnread = item.messages.any { msg ->
                isMessageUnreadForUser(msg.message, item.occurrence, currentUser, msg.reads)
            }
            when {
                item.occurrence.isUrgent && hasUnread -> 0
                item.occurrence.isUrgent -> 1
                hasUnread -> 2
                item.occurrence.status == "ABERTA" -> 3
                item.occurrence.status == "FINALIZADA" -> 4
                else -> 5
            }
        }.thenByDescending { 
            getOccurrenceLastActivityMillisFromReads(it.occurrence, it.messages)
        }.thenByDescending { it.occurrence.id }
    )

    val recentlyUpdatedOccurrences = remember(filteredOccurrences) {
        filteredOccurrences
            .sortedByDescending { getOccurrenceLastActivityMillisFromReads(it.occurrence, it.messages) }
            .take(3)
    }
    
    val openOccurrences = filteredOccurrences.filter { it.occurrence.status == "ABERTA" }
    val finishedOccurrences = filteredOccurrences.filter { it.occurrence.status == "FINALIZADA" }

    val handleSendQuickReply: (Long, String) -> Unit = { occurrenceId, text ->
        if (text.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                val msgId = System.currentTimeMillis()
                val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
                val msg = OccurrenceMessageEntity(
                    id = msgId,
                    occurrenceId = occurrenceId,
                    senderUsername = currentUser.username,
                    text = text,
                    date = dateStr,
                    syncStatus = SyncStatus.PENDING_UPDATE.name
                )
                dao.insertOccurrenceMessageReplace(msg)
                FirestoreSyncManager.syncOccurrenceMessage(msg)
                OccurrenceSyncScheduler.scheduleSync(context)

                val parentOcc = dao.getOccurrenceEntityById(occurrenceId)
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
                    body = "${currentUser.username}: $text",
                    senderUsername = currentUser.username,
                    occurrenceId = occurrenceId
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Painel Administrativo",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Olá, ${currentUser.username.uppercase()} • ${currentUser.role}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Data: ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                isTestingCloudinary = true
                                testCloudinaryConnection(context) { _, msg ->
                                    isTestingCloudinary = false
                                    testResultDialog = msg
                                }
                            },
                            enabled = !isTestingCloudinary
                        ) {
                            if (isTestingCloudinary) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.CloudUpload, contentDescription = "Testar Cloudinary", tint = MaterialTheme.colorScheme.primary)
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Dashboard, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }

            val canAccessFinanceHome = currentUser.role in listOf("ADMIN", "Síndico", "Conselheiro Fiscal")
            if (canAccessFinanceHome) {
                val pendingTransactions by dao.getPendingTransactionsFlow().collectAsState(initial = emptyList())
                val today = Date()
                val (overdue, dueSoon) = pendingTransactions.filter { it.type == "PAYABLE" }.partition { tx ->
                    try {
                        val parsed = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).parse(tx.dueDate)
                        parsed != null && parsed.before(today)
                    } catch (_: Exception) { false }
                }
                
                if (overdue.isNotEmpty() || dueSoon.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onNavigate(Screen.Accounts) },
                        colors = CardDefaults.cardColors(containerColor = if (overdue.isNotEmpty()) Color(0xFFFFEBEE) else Color(0xFFFFF3E0)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = if (overdue.isNotEmpty()) Color.Red else Color(0xFFF57C00), modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text("Atenção Financeira", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (overdue.isNotEmpty()) Color.Red else Color(0xFFF57C00))
                                if (overdue.isNotEmpty()) {
                                    Text("${overdue.size} conta(s) a pagar VENCIDA(S)!", style = MaterialTheme.typography.bodyMedium, color = Color.Red)
                                }
                                if (dueSoon.isNotEmpty()) {
                                    Text("${dueSoon.size} conta(s) a pagar pendentes.", style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                                }
                            }
                        }
                    }
                }
            }

            Text("Resumo de Ocorrências e Chamados", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryCard(
                    title = "Abertas",
                    count = openOccurrences.size,
                    color = Color(0xFF2196F3),
                    icon = Icons.Default.ChatBubbleOutline,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(Screen.OccurrencesListNav) }
                )
                SummaryCard(
                    title = "Finalizadas",
                    count = finishedOccurrences.size,
                    color = Color(0xFF4CAF50),
                    icon = Icons.Default.CheckCircle,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(Screen.OccurrencesListNav) }
                )
            }

            Text("Ações Rápidas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeQuickActionButton(
                    title = "Nova Ocorrência",
                    icon = Icons.Default.Add,
                    modifier = Modifier.weight(1f),
                    onClick = { showAddOccurrenceDialog = true }
                )
                HomeQuickActionButton(
                    title = "Lançar Horas",
                    icon = Icons.Default.AccessTime,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(Screen.Overtime) }
                )
                HomeQuickActionButton(
                    title = "Unidades",
                    icon = Icons.Default.Apartment,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(Screen.UnitsRegistry) }
                )
            }

            if (recentlyUpdatedOccurrences.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Mensagens recentes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                recentlyUpdatedOccurrences.forEach { occWithMsgs ->
                    val occIndex = allOccsSortedById.indexOfFirst { it.occurrence.id == occWithMsgs.occurrence.id }
                    val occNumber = if (occIndex >= 0) (occIndex + 1).toLong() else occWithMsgs.occurrence.id
                    RecentUpdatedOccurrenceCard(
                        occWithMsgs = occWithMsgs,
                        occNumber = occNumber,
                        currentUser = currentUser,
                        isDarkTheme = isDarkTheme,
                        users = users,
                        dao = dao,
                        context = context,
                        scope = scope,
                        onNavigate = onNavigate,
                        onNavigateToOccurrence = onNavigateToOccurrence,
                        onSendQuickReply = handleSendQuickReply
                    )
                }
            }

            Spacer(Modifier.height(70.dp))

            Spacer(Modifier.height(70.dp))
        }

        FloatingActionButton(
            onClick = { showAddOccurrenceDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Abrir Ocorrência")
                Text("Abrir Ocorrência", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showAddOccurrenceDialog) {
        RegisterOccurrenceDialog(
            currentUser = currentUser,
            dao = dao,
            initialDestination = null,
            onDismiss = { showAddOccurrenceDialog = false },
            onConfirm = { title, desc, apt, isUrgent, uris, dest ->
                scope.launch(Dispatchers.IO) {
                    val occId = System.currentTimeMillis()
                    com.example.condsuites.service.NotificationUtils.recordLocalAction(occId, "NEW_OCCURRENCE")
                    com.example.condsuites.service.NotificationUtils.recordLocalAction(occId, "EDIT")
                    val msgId = occId + 1
                    val newOcc = OccurrenceEntity(
                        id = occId,
                        title = title,
                        apartment = apt,
                        status = "ABERTA",
                        createdByUsername = currentUser.username,
                        date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()),
                        type = dest,
                        isUrgent = isUrgent,
                        syncStatus = SyncStatus.PENDING_UPDATE.name
                    )
                    dao.insertOccurrenceReplace(newOcc)
                    FirestoreSyncManager.syncOccurrence(newOcc)
                    if (isUrgent) {
                        com.example.condsuites.service.sync.UrgentOccurrenceScheduler.triggerImmediateCheck(context)
                    }
                    val notifTitle = if (isUrgent) "🚨 URGENTE: Nova Ocorrência - $title" else "Nova Ocorrência: $title"
                    sendFcmPushNotification(
                        context = context,
                        dao = dao,
                        title = notifTitle,
                        body = "Unidade $apt: $desc",
                        senderUsername = currentUser.username,
                        occurrenceId = occId
                    )
                    OccurrenceSyncScheduler.scheduleSync(context)

                    val firstMsg = OccurrenceMessageEntity(
                        id = msgId,
                        occurrenceId = occId,
                        senderUsername = currentUser.username,
                        text = desc,
                        date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()),
                        syncStatus = SyncStatus.PENDING_UPDATE.name
                    )
                    dao.insertOccurrenceMessageReplace(firstMsg)
                    FirestoreSyncManager.syncOccurrenceMessage(firstMsg)
                    OccurrenceSyncScheduler.scheduleSync(context)

                    for ((index, uri) in uris.withIndex()) {
                        val fileName = getFileName(context, uri)
                        val downloadUrl = suspendCancellableCoroutine<String?> { continuation ->
                            uploadImageToCloudinary(context, uri) { path ->
                                if (continuation.isActive) {
                                    continuation.resume(path)
                                }
                            }
                        }

                        if (downloadUrl != null) {
                            val attId = occId + 2 + index
                            val att = OccurrenceAttachmentEntity(
                                id = attId,
                                occurrenceId = occId,
                                messageId = msgId,
                                fileName = fileName,
                                filePath = downloadUrl,
                                syncStatus = SyncStatus.SYNCED.name
                            )
                            dao.insertAttachmentReplace(att)
                            FirestoreSyncManager.syncAttachment(att)
                            OccurrenceSyncScheduler.scheduleSync(context)
                        } else {
                            AppErrorHandler.showError("Falha no upload do anexo '$fileName' para o Cloudinary.")
                        }
                    }
                }
                showAddOccurrenceDialog = false
            }
        )
    }

    if (testResultDialog != null) {
        AlertDialog(
            onDismissRequest = { testResultDialog = null },
            title = { Text("Teste do Cloudinary") },
            text = { Text(testResultDialog!!) },
            confirmButton = {
                TextButton(onClick = { testResultDialog = null }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    try {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        val clip = android.content.ClipData.newPlainText("Resultado Teste Cloudinary", testResultDialog!!)
                        clipboard.setPrimaryClip(clip)
                        android.widget.Toast.makeText(context, "Copiado para a área de transferência!", android.widget.Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {}
                }) {
                    Text("Copiar Resultado")
                }
            }
        )
    }
}

@Composable
fun RecentUpdatedOccurrenceCard(
    occWithMsgs: OccurrenceWithMessagesSummary,
    occNumber: Long,
    currentUser: UserEntity,
    isDarkTheme: Boolean,
    users: List<UserEntity>,
    dao: AppDao,
    context: android.content.Context,
    scope: CoroutineScope,
    onNavigate: (Screen) -> Unit,
    onNavigateToOccurrence: (Long) -> Unit = {},
    onSendQuickReply: (occurrenceId: Long, text: String) -> Unit
) {
    val occ = occWithMsgs.occurrence
    val isCondo = occ.apartment == "CONDOMÍNIO"
    val messages = occWithMsgs.messages.sortedBy { it.message.id }
    val lastMessage = messages.lastOrNull()?.message
    val lastMsgDate = lastMessage?.date?.ifBlank { occ.date } ?: occ.date

    var showPopup by remember { mutableStateOf(false) }
    var showQuickReply by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    LaunchedEffect(showQuickReply) {
        if (showQuickReply) {
            focusRequester.requestFocus()
        }
    }

    val canSeeLastMsg = lastMessage?.let { msg ->
        when {
            msg.isSindicoOnly -> currentUser.role == "Síndico" || currentUser.role == "ADMIN" || msg.senderUsername == currentUser.username
            msg.isCouncilOnly -> currentUser.role == "Síndico" || currentUser.role == "Conselheiro Fiscal" || currentUser.role == "ADMIN" || msg.senderUsername == currentUser.username
            msg.isBudget -> currentUser.role == "Síndico" || currentUser.role == "Conselheiro Fiscal" || currentUser.role == "ADMIN" || currentUser.role == "Zelador" || msg.senderUsername == currentUser.username
            else -> true
        }
    } ?: true

    val displayLastMsgText = if (lastMessage == null) {
        "Nenhuma mensagem registrada."
    } else if (!canSeeLastMsg) {
        "Mensagem sigilosa"
    } else {
        val formattedMsg = formatMessagePreview(lastMessage.text)
        if (lastMessage.senderUsername.isNotBlank() && lastMessage.senderUsername != "SISTEMA") {
            "${lastMessage.senderUsername}: $formattedMsg"
        } else {
            formattedMsg
        }
    }

    val canReply = occ.status != "FINALIZADA" && occ.status != "ARQUIVADA" && currentUser.role != "Porteiro" && (currentUser.role != "Zelador" || occ.type == "GERAL")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { showPopup = true },
        border = if (occ.isUrgent) {
            if (isDarkTheme) BorderStroke(1.5.dp, Color(0xFFF59E0B)) else BorderStroke(1.5.dp, Color.Red)
        } else {
            if (isDarkTheme) BorderStroke(1.dp, Color(0xFF2C3545)) else BorderStroke(1.5.dp, Color(0xFF2196F3))
        },
        colors = CardDefaults.cardColors(
            containerColor = when {
                occ.isUrgent -> if (isDarkTheme) Color(0xFF261E12) else Color(0xFFFFF2F2)
                isCondo -> if (isDarkTheme) Color(0xFF1B202B) else Color(0xFFE8F4FD)
                else -> if (isDarkTheme) Color(0xFF1B202B) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Nº $occNumber",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (occ.isUrgent) {
                        Surface(
                            color = if (isDarkTheme) Color(0xFFF59E0B) else Color.Red,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                "URGENTE",
                                Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isDarkTheme) Color(0xFF111827) else Color.White
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (occ.isUrgent) Icons.Default.NotificationImportant else if (isCondo) Icons.Default.Apartment else Icons.Default.ChatBubbleOutline,
                    contentDescription = null,
                    tint = if (occ.isUrgent) {
                        if (isDarkTheme) Color(0xFFF59E0B) else Color.Red
                    } else {
                        if (isDarkTheme) Color(0xFF38BDF8) else Color(0xFF2196F3)
                    },
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = occ.title,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))

            if (displayLastMsgText.isNotBlank()) {
                Surface(
                    color = if (isDarkTheme) Color(0xFF141821) else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    border = if (isDarkTheme) BorderStroke(1.dp, Color(0xFF2A3346)) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Chat,
                                contentDescription = null,
                                tint = if (isDarkTheme) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp).padding(top = 2.dp)
                            )
                            ClickableUrlText(
                                text = displayLastMsgText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDarkTheme) Color(0xFFF1F5F9) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (lastMsgDate.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = lastMsgDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDarkTheme) Color(0xFF94A3B8) else Color.Gray,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }

            if (canReply) {
                Spacer(Modifier.height(6.dp))
                if (showQuickReply) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            placeholder = { Text("Resposta rápida...") },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            maxLines = 2,
                            shape = RoundedCornerShape(24.dp)
                        )
                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    onSendQuickReply(occ.id, replyText)
                                    replyText = ""
                                    showQuickReply = false
                                }
                            },
                            modifier = Modifier.size(40.dp),
                            enabled = replyText.isNotBlank()
                        ) {
                            Icon(
                                Icons.Default.Send,
                                contentDescription = "Enviar resposta",
                                tint = if (replyText.isNotBlank()) MaterialTheme.colorScheme.primary else Color.Gray
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showQuickReply = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Reply,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Resposta Rápida",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPopup) {
        OccurrencePopupDialog(
            occWithMsgsSummary = occWithMsgs,
            occNumber = occNumber,
            currentUser = currentUser,
            dao = dao,
            context = context,
            scope = scope,
            isDarkTheme = isDarkTheme,
            users = users,
            onDismiss = { showPopup = false },
            onNavigateToOccurrence = onNavigateToOccurrence
        )
    }
}

@Composable
fun HomeQuickActionButton(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
    }
}
