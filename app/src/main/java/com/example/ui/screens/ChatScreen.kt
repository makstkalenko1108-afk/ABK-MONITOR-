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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.ui.auth.GoogleSignInOutcome
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.isFirebaseConfigured
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutGoogle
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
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
            ChatAuthGateCard(
                isSigningIn = false,
                signInEnabled = false,
                authError = "Чат недоступний у цій збірці APK: не підключено конфігурацію Firebase (google-services.json).",
                pendingSharedTarget = pendingSharedTarget,
                onSignInClick = {}
            )
        } else {
            FirebaseReadyChatScreen(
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
private fun FirebaseReadyChatScreen(
    activeTargets: List<RadarTarget>,
    pendingSharedTarget: PendingSharedTarget?,
    onSelectPendingTarget: (PendingSharedTarget) -> Unit,
    onClearSharedTarget: () -> Unit,
    onJumpToTargetOnRadar: (LatLon) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(context)
        }
    }

    val user = currentUser
    if (user == null) {
        ChatAuthGateCard(
            isSigningIn = isSigningIn,
            signInEnabled = true,
            authError = authError,
            pendingSharedTarget = pendingSharedTarget,
            onSignInClick = {
                if (isSigningIn) return@ChatAuthGateCard
                scope.launch {
                    isSigningIn = true
                    authError = null
                    when (val outcome = onGoogleSignInClicked(context)) {
                        is GoogleSignInOutcome.Success -> isSigningIn = false
                        GoogleSignInOutcome.Cancelled -> isSigningIn = false
                        is GoogleSignInOutcome.Failed -> {
                            isSigningIn = false
                            authError = outcome.messageUk
                        }
                    }
                }
            }
        )
    } else {
        key(user.uid) {
            AuthenticatedChatContent(
                user = user,
                activeTargets = activeTargets,
                pendingSharedTarget = pendingSharedTarget,
                onSelectPendingTarget = onSelectPendingTarget,
                onClearSharedTarget = onClearSharedTarget,
                onJumpToTargetOnRadar = onJumpToTargetOnRadar,
                onSignOut = {
                    scope.launch {
                        signOutGoogle(context)
                    }
                }
            )
        }
    }
}

@Composable
private fun ChatAuthGateCard(
    isSigningIn: Boolean,
    signInEnabled: Boolean = true,
    authError: String?,
    pendingSharedTarget: PendingSharedTarget?,
    onSignInClick: () -> Unit
) {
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

                Text(
                    text = "Обмінюйтесь спостереженнями по регіонах, координуйте рух цілей у реальному часі та миттєво відкривайте мітки на радарі.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                if (pendingSharedTarget != null) {
                    Surface(
                        color = pendingSharedTarget.threatType.color.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pendingSharedTarget.threatType.color.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.GpsFixed,
                                contentDescription = null,
                                tint = pendingSharedTarget.threatType.color,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Готово до відправки: ${pendingSharedTarget.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }

                if (authError != null) {
                    Surface(
                        color = ThreatBallisticRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = authError,
                            style = MaterialTheme.typography.bodySmall,
                            color = ThreatBallisticRed,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Button(
                    onClick = onSignInClick,
                    enabled = signInEnabled && !isSigningIn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarCyan,
                        contentColor = RadarDeepBg
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("chat_google_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = RadarDeepBg,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Авторизація...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Увійти через Google", fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "Радар та карта працюють без авторизації. Вхід потрібен лише для захисту чату.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedChatContent(
    user: FirebaseUser,
    activeTargets: List<RadarTarget>,
    pendingSharedTarget: PendingSharedTarget?,
    onSelectPendingTarget: (PendingSharedTarget) -> Unit,
    onClearSharedTarget: () -> Unit,
    onJumpToTargetOnRadar: (LatLon) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val chatViewModel: ChatViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    repository = ChatRepository(context.applicationContext),
                    currentUserId = user.uid,
                    currentUserName = user.displayName
                        ?: user.email?.substringBefore('@')
                        ?: "Спостерігач ABK"
                )
            }
        }
    )
    val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()
    var messageDraft by remember { mutableStateOf("") }
    var showTargetPicker by remember { mutableStateOf(false) }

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
                        text = "${uiState.selectedRoom.subtitleUk} • ${chatViewModel.currentUserName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                color = RadarSurfaceHighlight,
                shape = CircleShape,
                border = BorderStroke(1.dp, RadarBorderSubtle)
            ) {
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Вийти з акаунта",
                        tint = TextSecondary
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
                                    onDelete = { chatViewModel.deleteMessage(msg.id) },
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
    onDelete: () -> Unit,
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
                    if (isOwnMessage) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Видалити",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable(onClick = onDelete)
                                .testTag("delete_message_${message.id}")
                        )
                    }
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
