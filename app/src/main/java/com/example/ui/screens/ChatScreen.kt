package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.geo.LatLon
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.example.data.model.RadarTarget
import com.example.data.repository.ChatRepository
import com.example.ui.ChatStreamState
import com.example.ui.ChatViewModel
import com.example.ui.auth.getOrCreateChatSenderId
import com.example.ui.auth.isFirebaseConfigured
import com.example.ui.auth.resolveChatDisplayName
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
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

@Composable
fun ChatScreen(
    chatNickname: String,
    onUpdateChatNickname: (String) -> Unit,
    onOpenSettings: () -> Unit,
    activeTargets: List<RadarTarget>,
    pendingSharedTarget: PendingSharedTarget?,
    onSelectPendingTarget: (PendingSharedTarget) -> Unit,
    onClearSharedTarget: () -> Unit,
    onJumpToTargetOnRadar: (LatLon) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val firebaseReady = remember(context) { isFirebaseConfigured(context) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(RadarCyan.copy(alpha = 0.09f), Color.Transparent),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.width * 0.85f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        if (!firebaseReady) {
            ChatUnavailableCard(pendingSharedTarget = pendingSharedTarget)
        } else {
            PublicChatContent(
                chatNickname = chatNickname,
                onUpdateChatNickname = onUpdateChatNickname,
                onOpenSettings = onOpenSettings,
                activeTargets = activeTargets,
                pendingSharedTarget = pendingSharedTarget,
                onSelectPendingTarget = onSelectPendingTarget,
                onClearSharedTarget = onClearSharedTarget,
                onJumpToTargetOnRadar = onJumpToTargetOnRadar
            )
        }
    }
}

@Composable
private fun ChatUnavailableCard(pendingSharedTarget: PendingSharedTarget?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TacticalPanelBg,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, RadarBorderBright),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_abk_foreground_1796934475854),
                    contentDescription = "ABK_MONITOR",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .border(2.dp, RadarCyan.copy(alpha = 0.75f), CircleShape)
                )
                Text(
                    text = "Чат спостерігачів ABK_MONITOR",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                if (pendingSharedTarget != null) {
                    Text(
                        text = "Ціль: ${pendingSharedTarget.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = pendingSharedTarget.threatType.color
                    )
                }
                Surface(
                    color = ThreatBallisticRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "Чат недоступний у цій збірці APK: не підключено конфігурацію Firebase (google-services.json).",
                        style = MaterialTheme.typography.bodySmall,
                        color = ThreatBallisticRed,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PublicChatContent(
    chatNickname: String,
    onUpdateChatNickname: (String) -> Unit,
    onOpenSettings: () -> Unit,
    activeTargets: List<RadarTarget>,
    pendingSharedTarget: PendingSharedTarget?,
    onSelectPendingTarget: (PendingSharedTarget) -> Unit,
    onClearSharedTarget: () -> Unit,
    onJumpToTargetOnRadar: (LatLon) -> Unit
) {
    val context = LocalContext.current
    val senderId = remember(context) { getOrCreateChatSenderId(context) }
    val effectiveNickname = remember(chatNickname, senderId) {
        resolveChatDisplayName(chatNickname, senderId)
    }

    val chatViewModel: ChatViewModel = viewModel(
        key = senderId,
        factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    repository = ChatRepository(context.applicationContext),
                    currentUserId = senderId,
                    initialUserName = effectiveNickname
                )
            }
        }
    )

    LaunchedEffect(effectiveNickname) {
        chatViewModel.updateSenderName(effectiveNickname)
    }

    val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()
    var messageDraft by remember { mutableStateOf("") }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }

    LaunchedEffect(pendingSharedTarget) {
        if (pendingSharedTarget != null) {
            ChatRoom.fromId(pendingSharedTarget.recommendedRoomId)?.let { room ->
                chatViewModel.selectRoom(room)
            }
            if (messageDraft.isBlank()) {
                messageDraft = "${pendingSharedTarget.threatType.labelRu}: ${pendingSharedTarget.label}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Glass Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(RadarAmber.copy(alpha = 0.16f))
                        .border(1.dp, RadarAmber.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Forum,
                        contentDescription = null,
                        tint = RadarAmber,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Чат ABK_MONITOR",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${uiState.selectedRoom.subtitleUk} • Нік: ${uiState.currentUserName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                color = RadarSurfaceHighlight,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .minimumInteractiveComponentSize()
                    .clickable { showNicknameDialog = true }
                    .testTag("chat_edit_nickname_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Змінити нік",
                        tint = RadarCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Нік",
                        style = MaterialTheme.typography.labelMedium,
                        color = RadarCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Regional Room Selector Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChatRoom.entries.forEach { room ->
                val selected = uiState.selectedRoom == room
                Surface(
                    color = if (selected) RadarCyan.copy(alpha = 0.22f) else RadarSurface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, if (selected) RadarCyan else RadarBorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { chatViewModel.selectRoom(room) }
                        .testTag("chat_room_${room.id}")
                ) {
                    Text(
                        text = room.titleUk,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) RadarCyan else TextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }

        HorizontalDivider(
            color = RadarBorderSubtle.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 6.dp)
        )

        if (uiState.transientError != null) {
            Surface(
                color = ThreatBallisticRed.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = uiState.transientError ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        color = ThreatBallisticRed,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { chatViewModel.dismissError() }) {
                        Text("ОК", color = ThreatBallisticRed)
                    }
                }
            }
        }

        // Message Stream
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val stream = uiState.streamState) {
                ChatStreamState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RadarCyan)
                    }
                }
                is ChatStreamState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stream.messageUk,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ThreatUavAmber,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { chatViewModel.retryStream() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RadarCyan,
                                    contentColor = RadarDeepBg
                                ),
                                modifier = Modifier.testTag("chat_retry_button")
                            ) {
                                Text("Повторити", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                is ChatStreamState.Ready -> {
                    if (stream.messages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forum,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "У кімнаті «${uiState.selectedRoom.titleUk}» ще немає повідомлень",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Поділіться інформацією про напрямок цілей або прикріпіть мітку з карти.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            reverseLayout = true,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(stream.messages, key = { it.id }) { msg ->
                                ChatMessageBubble(
                                    message = msg,
                                    isOwnMessage = msg.senderId == chatViewModel.currentUserId,
                                    onJumpToTarget = { coord -> onJumpToTargetOnRadar(coord) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Composer + Optional Attached Radar Target
        Surface(
            color = TacticalPanelBg,
            border = BorderStroke(1.dp, RadarBorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingSharedTarget != null) {
                    Surface(
                        color = pendingSharedTarget.threatType.color.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pendingSharedTarget.threatType.color.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.GpsFixed,
                                    contentDescription = null,
                                    tint = pendingSharedTarget.threatType.color,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Мітка: ${pendingSharedTarget.label} (${pendingSharedTarget.threatType.labelRu})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onClearSharedTarget,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Прибрати мітку",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                val quickChips = remember {
                    listOf(
                        "Чисто" to "Локаційно чисто, без звуків.",
                        "Чую БпЛА" to "Чую проліт БпЛА поруч.",
                        "Вибухи" to "Чути вибухи / роботу ППО.",
                        "Ціль пішла далі" to "Ціль пройшла транзитом далі за курсом."
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickChips.forEachIndexed { idx, (chipLabel, templateText) ->
                        Surface(
                            color = RadarSurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, RadarBorderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    messageDraft = if (messageDraft.isBlank()) {
                                        templateText
                                    } else {
                                        "$messageDraft $templateText".take(600)
                                    }
                                }
                                .testTag("chat_quick_chip_$idx")
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = RadarAmber,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeTargets.isNotEmpty()) {
                        Surface(
                            color = RadarSurfaceHighlight,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_attach_target_button")
                        ) {
                            IconButton(
                                onClick = { showTargetPicker = true },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GpsFixed,
                                    contentDescription = "Прикріпити ціль з радара",
                                    tint = RadarCyan
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = messageDraft,
                        onValueChange = { if (it.length <= 600) messageDraft = it },
                        placeholder = {
                            Text(
                                text = "Повідомлення у «${uiState.selectedRoom.titleUk}»...",
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (messageDraft.isNotBlank() && !uiState.isSending) {
                                    chatViewModel.sendMessage(
                                        text = messageDraft,
                                        attachment = pendingSharedTarget
                                    ) {
                                        messageDraft = ""
                                        onClearSharedTarget()
                                    }
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RadarCyan,
                            unfocusedBorderColor = RadarBorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = RadarSurfaceElevated,
                            unfocusedContainerColor = RadarSurfaceElevated
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )

                    Surface(
                        color = if (messageDraft.isNotBlank() && !uiState.isSending) RadarCyan else RadarSurfaceHighlight,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_send_button")
                    ) {
                        IconButton(
                            onClick = {
                                chatViewModel.sendMessage(
                                    text = messageDraft,
                                    attachment = pendingSharedTarget
                                ) {
                                    messageDraft = ""
                                    onClearSharedTarget()
                                }
                            },
                            enabled = messageDraft.isNotBlank() && !uiState.isSending,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            if (uiState.isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = RadarDeepBg,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Надіслати повідомлення",
                                    tint = if (messageDraft.isNotBlank()) RadarDeepBg else TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNicknameDialog) {
        var draftNick by remember(chatNickname) { mutableStateOf(chatNickname) }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            containerColor = RadarSurfaceElevated,
            titleContentColor = TextPrimary,
            title = { Text("Нік у чаті") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Змініть ім'я або позивний прямо тут чи у вкладці «Опції».",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = draftNick,
                        onValueChange = { if (it.length <= 40) draftNick = it },
                        label = { Text("Мій нік") },
                        placeholder = { Text("Напр.: Спостерігач Київ") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_dialog_nickname_input")
                    )
                    OutlinedButton(
                        onClick = {
                            showNicknameDialog = false
                            onOpenSettings()
                        },
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = RadarCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Відкрити в Налаштуваннях", color = RadarCyan)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateChatNickname(draftNick)
                        showNicknameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                    modifier = Modifier.testTag("chat_dialog_save_nickname")
                ) {
                    Text("Зберегти", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) {
                    Text("Скасувати", color = TextSecondary)
                }
            }
        )
    }

    if (showTargetPicker) {
        ModalBottomSheet(
            onDismissRequest = { showTargetPicker = false },
            containerColor = RadarSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Прикріпити активну ціль з радара",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(activeTargets.take(25), key = { it.id }) { target ->
                        Surface(
                            color = RadarSurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, target.threatType.color.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectPendingTarget(
                                        PendingSharedTarget(
                                            label = target.locationLabel,
                                            threatType = target.threatType,
                                            coordinate = target.coordinate,
                                            recommendedRoomId = ChatRoom.recommendForOblast(target.oblastId).id
                                        )
                                    )
                                    if (messageDraft.isBlank()) {
                                        messageDraft = "${target.threatType.labelRu}: ${target.locationLabel}"
                                    }
                                    showTargetPicker = false
                                }
                                .testTag("chat_pick_target_${target.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${target.threatType.labelRu} ×${target.quantity} • ${target.locationLabel}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = target.headingLabel?.let { "Курс: $it" } ?: target.latestSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = target.threatType.color,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "Обрати",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RadarCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isOwnMessage: Boolean,
    onJumpToTarget: (LatLon) -> Unit
) {
    val timeStr = remember(message.createdAt) {
        val ms = message.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        formatTimeHm(ms)
    }
    val bubbleBg = if (isOwnMessage) RadarSurfaceHighlight else RadarSurfaceElevated
    val bubbleBorder = if (isOwnMessage) RadarCyan.copy(alpha = 0.45f) else RadarBorderSubtle

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isOwnMessage) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            color = bubbleBg,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isOwnMessage) 18.dp else 4.dp,
                bottomEnd = if (isOwnMessage) 4.dp else 18.dp
            ),
            border = BorderStroke(1.dp, bubbleBorder),
            modifier = Modifier.widthIn(min = 140.dp, max = 340.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isOwnMessage) "Ви (${message.senderName})" else message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOwnMessage) RadarCyan else ThreatUavAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = TextMuted
                    )
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                val coord = message.attachmentCoordinate()
                if (coord != null) {
                    val threat = message.resolvedThreatType()
                    val accent = threat?.color ?: RadarCyan
                    Surface(
                        color = accent.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onJumpToTarget(coord) }
                            .testTag("chat_jump_target_${message.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.MyLocation,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = message.attachedTargetLabel ?: "Точка на мапі",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "На мапу",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }
                }
            }
        }
    }
}
