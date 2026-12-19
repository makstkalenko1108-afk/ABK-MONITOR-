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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.firebase.UserRoleKind
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.model.DisputeResolutionStatus
import com.example.data.model.DisputedMessageItem
import com.example.data.model.MotionCue
import com.example.data.model.NeedsReviewMessageItem
import com.example.data.model.RadarTarget
import com.example.data.model.RejectedMessageItem
import com.example.data.model.TargetSourceKind
import com.example.data.model.ThreatType
import com.example.ui.RadarUiState
import com.example.ui.components.TargetLegendGlyph
import com.example.ui.components.resolveThreatColor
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.formatTimeHm
import kotlin.math.roundToInt

private enum class OperatorStatusAction(val label: String, val color: Color) {
    IN_FLIGHT("У повітрі", RadarAmber),
    FALLING("Падає", ThreatUavAmber),
    DOWNED("Збито", RadarGreen),
    PVO_WORK("Працює ППО", RadarCyan),
    EXPLOSION("Вибух / Приліт", ThreatBallisticRed)
}

private val OperatorThreatOptions = listOf(
    ThreatType.UAV,
    ThreatType.REACTIVE_UAV,
    ThreatType.RECON_DRONE,
    ThreatType.CRUISE_MISSILE,
    ThreatType.BALLISTIC,
    ThreatType.CAB_GLIDE_BOMB,
    ThreatType.AVIATION,
    ThreatType.HELICOPTER
)

@Composable
fun OperatorConsoleScreen(
    uiState: RadarUiState,
    initialEditTarget: RadarTarget?,
    onClearInitialEdit: () -> Unit,
    onSaveTarget: (target: RadarTarget, notes: String, isExplosion: Boolean, isAirDefense: Boolean) -> Unit,
    onDeleteManualTarget: (String) -> Unit,
    onResolveDispute: (String, DisputeResolutionStatus) -> Unit,
    onLocateOnMap: (RadarTarget) -> Unit,
    onBackToRadar: () -> Unit,
    isUnlocked: Boolean = true,
    onUnlock: (String) -> Boolean = { true },
    onLock: () -> Unit = {},
    onAppendWaypoint: (String, CityBoundary, CityBoundary?, Int?, String) -> Unit = { _, _, _, _, _ -> },
    onMergeTracks: (String, String) -> Unit = { _, _ -> },
    onSplitTrack: (String) -> Unit = {},
    onSoftDeleteTrack: (String) -> Unit = {},
    onUndoSoftDelete: () -> Unit = {},
    onClearLastDeletedUndo: () -> Unit = {},
    onConfirmNeedsReview: (String, CityBoundary, String?, ThreatType?) -> Unit = { _, _, _, _ -> },
    onDismissNeedsReview: (String) -> Unit = {},
    onParseNeedsReviewWithAi: (NeedsReviewMessageItem) -> Unit = {},
    onCheckAiMergeSuggestion: () -> Unit = {},
    onDismissAiMergeSuggestion: () -> Unit = {},
    onResolveMapErrorReport: (String, String) -> Unit = { _, _ -> },
    onForcePromoteRejected: (RejectedMessageItem) -> Unit = {},
    onClaimMainAdmin: (String) -> Unit = {},
    onUpdateAdminCode: (String) -> Unit = {},
    onGoogleSignIn: () -> Unit = {},
    onGoogleSignOut: () -> Unit = {},
    onAssignUserRole: (String, UserRoleKind, String, String) -> Unit = { _, _, _, _ -> },
    onUpdateReactiveTriggerWords: (List<String>) -> Unit = {},
    onUpdateTargetSpeedsByType: (Map<String, Int>) -> Unit = {},
    onSetIconSetVariant: (com.example.data.model.IconSetVariant) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!isUnlocked) {
        OperatorAccessGate(
            onUnlock = onUnlock,
            onBackToRadar = onBackToRadar,
            modifier = modifier
        )
        return
    }

    var activeTab by remember { mutableIntStateOf(0) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var appendToTrackTarget by remember { mutableStateOf<RadarTarget?>(null) }
    var mergeSourceTrack by remember { mutableStateOf<RadarTarget?>(null) }
    var selectedCity by remember { mutableStateOf<CityBoundary?>(null) }
    var cityQuery by remember { mutableStateOf("") }
    var destCity by remember { mutableStateOf<CityBoundary?>(null) }
    var destQuery by remember { mutableStateOf("") }
    var selectedThreat by remember { mutableStateOf(ThreatType.UAV) }
    var quantity by remember { mutableIntStateOf(1) }
    var altitudeText by remember { mutableStateOf("280") }
    var speedText by remember { mutableStateOf("185") }
    var statusAction by remember { mutableStateOf(OperatorStatusAction.IN_FLIGHT) }
    var notesText by remember { mutableStateOf("") }

    fun loadTargetForEdit(tgt: RadarTarget) {
        editingId = tgt.id
        val foundCity = tgt.cityId?.let { CityGazetteerData.findCityById(it) }
            ?: CityGazetteerData.cities.minByOrNull { GeoMath.distanceKm(it.center, tgt.coordinate) }
        selectedCity = foundCity
        cityQuery = foundCity?.nameUk ?: tgt.locationLabel
        val foundDest = tgt.targetCityId?.let { CityGazetteerData.findCityById(it) }
        destCity = foundDest
        destQuery = foundDest?.nameUk ?: tgt.destinationLabel.orEmpty()
        selectedThreat = tgt.threatType
        quantity = tgt.quantity.coerceIn(1, 50)
        altitudeText = tgt.effectiveAltitudeMeters.toString()
        speedText = tgt.calculatedSpeedKmh.coerceAtLeast(tgt.threatType.estimatedSpeedKmh).toString()
        statusAction = when {
            tgt.isFalling -> OperatorStatusAction.FALLING
            tgt.isDowned -> OperatorStatusAction.DOWNED
            else -> OperatorStatusAction.IN_FLIGHT
        }
        notesText = tgt.latestSummary
        activeTab = 0
    }

    LaunchedEffect(isUnlocked, initialEditTarget?.id) {
        if (isUnlocked && initialEditTarget != null) {
            loadTargetForEdit(initialEditTarget)
            onClearInitialEdit()
        }
    }

    fun resetForm() {
        editingId = null
        appendToTrackTarget = null
        selectedCity = null
        cityQuery = ""
        destCity = null
        destQuery = ""
        selectedThreat = ThreatType.UAV
        quantity = 1
        altitudeText = ThreatType.UAV.defaultAltitudeMeters.toString()
        speedText = ThreatType.UAV.estimatedSpeedKmh.toString()
        statusAction = OperatorStatusAction.IN_FLIGHT
        notesText = ""
    }

    val citySuggestions = remember(cityQuery) {
        val q = cityQuery.trim().lowercase()
        if (q.length < 2) emptyList()
        else CityGazetteerData.cities.filter { city ->
            city.nameUk.lowercase().contains(q) ||
                city.nameRu.lowercase().contains(q) ||
                city.aliases.any { it.contains(q) }
        }.take(6)
    }

    val destSuggestions = remember(destQuery) {
        val q = destQuery.trim().lowercase()
        if (q.length < 2) emptyList()
        else CityGazetteerData.cities.filter { city ->
            city.nameUk.lowercase().contains(q) ||
                city.nameRu.lowercase().contains(q) ||
                city.aliases.any { it.contains(q) }
        }.take(5)
    }

    val pendingDisputes = uiState.pendingDisputesCount
    val pendingReviewAndReports = uiState.pendingNeedsReviewCount + uiState.pendingMapReportsCount

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RadarDeepBg)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Header Bar
        Surface(
            color = RadarSurface,
            border = BorderStroke(1.dp, RadarBorderSubtle)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onBackToRadar,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("operator_back_to_radar_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "На радар",
                                tint = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Пульт оператора",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = RadarGreen.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = if (uiState.currentUserRole == UserRoleKind.MAIN_ADMIN) "УЗШНИК" else "АБК ОПЕРАТОР",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (uiState.currentUserRole == UserRoleKind.MAIN_ADMIN) RadarAmber else RadarGreen,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Цілі, добір маршрутів, перевірка та ролі команди",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onLock,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("operator_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Заблокувати панель оператора",
                            tint = RadarAmber
                        )
                    }
                }

                // 4 Scrollable Tabs: Пульт / Перевірка / Спори / Адмін
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OperatorTabChip(
                        label = "Пульт (${uiState.allTargets.size})",
                        icon = Icons.Default.Person,
                        selected = activeTab == 0,
                        accent = RadarGreen,
                        onClick = { activeTab = 0 },
                        testTag = "operator_tab_targets"
                    )
                    OperatorTabChip(
                        label = if (pendingReviewAndReports > 0) "Перевірка ($pendingReviewAndReports)" else "Перевірка",
                        icon = Icons.Default.FactCheck,
                        selected = activeTab == 1,
                        accent = if (pendingReviewAndReports > 0) RadarCyan else TextSecondary,
                        onClick = { activeTab = 1 },
                        testTag = "operator_tab_review"
                    )
                    OperatorTabChip(
                        label = if (pendingDisputes > 0) "Спори ($pendingDisputes)" else "Спори",
                        icon = Icons.Default.Gavel,
                        selected = activeTab == 2,
                        accent = if (pendingDisputes > 0) ThreatUavAmber else RadarCyan,
                        onClick = { activeTab = 2 },
                        testTag = "operator_tab_moderation"
                    )
                    OperatorTabChip(
                        label = "Адмін",
                        icon = Icons.Default.AdminPanelSettings,
                        selected = activeTab == 3,
                        accent = RadarAmber,
                        onClick = { activeTab = 3 },
                        testTag = "operator_tab_admin"
                    )
                }
            }
        }

        when (activeTab) {
            0 -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.lastDeletedTrackId != null) {
                    item {
                        Surface(
                            color = RadarAmber.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Ціль прибрано з мапи", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = onUndoSoftDelete, modifier = Modifier.testTag("operator_undo_delete")) {
                                        Icon(Icons.Default.Undo, contentDescription = null, tint = RadarAmber, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Скасувати", color = RadarAmber, fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(onClick = onClearLastDeletedUndo, modifier = Modifier.minimumInteractiveComponentSize()) {
                                        Icon(Icons.Default.Close, contentDescription = "Закрити", tint = TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                uiState.aiMergeSuggestion?.let { mergeSug ->
                    item {
                        Surface(
                            color = RadarCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.75f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Схоже на ту саму ціль — об'єднати?",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RadarCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(mergeSug.title, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Text(mergeSug.reason, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onMergeTracks(mergeSug.primaryTrackId, mergeSug.secondaryTrackId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_merge_confirm")
                                    ) {
                                        Text("Об'єднати", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = onDismissAiMergeSuggestion,
                                        border = BorderStroke(1.dp, RadarBorderSubtle),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Ігнорувати", color = TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                mergeSourceTrack?.let { src ->
                    item {
                        Surface(
                            color = ThreatUavAmber.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.75f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Оберіть другу ціль у списку нижче для злиття з «${src.locationLabel}»",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ThreatUavAmber,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { mergeSourceTrack = null }) {
                                    Text("Скасувати", color = TextSecondary)
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        color = RadarSurfaceElevated,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RadarBorderBright)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        appendToTrackTarget != null -> "Наступна точка для: ${appendToTrackTarget!!.locationLabel}"
                                        editingId != null -> "Редагування цілі на планшеті"
                                        else -> "Нова ціль / подія за містом"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = when {
                                        appendToTrackTarget != null -> RadarCyan
                                        editingId != null -> RadarAmber
                                        else -> RadarGreen
                                    },
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (editingId != null || appendToTrackTarget != null) {
                                    TextButton(onClick = { resetForm() }) {
                                        Text("Скасувати", color = ThreatBallisticRed)
                                    }
                                }
                            }

                            // 1. Primary Settlement / City Picker
                            OutlinedTextField(
                                value = cityQuery,
                                onValueChange = { q ->
                                    cityQuery = q
                                    val exact = CityGazetteerData.cities.firstOrNull {
                                        it.nameUk.equals(q.trim(), ignoreCase = true) ||
                                            it.nameRu.equals(q.trim(), ignoreCase = true)
                                    }
                                    if (exact != null) selectedCity = exact
                                },
                                label = { Text("Місто / село або район Києва *") },
                                placeholder = { Text("Напр.: Бровари, Троєщина, Харків, Ірпінь") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = RadarCyan) },
                                singleLine = true,
                                colors = operatorFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("operator_city_input")
                            )

                            if (citySuggestions.isNotEmpty() && selectedCity?.nameUk != cityQuery) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    citySuggestions.forEach { city ->
                                        Surface(
                                            color = RadarSurfaceHighlight,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, RadarBorderSubtle),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    selectedCity = city
                                                    cityQuery = city.nameUk
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(city.nameUk, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    text = "${String.format(java.util.Locale.US, "%.2f", city.center.lat)}, ${String.format(java.util.Locale.US, "%.2f", city.center.lon)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = RadarCyan
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Destination City (auto-heading)
                            OutlinedTextField(
                                value = destQuery,
                                onValueChange = { q ->
                                    destQuery = q
                                    destCity = CityGazetteerData.cities.firstOrNull {
                                        it.nameUk.equals(q.trim(), ignoreCase = true) ||
                                            it.nameRu.equals(q.trim(), ignoreCase = true)
                                    }
                                },
                                label = { Text("Курсом на (опціонально)") },
                                placeholder = { Text("Напр.: Київ, Житомир, Полтава") },
                                singleLine = true,
                                colors = operatorFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("operator_destination_input")
                            )

                            if (destSuggestions.isNotEmpty() && destCity?.nameUk != destQuery) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    destSuggestions.forEach { dc ->
                                        Surface(
                                            color = RadarSurfaceHighlight,
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.5f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                    destCity = dc
                                                    destQuery = dc.nameUk
                                                }
                                        ) {
                                            Text(
                                                text = "→ ${dc.nameUk}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RadarCyan,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Threat Type selector (vector icon row, >= 48.dp touch targets)
                            Text("Тип цілі", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val cbMode = uiState.settings.colorblindMode
                                OperatorThreatOptions.forEach { type ->
                                    val selected = selectedThreat == type
                                    val typeColor = resolveThreatColor(type, cbMode)
                                    Surface(
                                        color = if (selected) typeColor.copy(alpha = 0.22f) else RadarSurfaceHighlight,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) typeColor else RadarBorderSubtle),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                selectedThreat = type
                                                altitudeText = type.defaultAltitudeMeters.toString()
                                                speedText = type.estimatedSpeedKmh.toString()
                                            }
                                            .testTag("operator_type_${type.name}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            TargetLegendGlyph(
                                                threatType = type,
                                                colorblindMode = cbMode,
                                                isLightSurface = false,
                                                glyphSize = 28.dp
                                            )
                                            Text(
                                                text = type.shortCode,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) typeColor else TextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            // 4. Quantity + Altitude + Speed
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = RadarSurfaceHighlight,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RadarBorderSubtle)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    ) {
                                        IconButton(
                                            onClick = { if (quantity > 1) quantity-- },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = "Менше", tint = TextPrimary)
                                        }
                                        Text(
                                            text = "×$quantity",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = RadarAmber
                                        )
                                        IconButton(
                                            onClick = { if (quantity < 50) quantity++ },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "Більше", tint = TextPrimary)
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = altitudeText,
                                    onValueChange = { v -> altitudeText = v.filter { it.isDigit() }.take(6) },
                                    label = { Text("Висота (м)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = operatorFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedTextField(
                                    value = speedText,
                                    onValueChange = { v -> speedText = v.filter { it.isDigit() }.take(5) },
                                    label = { Text("Швидк.") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = operatorFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // 5. Status Action Selector
                            Text("Поточний статус / подія", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OperatorStatusAction.entries.forEach { act ->
                                    val selected = statusAction == act
                                    Surface(
                                        color = if (selected) act.color.copy(alpha = 0.22f) else RadarSurfaceHighlight,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (selected) act.color else RadarBorderSubtle),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { statusAction = act }
                                    ) {
                                        Text(
                                            text = act.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) act.color else TextSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = notesText,
                                onValueChange = { notesText = it.take(180) },
                                label = { Text("Коментар / зведення") },
                                placeholder = { Text("Напр.: Пройшов Бровари, іде на Лісовий масив") },
                                maxLines = 2,
                                colors = operatorFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )

                            val resolvedCity = selectedCity ?: citySuggestions.firstOrNull()
                            Button(
                                onClick = {
                                    val city = resolvedCity ?: return@Button
                                    val resolvedDest = destCity ?: destSuggestions.firstOrNull()
                                    val appendTarget = appendToTrackTarget
                                    if (appendTarget != null) {
                                        onAppendWaypoint(
                                            appendTarget.id,
                                            city,
                                            resolvedDest,
                                            altitudeText.toIntOrNull(),
                                            notesText
                                        )
                                        resetForm()
                                        return@Button
                                    }
                                    val now = System.currentTimeMillis()
                                    val headingDeg = resolvedDest?.let { GeoMath.bearingDegrees(city.center, it.center) }
                                    val cue = when {
                                        statusAction == OperatorStatusAction.FALLING -> MotionCue.FALLING
                                        resolvedDest != null -> MotionCue.TOWARD_ARROW_FIRST
                                        else -> MotionCue.NEXT_CITY_FLY_FIRST
                                    }
                                    val id = editingId ?: "manual_${city.id}_$now"
                                    val tgt = RadarTarget(
                                        id = id,
                                        threatType = selectedThreat,
                                        quantity = quantity,
                                        coordinate = city.center,
                                        oblastId = city.oblastId,
                                        raionId = city.raionId,
                                        cityId = city.id,
                                        targetCityId = resolvedDest?.id,
                                        locationLabel = city.nameUk,
                                        destinationLabel = resolvedDest?.nameUk,
                                        headingDegrees = headingDeg,
                                        headingLabel = resolvedDest?.let { "→ ${it.nameUk}" },
                                        waypoints = listOf(city.center),
                                        waypointLabels = listOf(city.nameUk),
                                        waypointTimestampsMillis = listOf(now),
                                        firstSeenMillis = now,
                                        lastSeenMillis = now,
                                        confidence = 0.99f,
                                        corroboratingChannels = listOf("Оператор"),
                                        latestSummary = notesText.ifBlank { "${selectedThreat.labelRu}: ${city.nameUk} (${statusAction.label})" },
                                        isDowned = statusAction == OperatorStatusAction.DOWNED,
                                        downedAtMillis = if (statusAction == OperatorStatusAction.DOWNED) now else null,
                                        calculatedSpeedKmh = speedText.toIntOrNull() ?: selectedThreat.estimatedSpeedKmh,
                                        sourceKind = TargetSourceKind.OPERATOR_HUMAN,
                                        altitudeMeters = altitudeText.toIntOrNull() ?: selectedThreat.defaultAltitudeMeters,
                                        isFalling = statusAction == OperatorStatusAction.FALLING,
                                        fallingAtMillis = if (statusAction == OperatorStatusAction.FALLING) now else null,
                                        motionCue = cue
                                    )
                                    onSaveTarget(
                                        tgt,
                                        notesText,
                                        statusAction == OperatorStatusAction.EXPLOSION,
                                        statusAction == OperatorStatusAction.PVO_WORK
                                    )
                                    resetForm()
                                },
                                enabled = resolvedCity != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (appendToTrackTarget != null) RadarCyan else RadarGreen,
                                    contentColor = RadarDeepBg
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("operator_submit_target_button")
                            ) {
                                Text(
                                    text = when {
                                        appendToTrackTarget != null -> "Додати точку до маршруту"
                                        editingId != null -> "Зберегти зміни"
                                        else -> "Поставити"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (uiState.manualTargets.isNotEmpty()) {
                    item {
                        Text(
                            text = "Ручні цілі оператора (${uiState.manualTargets.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = RadarGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(uiState.manualTargets, key = { "man_${it.id}" }) { mt ->
                        OperatorTargetRow(
                            target = mt,
                            isManual = true,
                            onEdit = { loadTargetForEdit(mt) },
                            onLocate = { onLocateOnMap(mt) },
                            onDelete = { onDeleteManualTarget(mt.id) }
                        )
                    }
                }

                if (uiState.allTargets.size >= 2) {
                    item {
                        OutlinedButton(
                            onClick = onCheckAiMergeSuggestion,
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("operator_ai_merge_check_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Перевірити схожі треки (ІІ-злиття)", color = RadarCyan)
                        }
                    }
                }

                if (uiState.allTargets.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Усі активні цілі в небі (${uiState.allTargets.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = RadarAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(uiState.allTargets, key = { "live_${it.id}" }) { t ->
                        OperatorTargetRow(
                            target = t,
                            isManual = t.sourceKind == TargetSourceKind.OPERATOR_HUMAN && uiState.manualTargets.any { it.id == t.id },
                            isMergeSource = mergeSourceTrack?.id == t.id,
                            isMergeSelectionActive = mergeSourceTrack != null,
                            onEdit = { loadTargetForEdit(t) },
                            onLocate = { onLocateOnMap(t) },
                            onAppendWaypoint = {
                                appendToTrackTarget = t
                                editingId = null
                                selectedThreat = t.threatType
                                altitudeText = t.effectiveAltitudeMeters.toString()
                            },
                            onMergeAction = {
                                val src = mergeSourceTrack
                                if (src == null) {
                                    mergeSourceTrack = t
                                } else if (src.id == t.id) {
                                    mergeSourceTrack = null
                                } else {
                                    onMergeTracks(src.id, t.id)
                                    mergeSourceTrack = null
                                }
                            },
                            onSplitAction = if (t.waypoints.size >= 2) {
                                { onSplitTrack(t.id) }
                            } else null,
                            onSoftDelete = { onSoftDeleteTrack(t.id) },
                            onDelete = if (uiState.manualTargets.any { it.id == t.id }) {
                                { onDeleteManualTarget(t.id) }
                            } else null
                        )
                    }
                }
            }
            }
            1 -> OperatorNeedsReviewTab(
                uiState = uiState,
                onConfirmNeedsReview = onConfirmNeedsReview,
                onDismissNeedsReview = onDismissNeedsReview,
                onParseWithAi = onParseNeedsReviewWithAi,
                onResolveMapReport = onResolveMapErrorReport,
                onForcePromoteRejected = onForcePromoteRejected
            )
            2 -> {
                // Disputes Moderation Queue Tab
                if (uiState.disputedMessages.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = RadarSurfaceElevated,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, RadarBorderSubtle)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Gavel, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(32.dp))
                                Text(
                                    text = "Спірних повідомлень немає",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Коли два Telegram-канали розходяться у типі або секторі цілі, конфлікт з'явиться тут для модерації.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.disputedMessages, key = { it.id }) { disp ->
                            DisputeModerationCard(
                                dispute = disp,
                                onApproveA = { onResolveDispute(disp.id, DisputeResolutionStatus.APPROVED_A) },
                                onApproveB = { onResolveDispute(disp.id, DisputeResolutionStatus.APPROVED_B) },
                                onDismiss = { onResolveDispute(disp.id, DisputeResolutionStatus.DISMISSED) }
                            )
                        }
                    }
                }
            }
            3 -> Column(modifier = Modifier.fillMaxSize()) {
                AdminTargetTuningCard(
                    uiState = uiState,
                    onUpdateReactiveTriggerWords = onUpdateReactiveTriggerWords,
                    onUpdateTargetSpeedsByType = onUpdateTargetSpeedsByType,
                    onSetIconSetVariant = onSetIconSetVariant
                )
                Box(modifier = Modifier.weight(1f)) {
                    OperatorAdminTab(
                        uiState = uiState,
                        onClaimMainAdmin = onClaimMainAdmin,
                        onUpdateAdminCode = onUpdateAdminCode,
                        onGoogleSignIn = onGoogleSignIn,
                        onGoogleSignOut = onGoogleSignOut,
                        onAssignUserRole = onAssignUserRole
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminTargetTuningCard(
    uiState: RadarUiState,
    onUpdateReactiveTriggerWords: (List<String>) -> Unit,
    onUpdateTargetSpeedsByType: (Map<String, Int>) -> Unit,
    onSetIconSetVariant: (com.example.data.model.IconSetVariant) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var triggersDraft by remember(uiState.settings.reactiveTriggerWords) {
        mutableStateOf(uiState.settings.reactiveTriggerWords.joinToString(", "))
    }
    val tunableTypes = remember {
        listOf(
            ThreatType.UAV,
            ThreatType.REACTIVE_UAV,
            ThreatType.CRUISE_MISSILE,
            ThreatType.BALLISTIC,
            ThreatType.CAB_GLIDE_BOMB,
            ThreatType.AVIATION,
            ThreatType.HELICOPTER
        )
    }
    val speedDrafts = remember(uiState.settings.targetSpeedsByType) {
        mutableStateMapOf<String, String>().apply {
            for (t in tunableTypes) {
                val value = uiState.settings.targetSpeedsByType[t.name] ?: t.estimatedSpeedKmh
                put(t.name, value.toString())
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("admin_tuning_card"),
        shape = RoundedCornerShape(14.dp),
        color = RadarSurfaceElevated,
        border = BorderStroke(1.dp, RadarBorderSubtle)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .testTag("admin_tuning_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Налаштування типів цілей (швидкості, РБпЛА, значки)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = if (expanded) "Згорнути" else "Відкрити",
                    style = MaterialTheme.typography.labelSmall,
                    color = RadarCyan
                )
            }
            if (expanded) {
                OutlinedTextField(
                    value = triggersDraft,
                    onValueChange = { triggersDraft = it },
                    label = { Text("Тригер-слова РБпЛА (через кому)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_reactive_triggers_input"),
                    maxLines = 2
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.data.model.IconSetVariant.entries.forEach { variant ->
                        FilterChip(
                            selected = uiState.settings.iconSetVariant == variant,
                            onClick = { onSetIconSetVariant(variant) },
                            label = { Text(variant.labelUk, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("admin_icon_set_${variant.name}")
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tunableTypes.forEach { type ->
                        OutlinedTextField(
                            value = speedDrafts[type.name].orEmpty(),
                            onValueChange = { raw ->
                                speedDrafts[type.name] = raw.filter { ch -> ch.isDigit() }.take(5)
                            },
                            label = { Text("${type.shortCode} км/г") },
                            singleLine = true,
                            modifier = Modifier
                                .width(104.dp)
                                .testTag("admin_speed_${type.name}")
                        )
                    }
                }
                Button(
                    onClick = {
                        val words = triggersDraft.split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }
                        onUpdateReactiveTriggerWords(words)
                        val speeds = speedDrafts.mapNotNull { (k, v) ->
                            val num = v.toIntOrNull()
                            if (num != null && num in 40..12000) k to num else null
                        }.toMap()
                        onUpdateTargetSpeedsByType(speeds)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_tuning_save_btn")
                ) {
                    Text("Зберегти параметри цілей")
                }
            }
        }
    }
}

@Composable
private fun OperatorTabChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.20f) else RadarSurfaceHighlight,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) accent else RadarBorderSubtle),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OperatorTargetRow(
    target: RadarTarget,
    isManual: Boolean,
    isMergeSource: Boolean = false,
    isMergeSelectionActive: Boolean = false,
    onEdit: () -> Unit,
    onLocate: () -> Unit,
    onAppendWaypoint: () -> Unit = {},
    onMergeAction: () -> Unit = {},
    onSplitAction: (() -> Unit)? = null,
    onSoftDelete: (() -> Unit)? = null,
    onDelete: (() -> Unit)?
) {
    val accent = if (isMergeSource) ThreatUavAmber else target.threatType.color
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = if (isMergeSource) 0.95f else 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                        Text(
                            text = "${target.threatType.labelRu} ×${target.quantity} • ${target.locationLabel}",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = (if (isManual) RadarGreen else RadarCyan).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (isManual) "ОПЕР" else "АВТО",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (isManual) RadarGreen else RadarCyan,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = "${target.calculatedSpeedKmh} км/год • ${target.effectiveAltitudeMeters} м • ${target.destinationLabel?.let { "→ $it" } ?: formatTimeHm(target.lastSeenMillis)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TextSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onLocate, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.MyLocation, contentDescription = "На мапу", tint = RadarCyan)
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Edit, contentDescription = "Правити", tint = RadarAmber)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onAppendWaypoint,
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Точка", color = RadarCyan, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = onMergeAction,
                    border = BorderStroke(1.dp, if (isMergeSelectionActive) ThreatUavAmber else RadarBorderSubtle),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.CallMerge, contentDescription = null, tint = ThreatUavAmber, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            isMergeSource -> "Скасувати"
                            isMergeSelectionActive -> "Злити сюди"
                            else -> "Об'єднати"
                        },
                        color = ThreatUavAmber,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (onSplitAction != null) {
                    OutlinedButton(
                        onClick = onSplitAction,
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.CallSplit, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Розділити", color = RadarCyan, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.55f)),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = ThreatBallisticRed, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Видалити", color = ThreatBallisticRed, style = MaterialTheme.typography.labelSmall)
                    }
                } else if (onSoftDelete != null) {
                    OutlinedButton(
                        onClick = onSoftDelete,
                        border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.55f)),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ThreatBallisticRed, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Прибрати", color = ThreatBallisticRed, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DisputeModerationCard(
    dispute: DisputedMessageItem,
    onApproveA: () -> Unit,
    onApproveB: () -> Unit,
    onDismiss: () -> Unit
) {
    val isPending = dispute.status == DisputeResolutionStatus.PENDING
    val borderColor = if (isPending) ThreatUavAmber else RadarBorderSubtle
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.72f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = borderColor, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Розбіжність • ${formatTimeHm(dispute.timestampMillis)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = borderColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!isPending) {
                    Text(
                        text = dispute.status.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = RadarGreen
                    )
                }
            }

            Surface(
                color = RadarSurfaceHighlight.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Версія А (@${dispute.channelA}): ${dispute.threatTypeA.labelRu} • ${dispute.cityNameA}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RadarCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(dispute.summaryA, style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            Surface(
                color = RadarSurfaceHighlight.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Версія Б (@${dispute.channelB}): ${dispute.threatTypeB.labelRu} • ${dispute.cityNameB}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ThreatUavAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(dispute.summaryB, style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            if (isPending) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = RadarCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onApproveA)
                            .testTag("dispute_approve_a_${dispute.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Прийняти А", style = MaterialTheme.typography.labelSmall, color = RadarCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                    Surface(
                        color = ThreatUavAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onApproveB)
                            .testTag("dispute_approve_b_${dispute.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = ThreatUavAmber, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Прийняти Б", style = MaterialTheme.typography.labelSmall, color = ThreatUavAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                    Surface(
                        color = RadarSurfaceHighlight,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onDismiss)
                            .testTag("dispute_dismiss_${dispute.id}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Відхилити", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun operatorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = RadarCyan,
    unfocusedBorderColor = RadarBorderSubtle,
    focusedLabelColor = RadarCyan,
    unfocusedLabelColor = TextSecondary,
    cursorColor = RadarCyan
)

@Composable
private fun OperatorAccessGate(
    onUnlock: (String) -> Boolean,
    onBackToRadar: () -> Unit,
    modifier: Modifier = Modifier
) {
    var codeInput by remember { mutableStateOf("") }
    var showCode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submitCode() {
        if (onUnlock(codeInput)) {
            errorMessage = null
            codeInput = ""
        } else {
            errorMessage = "Невірний код доступу"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RadarDeepBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .testTag("operator_lock_screen")
    ) {
        Surface(
            color = RadarSurface,
            border = BorderStroke(1.dp, RadarBorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackToRadar,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("operator_gate_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "На радар",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Панель оператора",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = RadarSurfaceElevated,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, RadarBorderBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(RadarAmber.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Закрито кодом доступу",
                            tint = RadarAmber,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Text(
                        text = "Введіть код доступу",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Панель оператора захищена для запобігання випадковим змінам обстановки на планшеті",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = it
                            if (errorMessage != null) errorMessage = null
                        },
                        label = { Text("Код доступу") },
                        singleLine = true,
                        isError = errorMessage != null,
                        visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showCode = !showCode },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (showCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showCode) "Приховати код" else "Показати код",
                                    tint = TextSecondary
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitCode() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RadarAmber,
                            unfocusedBorderColor = RadarBorderSubtle,
                            errorBorderColor = ThreatBallisticRed,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("operator_code_input")
                    )

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = ThreatBallisticRed,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = { submitCode() },
                        enabled = codeInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarAmber,
                            contentColor = RadarDeepBg
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("operator_unlock_button")
                    ) {
                        Text(
                            text = "Розблокувати панель",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

