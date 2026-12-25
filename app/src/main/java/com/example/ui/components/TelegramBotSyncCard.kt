package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.telegram.TelegramBotSyncState
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TelegramBotSyncCard(
    syncState: TelegramBotSyncState,
    onConnectToken: (String) -> Unit,
    onCheckPairing: () -> Unit,
    onRegenerateCode: () -> Unit,
    onPushBackup: () -> Unit,
    onPullBackup: () -> Unit,
    onImportManualBackup: (String) -> Unit,
    onTogglePushAlerts: (Boolean) -> Unit,
    onDisconnect: (clearToken: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tokenDraft by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var showManualRestoreDialog by remember { mutableStateOf(false) }
    var manualRestoreText by remember { mutableStateOf("") }

    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (syncState.isPaired) RadarGreen.copy(alpha = 0.65f) else RadarBorderSubtle
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("telegram_bot_sync_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (syncState.isPaired) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Синхронізація з Telegram",
                    tint = if (syncState.isPaired) RadarGreen else RadarCyan,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(
                            "Синхронізація через Telegram-бота",
                            "Синхронизация через Telegram-бота",
                            "Sync via Telegram bot"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (syncState.isPaired) RadarGreen else RadarCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            syncState.isPaired -> tr(
                                "Підключено: ${syncState.linkedAccount?.displayLabel.orEmpty()}",
                                "Подключено: ${syncState.linkedAccount?.displayLabel.orEmpty()}",
                                "Linked: ${syncState.linkedAccount?.displayLabel.orEmpty()}"
                            )
                            syncState.hasToken && syncState.botUsername.isNotBlank() -> tr(
                                "Бот @${syncState.botUsername} чекає на підтвердження",
                                "Бот @${syncState.botUsername} ожидает подтверждения",
                                "Bot @${syncState.botUsername} is waiting for confirmation"
                            )
                            syncState.hasToken -> tr(
                                "Токен бота вже налаштовано — натисніть «Підключити»",
                                "Токен бота уже настроен — нажмите «Подключить»",
                                "Bot token is configured — tap Connect"
                            )
                            else -> tr(
                                "Замість Google-акаунта — ваша особиста прив'язка в Telegram",
                                "Вместо Google-аккаунта — ваша личная привязка в Telegram",
                                "Personal Telegram pairing instead of Google Sign-In"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (syncState.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = RadarCyan
                    )
                }
            }

            if (!syncState.hasToken) {
                Text(
                    text = "Створіть бота в @BotFather (/newbot), скопіюйте токен та вставте нижче. Токен зберігається лише на вашому пристрої.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = tokenDraft,
                    onValueChange = { tokenDraft = it },
                    label = { Text("Токен Telegram-бота") },
                    placeholder = { Text("123456789:AAH...") },
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showToken) "Сховати токен" else "Показати токен",
                                tint = TextSecondary
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("telegram_bot_token_input")
                )
                Button(
                    onClick = { onConnectToken(tokenDraft) },
                    enabled = tokenDraft.isNotBlank() && !syncState.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarSurface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("telegram_bot_connect_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Підключити бота", fontWeight = FontWeight.SemiBold)
                }
            } else if (!syncState.isPaired) {
                Surface(
                    color = RadarSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Код прив'язки:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = syncState.pairingCode,
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = RadarCyan,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = onRegenerateCode,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Новий код")
                            }
                        }
                        Text(
                            text = if (syncState.botUsername.isNotBlank()) {
                                tr(
                                    "Натисніть «Відкрити в Telegram» → Start у чаті з @${syncState.botUsername}, потім «Перевірити».",
                                    "Нажмите «Открыть в Telegram» → Start в чате с @${syncState.botUsername}, затем «Проверить».",
                                    "Tap Open in Telegram → Start with @${syncState.botUsername}, then tap Verify."
                                )
                            } else {
                                tr(
                                    "Натисніть «Підключити», щоб отримати ім'я бота з Telegram (потрібен інтернет).",
                                    "Нажмите «Подключить», чтобы получить имя бота из Telegram (нужен интернет).",
                                    "Tap Connect to load your bot username from Telegram (internet required)."
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (syncState.botUsername.isNotBlank()) {
                        Button(
                            onClick = {
                                val link = syncState.deepLinkUrl ?: return@Button
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                }
                            },
                            enabled = syncState.deepLinkUrl != null && !syncState.isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarSurface),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("telegram_open_bot_button")
                        ) {
                            Text(tr("Відкрити в Telegram", "Открыть в Telegram", "Open in Telegram"), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onCheckPairing,
                            enabled = !syncState.isBusy,
                            border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("telegram_verify_pairing_button")
                        ) {
                            Text(tr("Перевірити", "Проверить", "Verify"), color = RadarGreen, maxLines = 1)
                        }
                    } else {
                        Button(
                            onClick = onCheckPairing,
                            enabled = !syncState.isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarSurface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("telegram_verify_pairing_button")
                        ) {
                            Text(tr("Підключити бота", "Подключить бота", "Connect bot"), maxLines = 1)
                        }
                    }
                }

                TextButton(
                    onClick = { onDisconnect(true) },
                    modifier = Modifier
                        .align(Alignment.End)
                        .minimumInteractiveComponentSize()
                        .testTag("telegram_change_token_button")
                ) {
                    Text("Змінити токен бота", color = TextSecondary)
                }
            } else {
                val formattedLastSync = remember(syncState.lastSyncMillis) {
                    if (syncState.lastSyncMillis > 0L) {
                        SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(syncState.lastSyncMillis))
                    } else null
                }
                if (formattedLastSync != null) {
                    Text(
                        text = "Остання синхронізація: $formattedLastSync • бот @${syncState.botUsername}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPushBackup,
                        enabled = !syncState.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarSurface),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("telegram_push_backup_button")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Зберегти", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPullBackup,
                        enabled = !syncState.isBusy,
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("telegram_pull_backup_button")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp), tint = RadarCyan)
                        Spacer(Modifier.width(6.dp))
                        Text("Відновити", color = RadarCyan, maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Надсилати тривоги в Telegram",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Дублює червоний, жовтий рівень та відбій у ваш чат з ботом",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = syncState.pushAlertsEnabled,
                        onCheckedChange = onTogglePushAlerts,
                        modifier = Modifier.testTag("telegram_push_alerts_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showManualRestoreDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("telegram_paste_backup_button")
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text("Вставити копію", color = TextSecondary)
                    }
                    TextButton(
                        onClick = { onDisconnect(true) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("telegram_disconnect_button")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = ThreatBallisticRed)
                        Spacer(Modifier.width(4.dp))
                        Text("Відв'язати", color = ThreatBallisticRed)
                    }
                }
            }

            syncState.lastSyncMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = RadarGreen
                )
            }
            syncState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = ThreatBallisticRed
                )
            }
        }
    }

    if (showManualRestoreDialog) {
        AlertDialog(
            onDismissRequest = { showManualRestoreDialog = false },
            containerColor = RadarSurfaceElevated,
            title = { Text("Відновлення з повідомлення", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Вставте повідомлення #ABK_SYNC, збережене у вашому чаті з ботом.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = manualRestoreText,
                        onValueChange = { manualRestoreText = it },
                        minLines = 3,
                        maxLines = 6,
                        placeholder = { Text("#ABK_SYNC\n{...}") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("telegram_manual_restore_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportManualBackup(manualRestoreText)
                        manualRestoreText = ""
                        showManualRestoreDialog = false
                    },
                    enabled = manualRestoreText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarSurface)
                ) {
                    Text("Імпортувати")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualRestoreDialog = false }) {
                    Text("Скасувати", color = TextSecondary)
                }
            }
        )
    }
}
