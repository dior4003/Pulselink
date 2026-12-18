package com.pulselink.app.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulselink.app.data.CallRecord
import com.pulselink.app.data.ChatSummary
import com.pulselink.app.data.UserProfile
import com.pulselink.app.ui.components.UserAvatar

private val AVATAR_SWATCHES = listOf("#6366F1", "#06B6D4", "#8B5CF6", "#EC4899", "#F59E0B", "#3B82F6", "#F43F5E")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    currentUser: UserProfile,
    chats: List<ChatSummary>,
    users: List<UserProfile>,
    calls: List<CallRecord>,
    isConnected: Boolean,
    isDarkTheme: Boolean,
    isDevMode: Boolean,
    notifMessages: Boolean = true,
    notifCalls: Boolean = true,
    notifSound: Boolean = true,
    serverUrl: String,
    dbEngine: String,
    devLogs: List<String>,
    resolveMediaUrl: (String?) -> String? = { it },
    onToggleTheme: () -> Unit,
    onToggleDevMode: (Boolean) -> Unit,
    notifCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onUpdateNotifPrefs: (messages: Boolean, calls: Boolean, sound: Boolean) -> Unit = { _, _, _ -> },
    onOpenChat: (UserProfile) -> Unit,
    onUpdateProfile: (displayName: String, username: String, bio: String, phone: String, color: String) -> Unit,
    onUploadAvatar: (fileName: String, bytes: ByteArray) -> Unit = { _, _ -> },
    onDeleteAvatar: () -> Unit = {},
    onLogout: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = when (selectedTab) {
                                0 -> "PulseLink"
                                1 -> "Kontaktlar"
                                2 -> "Qo‘ng‘iroqlar"
                                else -> "Profil"
                            },
                            fontWeight = FontWeight.ExtraBold
                        )
                        Badge(
                            containerColor = if (isConnected) Color(0xFF10B981).copy(alpha = 0.2f) else Color(0xFFF59E0B).copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = if (isConnected) "Onlayn" else "Ulanmoqda",
                                color = if (isConnected) Color(0xFF34D399) else Color(0xFFFBBF24),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.5.sp
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenNotifications) {
                        BadgedBox(
                            badge = {
                                if (notifCount > 0) {
                                    Badge { Text(if (notifCount > 9) "9+" else "$notifCount") }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "Bildirishnomalar")
                        }
                    }
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Tema"
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.ChatBubbleOutline, contentDescription = "Chatlar") },
                    label = { Text("Chatlar") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.PeopleOutline, contentDescription = "Kontaktlar") },
                    label = { Text("Kontaktlar") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Call, contentDescription = "Qo‘ng‘iroqlar") },
                    label = { Text("Qo‘ng‘iroqlar") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.PersonOutline, contentDescription = "Profil") },
                    label = { Text("Profil") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (selectedTab < 2) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Qidirish...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            when (selectedTab) {
                0 -> {
                    val filtered = chats.filter {
                        it.peer.displayName.contains(searchQuery, true) ||
                            it.peer.username.contains(searchQuery, true) ||
                            it.peer.email.contains(searchQuery, true)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.peer.id }) { chat ->
                            val preview = when (chat.lastMessage?.type) {
                                "audio" -> "🎙 Ovozli xabar"
                                "image" -> "🖼 Rasm"
                                "file" -> "📎 ${chat.lastMessage.text.ifBlank { "Fayl" }}"
                                else -> chat.lastMessage?.text ?: ""
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onOpenChat(chat.peer) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                                )
                            ) {
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    leadingContent = {
                                        UserAvatar(
                                            chat.peer.displayName,
                                            chat.peer.avatarColor,
                                            chat.peer.online,
                                            avatarUrl = resolveMediaUrl(chat.peer.avatarUrl)
                                        )
                                    },
                                    headlineContent = {
                                        Text(chat.peer.displayName, fontWeight = FontWeight.Bold)
                                    },
                                    supportingContent = {
                                        Text(preview, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    trailingContent = {
                                        if (chat.unreadCount > 0) {
                                            Badge { Text("${chat.unreadCount}") }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    val filtered = users.filter {
                        it.displayName.contains(searchQuery, true) ||
                            it.username.contains(searchQuery, true) ||
                            it.email.contains(searchQuery, true)
                    }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { it.id }) { user ->
                            val handle = if (user.username.isNotBlank()) "@${user.username}" else user.email
                            ListItem(
                                modifier = Modifier.clickable { onOpenChat(user) },
                                leadingContent = {
                                    UserAvatar(
                                        user.displayName,
                                        user.avatarColor,
                                        user.online,
                                        avatarUrl = resolveMediaUrl(user.avatarUrl)
                                    )
                                },
                                headlineContent = {
                                    Text(user.displayName, fontWeight = FontWeight.Bold)
                                },
                                supportingContent = {
                                    Text("$handle • ${user.bio}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            )
                        }
                    }
                }

                2 -> {
                    if (calls.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "Hozircha qo‘ng‘iroqlar yo‘q",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(calls, key = { it.id }) { call ->
                                val peer = call.peer ?: return@items
                                val dir = if (call.direction == "outgoing") "Chiquvchi" else "Kiruvchi"
                                val kind = if (call.callType == "video") "Video" else "Audio"
                                val durText = formatCallDuration(call.durationSec)
                                val timeText = formatCallTimestamp(call.startedAt)
                                val statusText = translateCallStatus(call.status)
                                val metaLine = buildString {
                                    append("$dir • $kind")
                                    if (durText.isNotEmpty()) append(" • $durText") else append(" • $statusText")
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenChat(peer) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                                    )
                                ) {
                                    ListItem(
                                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                                        leadingContent = {
                                            UserAvatar(
                                                peer.displayName,
                                                peer.avatarColor,
                                                peer.online,
                                                avatarUrl = resolveMediaUrl(peer.avatarUrl)
                                            )
                                        },
                                        headlineContent = {
                                            Text(peer.displayName, fontWeight = FontWeight.Bold)
                                        },
                                        supportingContent = {
                                            Text(
                                                metaLine,
                                                color = if (durText.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 13.sp
                                            )
                                        },
                                        trailingContent = {
                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    if (call.callType == "video") Icons.Default.Videocam else Icons.Default.Call,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                if (timeText.isNotEmpty()) {
                                                    Text(
                                                        timeText,
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> {
                    ProfileTab(
                        user = currentUser,
                        isDevMode = isDevMode,
                        isConnected = isConnected,
                        serverUrl = serverUrl,
                        dbEngine = dbEngine,
                        devLogs = devLogs,
                        resolveMediaUrl = resolveMediaUrl,
                        onOpenSettings = onOpenSettings,
                        onToggleDevMode = onToggleDevMode,
                        onSave = onUpdateProfile,
                        onUploadAvatar = onUploadAvatar,
                        onDeleteAvatar = onDeleteAvatar,
                        onLogout = onLogout
                    )
                }
            }
        }
    }

}

@Composable
private fun NotifToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ProfileTab(
    user: UserProfile,
    isDevMode: Boolean,
    isConnected: Boolean,
    serverUrl: String,
    dbEngine: String,
    devLogs: List<String>,
    resolveMediaUrl: (String?) -> String?,
    onOpenSettings: () -> Unit = {},
    onToggleDevMode: (Boolean) -> Unit,
    onSave: (String, String, String, String, String) -> Unit,
    onUploadAvatar: (String, ByteArray) -> Unit,
    onDeleteAvatar: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var displayName by remember(user) { mutableStateOf(user.displayName) }
    var username by remember(user) { mutableStateOf(user.username) }
    var bio by remember(user) { mutableStateOf(user.bio) }
    var phone by remember(user) { mutableStateOf(user.phone) }
    var selectedColor by remember(user) { mutableStateOf(user.avatarColor) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                var name = "avatar_${System.currentTimeMillis()}.jpg"
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) {
                        name = cursor.getString(idx) ?: name
                    }
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    onUploadAvatar(name, bytes)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            UserAvatar(
                name = displayName,
                hexColor = selectedColor,
                online = true,
                size = 76.dp,
                avatarUrl = resolveMediaUrl(user.avatarUrl)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(user.displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(user.email, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (user.username.isNotBlank()) {
                    Text("@${user.username}", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { avatarPicker.launch("image/*") },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (user.avatarUrl.isNullOrBlank()) "Rasm yuklash" else "Yangilash", fontSize = 12.5.sp)
            }
            if (!user.avatarUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = onDeleteAvatar,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("O‘chirish", fontSize = 12.5.sp)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AVATAR_SWATCHES.forEach { hex ->
                val color = Color(android.graphics.Color.parseColor(hex))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(color)
                        .then(
                            if (hex == selectedColor) Modifier.border(3.dp, Color.White, CircleShape)
                            else Modifier
                        )
                        .clickable { selectedColor = hex }
                )
            }
        }

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text("Ko‘rinadigan ism") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Username (@)") },
            placeholder = { Text("masalan: ali_dev") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = bio,
            onValueChange = { bio = it },
            label = { Text("Bio / Holat") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Telefon raqami") },
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = { onSave(displayName, username, bio, phone, selectedColor) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Profilni saqlash", fontWeight = FontWeight.Bold)
        }

        // Full-screen Settings Hub button (Telegram-style)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenSettings),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF6366F1)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sozlamalar", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Bildirishnomalar, chat, maxfiylik, dasturchi rejimi",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Developer Mode Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dasturchi rejimi", fontWeight = FontWeight.Bold)
                    Switch(checked = isDevMode, onCheckedChange = onToggleDevMode)
                }
                if (isDevMode) {
                    Text(
                        text = "UserID: ${user.id}\nDB: $dbEngine\nServer: $serverUrl\nWS: ${if (isConnected) "Connected" else "Disconnected"}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    )
                    if (devLogs.isNotEmpty()) {
                        Text(
                            text = devLogs.take(25).joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) {
            Text("Hisobdan chiqish", fontWeight = FontWeight.Bold)
        }
    }
}


private fun formatCallDuration(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

private fun formatCallTimestamp(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching {
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        var parsed: java.util.Date? = null
        for (pat in patterns) {
            try {
                val sdf = java.text.SimpleDateFormat(pat, java.util.Locale.US)
                if (pat.endsWith("'Z'")) sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
                parsed = sdf.parse(raw)
                if (parsed != null) break
            } catch (_: Exception) {}
        }
        if (parsed != null) {
            java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()).format(parsed)
        } else {
            Regex("(\\d{2}:\\d{2})").find(raw)?.value ?: raw.take(16)
        }
    }.getOrElse { "" }
}

private fun translateCallStatus(status: String): String = when (status.lowercase()) {
    "ended" -> "Yakunlandi"
    "rejected" -> "Rad etildi"
    "missed", "timeout" -> "Javobsiz"
    "active", "connected" -> "Faol"
    "ringing" -> "Chaqirilmoqda"
    "unavailable" -> "Band/Oflayn"
    else -> status
}
