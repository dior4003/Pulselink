package com.pulselink.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.pulselink.app.data.ChatMessage
import com.pulselink.app.data.MediaCache
import com.pulselink.app.data.UserProfile
import com.pulselink.app.ui.components.UserAvatar
import com.pulselink.app.ui.theme.ElectricIndigo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private fun formatMessageTime(iso: String): String {
    if (iso.isBlank()) return ""
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss"
    )
    for (p in patterns) {
        val parsed = runCatching {
            val sdf = SimpleDateFormat(p, Locale.US)
            if (p.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(iso)
        }.getOrNull()
        if (parsed != null) {
            return SimpleDateFormat("HH:mm", Locale.getDefault()).format(parsed)
        }
    }
    return Regex("(\\d{2}:\\d{2})").find(iso)?.value ?: ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    currentUserId: String,
    peer: UserProfile,
    messages: List<ChatMessage>,
    isPeerTyping: Boolean,
    resolveMediaUrl: (String?) -> String? = { it },
    onBack: () -> Unit,
    onOpenPeerProfile: () -> Unit = {},
    onSendMessage: (String) -> Unit,
    onSendMedia: (fileName: String, bytes: ByteArray, forcedType: String?) -> Unit = { _, _, _ -> },
    onTyping: (Boolean) -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var isRecording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableStateOf(0) }
    var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    var playingId by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    val mediaCache = remember(context) { MediaCache(context) }
    val uiScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                var name = "file_${System.currentTimeMillis()}"
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) {
                        name = cursor.getString(idx) ?: name
                    }
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    onSendMedia(name, bytes, null)
                }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSec = 0
            while (isRecording) {
                delay(1000)
                recordSec += 1
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecorder?.release() }
            runCatching { mediaPlayer?.release() }
        }
    }

    fun startRecording() {
        runCatching {
            val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(outFile.absolutePath)
            rec.prepare()
            rec.start()
            activeRecorder = rec
            recordFile = outFile
            isRecording = true
        }
    }

    fun stopRecording(send: Boolean) {
        val rec = activeRecorder
        val file = recordFile
        isRecording = false
        activeRecorder = null
        recordFile = null
        runCatching {
            rec?.stop()
            rec?.release()
        }
        if (send && file != null && file.exists()) {
            runCatching {
                val bytes = file.readBytes()
                if (bytes.isNotEmpty()) {
                    onSendMedia(file.name, bytes, "audio")
                }
            }
        }
        runCatching { file?.delete() }
    }

    fun togglePlayAudio(msg: ChatMessage) {
        val url = resolveMediaUrl(msg.mediaUrl) ?: return
        if (playingId == msg.id) {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
            playingId = null
            return
        }
        uiScope.launch {
            downloadingId = msg.id
            val localFile = runCatching { mediaCache.getOrDownload(url, msg.text) }.getOrNull()
            downloadingId = null
            if (localFile != null && localFile.exists()) {
                runCatching {
                    mediaPlayer?.release()
                    val mp = MediaPlayer().apply {
                        setDataSource(localFile.absolutePath)
                        setOnCompletionListener {
                            playingId = null
                            release()
                            mediaPlayer = null
                        }
                        prepare()
                        start()
                    }
                    mediaPlayer = mp
                    playingId = msg.id
                }
            }
        }
    }

    fun openCachedFile(msg: ChatMessage) {
        val url = resolveMediaUrl(msg.mediaUrl) ?: return
        uiScope.launch {
            downloadingId = msg.id
            val localFile = runCatching { mediaCache.getOrDownload(url, msg.text) }.getOrNull()
            downloadingId = null
            if (localFile != null && localFile.exists()) {
                runCatching {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        localFile
                    )
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, mediaCache.getMimeType(localFile))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenPeerProfile() }
                            .padding(vertical = 4.dp, horizontal = 4.dp)
                    ) {
                        UserAvatar(
                            name = peer.displayName,
                            hexColor = peer.avatarColor,
                            online = peer.online,
                            size = 38.dp,
                            avatarUrl = resolveMediaUrl(peer.avatarUrl)
                        )
                        Column {
                            Text(peer.displayName, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = when {
                                    isPeerTyping -> "yozmoqda..."
                                    peer.online -> "Onlayn"
                                    else -> "@${peer.username.ifBlank { "user" }}"
                                },
                                fontSize = 11.5.sp,
                                color = if (isPeerTyping) ElectricIndigo else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onStartAudioCall) {
                        Icon(Icons.Default.Call, contentDescription = "Audio qo‘ng‘iroq")
                    }
                    IconButton(onClick = onStartVideoCall) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video qo‘ng‘iroq", tint = ElectricIndigo)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isOut = msg.senderId == currentUserId
                    val timeLabel = remember(msg.createdAt) { formatMessageTime(msg.createdAt) }
                    val resolvedUrl = resolveMediaUrl(msg.mediaUrl)
                    val bubbleShape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isOut) 16.dp else 4.dp,
                        bottomEnd = if (isOut) 4.dp else 16.dp
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isOut) Alignment.End else Alignment.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 64.dp, max = 280.dp)
                                .background(
                                    brush = if (isOut) {
                                        Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF6366F1)))
                                    } else {
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        )
                                    },
                                    shape = bubbleShape
                                )
                                .padding(
                                    horizontal = if (msg.type == "image") 6.dp else 12.dp,
                                    vertical = if (msg.type == "image") 6.dp else 8.dp
                                )
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                when (msg.type) {
                                    "image" -> {
                                        InlineImagePreview(
                                            url = resolvedUrl,
                                            fileName = msg.text.ifBlank { "image_${msg.id}.jpg" },
                                            mediaCache = mediaCache,
                                            onClick = { openCachedFile(msg) }
                                        )
                                        if (msg.text.isNotBlank() && !msg.text.endsWith(".png", true) && !msg.text.endsWith(".jpg", true) && !msg.text.endsWith(".jpeg", true)) {
                                            Text(
                                                text = msg.text,
                                                color = if (isOut) Color.White else MaterialTheme.colorScheme.onSurface,
                                                fontSize = 13.5.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp)
                                            )
                                        }
                                    }
                                    "audio" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .clickable { togglePlayAudio(msg) }
                                                .padding(vertical = 2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isOut) Color.White.copy(alpha = 0.22f)
                                                        else ElectricIndigo.copy(alpha = 0.16f)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    if (playingId == msg.id) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                    contentDescription = "Ijro etish",
                                                    tint = if (isOut) Color.White else ElectricIndigo,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = when {
                                                        downloadingId == msg.id -> "Yuklanmoqda..."
                                                        playingId == msg.id -> "Ijro etilmoqda..."
                                                        else -> msg.text.ifBlank { "Ovozli xabar" }
                                                    },
                                                    color = if (isOut) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "Audio",
                                                    color = if (isOut) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                        }
                                    }
                                    "file" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .clickable { openCachedFile(msg) }
                                                .padding(vertical = 2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (isOut) Color.White.copy(alpha = 0.22f)
                                                        else ElectricIndigo.copy(alpha = 0.16f)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Description,
                                                    contentDescription = null,
                                                    tint = if (isOut) Color.White else ElectricIndigo,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.widthIn(max = 200.dp)) {
                                                Text(
                                                    text = if (downloadingId == msg.id) "Yuklanmoqda..." else msg.text.ifBlank { "Fayl" },
                                                    color = if (isOut) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Yuklab olish / Ochish",
                                                    color = if (isOut) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        Text(
                                            text = msg.text,
                                            color = if (isOut) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.5.sp
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = if (msg.type == "image") 4.dp else 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (timeLabel.isNotEmpty()) {
                                        Text(
                                            text = timeLabel,
                                            fontSize = 10.sp,
                                            color = if (isOut) Color.White.copy(alpha = 0.75f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isOut) {
                                        Text(
                                            text = if (msg.status == "read") "✓✓" else "✓",
                                            fontSize = 10.sp,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isRecording) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "● Ovoz yozilmoqda... ${recordSec}s",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { stopRecording(false) }) {
                            Text("Bekor")
                        }
                        Button(onClick = { stopRecording(true) }) {
                            Text("Yuborish")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = { filePicker.launch("*/*") }) {
                        Icon(Icons.Default.AttachFile, contentDescription = "Fayl yuborish")
                    }
                    IconButton(onClick = { startRecording() }) {
                        Icon(Icons.Default.Mic, contentDescription = "Ovozli xabar", tint = ElectricIndigo)
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            onTyping(it.isNotEmpty())
                        },
                        placeholder = { Text("Xabar yozing...") },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f),
                        maxLines = 4
                    )
                    FilledIconButton(
                        onClick = {
                            val trimmed = text.trim()
                            if (trimmed.isNotEmpty()) {
                                onSendMessage(trimmed)
                                text = ""
                                onTyping(false)
                            }
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Yuborish")
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineImagePreview(
    url: String?,
    fileName: String,
    mediaCache: MediaCache,
    onClick: () -> Unit
) {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        if (url.isNullOrBlank()) {
            failed = true
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val file = mediaCache.getOrDownload(url, fileName)
                BitmapFactory.decodeFile(file.absolutePath)
            }.getOrNull()
        }
        if (decoded != null) {
            bmp = decoded
        } else {
            failed = true
        }
    }

    val loaded = bmp
    Box(
        modifier = Modifier
            .widthIn(min = 160.dp, max = 250.dp)
            .heightIn(min = 110.dp, max = 240.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x22000000))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        when {
            loaded != null -> {
                Image(
                    bitmap = loaded.asImageBitmap(),
                    contentDescription = fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                )
            }
            failed -> {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, tint = Color.White)
                    Text(fileName, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            else -> {
                CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp, color = Color.White)
            }
        }
    }
}
