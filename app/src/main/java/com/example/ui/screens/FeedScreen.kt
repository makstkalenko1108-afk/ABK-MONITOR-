package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.ThreatType
import com.example.ui.RadarUiState
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatUavAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FeedScreen(
    uiState: RadarUiState,
    onRefresh: () -> Unit,
    onLocateOnRadar: (LatLon) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<ThreatType?>(null) }

    val filtered = remember(uiState.parsedMessages, searchQuery, selectedType) {
        uiState.parsedMessages.filter { msg ->
            val matchesType = selectedType == null || msg.threatType == selectedType
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                msg.rawText.lowercase().contains(q) ||
                msg.channelTitle.lowercase().contains(q) ||
                msg.channelUsername.lowercase().contains(q) ||
                (msg.cityNameRu?.lowercase()?.contains(q) == true)
            matchesType && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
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
                Text("Лента перехватов", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                Text(
                    text = "Сообщений: ${filtered.size} из ${uiState.channels.count { it.isEnabled }} каналов",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("feed_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_refresh), tint = RadarCyan)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Поиск по городу, каналу или тексту...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = RadarSurface,
                unfocusedContainerColor = RadarSurface,
                focusedBorderColor = RadarCyan,
                unfocusedBorderColor = RadarBorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("feed_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        val filterChips = listOf(
            null to "Все",
            ThreatType.UAV to "БпЛА",
            ThreatType.CRUISE_MISSILE to "Ракеты",
            ThreatType.BALLISTIC to "Баллистика",
            ThreatType.CAB_GLIDE_BOMB to "КАБ",
            ThreatType.ALL_CLEAR to "Отбой"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filterChips.forEach { (type, label) ->
                val isSelected = selectedType == type
                val accent = type?.color ?: RadarCyan
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedType = if (isSelected) null else type },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = RadarSurface,
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        labelColor = TextSecondary,
                        selectedLabelColor = TextPrimary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            BoxEmptyFeed()
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { msg ->
                    FeedMessageCard(
                        message = msg,
                        onLocate = { msg.coordinate?.let(onLocateOnRadar) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedMessageCard(
    message: ParsedTelegramMessage,
    onLocate: () -> Unit
) {
    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(message.timestampMillis))
    val oblastName = message.oblastId?.let { OblastPolygonsData.findOblastById(it)?.nameRu }
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (message.threatType != ThreatType.INFO) {
                message.threatType.color.copy(alpha = 0.45f)
            } else {
                RadarBorderSubtle
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = message.threatType.color.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (message.quantity > 1) "${message.threatType.shortCode} ×${message.quantity}" else message.threatType.shortCode,
                            style = MaterialTheme.typography.labelMedium,
                            color = message.threatType.color,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "@${message.channelUsername}",
                        style = MaterialTheme.typography.labelLarge,
                        color = RadarCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (message.isSimulated) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "[ДЕМО]",
                            style = MaterialTheme.typography.labelSmall,
                            color = ThreatUavAmber
                        )
                    }
                }
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message.rawText,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            if (message.cityNameRu != null || oblastName != null || message.coordinate != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val geoLabel = listOfNotNull(
                        message.cityNameRu ?: oblastName,
                        message.headingLabel
                    ).joinToString(" • ")
                    Text(
                        text = geoLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (message.coordinate != null) {
                        TextButton(
                            onClick = onLocate,
                            modifier = Modifier.testTag("locate_msg_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = stringResource(R.string.action_locate_on_map),
                                modifier = Modifier.size(16.dp),
                                tint = RadarCyan
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("На радар", color = RadarCyan)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxEmptyFeed() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.Forum,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Лента пока пуста",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Нажмите «Обновить» для загрузки свежих постов из подключённых Telegram-каналов.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}
