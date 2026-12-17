package com.pulselink.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulselink.app.data.UserProfile

enum class SettingsPage(val title: String) {
    HUB("Sozlamalar"),
    NOTIFICATIONS("Bildirishnomalar"),
    CHAT("Chat sozlamalari"),
    PRIVACY("Maxfiylik va xavfsizlik"),
    DATA("Ma’lumotlar va xotira"),
    FOLDERS("Chat papkalari"),
    DEVICES("Qurilmalar"),
    POWER("Energiya tejash"),
    LANGUAGE("Til"),
    DEVELOPER("Dasturchi rejimi")
}

private data class SettingsItemSpec(
    val page: SettingsPage,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentPage: SettingsPage,
    user: UserProfile,
    isDarkTheme: Boolean,
    isDevMode: Boolean,
    isConnected: Boolean,
    serverUrl: String,
    dbEngine: String,
    devLogs: List<String>,
    notifMessages: Boolean,
    notifCalls: Boolean,
    notifSound: Boolean,
    onNavigate: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleDevMode: (Boolean) -> Unit,
    onUpdateNotifPrefs: (messages: Boolean, calls: Boolean, sound: Boolean) -> Unit
) {
    val mainItems = listOf(
        SettingsItemSpec(
            SettingsPage.CHAT,
            "Chat sozlamalari",
            "Yorug‘ / tungi rejim, ko‘rinish",
            Icons.Default.ChatBubble,
            Color(0xFFF59E0B)
        ),
        SettingsItemSpec(
            SettingsPage.PRIVACY,
            "Maxfiylik va xavfsizlik",
            "Kirish vaqti, qurilmalar, ruxsatlar",
            Icons.Default.Key,
            Color(0xFF22C55E)
        ),
        SettingsItemSpec(
            SettingsPage.NOTIFICATIONS,
            "Bildirishnomalar",
            "Ovozlar, qo‘ng‘iroqlar, xabarlar",
            Icons.Default.VolumeUp,
            Color(0xFFEF4444)
        ),
        SettingsItemSpec(
            SettingsPage.DATA,
            "Ma’lumotlar va xotira",
            "Media fayllarni yuklash va kesh",
            Icons.Default.PieChart,
            Color(0xFF3B82F6)
        ),
        SettingsItemSpec(
            SettingsPage.FOLDERS,
            "Chat papkalari",
            "Chatlarni papkalarga ajratish",
            Icons.Default.Folder,
            Color(0xFF0EA5E9)
        ),
        SettingsItemSpec(
            SettingsPage.DEVICES,
            "Qurilmalar",
            "Faol seanslarni boshqarish",
            Icons.Default.Devices,
            Color(0xFF06B6D4)
        ),
        SettingsItemSpec(
            SettingsPage.POWER,
            "Energiya tejash",
            "Batareyani tejash rejimi",
            Icons.Default.BatteryChargingFull,
            Color(0xFFF97316)
        ),
        SettingsItemSpec(
            SettingsPage.LANGUAGE,
            "Til",
            "O‘zbekcha",
            Icons.Default.Language,
            Color(0xFFA855F7)
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga")
                    }
                },
                title = { Text(currentPage.title, fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        when (currentPage) {
            SettingsPage.HUB -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(padding)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                    ) {
                        Column {
                            mainItems.forEachIndexed { index, item ->
                                SettingsRow(item = item, onClick = { onNavigate(item.page) })
                                if (index < mainItems.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                    ) {
                        SettingsRow(
                            item = SettingsItemSpec(
                                SettingsPage.DEVELOPER,
                                "Dasturchi rejimi",
                                "Server, WebSocket va WebRTC loglari",
                                Icons.Default.Code,
                                Color(0xFF6366F1)
                            ),
                            onClick = { onNavigate(SettingsPage.DEVELOPER) }
                        )
                    }
                }
            }

            SettingsPage.NOTIFICATIONS -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingsToggleRow("Xabar bildirishnomalari", notifMessages) {
                                onUpdateNotifPrefs(it, notifCalls, notifSound)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            SettingsToggleRow("Qo‘ng‘iroq bildirishnomalari", notifCalls) {
                                onUpdateNotifPrefs(notifMessages, it, notifSound)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            SettingsToggleRow("Ovozli signal va ringtone", notifSound) {
                                onUpdateNotifPrefs(notifMessages, notifCalls, it)
                            }
                        }
                    }
                }
            }

            SettingsPage.CHAT -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            SettingsToggleRow("Tungi rejim", isDarkTheme) {
                                onToggleTheme()
                            }
                        }
                    }
                }
            }

            SettingsPage.DEVELOPER -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingsToggleRow("Dasturchi rejimi", isDevMode, onToggleDevMode)
                            Text(
                                text = "UserID: ${user.id}\nDB: $dbEngine\nServer: $serverUrl\nWS: ${if (isConnected) "Connected" else "Disconnected"}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp
                            )
                            if (devLogs.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                Text(
                                    text = devLogs.take(30).joinToString("\n"),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.HourglassEmpty,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            text = "Hozircha hech nima yo‘q",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(item: SettingsItemSpec, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(item.color),
            contentAlignment = Alignment.Center
        ) {
            Icon(item.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                item.subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
