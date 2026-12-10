package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelSyncStatus
import com.example.data.model.TelegramChannelInfo
import com.example.ui.RadarUiState
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber

@Composable
fun ChannelsScreen(
    uiState: RadarUiState,
    onRefresh: () -> Unit,
    onToggleChannel: (String, Boolean) -> Unit,
    onAddChannel: (String, String) -> Unit,
    onRemoveCustomChannel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<ChannelCategory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(uiState.channels, selectedCategory) {
        if (selectedCategory == null) uiState.channels
        else uiState.channels.filter { it.category == selectedCategory }
    }
    val enabledCount = uiState.channels.count { it.isEnabled }
    val onlineCount = uiState.channels.count {
        it.syncStatus == ChannelSyncStatus.ONLINE || it.syncStatus == ChannelSyncStatus.QUIET
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = RadarDeepBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = RadarCyan,
                contentColor = RadarDeepBg,
                modifier = Modifier.testTag("add_channel_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_add_channel))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Telegram-источники", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Text(
                        text = "Включено: $enabledCount/${uiState.channels.size} • На связи: $onlineCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("channels_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_refresh), tint = RadarCyan)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("Все (${uiState.channels.size})", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = RadarSurface,
                        selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                        labelColor = TextSecondary,
                        selectedLabelColor = TextPrimary
                    )
                )
                ChannelCategory.entries.forEach { cat ->
                    val count = uiState.channels.count { it.category == cat }
                    val isSel = selectedCategory == cat
                    FilterChip(
                        selected = isSel,
                        onClick = { selectedCategory = if (isSel) null else cat },
                        label = { Text("${cat.labelRu} ($count)", style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                contentPadding = PaddingValues(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.username }) { ch ->
                    ChannelItemCard(
                        channel = ch,
                        onToggle = { enabled -> onToggleChannel(ch.username, enabled) },
                        onDelete = { onRemoveCustomChannel(ch.username) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddChannelDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { username, title ->
                onAddChannel(username, title)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ChannelItemCard(
    channel: TelegramChannelInfo,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (channel.syncStatus) {
        ChannelSyncStatus.ONLINE -> RadarGreen
        ChannelSyncStatus.QUIET -> RadarCyan
        ChannelSyncStatus.IDLE -> TextMuted
        ChannelSyncStatus.ERROR -> ThreatBallisticRed
    }
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = channel.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "@${channel.username} • ${channel.category.labelRu}",
                    style = MaterialTheme.typography.labelMedium,
                    color = RadarCyan.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val statsText = buildString {
                    append(channel.syncStatus.labelRu)
                    if (channel.parsedMessagesCount > 0) append(" • Постов: ${channel.parsedMessagesCount}")
                    if (channel.latencyMs > 0) append(" • ${channel.latencyMs}мс")
                }
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!channel.isBuiltIn) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Удалить канал",
                            tint = ThreatUavAmber
                        )
                    }
                }
                Switch(
                    checked = channel.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("channel_switch_${channel.username}")
                )
            }
        }
    }
}

@Composable
private fun AddChannelDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var usernameInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RadarSurfaceElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Добавить Telegram-канал") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Введите @username или ссылку t.me/канала. Радар автоматически подключится к публичному потоку без ботов и серверов.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    label = { Text("Канал (@username или t.me/...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_channel_username_input")
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Название (необязательно)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_channel_title_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(usernameInput, titleInput) },
                enabled = usernameInput.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                modifier = Modifier.testTag("confirm_add_channel_button")
            ) {
                Text("Подключить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = TextSecondary)
            }
        }
    )
}
