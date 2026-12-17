package com.pulselink.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulselink.app.data.UserProfile
import com.pulselink.app.ui.components.UserAvatar
import com.pulselink.app.ui.theme.ElectricIndigo
import com.pulselink.app.ui.theme.EmeraldAccept
import com.pulselink.app.ui.theme.NeonCyan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeerProfileScreen(
    peer: UserProfile,
    resolveMediaUrl: (String?) -> String? = { it },
    onBack: () -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga")
                    }
                },
                title = { Text("Profil", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                ElectricIndigo.copy(alpha = 0.25f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(vertical = 24.dp, horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserAvatar(
                        name = peer.displayName,
                        hexColor = peer.avatarColor,
                        online = peer.online,
                        size = 108.dp,
                        avatarUrl = resolveMediaUrl(peer.avatarUrl)
                    )
                    Text(
                        text = peer.displayName,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "@${peer.username.ifBlank { "user" }}",
                        fontSize = 14.sp,
                        color = NeonCyan,
                        fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (peer.online) EmeraldAccept.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (peer.online) "● Onlayn" else "○ Oflayn",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (peer.online) EmeraldAccept else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileActionButton(
                            icon = Icons.Default.ChatBubble,
                            label = "Xabar",
                            container = MaterialTheme.colorScheme.surfaceVariant,
                            content = MaterialTheme.colorScheme.onSurface,
                            onClick = onBack
                        )
                        ProfileActionButton(
                            icon = Icons.Default.Call,
                            label = "Audio",
                            container = ElectricIndigo,
                            content = Color.White,
                            onClick = onStartAudioCall
                        )
                        ProfileActionButton(
                            icon = Icons.Default.Videocam,
                            label = "Video",
                            container = Color(0xFF0891B2),
                            content = Color.White,
                            onClick = onStartVideoCall
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InfoRowCard(
                    icon = Icons.Default.Info,
                    label = "Bio / Holat",
                    value = peer.bio.ifBlank { "Bio kiritilmagan" }
                )
                if (peer.phone.isNotBlank()) {
                    InfoRowCard(
                        icon = Icons.Default.Phone,
                        label = "Telefon",
                        value = peer.phone
                    )
                }
                if (peer.email.isNotBlank()) {
                    InfoRowCard(
                        icon = Icons.Default.Email,
                        label = "Email",
                        value = peer.email
                    )
                }
                InfoRowCard(
                    icon = Icons.Default.AlternateEmail,
                    label = "Foydalanuvchi nomi",
                    value = "@${peer.username.ifBlank { "user" }}"
                )
            }
        }
    }
}

@Composable
private fun ProfileActionButton(
    icon: ImageVector,
    label: String,
    container: Color,
    content: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilledIconButton(
            onClick = onClick,
            shape = CircleShape,
            modifier = Modifier.size(54.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = container,
                contentColor = content
            )
        ) {
            Icon(icon, contentDescription = label)
        }
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun InfoRowCard(icon: ImageVector, label: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(22.dp))
            Column {
                Text(label, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
