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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiParsedMessageSuggestion
import com.example.data.firebase.CloudOperatorRepository
import com.example.data.firebase.UserRoleKind
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.model.MapErrorReport
import com.example.data.model.NeedsReviewMessageItem
import com.example.data.model.RadarTarget
import com.example.data.model.RejectedMessageItem
import com.example.data.model.ReviewStatus
import com.example.data.model.ThreatType
import com.example.ui.RadarUiState
import com.example.ui.auth.GoogleSignInAccountCard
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.formatTimeHm

@Composable
internal fun OperatorNeedsReviewTab(
    uiState: RadarUiState,
    onConfirmNeedsReview: (String, CityBoundary, String?, ThreatType?) -> Unit,
    onDismissNeedsReview: (String) -> Unit,
    onParseWithAi: (NeedsReviewMessageItem) -> Unit,
    onResolveMapReport: (String, String) -> Unit,
    onForcePromoteRejected: (RejectedMessageItem) -> Unit = {}
) {
    val pendingReviews = remember(uiState.needsReviewMessages) {
        uiState.needsReviewMessages.filter { it.status == ReviewStatus.PENDING }
    }
    val pendingReports = remember(uiState.mapErrorReports) {
        uiState.mapErrorReports.filter { it.status == "PENDING" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Черга на підтвердження (${pendingReviews.size})",
                style = MaterialTheme.typography.titleSmall,
                color = RadarCyan,
                fontWeight = FontWeight.Bold
            )
        }

        if (pendingReviews.isEmpty()) {
            item {
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Повідомлень із неясним населеним пунктом зараз немає.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(pendingReviews, key = { it.id }) { item ->
                NeedsReviewCard(
                    item = item,
                    aiSuggestion = uiState.aiParsedSuggestions[item.id],
                    isAiParsing = uiState.aiParsingMessageId == item.id,
                    activeTracks = uiState.allTargets.filter { !it.isSimulated },
                    onParseWithAi = { onParseWithAi(item) },
                    onConfirm = { city, trackId, threatType ->
                        onConfirmNeedsReview(item.id, city, trackId, threatType)
                    },
                    onDismiss = { onDismissNeedsReview(item.id) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Скарги глядачів «Помилка на карті» (${pendingReports.size})",
                style = MaterialTheme.typography.titleSmall,
                color = ThreatUavAmber,
                fontWeight = FontWeight.Bold
            )
        }

        if (pendingReports.isEmpty()) {
            item {
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Активних звернень про неточність на мапі немає.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(uiState.mapErrorReports, key = { it.id }) { report ->
                MapErrorReportCard(
                    report = report,
                    onResolve = { onResolveMapReport(report.id, "RESOLVED") },
                    onDismiss = { onResolveMapReport(report.id, "DISMISSED") }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Відхилені системою (новини / шум) (${uiState.rejectedMessages.size})",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
                fontWeight = FontWeight.Bold
            )
        }

        if (uiState.rejectedMessages.isEmpty()) {
            item {
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Відхилених новинних чи шумових постів зараз немає.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(uiState.rejectedMessages.take(30), key = { "rej_${it.id}" }) { rej ->
                RejectedMessageCard(
                    item = rej,
                    onForcePromote = { onForcePromoteRejected(rej) }
                )
            }
        }
    }
}

@Composable
private fun RejectedMessageCard(
    item: RejectedMessageItem,
    onForcePromote: () -> Unit
) {
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "@${item.channelUsername} • ${formatTimeHm(item.timestampMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = RadarCyan,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = ThreatUavAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = item.reasonLabelUk.ifBlank { item.reasonCode },
                        style = MaterialTheme.typography.labelSmall,
                        color = ThreatUavAmber,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = item.rawText,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            OutlinedButton(
                onClick = onForcePromote,
                border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.65f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("force_promote_rejected_${item.id}")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = RadarGreen, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Усе ж ціль", color = RadarGreen, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NeedsReviewCard(
    item: NeedsReviewMessageItem,
    aiSuggestion: AiParsedMessageSuggestion?,
    isAiParsing: Boolean,
    activeTracks: List<RadarTarget>,
    onParseWithAi: () -> Unit,
    onConfirm: (CityBoundary, String?, ThreatType?) -> Unit,
    onDismiss: () -> Unit
) {
    var cityQuery by remember(item.id) { mutableStateOf("") }
    var pickedCity by remember(item.id) { mutableStateOf<CityBoundary?>(null) }
    var selectedTrackId by remember(item.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(aiSuggestion?.cityId) {
        val suggestedId = aiSuggestion?.cityId ?: return@LaunchedEffect
        val city = CityGazetteerData.findCityById(suggestedId) ?: return@LaunchedEffect
        pickedCity = city
        cityQuery = city.nameUk
        selectedTrackId = aiSuggestion.suggestedTrackId
    }

    val suggestions = remember(cityQuery) {
        val q = cityQuery.trim().lowercase()
        if (q.length < 2) emptyList()
        else CityGazetteerData.cities.filter {
            it.nameUk.lowercase().contains(q) || it.nameRu.lowercase().contains(q)
        }.take(5)
    }

    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "@${item.channelUsername} • ${formatTimeHm(item.timestampMillis)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = RadarCyan,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = onParseWithAi,
                    enabled = !isAiParsing,
                    border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_parse_review_${item.id}")
                ) {
                    if (isAiParsing) {
                        CircularProgressIndicator(color = RadarAmber, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = RadarAmber, modifier = Modifier.size(14.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ІІ-розбір", color = RadarAmber, style = MaterialTheme.typography.labelSmall)
                }
            }

            Text(item.rawText, style = MaterialTheme.typography.bodySmall, color = TextPrimary)

            aiSuggestion?.let { sug ->
                Surface(
                    color = RadarCyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "ІІ-підказка: ${sug.cityNameUk ?: "не знайдено"} (${sug.threatType.labelRu}) — ${sug.confidenceReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarCyan,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            OutlinedTextField(
                value = cityQuery,
                onValueChange = { q ->
                    cityQuery = q
                    pickedCity = CityGazetteerData.cities.firstOrNull {
                        it.nameUk.equals(q.trim(), ignoreCase = true) || it.nameRu.equals(q.trim(), ignoreCase = true)
                    }
                },
                label = { Text("Прив'язати до міста / села *") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = RadarCyan) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedBorderColor = RadarCyan,
                    unfocusedBorderColor = RadarBorderSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("review_city_input_${item.id}")
            )

            if (suggestions.isNotEmpty() && pickedCity?.nameUk != cityQuery) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { c ->
                        FilterChip(
                            selected = pickedCity?.id == c.id,
                            onClick = {
                                pickedCity = c
                                cityQuery = c.nameUk
                            },
                            label = { Text(c.nameUk) }
                        )
                    }
                }
            }

            if (activeTracks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedTrackId == null,
                        onClick = { selectedTrackId = null },
                        label = { Text("Новий трек") }
                    )
                    activeTracks.take(4).forEach { tr ->
                        FilterChip(
                            selected = selectedTrackId == tr.id,
                            onClick = { selectedTrackId = tr.id },
                            label = { Text("До: ${tr.locationLabel}") }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val city = pickedCity ?: suggestions.firstOrNull() ?: return@Button
                        onConfirm(city, selectedTrackId, aiSuggestion?.threatType ?: item.threatType)
                    },
                    enabled = (pickedCity ?: suggestions.firstOrNull()) != null,
                    colors = ButtonDefaults.buttonColors(containerColor = RadarGreen, contentColor = RadarDeepBg),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("review_confirm_${item.id}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("На мапу", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("review_dismiss_${item.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Відхилити", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun MapErrorReportCard(
    report: MapErrorReport,
    onResolve: () -> Unit,
    onDismiss: () -> Unit
) {
    val isPending = report.status == "PENDING"
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isPending) ThreatUavAmber.copy(alpha = 0.65f) else RadarBorderSubtle)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = ThreatUavAmber, modifier = Modifier.size(15.dp))
                    Text(report.locationLabel, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                Text(
                    text = if (isPending) "ОЧІКУЄ" else report.status,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (isPending) ThreatUavAmber else RadarGreen
                )
            }
            Text(report.comment, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
                text = "Від: ${report.reportedByName.ifBlank { "Користувач" }} • ${formatTimeHm(report.createdAtMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            if (isPending) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onResolve,
                        colors = ButtonDefaults.buttonColors(containerColor = RadarGreen, contentColor = RadarDeepBg),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("resolve_map_report_${report.id}")
                    ) {
                        Text("Виправлено", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dismiss_map_report_${report.id}")
                    ) {
                        Text("Відхилити", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun OperatorAdminTab(
    uiState: RadarUiState,
    onClaimMainAdmin: (String) -> Unit,
    onUpdateAdminCode: (String) -> Unit,
    onGoogleSignIn: () -> Unit = {},
    onGoogleSignOut: () -> Unit = {},
    onAssignUserRole: (String, UserRoleKind, String, String) -> Unit = { _, _, _, _ -> }
) {
    var claimCode by remember { mutableStateOf("") }
    var newAdminCode by remember { mutableStateOf("") }
    val isMainAdmin = uiState.currentUserRole == UserRoleKind.MAIN_ADMIN
    val evalNowMs = uiState.presenceEvalNowMillis
    val activeOnlineCount = remember(uiState.onlineOperators, evalNowMs) {
        uiState.onlineOperators.count { op ->
            CloudOperatorRepository.isPresenceActive(op, evalNowMs)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Cloud Google Account & Role Card
        item {
            GoogleSignInAccountCard(
                authSession = uiState.authSession,
                role = uiState.currentUserRole,
                isLoading = uiState.isAuthLoading,
                authError = uiState.authError,
                onSignIn = onGoogleSignIn,
                onSignOut = onGoogleSignOut
            )
        }

        // 1. Main Admin ("узшник") Claim & Code Management Card
        item {
            Surface(
                color = RadarSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (isMainAdmin) RadarAmber.copy(alpha = 0.75f) else RadarBorderBright)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = RadarAmber)
                        Text("Головний адмін («узшник»)", style = MaterialTheme.typography.titleMedium, color = RadarAmber, fontWeight = FontWeight.Bold)
                    }

                    if (!isMainAdmin) {
                        Text(
                            text = "Поточний статус: ${uiState.currentUserRole.labelUk}. Введіть секретний ключ для підтвердження Головного адміна.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = claimCode,
                            onValueChange = { claimCode = it },
                            label = { Text("Ключ Головного адміна") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = RadarAmber,
                                unfocusedBorderColor = RadarBorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("claim_main_admin_input")
                        )
                        Button(
                            onClick = {
                                onClaimMainAdmin(claimCode)
                                claimCode = ""
                            },
                            enabled = claimCode.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = RadarAmber, contentColor = RadarDeepBg),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("claim_main_admin_button")
                        ) {
                            Text("Підтвердити Головного адміна", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Surface(
                            color = RadarAmber.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = RadarAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Статус: Головний адмін «узшник» (неприкосновенний захист акаунта)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RadarAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.5f))
                        Text("Зміна секретного коду доступу", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        OutlinedTextField(
                            value = newAdminCode,
                            onValueChange = { newAdminCode = it },
                            label = { Text("Новий код доступу (мін. 6 символів)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = RadarCyan,
                                unfocusedBorderColor = RadarBorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_admin_code_input")
                        )
                        Button(
                            onClick = {
                                onUpdateAdminCode(newAdminCode)
                                newAdminCode = ""
                            },
                            enabled = newAdminCode.trim().length >= 6,
                            colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("update_admin_code_button")
                        ) {
                            Text("Оновити код доступу", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Online Operators Presence (visible strictly for MAIN_ADMIN)
        if (isMainAdmin) {
            item {
                Text(
                    text = "Оператори онлайн ($activeOnlineCount / ${uiState.onlineOperators.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = RadarGreen,
                    fontWeight = FontWeight.Bold
                )
            }
            if (uiState.authSession == null) {
                item {
                    Text(
                        text = "Увійдіть через Google, щоб бачити живий список операторів у хмарі.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else if (uiState.onlineOperators.isEmpty()) {
                item {
                    Text(
                        text = "Активних сесій у базі ще немає.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                items(uiState.onlineOperators, key = { it.uid }) { op ->
                    val isActiveNow = CloudOperatorRepository.isPresenceActive(op, evalNowMs)
                    val statusColor = if (isActiveNow) RadarGreen else TextSecondary
                    val statusLabel = if (isActiveNow) "Онлайн" else "Неактивний"
                    val roleLabel = runCatching { UserRoleKind.valueOf(op.role).labelUk }.getOrElse { op.role }
                    val loginTimeText = if (op.connectedAtMillis > 0L) formatTimeHm(op.connectedAtMillis) else "—"
                    val lastSeenText = if (op.lastSeenMillis > 0L) formatTimeHm(op.lastSeenMillis) else "—"

                    Surface(
                        color = RadarSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isActiveNow) RadarGreen.copy(alpha = 0.5f) else RadarBorderSubtle
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                                .testTag("operator_presence_${op.uid}"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Text(
                                        text = op.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    color = statusColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "$roleLabel • екран: ${op.activeScreen.ifBlank { "radar" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Вхід: $loginTimeText • Активність: $lastSeenText",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = RadarCyan
                            )
                        }
                    }
                }
            }

            // 2b. Cloud Presence Entry/Exit Log
            item {
                Text(
                    text = "Журнал входів / виходів (${uiState.presenceLog.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = RadarCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            if (uiState.presenceLog.isEmpty()) {
                item {
                    Text(
                        text = "Подій підключення / відключення ще немає.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                items(uiState.presenceLog.take(25), key = { it.id }) { pLog ->
                    val isOnlineEvt = pLog.event == "ONLINE"
                    val evtColor = if (isOnlineEvt) RadarGreen else ThreatUavAmber
                    Surface(
                        color = RadarSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${pLog.name} • ${if (isOnlineEvt) "УВІЙШОВ" else "ВИЙШОВ"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = evtColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${pLog.role} • екран: ${pLog.screen.ifBlank { "radar" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Text(
                                text = formatTimeHm(pLog.timestampMillis),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // 2c. Role Assignment Management (Firestore /roles)
            if (uiState.managedRoles.isNotEmpty()) {
                item {
                    Text(
                        text = "Керування ролями команди (${uiState.managedRoles.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = RadarAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(uiState.managedRoles, key = { it.uid }) { userRole ->
                    val isTargetMainAdmin = userRole.role == UserRoleKind.MAIN_ADMIN.name
                    Surface(
                        color = RadarSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = userRole.displayName.ifBlank { userRole.email.ifBlank { userRole.uid.take(10) } },
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "${userRole.email.ifBlank { userRole.uid }} • Поточна роль: ${userRole.role}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            if (!isTargetMainAdmin) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(UserRoleKind.USER, UserRoleKind.OPERATOR, UserRoleKind.ADMIN).forEach { opt ->
                                        val selected = userRole.role == opt.name
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                onAssignUserRole(
                                                    userRole.uid,
                                                    opt,
                                                    userRole.email,
                                                    userRole.displayName
                                                )
                                            },
                                            label = { Text(opt.name) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                                                selectedLabelColor = RadarCyan
                                            ),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Operator Audit Log (visible for MAIN_ADMIN)
        if (isMainAdmin) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = RadarAmber, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Журнал дій операторів (${uiState.auditLog.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = RadarAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (uiState.auditLog.isEmpty()) {
                item {
                    Text(
                        text = "Записів у журналі дій поки що немає.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                items(uiState.auditLog.take(30), key = { it.id }) { entry ->
                    Surface(
                        color = RadarSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "${entry.actorName} • ${entry.action}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RadarCyan
                                )
                                Text(
                                    text = formatTimeHm(entry.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextSecondary
                                )
                            }
                            Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        }
                    }
                }
            }
        }
    }
}
