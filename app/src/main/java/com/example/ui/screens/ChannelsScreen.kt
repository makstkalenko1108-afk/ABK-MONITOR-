package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelSyncStatus
import com.example.data.model.TelegramChannelInfo
import com.example.data.telegram.AutonomousTelegramFilterEngine
import com.example.ui.RadarUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.formatTimeHm
import java.util.Locale

private enum class ChannelStatusFilter(val labelUk: String) {
    ALL("Усі"),
    ONLINE("Онлайн"),
    ERRORS("Помилки"),
    DISABLED("Вимк.")
}

private enum class ChannelSortMode(val labelUk: String) {
    STATUS("Статус"),
    WEIGHT("Вага"),
    LATENCY("Швидкі"),
    POSTS("Події")
}

@Composable
fun ChannelsScreen(
    uiState: RadarUiState,
    onRefresh: () -> Unit,
    onToggleChannel: (String, Boolean) -> Unit,
    onEnableAllPopular: () -> Unit,
    onAddChannel: (String, String) -> Unit,
    onRemoveCustomChannel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<ChannelCategory?>(null) }
    var statusFilter by remember { mutableStateOf(ChannelStatusFilter.ALL) }
    var sortMode by remember { mutableStateOf(ChannelSortMode.STATUS) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    val statusCounts = remember(uiState.channels) {
        mapOf(
            ChannelStatusFilter.ALL to uiState.channels.size,
            ChannelStatusFilter.ONLINE to uiState.channels.count {
                it.syncStatus == ChannelSyncStatus.ONLINE || it.syncStatus == ChannelSyncStatus.QUIET
            },
            ChannelStatusFilter.ERRORS to uiState.channels.count { it.syncStatus == ChannelSyncStatus.ERROR },
            ChannelStatusFilter.DISABLED to uiState.channels.count { !it.isEnabled }
        )
    }

    val filtered = remember(uiState.channels, selectedCategory, statusFilter, sortMode, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT).removePrefix("@")
        val base = uiState.channels.filter { ch ->
            val catOk = selectedCategory == null || ch.category == selectedCategory
            val statusOk = when (statusFilter) {
                ChannelStatusFilter.ALL -> true
                ChannelStatusFilter.ONLINE -> ch.syncStatus == ChannelSyncStatus.ONLINE || ch.syncStatus == ChannelSyncStatus.QUIET
                ChannelStatusFilter.ERRORS -> ch.syncStatus == ChannelSyncStatus.ERROR
                ChannelStatusFilter.DISABLED -> !ch.isEnabled
            }
            val queryOk = q.isEmpty() ||
                ch.username.lowercase(Locale.ROOT).contains(q) ||
                ch.title.lowercase(Locale.ROOT).contains(q)
            catOk && statusOk && queryOk
        }
        when (sortMode) {
            ChannelSortMode.STATUS -> base.sortedWith(
                compareByDescending<TelegramChannelInfo> { it.isEnabled }
                    .thenBy {
                        when (it.syncStatus) {
                            ChannelSyncStatus.ONLINE -> 0
                            ChannelSyncStatus.QUIET -> 1
                            ChannelSyncStatus.IDLE -> 2
                            ChannelSyncStatus.ERROR -> 3
                        }
                    }
                    .thenByDescending { it.reliabilityWeight }
            )
            ChannelSortMode.WEIGHT -> base.sortedByDescending { it.reliabilityWeight }
            ChannelSortMode.LATENCY -> base.sortedBy { if (it.latencyMs > 0L) it.latencyMs else Long.MAX_VALUE }
            ChannelSortMode.POSTS -> base.sortedByDescending { it.parsedMessagesCount }
        }
    }
    val categoryCounts = remember(uiState.channels) {
        uiState.channels.groupingBy { it.category }.eachCount()
    }
    val enabledCount = remember(uiState.channels) { uiState.channels.count { it.isEnabled } }
    val onlineCount = statusCounts[ChannelStatusFilter.ONLINE] ?: 0
    val avgLatencyMs = remember(uiState.channels) {
        val valid = uiState.channels.mapNotNull { ch -> ch.latencyMs.takeIf { it in 1L..15_000L } }
        if (valid.isEmpty()) 0L else valid.average().toLong()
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
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("add_channel_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_add_channel))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(RadarCyan.copy(alpha = 0.09f), Color.Transparent),
                            center = Offset(size.width * 0.9f, 0f),
                            radius = size.width * 0.8f
                        )
                    )
                }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("Джерела моніторингу", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Text(
                        text = "Увімкнено: $enabledCount/${uiState.channels.size} • На зв'язку: $onlineCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Surface(
                    color = RadarSurfaceHighlight,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, RadarBorderBright.copy(alpha = 0.7f))
                ) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("channels_refresh_button")
                    ) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = RadarCyan,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_refresh), tint = RadarCyan)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val filterStats = uiState.filterStats
            val popularTotal = AutonomousTelegramFilterEngine.popularChannelUsernames.size
            val allPopularEnabled = filterStats.activePopularChannelsCount >= popularTotal
            Surface(
                color = TacticalPanelBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.9.dp, RadarCyan.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_filter_summary_card")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Авто-фільтр популярних каналів",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RadarCyan
                            )
                            val pingPart = if (avgLatencyMs > 0L) " · ~${avgLatencyMs}мс" else ""
                            Text(
                                text = "${uiState.autoSyncHealth.labelUk} · Цілі ${filterStats.acceptedTargetsCount} · Шум -${filterStats.filteredNoiseCount}$pingPart",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = TextSecondary
                            )
                        }
                        if (!allPopularEnabled) {
                            TextButton(
                                onClick = onEnableAllPopular,
                                modifier = Modifier.testTag("enable_all_popular_button")
                            ) {
                                Text("Усі популярні", color = RadarGreen)
                            }
                        }
                    }
                    if (filterStats.topMatchedKeywords.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Активні ключі: ${filterStats.topMatchedKeywords.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ThreatUavAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Instant channel search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Пошук каналу або @username…", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Очистити пошук", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("channels_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Status filter tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ChannelStatusFilter.entries.forEach { sf ->
                    val count = statusCounts[sf] ?: 0
                    val isSel = statusFilter == sf
                    val accent = when (sf) {
                        ChannelStatusFilter.ALL -> RadarCyan
                        ChannelStatusFilter.ONLINE -> RadarGreen
                        ChannelStatusFilter.ERRORS -> ThreatBallisticRed
                        ChannelStatusFilter.DISABLED -> ThreatUavAmber
                    }
                    Surface(
                        color = if (isSel) accent.copy(alpha = 0.18f) else RadarSurface,
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(0.9.dp, if (isSel) accent.copy(alpha = 0.85f) else RadarBorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { statusFilter = sf }
                            .testTag("channels_status_filter_${sf.name}")
                    ) {
                        Text(
                            text = "${sf.labelUk} $count",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSel) TextPrimary else TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Category + Sort selector row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allSel = selectedCategory == null
                Surface(
                    color = if (allSel) RadarCyan.copy(alpha = 0.18f) else RadarSurface,
                    shape = RoundedCornerShape(7.dp),
                    border = BorderStroke(0.85.dp, if (allSel) RadarCyan else RadarBorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { selectedCategory = null }
                ) {
                    Text(
                        text = "Усі кат.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allSel) TextPrimary else TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                ChannelCategory.entries.forEach { cat ->
                    val count = categoryCounts[cat] ?: 0
                    val isSel = selectedCategory == cat
                    Surface(
                        color = if (isSel) RadarCyan.copy(alpha = 0.18f) else RadarSurface,
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(0.85.dp, if (isSel) RadarCyan else RadarBorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { selectedCategory = if (isSel) null else cat }
                    ) {
                        Text(
                            text = "${cat.labelRu} $count",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isSel) TextPrimary else TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Text(
                    text = "|",
                    color = RadarBorderSubtle,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                ChannelSortMode.entries.forEach { sm ->
                    val isSel = sortMode == sm
                    Surface(
                        color = if (isSel) RadarGreen.copy(alpha = 0.16f) else Color.Transparent,
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(0.85.dp, if (isSel) RadarGreen.copy(alpha = 0.72f) else RadarBorderSubtle.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { sortMode = sm }
                            .testTag("channels_sort_${sm.name}")
                    ) {
                        Text(
                            text = "⇅ ${sm.labelUk}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSel) RadarGreen else TextMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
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
    val isPopular = remember(channel.username) {
        AutonomousTelegramFilterEngine.isPopularChannel(channel.username)
    }

    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.9.dp, if (channel.isEnabled) RadarBorderSubtle else RadarBorderSubtle.copy(alpha = 0.45f)),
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
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPopular) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = RadarCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "ТОП",
                                style = MaterialTheme.typography.labelSmall,
                                color = RadarCyan,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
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
                    append(String.format(Locale.US, " • Пріор. x%.1f", channel.reliabilityWeight))
                    if (channel.parsedMessagesCount > 0) append(" • Постів: ${channel.parsedMessagesCount}")
                    if (channel.latencyMs > 0) append(" • ${channel.latencyMs}мс")
                }
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = TextSecondary
                )
                val lastMsgLabel = if (channel.lastPostMillis > 0L) {
                    val ageMin = ((System.currentTimeMillis() - channel.lastPostMillis).coerceAtLeast(0L) / 60_000L).toInt()
                    val ageText = when {
                        ageMin <= 0 -> "щойно"
                        ageMin < 60 -> "$ageMin хв тому"
                        else -> "${ageMin / 60} год тому"
                    }
                    "Останнє повід.: ${formatTimeHm(channel.lastPostMillis)} ($ageText)"
                } else {
                    "Повідомлень ще не було"
                }
                Text(
                    text = lastMsgLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = if (channel.lastPostMillis > 0L) RadarGreen else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                            contentDescription = "Видалити канал",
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
        title = { Text("Додати Telegram-канал") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Введіть @username або посилання t.me/каналу. Радар автоматично підключиться до публічного потоку.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    label = { Text("Канал (@username або t.me/...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_channel_username_input")
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Назва (необов'язково)") },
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
                Text("Підключити")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати", color = TextSecondary)
            }
        }
    )
}
