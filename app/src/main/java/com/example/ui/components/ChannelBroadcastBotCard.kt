package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.geo.OblastPolygonsData
import com.example.data.telegram.ChannelBroadcastBotState
import com.example.data.telegram.ChannelSubscription
import com.example.data.telegram.ChannelSubscriptionLogic
import com.example.data.telegram.SubscriptionStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SubFilterTab(val label: String) {
    ALL("Усі"),
    ACTIVE("Активні"),
    EXPIRING("≤3 дн."),
    BLOCKED("Блок"),
    EXPIRED("Минув")
}

@Composable
fun ChannelBroadcastBotCard(
    botState: ChannelBroadcastBotState,
    onConnectToken: (String) -> Unit,
    onDisconnect: () -> Unit,
    onSaveAdminUserId: (Long) -> Unit,
    onDetectAdminUserId: () -> Unit,
    onToggleAutoBroadcast: (Boolean) -> Unit,
    onToggleCommandPolling: (Boolean) -> Unit,
    onCreateSubscription: (customId: String, channelName: String, link: String, days: Int, allRegions: Boolean, oblastIds: Set<String>, note: String) -> Unit,
    onExtendSubscription: (id: String, days: Int) -> Unit,
    onSetBlocked: (id: String, blocked: Boolean) -> Unit,
    onUpdateSubscriptionLink: (id: String, newLink: String, resetChatId: Boolean) -> Unit,
    onUpdateSubscriptionRegions: (id: String, allRegions: Boolean, oblastIds: Set<String>) -> Unit,
    onSendTest: (id: String) -> Unit,
    onDeleteSubscription: (id: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var expanded by remember { mutableStateOf(false) }
    var tokenDraft by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var adminIdDraft by remember(botState.adminTelegramUserId) {
        mutableStateOf(if (botState.adminTelegramUserId > 0L) botState.adminTelegramUserId.toString() else "")
    }
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(SubFilterTab.ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingSub by remember { mutableStateOf<ChannelSubscription?>(null) }

    val now = System.currentTimeMillis()
    val activeCount = botState.subscriptions.count {
        val st = ChannelSubscriptionLogic.subscriptionStatus(it, now)
        st == SubscriptionStatus.ACTIVE || st == SubscriptionStatus.EXPIRING_SOON
    }
    val monthlyRevenue = activeCount * botState.priceUahPerMonth

    val filteredSubs = remember(botState.subscriptions, searchQuery, filterTab) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        botState.subscriptions.filter { sub ->
            val st = ChannelSubscriptionLogic.subscriptionStatus(sub, now)
            val tabOk = when (filterTab) {
                SubFilterTab.ALL -> true
                SubFilterTab.ACTIVE -> st == SubscriptionStatus.ACTIVE || st == SubscriptionStatus.EXPIRING_SOON
                SubFilterTab.EXPIRING -> st == SubscriptionStatus.EXPIRING_SOON
                SubFilterTab.BLOCKED -> st == SubscriptionStatus.BLOCKED
                SubFilterTab.EXPIRED -> st == SubscriptionStatus.EXPIRED
            }
            val queryOk = q.isBlank() ||
                sub.id.lowercase(Locale.ROOT).contains(q) ||
                sub.channelName.lowercase(Locale.ROOT).contains(q) ||
                sub.expectedLink.lowercase(Locale.ROOT).contains(q) ||
                sub.boundTitle.lowercase(Locale.ROOT).contains(q)
            tabOk && queryOk
        }
    }

    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (botState.hasToken) RadarCyan.copy(alpha = 0.55f) else RadarBorderSubtle
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("channel_broadcast_bot_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val hasError = !botState.errorMessage.isNullOrBlank()
            val pollFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
            val pollFresh = botState.lastPollMillis > 0L && (now - botState.lastPollMillis) < 25_000L
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Campaign,
                    contentDescription = "Бот розсилки у канали",
                    tint = when {
                        hasError -> ThreatBallisticRed
                        botState.hasToken && pollFresh -> RadarGreen
                        botState.hasToken -> ThreatUavAmber
                        else -> RadarCyan
                    },
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Бот розсилки у канали (15 грн/міс)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    val subtitle = when {
                        hasError -> botState.errorMessage.orEmpty()
                        botState.hasToken -> {
                            val pollLabel = if (botState.lastPollMillis > 0L) {
                                " • опит ${pollFmt.format(Date(botState.lastPollMillis))}"
                            } else " • запуск…"
                            "@${botState.botUsername.ifBlank { "broadcast_bot" }}$pollLabel • активних: $activeCount (~$monthlyRevenue грн/міс)"
                        }
                        else -> "Додайте TELEGRAM_BOT_1_TOKEN у Secrets • адмін: тільки @${botState.allowedAdminUsername}"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (hasError) ThreatBallisticRed else TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("channel_bot_expand_btn")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Згорнути" else "Розгорнути",
                        tint = RadarCyan
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 1. Unified Secrets bot connection
                    if (!botState.hasToken) {
                        Text(
                            text = "Додайте токен бота у панель Secrets в AI Studio під ключем TELEGRAM_BOT_1_TOKEN (або тимчасово вставте нижче). Продовжувати та керувати підписками зможе лише @${botState.allowedAdminUsername}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = tokenDraft,
                            onValueChange = { tokenDraft = it },
                            label = { Text("Токен єдиного бота (@BotFather)") },
                            placeholder = { Text("123456789:AA...") },
                            singleLine = true,
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Показати токен"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("channel_bot_token_input")
                        )
                        Button(
                            onClick = {
                                onConnectToken(tokenDraft)
                                tokenDraft = ""
                            },
                            enabled = !botState.isBusy && tokenDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("channel_bot_connect_btn")
                        ) {
                            if (botState.isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = RadarDeepBg)
                            } else {
                                Text("Підключити єдиного бота", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Surface(
                            color = RadarSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RadarGreen, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@${botState.botUsername.ifBlank { "bot" }} ${if (botState.usingSecretsToken) "(із Secrets)" else "(вручну)"}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Адмін підписок: тільки @${botState.allowedAdminUsername}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RadarGreen
                                    )
                                }
                                if (!botState.usingSecretsToken) {
                                    IconButton(onClick = onDisconnect) {
                                        Icon(Icons.Default.LinkOff, contentDescription = "Очистити ручний токен", tint = ThreatBallisticRed)
                                    }
                                }
                            }
                        }

                        // Numeric ID lock status for @nevestk1
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = adminIdDraft,
                                onValueChange = { if (it.all(Char::isDigit)) adminIdDraft = it },
                                label = { Text("Закріплений ID @${botState.allowedAdminUsername} (авто)") },
                                placeholder = { Text("Авто при першій команді") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { adminIdDraft.toLongOrNull()?.let(onSaveAdminUserId) },
                                enabled = adminIdDraft.toLongOrNull()?.let { it > 0L } == true,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("OK") }
                        }
                        OutlinedButton(
                            onClick = onDetectAdminUserId,
                            enabled = !botState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("channel_bot_detect_admin_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Закріпити ID @${botState.allowedAdminUsername}")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Авторозсилка тривог", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Switch(checked = botState.autoBroadcastEnabled, onCheckedChange = onToggleAutoBroadcast)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Приймати команди у боті", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Switch(checked = botState.commandPollingEnabled, onCheckedChange = onToggleCommandPolling)
                        }

                        Surface(
                            color = RadarSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RadarBorderSubtle)
                        ) {
                            Text(
                                text = "Кнопкова панель (тільки для @${botState.allowedAdminUsername}):\n" +
                                    "/panel або /start — меню з кнопками:\n" +
                                    "  ➕ Додати канал (покроково: ID → назва → лінк → дні → регіони)\n" +
                                    "  📋 Усі канали • ⏳ +30 дн. • ⛔ Блок/Розбл. • 🗑 Видалити\n" +
                                    "Для клієнта: /start ID (і переслати пост з каналу)\n" +
                                    "Або в каналі клієнта: /bind ID",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextSecondary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (!botState.lastStatusMessage.isNullOrBlank()) {
                        Text(
                            text = botState.lastStatusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = RadarCyan
                        )
                    }
                    if (!botState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = botState.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = ThreatBallisticRed
                        )
                    }

                    HorizontalDivider(color = RadarBorderSubtle)

                    // 2. Subscriptions list & controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Підписки (${botState.subscriptions.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("channel_bot_add_sub_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Новий канал", fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Пошук за ID або посиланням") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SubFilterTab.entries.forEach { tab ->
                            FilterChip(
                                selected = filterTab == tab,
                                onClick = { filterTab = tab },
                                label = { Text(tab.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = RadarCyan
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }

                    if (filteredSubs.isEmpty()) {
                        Text(
                            text = "Каналів за цим фільтром поки немає.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        filteredSubs.forEach { sub ->
                            SubscriptionItemCard(
                                sub = sub,
                                nowMillis = now,
                                onCopyId = {
                                    clipboard.setText(AnnotatedString("/start ${sub.id}"))
                                },
                                onExtend30 = { onExtendSubscription(sub.id, 30) },
                                onToggleBlock = { onSetBlocked(sub.id, !sub.blocked) },
                                onEdit = { editingSub = sub },
                                onSendTest = { onSendTest(sub.id) },
                                onDelete = { onDeleteSubscription(sub.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateChannelSubscriptionDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { customId, channelName, link, days, allRegions, oblasts, note ->
                onCreateSubscription(customId, channelName, link, days, allRegions, oblasts, note)
                showCreateDialog = false
            }
        )
    }

    editingSub?.let { target ->
        EditChannelSubscriptionDialog(
            sub = target,
            onDismiss = { editingSub = null },
            onSave = { newLink, resetChatId, allRegions, oblasts ->
                if (newLink != target.expectedLink || resetChatId) {
                    onUpdateSubscriptionLink(target.id, newLink, resetChatId)
                }
                onUpdateSubscriptionRegions(target.id, allRegions, oblasts)
                editingSub = null
            }
        )
    }
}

@Composable
private fun SubscriptionItemCard(
    sub: ChannelSubscription,
    nowMillis: Long,
    onCopyId: () -> Unit,
    onExtend30: () -> Unit,
    onToggleBlock: () -> Unit,
    onEdit: () -> Unit,
    onSendTest: () -> Unit,
    onDelete: () -> Unit
) {
    val status = ChannelSubscriptionLogic.subscriptionStatus(sub, nowMillis)
    val daysLeft = ChannelSubscriptionLogic.remainingDays(sub, nowMillis)
    val (statusText, statusColor) = when (status) {
        SubscriptionStatus.ACTIVE -> "АКТИВНА" to RadarGreen
        SubscriptionStatus.EXPIRING_SOON -> "≤3 ДНІ" to ThreatUavAmber
        SubscriptionStatus.EXPIRED -> "МИНУЛА" to TextSecondary
        SubscriptionStatus.BLOCKED -> "БЛОК" to ThreatBallisticRed
    }
    val dateFmt = remember { SimpleDateFormat("dd.MM.yyyy", Locale.US) }

    Surface(
        color = RadarSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_sub_item_${sub.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = sub.id,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = RadarCyan,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "$daysLeft дн.",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextPrimary
                )
            }
            if (sub.channelName.isNotBlank()) {
                Text(
                    text = sub.channelName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Посилання: ${sub.expectedLink}",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    sub.boundChatId != null && sub.botAdminVerified ->
                        "✅ Канал активовано • chat_id: ${sub.boundChatId} ${sub.boundTitle.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()}"
                    sub.boundChatId != null ->
                        "⚠️ Прив'язано chat_id: ${sub.boundChatId} — перевірте права адміна"
                    else ->
                        "Не прив'язано — клієнту: /start ${sub.id} (або /bind ${sub.id} у каналі)"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = when {
                    sub.boundChatId != null && sub.botAdminVerified -> RadarGreen
                    else -> ThreatUavAmber
                }
            )
            if (sub.lastReadAtMillis > 0L) {
                val readFmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.US) }
                Text(
                    text = "Читає канал • останній пост: ${readFmt.format(Date(sub.lastReadAtMillis))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = RadarCyan
                )
            }
            Text(
                text = "Регіони: ${ChannelSubscriptionLogic.formatRegionsSummary(sub)} • до ${dateFmt.format(Date(sub.expiresAtMillis))} • надіслано: ${sub.sentCount}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onExtend30,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text("+30 дн.") }
                OutlinedButton(
                    onClick = onToggleBlock,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (sub.blocked) Icons.Default.LockOpen else Icons.Default.Block,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (sub.blocked) RadarGreen else ThreatBallisticRed
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (sub.blocked) "Розбл." else "Блок")
                }
                IconButton(onClick = onCopyId) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Копіювати /start ID", tint = RadarCyan)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Редагувати", tint = TextPrimary)
                }
                IconButton(onClick = onSendTest) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Тест повідомлення", tint = RadarGreen)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Видалити", tint = ThreatBallisticRed)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateChannelSubscriptionDialog(
    onDismiss: () -> Unit,
    onCreate: (customId: String, channelName: String, link: String, days: Int, allRegions: Boolean, oblastIds: Set<String>, note: String) -> Unit
) {
    var customId by remember { mutableStateOf("") }
    var channelName by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("30") }
    var note by remember { mutableStateOf("15 грн/міс") }
    var allRegions by remember { mutableStateOf(true) }
    var selectedOblasts by remember { mutableStateOf(emptySet<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Нова підписка каналу") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customId,
                    onValueChange = { customId = it },
                    label = { Text("ID підписки (необов'язково)") },
                    placeholder = { Text("Напр. ABK-1042 (або авто)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = channelName,
                    onValueChange = { channelName = it },
                    label = { Text("Назва каналу (необов'язково)") },
                    placeholder = { Text("Напр. Київ Тривога 24/7") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Посилання або @username каналу") },
                    placeholder = { Text("@kyiv_alerts або https://t.me/+...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { if (it.all(Char::isDigit)) daysText = it },
                    label = { Text("Термін (днів)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Нотатка (оплата)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Вся Україна", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = allRegions, onCheckedChange = { allRegions = it })
                }
                if (!allRegions) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OblastPolygonsData.oblasts.forEach { ob ->
                            val selected = ob.id in selectedOblasts
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedOblasts = if (selected) selectedOblasts - ob.id else selectedOblasts + ob.id
                                },
                                label = { Text(ob.nameUk.replace(" область", "")) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val days = daysText.toIntOrNull()?.coerceIn(1, 3650) ?: 30
                    onCreate(customId, channelName, link, days, allRegions, selectedOblasts, note)
                },
                enabled = link.isNotBlank()
            ) { Text("Видати ID") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Скасувати") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditChannelSubscriptionDialog(
    sub: ChannelSubscription,
    onDismiss: () -> Unit,
    onSave: (newLink: String, resetChatId: Boolean, allRegions: Boolean, oblastIds: Set<String>) -> Unit
) {
    var link by remember { mutableStateOf(sub.expectedLink) }
    var resetChat by remember { mutableStateOf(false) }
    var allRegions by remember { mutableStateOf(sub.allRegions) }
    var selectedOblasts by remember { mutableStateOf(sub.selectedOblastIds) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Редагувати ${sub.id}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Посилання / @username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Скинути прив'язку chat_id", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = resetChat, onCheckedChange = { resetChat = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Вся Україна", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = allRegions, onCheckedChange = { allRegions = it })
                }
                if (!allRegions) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OblastPolygonsData.oblasts.forEach { ob ->
                            val selected = ob.id in selectedOblasts
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedOblasts = if (selected) selectedOblasts - ob.id else selectedOblasts + ob.id
                                },
                                label = { Text(ob.nameUk.replace(" область", "")) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(link, resetChat, allRegions, selectedOblasts) },
                enabled = link.isNotBlank()
            ) { Text("Зберегти") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Скасувати") }
        }
    )
}
