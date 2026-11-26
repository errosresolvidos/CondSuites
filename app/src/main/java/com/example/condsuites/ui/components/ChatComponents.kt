package com.example.condsuites.ui.components

import com.example.condsuites.data.model.OccurrenceMessageReadEntity

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.condsuites.utils.AppErrorHandler
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import android.widget.VideoView
import kotlinx.coroutines.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.condsuites.data.model.AttachmentWithVotes
import com.example.condsuites.data.model.UserEntity
import com.example.condsuites.utils.CurrencyVisualTransformation
import com.example.condsuites.utils.downloadFile
import com.example.condsuites.utils.formatCurrency
import com.example.condsuites.utils.getFileName
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.example.condsuites.utils.executeCloudinaryDownloadToBytes
import com.example.condsuites.utils.isAudioFile
import com.example.condsuites.utils.isImageFile
import com.example.condsuites.utils.isPdfFile
import com.example.condsuites.utils.isVideoFile
import com.example.condsuites.utils.openFile
import com.example.condsuites.utils.openVideoFile
import com.example.condsuites.utils.sanitizeLocalPath
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone



fun getImageModel(filePath: String): Any {
    val cleanPath = if (filePath.contains("/raw/upload/")) {
        filePath.replace("/raw/upload/", "/image/upload/")
    } else filePath

    return when {
        cleanPath.startsWith("data:") -> {
            try {
                val pure = if (cleanPath.contains(",")) cleanPath.substringAfter(",") else cleanPath
                val bytes = android.util.Base64.decode(pure, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: cleanPath
            } catch (e: Exception) {
                cleanPath
            }
        }
        cleanPath.startsWith("http://") || cleanPath.startsWith("https://") -> cleanPath
        cleanPath.startsWith("content://") -> Uri.parse(cleanPath)
        else -> {
            val file = File(sanitizeLocalPath(cleanPath))
            if (file.exists()) file else Uri.parse(cleanPath)
        }
    }
}

@Composable
fun StorageSourceBadge(
    filePath: String,
    modifier: Modifier = Modifier
) {
    val isLocal = filePath.startsWith("/") || filePath.startsWith("file://") || filePath.startsWith("content://") || !filePath.startsWith("http")
    if (isLocal) return

    val isCloudinary = filePath.contains("cloudinary.com", ignoreCase = true)
    val isFirebase = filePath.contains("firebasestorage", ignoreCase = true) || filePath.contains("firebase", ignoreCase = true)

    val sourceName = when {
        isFirebase -> "Firebase"
        isCloudinary -> "Cloudinary (Legado)"
        else -> "Servidor"
    }

    val badgeBg = Color(0xFF3448C5)
    val icon = Icons.Default.CloudUpload

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = badgeBg.copy(alpha = 0.15f),
        border = BorderStroke(0.5.dp, badgeBg.copy(alpha = 0.5f)),
        modifier = modifier.padding(vertical = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = sourceName,
                tint = badgeBg,
                modifier = Modifier.size(11.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = sourceName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = badgeBg
            )
        }
    }
}

@Composable
fun VideoThumbnailImage(
    filePath: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var bitmap by remember(filePath) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(filePath) { mutableStateOf(true) }

    val isCloudinaryVideo = filePath.contains("cloudinary.com") && (filePath.contains("/video/") || isVideoFile("", filePath))
    val posterUrl = if (isCloudinaryVideo) {
        filePath.replace(Regex("/(image|auto)/upload/"), "/video/upload/")
            .replace(Regex("\\.(mp4|mov|mkv|webm|avi|3gp|flv|wmv|m4v)($|\\?)", RegexOption.IGNORE_CASE), ".jpg$2")
    } else null

    LaunchedEffect(filePath) {
        if (bitmap == null && posterUrl == null) {
            withContext(Dispatchers.IO) {
                var retriever: MediaMetadataRetriever? = null
                try {
                    retriever = MediaMetadataRetriever()
                    when {
                        filePath.startsWith("data:") -> {
                            val pure = if (filePath.contains(",")) filePath.substringAfter(",") else filePath
                            val bytes = android.util.Base64.decode(pure, android.util.Base64.DEFAULT)
                            val tempFile = File(context.cacheDir, "video_thumb_${filePath.hashCode()}.mp4")
                            tempFile.writeBytes(bytes)
                            retriever.setDataSource(tempFile.absolutePath)
                        }
                        filePath.startsWith("http://") || filePath.startsWith("https://") -> {
                            retriever.setDataSource(filePath, HashMap<String, String>())
                        }
                        filePath.startsWith("content://") -> {
                            try {
                                retriever.setDataSource(context, Uri.parse(filePath))
                            } catch (_: Exception) {
                                val pfd = context.contentResolver.openFileDescriptor(Uri.parse(filePath), "r")
                                if (pfd != null) {
                                    retriever.setDataSource(pfd.fileDescriptor)
                                    pfd.close()
                                }
                            }
                        }
                        else -> {
                            val cleanPath = sanitizeLocalPath(filePath)
                            val file = File(cleanPath)
                            if (file.exists()) {
                                retriever.setDataSource(file.absolutePath)
                            } else {
                                retriever.setDataSource(filePath)
                            }
                        }
                    }
                    val frame = try {
                        retriever.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } catch (_: Exception) { null }
                    ?: try {
                        retriever.frameAtTime
                    } catch (_: Exception) { null }
                    ?: try {
                        retriever.getFrameAtTime(0)
                    } catch (_: Exception) { null }

                    bitmap = frame
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    try { retriever?.release() } catch (_: Exception) {}
                    isLoading = false
                }
            }
        } else {
            isLoading = false
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (posterUrl != null) {
            AsyncImage(
                model = posterUrl,
                contentDescription = "Miniatura do vídeo",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Miniatura do vídeo",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.DarkGray),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = "Vídeo",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.55f),
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.9f)),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Reproduzir vídeo",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
fun FullScreenVideoDialog(
    videoPath: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                videoViewRef?.stopPlayback()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    Dialog(
        onDismissRequest = {
            try { videoViewRef?.stopPlayback() } catch (_: Exception) {}
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (!hasError) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            videoViewRef = this
                            try {
                                if (videoPath.startsWith("data:")) {
                                    val pure = if (videoPath.contains(",")) videoPath.substringAfter(",") else videoPath
                                    val bytes = android.util.Base64.decode(pure, android.util.Base64.DEFAULT)
                                    val tempFile = File(context.cacheDir, "video_full_${videoPath.hashCode()}.mp4")
                                    tempFile.writeBytes(bytes)
                                    setVideoPath(tempFile.absolutePath)
                                } else if (videoPath.startsWith("http://") || videoPath.startsWith("https://") || videoPath.startsWith("content://")) {
                                    setVideoURI(videoPath.toUri())
                                } else {
                                    val file = File(videoPath)
                                    if (file.exists()) {
                                        setVideoPath(file.absolutePath)
                                    } else {
                                        setVideoURI(videoPath.toUri())
                                    }
                                }
                                setOnPreparedListener { mp ->
                                    isPrepared = true
                                    mp.isLooping = true
                                    start()
                                    isPlaying = true
                                }
                                setOnErrorListener { _, _, _ ->
                                    hasError = true
                                    openVideoFile(ctx, videoPath)
                                    onDismiss()
                                    true
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                                hasError = true
                                openVideoFile(ctx, videoPath)
                                onDismiss()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            videoViewRef?.let { vv ->
                                try {
                                    if (vv.isPlaying) {
                                        vv.pause()
                                        isPlaying = false
                                    } else {
                                        vv.start()
                                        isPlaying = true
                                    }
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        }
                )
            }

            if (!isPrepared && !hasError) {
                CircularProgressIndicator(color = Color.White)
            }

            if (isPrepared && !isPlaying && !hasError) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(64.dp)
                        .clickable {
                            videoViewRef?.let { vv ->
                                try {
                                    vv.start()
                                    isPlaying = true
                                } catch (_: Exception) {}
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Reproduzir",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    try { videoViewRef?.stopPlayback() } catch (_: Exception) {}
                    openVideoFile(context, videoPath)
                    onDismiss()
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Abrir em aplicativo externo",
                        tint = Color.White
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Vídeo ",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    StorageSourceBadge(filePath = videoPath)
                }

                IconButton(onClick = {
                    try { videoViewRef?.stopPlayback() } catch (_: Exception) {}
                    onDismiss()
                }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ProfessionalBudgetBadgeIcon(
    modifier: Modifier = Modifier,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    iconColor: Color = MaterialTheme.colorScheme.onPrimary,
    size: Dp = 36.dp
) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(10.dp),
        color = badgeColor,
        shadowElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                contentDescription = "Orçamento",
                tint = iconColor,
                modifier = Modifier.size(size * 0.58f)
            )
        }
    }
}

@Composable
fun ProfessionalBudgetActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                contentDescription = "Orçamento",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Orçamento",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Suppress("unused")
@Composable
fun BudgetOptionChoiceDialog(
    onDismiss: () -> Unit,
    onSelectSingle: () -> Unit,
    onSelectMultiple: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfessionalBudgetBadgeIcon(size = 32.dp)
                Spacer(Modifier.width(10.dp))
                Text("Escolha o tipo de Orçamento")
            }
        },
        text = {
            Text("Deseja enviar apenas um orçamento ou vários para aprovação do conselho?")
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onSelectSingle()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Apenas um")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSelectMultiple()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Vários")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Suppress("unused")
@Composable
fun BudgetReplyDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, List<Uri>) -> Unit
) {
    var note by remember { mutableStateOf("") }
    var isUploading by remember { mutableStateOf(false) }
    val selectedUris = remember { mutableStateListOf<Uri>() }
    val context = LocalContext.current

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        selectedUris.addAll(uris)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfessionalBudgetBadgeIcon(size = 32.dp)
                Spacer(Modifier.width(10.dp))
                Text("Enviar Orçamentos")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Esta mensagem e anexos serão visíveis apenas para o Síndico e o Conselho Fiscal.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                
                Text("Anexe os documentos dos orçamentos.", style = MaterialTheme.typography.bodySmall)
                
                OutlinedButton(
                    onClick = { fileLauncher.launch("*/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Anexar Orçamentos")
                }
                
                SelectedAttachmentsPreview(
                    selectedUris = selectedUris,
                    onRemoveUri = { uri -> selectedUris.remove(uri) },
                    isUploading = isUploading
                )

                if (isUploading) {
                    Spacer(Modifier.height(4.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Enviando arquivo(s)...",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Mensagem/Observações") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hasImageOrPdf = selectedUris.any {
                        val fName = getFileName(context, it)
                        isImageFile(fName, it.toString()) || isPdfFile(fName, it.toString())
                    }
                    if (hasImageOrPdf) {
                        isUploading = true
                    }
                    onConfirm(note, selectedUris.toList())
                },
                enabled = !isUploading
            ) {
                Text("Enviar ao Conselho")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}



data class BudgetDetails(
    val name: String,
    val total: Double,
    val installments: Int,
    val startDate: String,
    val duration: String
)

fun extractBudgetDetails(text: String, defaultName: String): BudgetDetails {
    var name = defaultName
    var total = 0.0
    var installments = 1
    var startDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
    var duration = ""
    try {
        text.lines().forEach { line ->
            when {
                line.contains("Orçamento:", ignoreCase = true) || line.contains("Prestador/Fornecedor:", ignoreCase = true) || line.contains("Fornecedor:", ignoreCase = true) -> {
                    val extracted = line.substringAfter(":").trim()
                    if (extracted.isNotBlank()) name = extracted
                }
                line.contains("Valor Total:", ignoreCase = true) -> {
                    val clean = line.replace("R$", "").replace(".", "").replace(",", ".").filter { it.isDigit() || it == '.' }
                    total = clean.toDoubleOrNull() ?: 0.0
                }
                line.contains("Parcelas:", ignoreCase = true) -> {
                    val countStr = line.substringBefore("x").filter { it.isDigit() }
                    installments = countStr.toIntOrNull() ?: 1
                }
                line.contains("Início:", ignoreCase = true) -> {
                    val extracted = line.substringAfter(":").trim()
                    if (extracted.isNotBlank()) startDate = extracted
                }
                line.contains("Duração:", ignoreCase = true) -> {
                    val extracted = line.substringAfter(":").trim()
                    if (extracted.isNotBlank()) duration = extracted
                }
            }
        }
    } catch (_: Exception) {}
    return BudgetDetails(name, total, installments, startDate, duration)
}

@Composable
fun DownloadProgressDialog(
    fileName: String,
    progress: Float,
    onDismiss: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Baixando arquivo...")
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (progress >= 1f) "Download concluído!" else "${(progress * 100).toInt()}% - Aguarde...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {}
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BudgetVotingCard(
    text: String,
    author: String,
    date: String,
    isFromMe: Boolean,
    currentUser: UserEntity,
    onToggleVote: (Long, String) -> Unit,
    onOpenImage: (String) -> Unit,
    modifier: Modifier = Modifier,
    role: String = "",
    isConfidential: Boolean = false,
    isSindicoOnly: Boolean = false,
    isRead: Boolean = false,
    isVotingClosed: Boolean = false,
    isEdited: Boolean = false,
    attachments: List<AttachmentWithVotes> = emptyList(),
    isSelected: Boolean = false,
    onLongClick: () -> Unit = {},
    onCloseVoting: (String?, Double?, Int?, Double?, String?, String?) -> Unit = { _, _, _, _, _, _ -> },
    onEditBudget: (() -> Unit)? = null,
    onOpenPdf: (String, String) -> Unit = { _, _ -> },
    userRoleMap: Map<String, String> = emptyMap(),
    reads: List<OccurrenceMessageReadEntity> = emptyList()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fullScreenVideoPath by remember { mutableStateOf<String?>(null) }
    var viewingPdf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var viewingDocument by remember { mutableStateOf<Pair<String, String>?>(null) }

    val totalVotes = attachments.sumOf { it.votes.size }
    val canVote = (currentUser.role == "Conselheiro Fiscal" || currentUser.role == "Síndico" || currentUser.role == "ADMIN") && !isVotingClosed

    val allVotes = attachments.flatMap { it.votes }
    val acceptVotes = allVotes.filter { it.voteType == "ACCEPT" }

    val councilAcceptVoters = acceptVotes.map { it.username }.distinct().filter { username ->
        val vRole = if (username.equals("admin", ignoreCase = true)) "ADMIN" else userRoleMap[username.lowercase()] ?: ""
        vRole == "Conselheiro Fiscal"
    }
    val councilAcceptCount = councilAcceptVoters.size
    val totalCouncil = userRoleMap.values.count { it == "Conselheiro Fiscal" }
    val canSindicoAuthorize = councilAcceptCount >= 2 || (totalCouncil in 1..councilAcceptCount)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .fillMaxWidth(0.92f)
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick
            )
    ) {
        Column {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            ProfessionalBudgetBadgeIcon(size = 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Aprovação de Orçamento",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                val senderText = if (role.isNotBlank() && author.uppercase() != "SISTEMA") {
                                    "${author.uppercase()} • $role"
                                } else {
                                    author.uppercase()
                                }
                                Text(
                                    text = "Enviado por $senderText • $date${if (isEdited) " (editada)" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onEditBudget != null) {
                                IconButton(onClick = { onEditBudget.invoke() }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Editar", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            if (isConfidential || isSindicoOnly) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = "Confidencial",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            if (isFromMe) {
                                var showReadersDialog by remember { mutableStateOf(false) }
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = "Visualizadores de lida",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { showReadersDialog = true },
                                    tint = if (isRead) MaterialTheme.colorScheme.primary else Color.Gray
                                )
                                if (showReadersDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showReadersDialog = false },
                                        title = { Text("Visualizadores da Mensagem") },
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (reads.isEmpty()) {
                                                    Text("Ainda não visualizada por outros usuários.", style = MaterialTheme.typography.bodyMedium)
                                                } else {
                                                    reads.forEach { read ->
                                                        val timeStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(read.timestamp))
                                                        Text("• ${read.username} às $timeStr", style = MaterialTheme.typography.bodyMedium)
                                                    }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(onClick = { showReadersDialog = false }) {
                                                Text("Fechar")
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (text.isNotEmpty() && text != "Mensagem sigilosa") {
                        Spacer(Modifier.height(8.dp))
                        ClickableUrlText(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            linkColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (text == "Mensagem sigilosa") {
                    Text(
                        text = "Mensagem sigilosa",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = Color.Gray
                    )
                } else if (attachments.isEmpty()) {
                    Text(
                        text = "Nenhum orçamento anexado.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                } else {
                    if (attachments.size > 1) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Comparativo com ${attachments.size} documentos de orçamento",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    val maxAcceptVotes = attachments.maxOfOrNull { a -> a.votes.count { it.voteType == "ACCEPT" } } ?: 0
                    val isEntireCardRejected = text.contains("Rejeitado", ignoreCase = true)
                    val chosenName = extractBudgetDetails(text, "").name.lowercase().trim()

                    val chosenAttachmentId = if (isEntireCardRejected) {
                        null
                    } else if (attachments.size == 1) {
                        attachments.firstOrNull()?.attachment?.id
                    } else {
                        val match = attachments.firstOrNull { a ->
                            val cleanAtt = a.attachment.fileName.lowercase().trim()
                            cleanAtt.isNotBlank() && chosenName.isNotBlank() && (
                                cleanAtt == chosenName || 
                                cleanAtt.contains(chosenName) || 
                                chosenName.contains(cleanAtt.substringBeforeLast("."))
                            )
                        }
                        match?.attachment?.id ?: attachments.maxByOrNull { a -> a.votes.count { it.voteType == "ACCEPT" } }?.attachment?.id
                    }

                    attachments.forEachIndexed { index, attWithVotes ->
                        val att = attWithVotes.attachment
                        val votesCount = attWithVotes.votes.size
                        val acceptVotesCount = attWithVotes.votes.count { it.voteType == "ACCEPT" }
                        val voteFraction = if (totalVotes > 0) votesCount.toFloat() / totalVotes else 0f
                        val votePercent = (voteFraction * 100).toInt()
                        val hasUserAccepted = attWithVotes.votes.any { it.username == currentUser.username && it.voteType == "ACCEPT" }
                        val hasUserRejected = attWithVotes.votes.any { it.username == currentUser.username && it.voteType == "REJECT" }
                        val isLeading = acceptVotesCount > 0 && acceptVotesCount == maxAcceptVotes && attachments.size > 1
                        val isThisChosen = isVotingClosed && (att.id == chosenAttachmentId) && !isEntireCardRejected
                        val isImg = isImageFile(att.fileName, att.filePath)
                        val isPdf = isPdfFile(att.fileName, att.filePath)
                        val isVid = isVideoFile(att.fileName, att.filePath)
                        val ext = att.fileName.substringAfterLast('.', "").uppercase()

                        Surface(
                            color = when {
                                isThisChosen -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                isVotingClosed -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f)
                                hasUserAccepted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (hasUserAccepted || isLeading || isThisChosen) 1.5.dp else 0.5.dp,
                                color = when {
                                    isThisChosen -> MaterialTheme.colorScheme.primary
                                    isVotingClosed -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                                    hasUserAccepted -> MaterialTheme.colorScheme.primary
                                    isLeading -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.InsertDriveFile,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = if (attachments.size > 1) "OPÇÃO ${index + 1}" else "DOCUMENTO",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (isLeading && !isVotingClosed) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Default.Star,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(11.dp),
                                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                    Spacer(Modifier.width(3.dp))
                                                    Text(
                                                        text = "Mais Votado",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        fontSize = 10.sp
                                                    )
                                                }
                                            }
                                        }
                                        if (hasUserAccepted && !isVotingClosed) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primary,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "✓ Votado",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                if (att.filePath.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = when (ext) {
                                                "PDF" -> Color(0xFFFFF0F0)
                                                "XLS", "XLSX", "CSV" -> Color(0xFFF0FFF4)
                                                "DOC", "DOCX" -> Color(0xFFF0F7FF)
                                                else -> MaterialTheme.colorScheme.surface
                                            },
                                            border = BorderStroke(0.5.dp, Color.LightGray),
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clickable {
                                                    if (isImg) {
                                                        val imageAttachments = attachments.filter { isImageFile(it.attachment.fileName, it.attachment.filePath) }
                                                        val joinedPaths = imageAttachments.joinToString("|") { it.attachment.filePath }
                                                        onOpenImage(joinedPaths.ifEmpty { att.filePath })
                                                    }
                                                    else if (isPdf) onOpenPdf(att.filePath, att.fileName)
                                                    else if (isVid) fullScreenVideoPath = att.filePath
                                                    else openFile(context, att.filePath, att.fileName)
                                                }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (isImg) {
                                                    val imageModel = remember(att.filePath) {
                                                        getImageModel(att.filePath)
                                                    }
                                                    AsyncImage(
                                                        model = imageModel,
                                                        contentDescription = null,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else if (isPdf) {
                                                    PdfThumbnailImage(
                                                        filePath = att.filePath,
                                                        fileName = att.fileName,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else if (isVid) {
                                                    VideoThumbnailImage(
                                                        filePath = att.filePath,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    val docIcon = when (ext) {
                                                        "PDF" -> Icons.Default.PictureAsPdf
                                                        "XLS", "XLSX", "CSV" -> Icons.Default.TableChart
                                                        "DOC", "DOCX" -> Icons.Default.Description
                                                        else -> Icons.AutoMirrored.Filled.InsertDriveFile
                                                    }
                                                    val docColor = when (ext) {
                                                        "PDF" -> Color(0xFF0A0A0A)
                                                        "XLS", "XLSX", "CSV" -> Color(0xFF2E7D32)
                                                        "DOC", "DOCX" -> Color(0xFF1976D2)
                                                        else -> MaterialTheme.colorScheme.primary
                                                    }
                                                    Icon(
                                                        docIcon,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(26.dp),
                                                        tint = docColor
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(Modifier.width(10.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = att.fileName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            StorageSourceBadge(filePath = att.filePath)
                                        }

                                        IconButton(
                                            onClick = {
                                                scope.launch(Dispatchers.IO) {
                                                    val success = downloadFile(context, att.filePath, att.fileName)
                                                    withContext(Dispatchers.Main) {
                                                        Toast.makeText(context, if (success) "Download concluído!" else "Falha no download", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = "Download", modifier = Modifier.size(18.dp), tint = Color.Gray)
                                        }
                                    }
                                }

                                if (!isVotingClosed && canVote) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = { onToggleVote(att.id, "ACCEPT") },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (hasUserAccepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                                contentColor = if (hasUserAccepted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                                            ),
                                            modifier = Modifier.weight(1f).height(38.dp)
                                        ) {
                                            Icon(Icons.Default.Check, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Aceitar", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        }

                                        OutlinedButton(
                                            onClick = { onToggleVote(att.id, "REJECT") },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (hasUserRejected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (hasUserRejected) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
                                                contentColor = if (hasUserRejected) MaterialTheme.colorScheme.error else Color.Gray
                                            ),
                                            modifier = Modifier.weight(1f).height(38.dp)
                                        ) {
                                            Icon(Icons.Default.Close, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Rejeitar", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$acceptVotesCount voto(s) de aprovação",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "$votePercent%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Spacer(Modifier.height(4.dp))

                                LinearProgressIndicator(
                                    progress = { voteFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )

                                Spacer(Modifier.height(6.dp))

                                val accepts = attWithVotes.votes.filter { it.voteType == "ACCEPT" }
                                val rejects = attWithVotes.votes.filter { it.voteType == "REJECT" }

                                if (accepts.isNotEmpty() || rejects.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (accepts.isNotEmpty()) {
                                            val acceptedList = accepts.joinToString(", ") { it.username }
                                            Text(
                                                text = "Aceito por: $acceptedList",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (rejects.isNotEmpty()) {
                                            val rejectedList = rejects.joinToString(", ") { it.username }
                                            Text(
                                                text = "Rejeitado por: $rejectedList",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "Nenhum voto registrado para este documento",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.Gray,
                                        fontStyle = FontStyle.Italic
                                    )
                                }

                                if (isVotingClosed) {
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        color = if (isThisChosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                if (isThisChosen) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                                contentDescription = null,
                                                tint = if (isThisChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (isThisChosen) "Status: Orçamento Aprovado" else "Status: Rejeitado",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isThisChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                if (!isVotingClosed && (currentUser.role == "Síndico" || currentUser.role == "ADMIN" || currentUser.username.equals("admin", ignoreCase = true))) {
                    Spacer(Modifier.height(8.dp))
                    if (canSindicoAuthorize) {
                        Button(
                            onClick = {
                                val budgets = extractMultipleBudgets(text)
                                val sortedAttachments = attachments.sortedBy { it.attachment.id }
                                val maxAcceptVotes = sortedAttachments.maxOfOrNull { a -> a.votes.count { it.voteType == "ACCEPT" } } ?: 0
                                
                                val mostVotedAttachment = sortedAttachments.firstOrNull { a -> a.votes.count { it.voteType == "ACCEPT" } == maxAcceptVotes }
                                val mostVotedIndex = sortedAttachments.indexOf(mostVotedAttachment)
                                
                                val chosenBudget = if (mostVotedIndex in budgets.indices) budgets[mostVotedIndex] else budgets.firstOrNull()
                                
                                val name = chosenBudget?.name?.takeIf { it.isNotBlank() } 
                                    ?: mostVotedAttachment?.attachment?.fileName 
                                    ?: ""
                                val total = chosenBudget?.total ?: 0.0
                                val count = chosenBudget?.installments ?: 1
                                val instValue = if (count > 0) total / count else 0.0
                                val start = chosenBudget?.startDate?.takeIf { it.isNotBlank() } 
                                    ?: SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
                                val dur = chosenBudget?.duration ?: ""
                                
                                onCloseVoting(name, total, count, instValue, start, dur)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Autorizar Orçamento", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Aguardando aceite de pelo menos 2 conselheiros ($councilAcceptCount/2 conselheiros aceitaram)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }

                if (isVotingClosed) {
                    val isRejectedStatus = text.contains("Rejeitado", ignoreCase = true)
                    Surface(
                        color = if (isRejectedStatus) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                if (isRejectedStatus) Icons.Default.Cancel else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (isRejectedStatus) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isRejectedStatus) "❌ Status: Orçamento Rejeitado" else "✅ Status: Orçamento Aprovado",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isRejectedStatus) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (fullScreenVideoPath != null) {
        FullScreenVideoDialog(
            videoPath = fullScreenVideoPath!!,
            onDismiss = { fullScreenVideoPath = null }
        )
    }

    if (viewingPdf != null) {
        FullScreenPdfDialog(
            filePath = viewingPdf!!.first,
            fileName = viewingPdf!!.second,
            onDismiss = { viewingPdf = null }
        )
    }

    if (viewingDocument != null) {
        DocumentViewerDialog(
            filePath = viewingDocument!!.first,
            fileName = viewingDocument!!.second,
            onDismiss = { viewingDocument = null }
        )
    }
}

@Composable
fun ClickableUrlText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    linkColor: Color = Color(0xFF1E88E5)
) {
    val urlRegex = remember { Regex("""(?i)\b(?:https?://|www\.)[^\s<>"'\(\)]+""") }
    val matches = remember(text) { urlRegex.findAll(text).toList() }

    if (matches.isEmpty() || text == "Mensagem sigilosa") {
        Text(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            fontStyle = fontStyle,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = overflow
        )
    } else {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current

        val annotatedString = remember(text, color, linkColor) {
            buildAnnotatedString {
                var lastIndex = 0
                for (match in matches) {
                    val rawUrl = match.value
                    val matchStart = match.range.first
                    val matchEnd = match.range.last + 1

                    if (matchStart > lastIndex) {
                        append(text.substring(lastIndex, matchStart))
                    }

                    var cleanedUrl = rawUrl
                    var trailingPunctuation = ""
                    val punctuationSet = setOf('.', ',', ';', '!', '?', ')', ']', '}')
                    while (cleanedUrl.isNotEmpty() && cleanedUrl.last() in punctuationSet) {
                        trailingPunctuation = cleanedUrl.last() + trailingPunctuation
                        cleanedUrl = cleanedUrl.dropLast(1)
                    }

                    val fullUrl = if (!cleanedUrl.startsWith("http://", ignoreCase = true) && 
                                      !cleanedUrl.startsWith("https://", ignoreCase = true)) {
                        "https://$cleanedUrl"
                    } else {
                        cleanedUrl
                    }

                    if (cleanedUrl.isNotEmpty()) {
                        val linkStyle = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        
                        val linkAnnotation = LinkAnnotation.Url(
                            url = fullUrl,
                            styles = linkStyle,
                            linkInteractionListener = { annotation ->
                                val urlToOpen = (annotation as? LinkAnnotation.Url)?.url ?: fullUrl
                                try {
                                    uriHandler.openUri(urlToOpen)
                                } catch (e: Exception) {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlToOpen)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (e2: Exception) {
                                        e2.printStackTrace()
                                    }
                                }
                            }
                        )

                        val startPos = length
                        append(cleanedUrl)
                        val endPos = length
                        addLink(linkAnnotation, startPos, endPos)
                    }

                    if (trailingPunctuation.isNotEmpty()) {
                        append(trailingPunctuation)
                    }

                    lastIndex = matchEnd
                }

                if (lastIndex < text.length) {
                    append(text.substring(lastIndex))
                }
            }
        }

        Text(
            text = annotatedString,
            modifier = modifier,
            style = style,
            color = color,
            fontStyle = fontStyle,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = overflow
        )
    }
}

fun extractMediaUrls(text: String): List<String> {
    if (text.isBlank() || text == "Mensagem sigilosa") return emptyList()
    val regex = Regex("""(?i)(https?://[^\s<>"'\(\)]+|(?:content|file)://[^\s<>"'\(\)]+|data:(?:image|video)/[^\s<>"'\(\)]+)""")
    return regex.findAll(text).map { match ->
        var url = match.value
        val punctuationSet = setOf('.', ',', ';', '!', '?', ')', ']', '}')
        while (url.isNotEmpty() && url.last() in punctuationSet) {
            url = url.dropLast(1)
        }
        url
    }.filter { url ->
        url.contains("cloudinary.com", ignoreCase = true) ||
        url.contains("firebasestorage", ignoreCase = true) ||
        url.startsWith("data:", ignoreCase = true) ||
        url.startsWith("content://", ignoreCase = true) ||
        url.startsWith("file://", ignoreCase = true) ||
        isImageFile("", url) ||
        isVideoFile("", url) ||
        isPdfFile("", url)
    }.distinct().toList()
}

fun extractCloudinaryUrls(text: String): List<String> = extractMediaUrls(text)

@Composable
fun AudioPlayerCard(
    url: String,
    fileNameHint: String = "",
    isFromMe: Boolean,
    primaryTextColor: Color,
    cardBg: Color
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var durationMs by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var mediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var isError by remember { mutableStateOf(false) }

    val formattedCurrentTime = remember(currentPositionMs) {
        val totalSec = currentPositionMs / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        String.format(java.util.Locale.getDefault(), "%d:%02d", min, sec)
    }

    val formattedDuration = remember(durationMs) {
        val totalSec = durationMs / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        String.format(java.util.Locale.getDefault(), "%d:%02d", min, sec)
    }

    androidx.compose.runtime.DisposableEffect(url) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {}
            mediaPlayer = null
        }
    }

    androidx.compose.runtime.LaunchedEffect(isPlaying) {
        while (isPlaying) {
            mediaPlayer?.let { mp ->
                try {
                    if (mp.isPlaying) {
                        currentPositionMs = mp.currentPosition
                        durationMs = mp.duration
                    }
                } catch (_: Exception) {}
            }
            kotlinx.coroutines.delay(200)
        }
    }

    val togglePlayPause = {
        if (isError) {
            Toast.makeText(context, "Erro ao carregar áudio", Toast.LENGTH_SHORT).show()
        } else if (mediaPlayer == null) {
            try {
                val mp = android.media.MediaPlayer().apply {
                    setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    val cleanPath = sanitizeLocalPath(url)
                    val file = File(cleanPath)
                    if (file.exists()) {
                        setDataSource(file.absolutePath)
                    } else {
                        setDataSource(context, Uri.parse(url))
                    }
                    setOnPreparedListener { player ->
                        durationMs = player.duration
                        player.start()
                        isPlaying = true
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        currentPositionMs = 0
                    }
                    setOnErrorListener { _, _, _ ->
                        isError = true
                        isPlaying = false
                        Toast.makeText(context, "Falha ao reproduzir áudio", Toast.LENGTH_SHORT).show()
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
            } catch (e: Exception) {
                e.printStackTrace()
                isError = true
                Toast.makeText(context, "Erro ao abrir áudio", Toast.LENGTH_SHORT).show()
            }
        } else {
            mediaPlayer?.let { mp ->
                try {
                    if (mp.isPlaying) {
                        mp.pause()
                        isPlaying = false
                    } else {
                        mp.start()
                        isPlaying = true
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentGreen = Color(0xFF25D366)

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.5.dp, if (isDarkTheme) Color(0xFF374359) else Color.LightGray.copy(alpha = 0.5f)),
        modifier = Modifier
            .width(260.dp)
            .padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { togglePlayPause() },
                modifier = Modifier
                    .size(40.dp)
                    .background(if (isFromMe) Color(0xFF075E54) else accentGreen, CircleShape)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pausar Áudio" else "Reproduzir Áudio",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                val progress = if (durationMs > 0) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (isFromMe) Color(0xFF075E54) else accentGreen,
                    trackColor = primaryTextColor.copy(alpha = 0.2f)
                )

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPlaying || currentPositionMs > 0) formattedCurrentTime else (if (durationMs > 0) formattedDuration else "Áudio"),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = primaryTextColor.copy(alpha = 0.8f)
                    )
                    Text(
                        text = "Mensagem de voz",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontStyle = FontStyle.Italic,
                        color = primaryTextColor.copy(alpha = 0.6f)
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                tint = if (isFromMe) Color(0xFF075E54) else accentGreen,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun CloudinaryMediaCard(
    url: String,
    fileNameHint: String = "",
    isFromMe: Boolean,
    onOpenImage: (String) -> Unit,
    onOpenPdf: (String, String) -> Unit,
    onOpenVideo: (String) -> Unit,
    onOpenDocument: (String, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val fileName = remember(url, fileNameHint) {
        if (fileNameHint.isNotBlank()) fileNameHint
        else {
            val raw = url.substringAfterLast('/').substringBefore('?')
            try {
                java.net.URLDecoder.decode(raw, "UTF-8")
            } catch (_: Exception) {
                raw
            }
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardBg = if (isDarkTheme) {
        if (isFromMe) Color(0xFF1E3A29) else Color(0xFF262D3D)
    } else {
        if (isFromMe) Color(0xFFBBE5A3) else Color(0xFFE8E8E8)
    }
    val primaryTextColor = if (isDarkTheme) Color(0xFFE1E7EF) else if (isFromMe) Color(0xFF075E54) else MaterialTheme.colorScheme.onSurface

    val isAud = isAudioFile(fileName, url)
    if (isAud) {
        AudioPlayerCard(
            url = url,
            fileNameHint = fileName,
            isFromMe = isFromMe,
            primaryTextColor = primaryTextColor,
            cardBg = cardBg
        )
        return
    }

    val isImg = isImageFile(fileName, url)
    val isPdf = isPdfFile(fileName, url)
    val isVid = isVideoFile(fileName, url)
    val ext = fileName.substringAfterLast('.', "").uppercase()
    val cardBorder = if (isDarkTheme) Color(0xFF374359) else Color.LightGray.copy(alpha = 0.5f)

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, cardBorder),
        modifier = Modifier
            .width(260.dp)
            .padding(vertical = 2.dp)
            .clickable {
                if (isImg) onOpenImage(url)
                else if (isPdf) onOpenPdf(url, fileName)
                else if (isVid) onOpenVideo(url)
                else onOpenDocument(url, fileName)
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isImg) {
                val imageModel = remember(url) {
                    getImageModel(url)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(Color.Black.copy(alpha = 0.05f)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = fileName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            } else if (isVid) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    VideoThumbnailImage(
                        filePath = url,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Reproduzir vídeo",
                            modifier = Modifier.size(32.dp),
                            tint = Color.White
                        )
                    }
                }
            } else {
                // Document card (PDF, DOCX, XLSX, CSV, TXT, etc.)
                val (docBadgeBg, docBadgeIcon, docBadgeText) = when {
                    isPdf || ext == "PDF" -> Triple(Color(0xFFD32F2F), Icons.Default.PictureAsPdf, "PDF")
                    ext in listOf("XLS", "XLSX", "CSV") -> Triple(Color(0xFF2E7D32), Icons.Default.TableChart, ext)
                    ext in listOf("DOC", "DOCX") -> Triple(Color(0xFF1976D2), Icons.Default.Description, ext)
                    ext in listOf("ZIP", "RAR", "7Z") -> Triple(Color(0xFFF57C00), Icons.AutoMirrored.Filled.InsertDriveFile, ext)
                    else -> Triple(Color(0xFF075E54), Icons.AutoMirrored.Filled.InsertDriveFile, ext.ifEmpty { "DOC" })
                }

                Row(
                    modifier = Modifier
                        .padding(10.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = docBadgeBg,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = docBadgeIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = Color.White
                                )
                                Text(
                                    text = docBadgeText.take(4),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = primaryTextColor
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (isPdf) "Documento PDF" else "$ext • Documento",
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryTextColor.copy(alpha = 0.7f)
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    IconButton(
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val success = downloadFile(context, url, fileName)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        if (success) "Download concluído!" else "Falha no download",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Baixar",
                            modifier = Modifier.size(20.dp),
                            tint = primaryTextColor
                        )
                    }
                }
            }

            if (isImg || isVid) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val itemIcon = if (isImg) Icons.Default.Image else Icons.Default.Videocam
                    Icon(
                        imageVector = itemIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = primaryTextColor.copy(alpha = 0.8f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = primaryTextColor,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val success = downloadFile(context, url, fileName)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        if (success) "Download concluído!" else "Falha no download",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Baixar",
                            modifier = Modifier.size(18.dp),
                            tint = primaryTextColor
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatBubble(
    text: String,
    author: String,
    date: String,
    isFromMe: Boolean,
    currentUser: UserEntity,
    onToggleVote: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
    role: String = "",
    isConfidential: Boolean = false,
    isSindicoOnly: Boolean = false,
    isRead: Boolean = false,
    isVotingClosed: Boolean = false,
    isBudget: Boolean = false,
    isEdited: Boolean = false,
    attachments: List<AttachmentWithVotes> = emptyList(),
    isSelected: Boolean = false,
    onLongClick: () -> Unit = {},
    onCloseVoting: (String?, Double?, Int?, Double?, String?, String?) -> Unit = { _, _, _, _, _, _ -> },
    onEditBudget: (() -> Unit)? = null,
    userRoleMap: Map<String, String> = emptyMap(),
    reads: List<OccurrenceMessageReadEntity> = emptyList()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fullScreenImagePath by remember { mutableStateOf<String?>(null) }
    var fullScreenVideoPath by remember { mutableStateOf<String?>(null) }
    var viewingPdf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var viewingDocument by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showCloseVotingDialog by remember { mutableStateOf(false) }

    val alignment = if (isFromMe) Alignment.End else Alignment.Start

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = alignment) {
        if (isBudget) {
            BudgetVotingCard(
                text = text,
                author = author,
                date = date,
                isFromMe = isFromMe,
                currentUser = currentUser,
                role = role,
                isConfidential = isConfidential,
                isSindicoOnly = isSindicoOnly,
                isRead = isRead,
                isVotingClosed = isVotingClosed,
                isEdited = isEdited,
                attachments = attachments,
                isSelected = isSelected,
                onLongClick = onLongClick,
                onToggleVote = onToggleVote,
                onCloseVoting = onCloseVoting,
                onEditBudget = onEditBudget,
                onOpenImage = { fullScreenImagePath = it },
                onOpenPdf = { path, name -> viewingPdf = Pair(path, name) },
                userRoleMap = userRoleMap,
                reads = reads
            )
        } else {
            val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val bubbleColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else if (isDarkTheme) Color(0xFF141821) else if (isFromMe) Color(0xFFDCF8C6) else Color.White
            val shape = if (isFromMe) {
                RoundedCornerShape(12.dp, 12.dp, 0.dp, 12.dp)
            } else {
                RoundedCornerShape(12.dp, 12.dp, 12.dp, 0.dp)
            }

            Surface(
                color = bubbleColor,
                shape = shape,
                border = if (isDarkTheme) BorderStroke(1.dp, Color(0xFF2A3346)) else null,
                shadowElevation = 1.dp,
                modifier = Modifier.combinedClickable(
                    onClick = { },
                    onLongClick = onLongClick
                )
            ) {
                Column(Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val authorText = if (role.isNotBlank() && author.uppercase() != "SISTEMA") {
                            "${author.uppercase()} • $role"
                        } else {
                            author.uppercase()
                        }
                        Text(
                            authorText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isFromMe && !isDarkTheme) Color(0xFF075E54) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isConfidential || isSindicoOnly) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Default.Lock, 
                                contentDescription = "Confidencial", 
                                Modifier.size(12.dp),
                                tint = Color.Gray
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    
                    val mediaUrlsInText = remember(text) { extractMediaUrls(text) }
                    val attachmentPaths = remember(attachments) { attachments.map { it.attachment.filePath } }
                    val textMediaToRender = remember(mediaUrlsInText, attachmentPaths) {
                        mediaUrlsInText.filter { url -> !attachmentPaths.contains(url) }
                    }

                    val cleanText = remember(text, mediaUrlsInText) {
                        if (text == "Mensagem sigilosa" || mediaUrlsInText.isEmpty()) text
                        else {
                            var clean = text
                            mediaUrlsInText.forEach { url ->
                                clean = clean.replace(url, "")
                            }
                            clean.trim()
                        }
                    }

                    if (cleanText.isNotEmpty()) {
                        val linkColor = if (isDarkTheme) Color(0xFF64B5F6) else if (isFromMe) Color(0xFF0D47A1) else Color(0xFF1976D2)
                        ClickableUrlText(
                            text = cleanText, 
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = if (cleanText == "Mensagem sigilosa") FontStyle.Italic else FontStyle.Normal,
                            color = if (cleanText == "Mensagem sigilosa") Color.Gray else if (isDarkTheme) Color(0xFFF1F5F9) else Color.Black,
                            linkColor = linkColor
                        )
                    }

                    if (textMediaToRender.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            textMediaToRender.forEach { url ->
                                CloudinaryMediaCard(
                                    url = url,
                                    isFromMe = isFromMe,
                                    onOpenImage = { fullScreenImagePath = it },
                                    onOpenPdf = { path, name -> viewingPdf = Pair(path, name) },
                                    onOpenVideo = { path -> fullScreenVideoPath = path },
                                    onOpenDocument = { path, name -> viewingDocument = Pair(path, name) }
                                )
                            }
                        }
                    }

                    if (attachments.isNotEmpty() && text != "Mensagem sigilosa") {
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            attachments.forEach { attWithVotes ->
                                val att = attWithVotes.attachment
                                if (att.filePath.isNotBlank()) {
                                    CloudinaryMediaCard(
                                        url = att.filePath,
                                        fileNameHint = att.fileName,
                                        isFromMe = isFromMe,
                                        onOpenImage = {
                                            val imageAttachments = attachments.filter { isImageFile(it.attachment.fileName, it.attachment.filePath) }
                                            val joinedPaths = imageAttachments.joinToString("|") { it.attachment.filePath }
                                            fullScreenImagePath = joinedPaths.ifEmpty { att.filePath }
                                        },
                                        onOpenPdf = { path, name -> viewingPdf = Pair(path, name) },
                                        onOpenVideo = { path -> fullScreenVideoPath = path },
                                        onOpenDocument = { path, name -> viewingDocument = Pair(path, name) }
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.End)) {
                        if (isEdited) {
                            Text(
                                "(editada)",
                                style = MaterialTheme.typography.labelSmall,
                                fontStyle = FontStyle.Italic,
                                color = Color.Gray,
                                modifier = Modifier.padding(top = 2.dp, end = 4.dp)
                            )
                        }
                        Text(
                            date, 
                            style = MaterialTheme.typography.labelSmall, 
                            color = Color.Gray, 
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        if (isFromMe) {
                            Spacer(Modifier.width(4.dp))
                            var showReadersDialog by remember { mutableStateOf(false) }
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = "Visualizadores de lida",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { showReadersDialog = true },
                                tint = if (isRead) Color(0xFF34B7F1) else Color.Gray
                            )
                            if (showReadersDialog) {
                                AlertDialog(
                                    onDismissRequest = { showReadersDialog = false },
                                    title = { Text("Visualizadores da Mensagem") },
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (reads.isEmpty()) {
                                                Text("Ainda não visualizada por outros usuários.", style = MaterialTheme.typography.bodyMedium)
                                            } else {
                                                reads.forEach { read ->
                                                    val timeStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(read.timestamp))
                                                    Text("• ${read.username} às $timeStr", style = MaterialTheme.typography.bodyMedium)
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = { showReadersDialog = false }) {
                                            Text("Fechar")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCloseVotingDialog) {
        CloseVotingDialog(
            attachments = attachments,
            isNameReadOnly = true,
            showDocumentPicker = false,
            onDismiss = { showCloseVotingDialog = false },
            onConfirm = { name, total, count, instValue, start, dur, _ ->
                onCloseVoting(name, total, count, instValue, start, dur)
                showCloseVotingDialog = false
            }
        )
    }

    if (fullScreenImagePath != null) {
        FullScreenImageDialog(
            filePath = fullScreenImagePath!!,
            onDismiss = { fullScreenImagePath = null }
        )
    }

    if (fullScreenVideoPath != null) {
        FullScreenVideoDialog(
            videoPath = fullScreenVideoPath!!,
            onDismiss = { fullScreenVideoPath = null }
        )
    }

    if (viewingPdf != null) {
        FullScreenPdfDialog(
            filePath = viewingPdf!!.first,
            fileName = viewingPdf!!.second,
            onDismiss = { viewingPdf = null }
        )
    }

    if (viewingDocument != null) {
        DocumentViewerDialog(
            filePath = viewingDocument!!.first,
            fileName = viewingDocument!!.second,
            onDismiss = { viewingDocument = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloseVotingDialog(
    attachments: List<AttachmentWithVotes> = emptyList(),
    initialText: String = "",
    isNameReadOnly: Boolean = false,
    showDocumentPicker: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (budgetName: String, totalValue: Double, installmentsCount: Int, installmentValue: Double, startDate: String, duration: String, attachedUri: Uri?) -> Unit = { _, _, _, _, _, _, _ -> }
) {
    val parsedDetails = remember(initialText) {
        if (initialText.isNotBlank()) extractBudgetDetails(initialText, "") else null
    }

    var budgetName by remember { 
        mutableStateOf(
            parsedDetails?.name?.takeIf { it.isNotBlank() }
                ?: attachments.maxByOrNull { it.votes.size }?.attachment?.fileName
                ?: ""
        ) 
    }
    var totalValueStr by remember { 
        mutableStateOf(
            if (parsedDetails != null && parsedDetails.total > 0) (parsedDetails.total * 100).toLong().toString() else ""
        ) 
    }
    var installmentsCountStr by remember { 
        mutableStateOf(parsedDetails?.installments?.toString() ?: "1") 
    }
    var startDate by remember { 
        mutableStateOf(
            parsedDetails?.startDate?.takeIf { it.isNotBlank() }
                ?: SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        ) 
    }
    var duration by remember { 
        mutableStateOf(parsedDetails?.duration ?: "") 
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val singleFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedUri = uri
        }
    }
    
    val totalValue = (totalValueStr.toDoubleOrNull() ?: 0.0) / 100
    val installmentsCount = installmentsCountStr.toIntOrNull() ?: 1
    val installmentValue = if (installmentsCount > 0) totalValue / installmentsCount else 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Definir Orçamento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = budgetName,
                    onValueChange = { if (!isNameReadOnly) budgetName = it },
                    label = { Text("Nome do Orçamento/Fornecedor") },
                    readOnly = isNameReadOnly,
                    enabled = !isNameReadOnly,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = totalValueStr,
                    onValueChange = { if (it.length <= 12) totalValueStr = it.filter { c -> c.isDigit() } },
                    label = { Text("Valor Total do Serviço") },
                    prefix = { Text("R$ ") },
                    visualTransformation = CurrencyVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = installmentsCountStr,
                    onValueChange = { installmentsCountStr = it.filter { c -> c.isDigit() } },
                    label = { Text("Quantidade de Parcelas") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = formatCurrency(installmentValue),
                    onValueChange = {},
                    label = { Text("Valor da Parcela (Calculado)") },
                    readOnly = true,
                    prefix = { Text("R$ ") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = startDate,
                    onValueChange = {},
                    label = { Text("Data de Início") },
                    readOnly = true,
                    trailingIcon = { IconButton({ showDatePicker = true }) { Icon(Icons.Default.CalendarToday, null) } },
                    modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }
                )

                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("Tempo de Execução (ex: 5 dias)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (showDocumentPicker) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Documento do Orçamento",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { singleFileLauncher.launch("*/*") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (selectedUri != null) "Alterar Documento" else "Adicionar Documento")
                        }
                        if (selectedUri != null) {
                            SelectedAttachmentsPreview(
                                selectedUris = listOf(selectedUri!!),
                                onRemoveUri = { selectedUri = null },
                                isUploading = isUploading
                            )
                        }
                        if (isUploading) {
                            Spacer(Modifier.height(4.dp))
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Enviando documento...",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(2.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(4.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedUri != null) {
                        val fName = getFileName(context, selectedUri!!)
                        if (isImageFile(fName, selectedUri.toString()) || isPdfFile(fName, selectedUri.toString())) {
                            isUploading = true
                        }
                    }
                    onConfirm(budgetName, totalValue, installmentsCount, installmentValue, startDate, duration, selectedUri)
                },
                enabled = !isUploading && totalValue > 0 && budgetName.isNotBlank()
            ) {
                Text("Confirmar e Encerrar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        startDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { 
                            timeZone = TimeZone.getTimeZone("UTC") 
                        }.format(Date(it))
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenImageDialog(filePath: String, onDismiss: () -> Unit) {
    var downloadingState by remember { mutableStateOf<Pair<String, Float>?>(null) }
    val pageUrls = if (filePath.contains("|")) {
        filePath.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    } else {
        listOf(filePath)
    }

    if (downloadingState != null) {
        DownloadProgressDialog(
            fileName = downloadingState!!.first,
            progress = downloadingState!!.second
        )
    }

    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pageUrls.size })
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val url = pageUrls[pageIndex]
                val imageModel = remember(url) {
                    getImageModel(url)
                }

                var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
                var offset by remember(pageIndex) { mutableStateOf(Offset.Zero) }
                val minScale = 1f
                val maxScale = 5f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(minScale, maxScale)
                                if (scale <= 1f) {
                                    offset = Offset.Zero
                                } else {
                                    val maxOffsetX = (size.width * (scale - 1)) / 2
                                    val maxOffsetY = (size.height * (scale - 1)) / 2
                                    offset = Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                        y = (offset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                    )
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { _ ->
                                    if (scale > 1f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                },
                                onTap = {
                                    if (scale == 1f) {
                                        onDismiss()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = "Página ${pageIndex + 1} de ${pageUrls.size}",
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            ),
                        contentScale = ContentScale.Fit
                    )
                }
            }

            if (pageUrls.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(16.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Página ${pagerState.currentPage + 1} de ${pageUrls.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            val currentUrl = pageUrls[pagerState.currentPage]
                            val pageFileName = "documento_p${pagerState.currentPage + 1}.jpg"
                            downloadingState = Pair(pageFileName, 0.05f)
                            CoroutineScope(Dispatchers.IO).launch {
                                val success = downloadFile(context, currentUrl, pageFileName) { pct ->
                                    downloadingState = Pair(pageFileName, pct)
                                }
                                withContext(Dispatchers.Main) {
                                    downloadingState = null
                                    Toast.makeText(context, if (success) "Página baixada para Downloads/CondSuites" else "Erro ao baixar", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Baixar página atual", tint = Color.White)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Fechar", tint = Color.White)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StorageSourceBadge(filePath = filePath)
                }
                
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(Icons.Default.Close, null, tint = Color.White)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DocumentViewerDialog(filePath: String, fileName: String, onDismiss: () -> Unit) {
    var downloadingState by remember { mutableStateOf<Pair<String, Float>?>(null) }
    val context = LocalContext.current

    if (downloadingState != null) {
        DownloadProgressDialog(
            fileName = downloadingState!!.first,
            progress = downloadingState!!.second
        )
    }
    val extension = fileName.substringAfterLast('.', "").lowercase()
    val viewerUrl = if (filePath.startsWith("http://") || filePath.startsWith("https://")) {
        if (extension in listOf("doc", "docx", "xls", "xlsx", "ppt", "pptx")) {
            "https://docs.google.com/gview?embedded=true&url=" + Uri.encode(filePath)
        } else {
            filePath
        }
    } else {
        filePath
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Description, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row {
                        IconButton(onClick = {
                            downloadingState = Pair(fileName, 0.05f)
                            CoroutineScope(Dispatchers.IO).launch {
                                val success = downloadFile(context, filePath, fileName) { pct ->
                                    downloadingState = Pair(fileName, pct)
                                }
                                withContext(Dispatchers.Main) {
                                    downloadingState = null
                                    Toast.makeText(context, if (success) "Baixado para Downloads/CondSuites" else "Erro ao baixar", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Baixar")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Fechar")
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                webViewClient = WebViewClient()
                                loadUrl(viewerUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
fun PdfThumbnailImage(
    filePath: String,
    modifier: Modifier = Modifier,
    fileName: String = "",
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var firstPageBitmap by remember(filePath) { mutableStateOf<Bitmap?>(null) }
    var pageCount by remember(filePath) { mutableIntStateOf(0) }
    var isLoading by remember(filePath) { mutableStateOf(true) }
    var pdfLoadError by remember(filePath) { mutableStateOf<String?>(null) }

    LaunchedEffect(filePath) {
        if (firstPageBitmap == null) {
            withContext(Dispatchers.IO) {
            try {
                val pfd: ParcelFileDescriptor? = when {
                    filePath.startsWith("data:") -> {
                        try {
                            val pure = if (filePath.contains(",")) filePath.substringAfter(",") else filePath
                            val bytes = android.util.Base64.decode(pure, android.util.Base64.DEFAULT)
                            val tempFile = File(context.cacheDir, "pdf_thumb_${filePath.hashCode()}.pdf")
                            tempFile.writeBytes(bytes)
                            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        } catch (e: Exception) {
                            e.printStackTrace()
                            pdfLoadError = e.localizedMessage
                            null
                        }
                    }
                    filePath.startsWith("http://") || filePath.startsWith("https://") -> {
                        val okHttpClient = OkHttpClient.Builder()
                            .followRedirects(true)
                            .connectTimeout(15, TimeUnit.SECONDS)
                            .readTimeout(15, TimeUnit.SECONDS)
                            .build()
                        val bytes = executeCloudinaryDownloadToBytes(okHttpClient, filePath)
                        if (bytes != null && bytes.isNotEmpty()) {
                            val tempFile = File(context.cacheDir, "pdf_thumb_${filePath.hashCode()}.pdf")
                            tempFile.writeBytes(bytes)
                            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        } else {
                            pdfLoadError = "Falha ao baixar bytes da URL (HTTP 403/404/Erro de Rede)"
                            null
                        }
                    }
                    filePath.startsWith("content://") -> {
                        try {
                            context.contentResolver.openFileDescriptor(Uri.parse(filePath), "r")
                        } catch (_: Exception) {
                            try { context.contentResolver.openFileDescriptor(filePath.toUri(), "r") } catch (_: Exception) { null }
                        }
                    }
                    else -> {
                        val cleanPath = sanitizeLocalPath(filePath)
                        val file = File(cleanPath)
                        if (file.exists()) ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) else {
                            pdfLoadError = "Arquivo local não encontrado: $cleanPath"
                            null
                        }
                    }
                }

                if (pfd != null) {
                    val pdfRenderer = android.graphics.pdf.PdfRenderer(pfd)
                    pageCount = pdfRenderer.pageCount
                    if (pageCount > 0) {
                        val page = pdfRenderer.openPage(0)
                        val width = page.width * 2
                        val height = page.height * 2
                        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        firstPageBitmap = bitmap
                    }
                    pdfRenderer.close()
                    pfd.close()
                } else if (pdfLoadError == null) {
                    pdfLoadError = "Não foi possível abrir o descritor de arquivo PDF (PFD null)"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                pdfLoadError = e.localizedMessage ?: e.javaClass.simpleName
            } finally {
                isLoading = false
            }
        }
      }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (firstPageBitmap != null) {
            Image(
                bitmap = firstPageBitmap!!.asImageBitmap(),
                contentDescription = "Miniatura do PDF",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
            Surface(
                color = Color(0xCC000000),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (pageCount > 1) "PDF ($pageCount pág.)" else "PDF",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFF0F0))
                    .clickable {
                        val detail = pdfLoadError ?: "Erro desconhecido ao carregar PDF."
                        AppErrorHandler.showError("Erro ao carregar PDF (${fileName.ifBlank { "Documento" }}):\nURL/Caminho: $filePath\nDetalhes: $detail")
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(4.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color(0xFFD32F2F),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = Color(0xFFFF5252)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Erro PDF\nToque p/ ver erro",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFF5252),
                            fontSize = 9.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenPdfDialog(
    filePath: String,
    fileName: String = "Documento.pdf",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density

    var pdfBitmaps by remember(filePath) { mutableStateOf<List<Bitmap>?>(null) }
    var isLoading by remember(filePath) { mutableStateOf(true) }
    var errorMessage by remember(filePath) { mutableStateOf<String?>(null) }

    LaunchedEffect(filePath) {
        withContext(Dispatchers.IO) {
            try {
                val pfd: ParcelFileDescriptor? = when {
                    filePath.startsWith("data:") -> {
                        try {
                            val pure = if (filePath.contains(",")) filePath.substringAfter(",") else filePath
                            val bytes = android.util.Base64.decode(pure, android.util.Base64.DEFAULT)
                            val tempFile = File(context.cacheDir, "pdf_full_${filePath.hashCode()}.pdf")
                            tempFile.writeBytes(bytes)
                            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        } catch (e: Exception) {
                            e.printStackTrace()
                            null
                        }
                    }
                    filePath.startsWith("http://") || filePath.startsWith("https://") -> {
                        val okHttpClient = OkHttpClient.Builder()
                            .followRedirects(true)
                            .connectTimeout(30, TimeUnit.SECONDS)
                            .readTimeout(60, TimeUnit.SECONDS)
                            .build()
                        val bytes = executeCloudinaryDownloadToBytes(okHttpClient, filePath)
                        if (bytes != null && bytes.isNotEmpty()) {
                            val tempFile = File(context.cacheDir, "pdf_full_${filePath.hashCode()}.pdf")
                            tempFile.writeBytes(bytes)
                            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        } else null
                    }
                    filePath.startsWith("content://") -> {
                        try {
                            context.contentResolver.openFileDescriptor(Uri.parse(filePath), "r")
                        } catch (_: Exception) {
                            try { context.contentResolver.openFileDescriptor(filePath.toUri(), "r") } catch (_: Exception) { null }
                        }
                    }
                    else -> {
                        val cleanPath = sanitizeLocalPath(filePath)
                        val file = File(cleanPath)
                        if (file.exists()) ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) else null
                    }
                }

                if (pfd != null) {
                    val pdfRenderer = android.graphics.pdf.PdfRenderer(pfd)
                    val count = pdfRenderer.pageCount
                    val bitmaps = mutableListOf<Bitmap>()
                    val scale = (density * 1.5f).coerceAtLeast(1.5f)

                    for (i in 0 until count) {
                        val page = pdfRenderer.openPage(i)
                        val width = (page.width * scale).toInt()
                        val height = (page.height * scale).toInt()
                        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        bitmaps.add(bitmap)
                    }
                    pdfRenderer.close()
                    pfd.close()

                    if (bitmaps.isNotEmpty()) {
                        pdfBitmaps = bitmaps
                    } else {
                        errorMessage = "O PDF não possui páginas."
                    }
                } else {
                    errorMessage = "Não foi possível carregar o arquivo PDF."
                }
            } catch (e: Exception) {
                e.printStackTrace()
                errorMessage = "Erro ao processar PDF: ${e.localizedMessage ?: "Erro desconhecido"}"
            } finally {
                isLoading = false
            }
        }
    }

    DisposableEffect(filePath) {
        onDispose {
            pdfBitmaps?.forEach { bitmap ->
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    val pageCount = pdfBitmaps?.size ?: 0
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pageCount })
    var downloadingState by remember { mutableStateOf<Pair<String, Float>?>(null) }

    if (downloadingState != null) {
        DownloadProgressDialog(
            fileName = downloadingState!!.first,
            progress = downloadingState!!.second
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Carregando páginas do PDF...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                    }
                }
                errorMessage != null || pdfBitmaps.isNullOrEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            errorMessage ?: "Erro ao abrir PDF.",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(20.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    scope.launch(Dispatchers.IO) {
                                        val db = com.example.condsuites.data.db.AppDatabase.getDatabase(context)
                                        val samuelUser = db.appDao().getUserByUsername("samuel")
                                        val rawPhone = samuelUser?.phone?.takeIf { it.isNotBlank() } ?: ""
                                        val cleanPhone = rawPhone.replace(Regex("[^0-9]"), "")
                                        val finalPhone = if (cleanPhone.length in 10..11 && !cleanPhone.startsWith("55")) "55$cleanPhone" else cleanPhone

                                        val err = errorMessage ?: "Não foi possível carregar o arquivo PDF."
                                        val formattedMsg = "Olá Samuel, ocorreu um erro ao carregar/visualizar o PDF '$fileName' no CondSuites:\n\nCaminho/URL: $filePath\n\nErro: $err"
                                        val url = if (finalPhone.isNotBlank()) {
                                            "https://api.whatsapp.com/send?phone=$finalPhone&text=${Uri.encode(formattedMsg)}"
                                        } else {
                                            "https://api.whatsapp.com/send?text=${Uri.encode(formattedMsg)}"
                                        }

                                        withContext(Dispatchers.Main) {
                                            try {
                                                val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "Não foi possível abrir o WhatsApp.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Enviar Erro p/ Samuel (WhatsApp)", color = Color.White, fontWeight = FontWeight.Bold)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { openFile(context, filePath, fileName) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Text("Abrir em App Externo")
                                }
                                OutlinedButton(
                                    onClick = onDismiss,
                                    border = BorderStroke(1.dp, Color.White)
                                ) {
                                    Text("Fechar", color = Color.White)
                                }
                            }
                        }
                    }
                }
                else -> {
                    val bitmaps = pdfBitmaps!!
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIndex ->
                        var scale by remember { mutableFloatStateOf(1f) }
                        var offset by remember { mutableStateOf(Offset.Zero) }
                        val minScale = 1f
                        val maxScale = 5f

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        scale = (scale * zoom).coerceIn(minScale, maxScale)
                                        if (scale <= 1f) {
                                            offset = Offset.Zero
                                        } else {
                                            val maxOffsetX = (size.width * (scale - 1)) / 2
                                            val maxOffsetY = (size.height * (scale - 1)) / 2
                                            offset = Offset(
                                                x = (offset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                                y = (offset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                            )
                                        }
                                    }
                                }
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onDoubleTap = { _ ->
                                            if (scale > 1f) {
                                                scale = 1f
                                                offset = Offset.Zero
                                            } else {
                                                scale = 2.5f
                                            }
                                        },
                                        onTap = {
                                            if (scale == 1f) {
                                                onDismiss()
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bitmaps[pageIndex].asImageBitmap(),
                                contentDescription = "Página ${pageIndex + 1} de $pageCount",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = scale,
                                        scaleY = scale,
                                        translationX = offset.x,
                                        translationY = offset.y
                                    ),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    // Top Bar Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.75f))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fileName.ifBlank { "Documento PDF" },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Página ${pagerState.currentPage + 1} de $pageCount",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.LightGray
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (pageCount > 1) {
                                IconButton(
                                    onClick = {
                                        if (pagerState.currentPage > 0) {
                                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                        }
                                    },
                                    enabled = pagerState.currentPage > 0
                                ) {
                                    Icon(
                                        Icons.Default.ChevronLeft,
                                        contentDescription = "Página Anterior",
                                        tint = if (pagerState.currentPage > 0) Color.White else Color.Gray
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (pagerState.currentPage < pageCount - 1) {
                                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                        }
                                    },
                                    enabled = pagerState.currentPage < pageCount - 1
                                ) {
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = "Próxima Página",
                                        tint = if (pagerState.currentPage < pageCount - 1) Color.White else Color.Gray
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    val targetName = fileName.ifBlank { "documento.pdf" }
                                    downloadingState = Pair(targetName, 0.05f)
                                    scope.launch(Dispatchers.IO) {
                                        val success = downloadFile(context, filePath, targetName) { pct ->
                                            downloadingState = Pair(targetName, pct)
                                        }
                                        withContext(Dispatchers.Main) {
                                            downloadingState = null
                                            Toast.makeText(context, if (success) "PDF baixado para Downloads/CondSuites" else "Erro ao baixar PDF", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Baixar PDF", tint = Color.White)
                            }

                            IconButton(onClick = { openFile(context, filePath, fileName) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Abrir externo", tint = Color.White)
                            }

                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Fechar", tint = Color.White)
                            }
                        }
                    }

                    // Bottom Navigation Bar for Multi-page PDFs
                    if (pageCount > 1) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(pageCount) { index ->
                                    val isSelected = index == pagerState.currentPage
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.DarkGray,
                                        border = BorderStroke(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) Color.White else Color.Gray
                                        ),
                                        modifier = Modifier
                                            .size(width = 40.dp, height = 52.dp)
                                            .clickable {
                                                scope.launch { pagerState.animateScrollToPage(index) }
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Image(
                                                bitmap = bitmaps[index].asImageBitmap(),
                                                contentDescription = "Miniatura Pág ${index + 1}",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(if (isSelected) Color.Transparent else Color.Black.copy(alpha = 0.3f))
                                            )
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .background(Color.Black.copy(alpha = 0.7f))
                                                    .fillMaxWidth(),
                                                textAlign = TextAlign.Center,
                                                fontSize = 9.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CameraPreviewCaptionDialog(
    photoUri: Uri,
    onDismiss: () -> Unit,
    onSend: (String, Uri) -> Unit
) {
    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    val imageBitmap = remember(photoUri) {
        try {
            val inputStream = context.contentResolver.openInputStream(photoUri)
            val bmp = android.graphics.BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            bmp?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .fillMaxHeight(0.85f)
            .padding(16.dp),
        title = { Text("Enviar Foto") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (imageBitmap != null) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Prévia da foto",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    placeholder = { Text("Adicionar legenda...") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    minLines = 1,
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSend(caption.trim(), photoUri)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Enviar Foto", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(24.dp)) {
                Text("Cancelar")
            }
        }
    )
}

fun extractMultipleBudgets(messageText: String): List<BudgetDetails> {
    if (!messageText.contains("--- Orçamento")) {
        // Fallback for older messages
        return listOf(extractBudgetDetails(messageText, ""))
    }
    
    val budgets = mutableListOf<BudgetDetails>()
    val parts = messageText.split("--- Orçamento").drop(1)
    
    parts.forEach { part ->
        val details = extractBudgetDetails(part, "")
        budgets.add(details)
    }
    return budgets
}

@Suppress("unused")
@Composable
fun AddLinkAttachmentDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar Mídia ou Documento por Link (URL)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Para evitar travamentos com vídeos grandes e contornar o limite do plano gratuito do Firebase, adicione o link público (YouTube, Google Drive, OneDrive, MP4, Imgur, etc.):", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do Arquivo/Vídeo (ex: Vídeo da Obra.mp4)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Link / URL Pública (https://...)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onAdd(name.trim(), url.trim())
                        onDismiss()
                    }
                }
            ) {
                Text("Adicionar Link")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun SelectedAttachmentsPreview(
    selectedUris: List<Uri>,
    onRemoveUri: (Uri) -> Unit,
    isUploading: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (selectedUris.isEmpty()) return
    
    val context = LocalContext.current
    var fullScreenImagePath by remember { mutableStateOf<String?>(null) }
    var viewingPdf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var fullScreenVideoPath by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = "Anexos selecionados (${selectedUris.size}) - Toque na miniatura para abrir:",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(items = selectedUris, key = { uri -> uri.toString() }) { uri ->
                val fileName = getFileName(context, uri)
                val isAud = isAudioFile(fileName, uri.toString())
                val isImg = isImageFile(fileName, uri.toString())
                val isPdf = isPdfFile(fileName, uri.toString())
                val isVid = isVideoFile(fileName, uri.toString())

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .width(105.dp)
                        .height(125.dp)
                        .clickable {
                            val uriStr = uri.toString()
                            if (isImg) {
                                val imageUris = selectedUris.filter { isImageFile(getFileName(context, it), it.toString()) }
                                val joined = imageUris.joinToString("|") { it.toString() }
                                fullScreenImagePath = joined.ifEmpty { uriStr }
                            } else if (isPdf) {
                                viewingPdf = Pair(uriStr, fileName)
                            } else if (isVid) {
                                fullScreenVideoPath = uriStr
                            } else {
                                openFile(context, uriStr, fileName)
                            }
                        }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(82.dp)
                                    .background(Color.Black.copy(alpha = 0.05f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isAud) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Mic,
                                            contentDescription = null,
                                            modifier = Modifier.size(32.dp),
                                            tint = Color(0xFF25D366)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color(0xFF25D366).copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "ÁUDIO",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF075E54),
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                } else if (isImg) {
                                    val imageModel = remember(uri) {
                                        getImageModel(uri.toString())
                                    }
                                    AsyncImage(
                                        model = imageModel,
                                        contentDescription = fileName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else if (isPdf) {
                                    PdfThumbnailImage(
                                        filePath = uri.toString(),
                                        fileName = fileName,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (isVid) {
                                    VideoThumbnailImage(
                                        filePath = uri.toString(),
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    val ext = fileName.substringAfterLast('.', "").uppercase()
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = when (ext) {
                                                "XLS", "XLSX", "CSV" -> Icons.Default.TableChart
                                                "DOC", "DOCX" -> Icons.Default.Description
                                                else -> Icons.AutoMirrored.Filled.InsertDriveFile
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(32.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = ext.ifEmpty { "DOC" },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }

                        IconButton(
                            onClick = { onRemoveUri(uri) },
                            enabled = !isUploading,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .size(22.dp)
                                .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remover",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (fullScreenImagePath != null) {
        FullScreenImageDialog(
            filePath = fullScreenImagePath!!,
            onDismiss = { fullScreenImagePath = null }
        )
    }

    if (viewingPdf != null) {
        FullScreenPdfDialog(
            filePath = viewingPdf!!.first,
            fileName = viewingPdf!!.second,
            onDismiss = { viewingPdf = null }
        )
    }

    if (fullScreenVideoPath != null) {
        FullScreenVideoDialog(
            videoPath = fullScreenVideoPath!!,
            onDismiss = { fullScreenVideoPath = null }
        )
    }
}
