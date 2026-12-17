package com.pulselink.app.ui.screens

import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.pulselink.app.data.MediaCache
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulselink.app.data.ChatMessage
import com.pulselink.app.data.UserProfile
import com.pulselink.app.ui.components.UserAvatar
import com.pulselink.app.ui.theme.ElectricIndigo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    currentUserId: String,
    peer: UserProfile,
    messages: List<ChatMessage>,
    isPeerTyping: Boolean,
    resolveMediaUrl: (String?) -> String? = { it },
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onSendMedia: (fileName: String, bytes: ByteArray, forcedType: String?) -> Unit = { _, _, _ -> },
    onTyping: (Boolean) -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var showPeerProfile by remember { mutableStateOf(false) }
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
                            .clickable { showPeerProfile = true }
                            .padding(vertical = 4.dp, horizontal = 4.dp)
                    ) {
                        UserAvatar(peer.displayName, peer.avatarColor, peer.online, size = 38.dp)
                        Column {
                            Text(peer.displayName, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = when {
                                    isPeerTyping -> "yozmoqda..."
                                    peer.online -> "Onlayn"
                                    else -> "@${peer.username.ifBlank { "user" }}"
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isOut = msg.senderId == currentUserId
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isOut) Alignment.End else Alignment.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 280.dp)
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
                                    shape = RoundedCornerShape(
                                        topStart = 18.dp,
                                        topEnd = 18.dp,
                                        bottomStart = if (isOut) 18.dp else 4.dp,
                                        bottomEnd = if (isOut) 4.dp else 18.dp
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            when (msg.type) {
                                "audio" -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.clickable { togglePlayAudio(msg) }
                                    ) {
                                        Icon(
                                            if (playingId == msg.id) Icons.Default.Stop else Icons.Default.PlayArrow,
                                            contentDescription = "Ijro etish",
                                            tint = if (isOut) Color.White else ElectricIndigo
                                        )
                                        Text(
                                            text = when {
                                                downloadingId == msg.id -> "Yuklanmoqda..."
                                                playingId == msg.id -> "Ijro etilmoqda..."
                                                else -> msg.text.ifBlank { "Ovozli xabar" }
                                            },
                                            color = if (isOut) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                                "file", "image" -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.clickable {
                                            openCachedFile(msg)
                                        }
                                    ) {
                                        Icon(
                                            if (msg.type == "image") Icons.Default.Image else Icons.Default.AttachFile,
                                            contentDescription = null,
                                            tint = if (isOut) Color.White else ElectricIndigo
                                        )
                                        Text(
                                            text = if (downloadingId == msg.id) "Yuklanmoqda..." else msg.text.ifBlank { if (msg.type == "image") "Rasm" else "Fayl" },
                                            color = if (isOut) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp
                                        )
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
                        }
                        if (isOut) {
                            Text(
                                text = if (msg.status == "read") "✓✓" else "✓",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp, end = 4.dp)
                            )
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
                        .padding(8.dp),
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
                        shape = RoundedCornerShape(16.dp),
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
                        modifier = Modifier.size(46.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Yuborish")
                    }
                }
            }
        }
    }

    if (showPeerProfile) {
        AlertDialog(
            onDismissRequest = { showPeerProfile = false },
            confirmButton = {
                TextButton(onClick = { showPeerProfile = false }) { Text("Yopish") }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UserAvatar(peer.displayName, peer.avatarColor, peer.online, size = 54.dp)
                    Column {
                        Text(peer.displayName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "@${peer.username.ifBlank { "user" }} • ${if (peer.online) "Onlayn" else "Oflayn"}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bio:", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text(peer.bio.ifBlank { "Bio kiritilmagan" })
                    if (peer.phone.isNotBlank()) {
                        Text("Telefon: ${peer.phone}", fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            showPeerProfile = false
                            onStartAudioCall()
                        }) { Text("Audio") }
                        Button(onClick = {
                            showPeerProfile = false
                            onStartVideoCall()
                        }) { Text("Video") }
                    }
                }
            }
        )
    }
}
