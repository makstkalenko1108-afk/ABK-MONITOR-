package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.example.data.repository.ChatRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ChatStreamState {
    data object Loading : ChatStreamState
    data class Ready(val messages: List<ChatMessage>) : ChatStreamState
    data class Error(val messageUk: String) : ChatStreamState
}

data class ChatUiState(
    val selectedRoom: ChatRoom = ChatRoom.GENERAL,
    val streamState: ChatStreamState = ChatStreamState.Loading,
    val isSending: Boolean = false,
    val transientError: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    val currentUserName: String
) : ViewModel() {

    private val selectedRoomState = MutableStateFlow(ChatRoom.GENERAL)
    private val retryTriggerState = MutableStateFlow(0)
    private val sendingState = MutableStateFlow(false)
    private val errorBannerState = MutableStateFlow<String?>(null)

    private val messagesFlow = combine(selectedRoomState, retryTriggerState) { room, _ -> room }
        .flatMapLatest { room ->
            repository.observeMessages(room.id)
                .map<List<ChatMessage>, ChatStreamState> { msgs -> ChatStreamState.Ready(msgs) }
                .catch { cause ->
                    val rootFirestore = generateSequence(cause) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (cause is CancellationException && rootFirestore == null) throw cause

                    val readable = when (rootFirestore?.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                            "Немає доступу до чату. Спробуйте оновити або вийти та увійти знову."
                        FirebaseFirestoreException.Code.UNAVAILABLE ->
                            "Сервер тимчасово недоступний. Перевірте інтернет."
                        else -> rootFirestore?.localizedMessage
                            ?: "Не вдалося завантажити повідомлення чату."
                    }
                    emit(ChatStreamState.Error(readable))
                }
        }

    val uiState: StateFlow<ChatUiState> = combine(
        selectedRoomState,
        messagesFlow,
        sendingState,
        errorBannerState
    ) { room, stream, sending, err ->
        ChatUiState(
            selectedRoom = room,
            streamState = stream,
            isSending = sending,
            transientError = err
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChatUiState()
    )

    fun selectRoom(room: ChatRoom) {
        selectedRoomState.value = room
    }

    fun retryStream() {
        retryTriggerState.value += 1
    }

    fun sendMessage(
        text: String,
        attachment: PendingSharedTarget?,
        onSentSuccess: () -> Unit
    ) {
        if (sendingState.value) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            sendingState.value = true
            val targetRoomId = selectedRoomState.value.id
            val res = repository.sendMessage(
                roomId = targetRoomId,
                rawText = trimmed,
                attachment = attachment
            )
            sendingState.value = false
            res.onSuccess {
                errorBannerState.value = null
                onSentSuccess()
            }.onFailure { err ->
                val firestoreCode = generateSequence(err) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()?.code
                errorBannerState.value = when (firestoreCode) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "Повідомлення відхилено правилами безпеки (перевірте довжину тексту)."
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "Немає зв'язку з сервером. Повторіть спробу."
                    else -> err.localizedMessage ?: "Не вдалося надіслати повідомлення"
                }
            }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            val res = repository.deleteMessage(selectedRoomState.value.id, messageId)
            res.onFailure {
                errorBannerState.value = "Не вдалося видалити повідомлення"
            }
        }
    }

    fun dismissError() {
        errorBannerState.value = null
    }
}
