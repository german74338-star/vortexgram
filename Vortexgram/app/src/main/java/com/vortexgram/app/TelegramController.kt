package com.vortexgram.app

import android.content.Context
import android.os.Build
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Owns one TDLib client instance and translates Telegram authorization updates
 * into simple states that the Compose UI can display.
 *
 * API credentials are supplied locally by the user and are never hard-coded.
 */
object TelegramController {
    data class ChatPreview(val id: Long, val title: String, val unreadCount: Int, val lastMessage: String = "", val lastMessageDate: Int = 0)
    data class MessagePreview(val id: Long, val text: String, val outgoing: Boolean, val date: Int, val mediaKind: String? = null, val fileId: Int? = null, val localPath: String? = null, val fileName: String? = null, val senderName: String = "")

    data class UiState(
        val status: String = "Не подключено",
        val authorizationStep: String = "credentials",
        val isReady: Boolean = false,
        val error: String? = null,
        val chats: List<ChatPreview> = emptyList(),
        val selectedChatId: Long? = null,
        val selectedChatTitle: String = "",
        val messages: List<MessagePreview> = emptyList(),
        val hasOlderMessages: Boolean = false,
        val loadingOlderMessages: Boolean = false
    )

    private val listeners = CopyOnWriteArrayList<(UiState) -> Unit>()
    @Volatile private var currentState = UiState()
    @Volatile private var client: Client? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var configuredApiId: Int = 0
    @Volatile private var configuredApiHash: String = ""

    fun state(): UiState = currentState

    fun observe(listener: (UiState) -> Unit): AutoCloseable {
        listeners.add(listener)
        listener(currentState)
        return AutoCloseable { listeners.remove(listener) }
    }

    private fun publish(state: UiState) {
        currentState = state
        listeners.forEach { listener -> runCatching { listener(state) } }
    }

    fun start(context: Context, apiId: Int, apiHash: String) {
        require(apiId > 0) { "Проверьте API ID" }
        require(apiHash.isNotBlank()) { "Введите API Hash" }
        if (client != null) return

        appContext = context.applicationContext
        configuredApiId = apiId
        configuredApiHash = apiHash.trim()
        publish(UiState("Запуск TDLib…", "initializing"))

        runCatching { Client.execute(TdApi.SetLogVerbosityLevel(0)) }
        client = Client.create(
            { update ->
                when (update) {
                    is TdApi.UpdateAuthorizationState -> handleAuthorizationState(update.authorizationState)
                    is TdApi.UpdateNewChat -> upsertChat(update.chat)
                    is TdApi.UpdateChatTitle -> updateChatTitle(update.chatId, update.title)
                    is TdApi.UpdateNewMessage -> upsertMessage(update.message)
                    is TdApi.UpdateFile -> updateDownloadedFile(update.file)
                    is TdApi.UpdateChatLastMessage -> updateLastMessage(update.chatId)
                }
            },
            { error -> publish(currentState.copy(status = "Ошибка TDLib", error = error.message)) },
            { error -> publish(currentState.copy(status = "Ошибка TDLib", error = error.message)) }
        )
    }

    private fun handleAuthorizationState(auth: TdApi.AuthorizationState) {
        when (auth) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val context = appContext ?: return
                val database = File(context.noBackupFilesDir, "tdlib")
                val files = File(context.filesDir, "tdlib-files")
                database.mkdirs()
                files.mkdirs()

                val parameters = TdApi.SetTdlibParameters()
                parameters.useTestDc = false
                parameters.databaseDirectory = database.absolutePath
                parameters.filesDirectory = files.absolutePath
                parameters.databaseEncryptionKey = ByteArray(0)
                parameters.useFileDatabase = true
                parameters.useChatInfoDatabase = true
                parameters.useMessageDatabase = true
                parameters.useSecretChats = false
                parameters.apiId = configuredApiId
                parameters.apiHash = configuredApiHash
                parameters.systemLanguageCode = Locale.getDefault().toLanguageTag()
                parameters.deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
                parameters.systemVersion = Build.VERSION.RELEASE ?: "Android"
                parameters.applicationVersion = "0.4.0"
                client?.send(parameters) { result ->
                    if (result is TdApi.Error) {
                        publish(currentState.copy(status = "Не удалось настроить TDLib", error = result.message))
                    }
                }
                publish(UiState("Подключаемся к Telegram…", "initializing"))
            }
            is TdApi.AuthorizationStateWaitPhoneNumber ->
                publish(UiState("Введите номер телефона Telegram", "phone"))
            is TdApi.AuthorizationStateWaitCode ->
                publish(UiState("Введите код из Telegram", "code"))
            is TdApi.AuthorizationStateWaitPassword ->
                publish(UiState("Введите пароль двухэтапной проверки", "password"))
            is TdApi.AuthorizationStateWaitRegistration ->
                publish(UiState("Нужно завершить регистрацию Telegram", "registration"))
            is TdApi.AuthorizationStateWaitEmailAddress ->
                publish(UiState("Введите адрес электронной почты", "email"))
            is TdApi.AuthorizationStateWaitEmailCode ->
                publish(UiState("Введите код из письма", "email_code"))
            is TdApi.AuthorizationStateReady -> {
                publish(currentState.copy(status = "Telegram подключён", authorizationStep = "ready", isReady = true, error = null))
                loadChats()
            }
            is TdApi.AuthorizationStateLoggingOut ->
                publish(UiState("Выход из аккаунта…", "logging_out"))
            is TdApi.AuthorizationStateClosing ->
                publish(UiState("Закрытие соединения…", "closing"))
            is TdApi.AuthorizationStateClosed ->
                publish(UiState("Соединение закрыто", "closed"))
            else -> publish(UiState("Ожидание авторизации Telegram…", "waiting"))
        }
    }

    private fun loadChats() {
        client?.send(TdApi.GetChats(TdApi.ChatListMain(), 100)) { result ->
            when (result) {
                is TdApi.Chats -> result.chatIds.forEach { chatId ->
                    client?.send(TdApi.GetChat(chatId)) { chatResult ->
                        if (chatResult is TdApi.Chat) upsertChat(chatResult)
                    }
                }
                is TdApi.Error -> publish(currentState.copy(error = result.message))
            }
        }
    }

    fun openChat(chatId: Long) {
        val chat = currentState.chats.firstOrNull { it.id == chatId }
        publish(currentState.copy(
            selectedChatId = chatId,
            selectedChatTitle = chat?.title.orEmpty(),
            messages = emptyList(),
            hasOlderMessages = false,
            loadingOlderMessages = true,
            error = null
        ))
        client?.send(TdApi.OpenChat(chatId)) { openResult ->
            if (openResult is TdApi.Error) publish(currentState.copy(error = openResult.message, loadingOlderMessages = false))
        }
        client?.send(TdApi.GetChatHistory(chatId, 0, 0, 100, false)) { result ->
            when (result) {
                is TdApi.Messages -> {
                    val loaded = result.messages.mapNotNull { toPreview(it) }.sortedByDescending { it.id }
                    if (currentState.selectedChatId == chatId) {
                        publish(currentState.copy(messages = loaded, hasOlderMessages = result.totalCount > loaded.size || result.messages.size >= 100, loadingOlderMessages = false))
                        loaded.mapNotNull { it.fileId }.distinct().forEach { downloadMedia(it) }
                    }
                }
                is TdApi.Error -> publish(currentState.copy(error = result.message, loadingOlderMessages = false))
            }
        }
    }

    fun loadOlderMessages() {
        val chatId = currentState.selectedChatId ?: return
        if (currentState.loadingOlderMessages || !currentState.hasOlderMessages) return
        val oldestId = currentState.messages.minOfOrNull { it.id } ?: return
        publish(currentState.copy(loadingOlderMessages = true, error = null))
        client?.send(TdApi.GetChatHistory(chatId, oldestId, -1, 100, false)) { result ->
            when (result) {
                is TdApi.Messages -> {
                    if (currentState.selectedChatId == chatId) {
                        val older = result.messages.mapNotNull { toPreview(it) }
                        val merged = (older + currentState.messages).distinctBy { it.id }.sortedByDescending { it.id }
                        publish(currentState.copy(messages = merged, hasOlderMessages = result.totalCount > merged.size || result.messages.size >= 100, loadingOlderMessages = false))
                        older.mapNotNull { it.fileId }.distinct().forEach { downloadMedia(it) }
                    }
                }
                is TdApi.Error -> publish(currentState.copy(error = result.message, loadingOlderMessages = false))
            }
        }
    }

    fun closeChat() {
        publish(currentState.copy(selectedChatId = null, selectedChatTitle = "", messages = emptyList()))
    }

    fun sendMedia(path: String, kind: String, fileName: String) {
        val chatId = currentState.selectedChatId ?: return
        val inputFile = TdApi.InputFileLocal(path)
        val emptyCaption = TdApi.FormattedText("", emptyArray())
        val content: TdApi.InputMessageContent = when (kind) {
            "photo" -> TdApi.InputMessagePhoto(
                TdApi.InputPhoto(inputFile, null, null, intArrayOf(), 0, 0),
                emptyCaption, false, null, false
            )
            "video" -> TdApi.InputMessageVideo(
                TdApi.InputVideo(inputFile, null, null, 0, intArrayOf(), 0, 0, 0, true),
                emptyCaption, false, null, false
            )
            else -> TdApi.InputMessageDocument(
                TdApi.InputDocument(inputFile, null, false),
                emptyCaption
            )
        }
        client?.send(TdApi.SendMessage(chatId, null, null, null, null, content)) { result ->
            if (result is TdApi.Error) publish(currentState.copy(error = result.message))
        }
    }

    private fun downloadMedia(fileId: Int) {
        client?.send(TdApi.DownloadFile(fileId, 16, 0, 0, false)) { }
    }

    private fun updateDownloadedFile(file: TdApi.File) {
        if (file.local?.isDownloadingCompleted != true || file.local.path.isBlank()) return
        val updated = currentState.messages.map { message ->
            if (message.fileId == file.id) message.copy(localPath = file.local.path) else message
        }
        if (updated != currentState.messages) publish(currentState.copy(messages = updated))
    }

    fun sendMessage(text: String) {
        val chatId = currentState.selectedChatId ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        val content = TdApi.InputMessageText(
            TdApi.FormattedText(body, emptyArray()),
            null,
            true
        )
        client?.send(TdApi.SendMessage(chatId, null, null, null, null, content)) { result ->
            if (result is TdApi.Error) publish(currentState.copy(error = result.message))
        }
    }

    private fun toPreview(message: TdApi.Message): MessagePreview? {
        val content = message.content
        val media = when (content) {
            is TdApi.MessagePhoto -> content.photo.sizes.maxByOrNull { it.width.toLong() * it.height }?.photo?.let { Triple("photo", it.id, null as String?) }
            is TdApi.MessageVideo -> Triple("video", content.video.video.id, content.video.fileName)
            is TdApi.MessageDocument -> Triple("document", content.document.document.id, content.document.fileName)
            else -> null
        }
        val text = when (content) {
            is TdApi.MessageText -> content.text.text
            is TdApi.MessagePhoto -> content.caption.text.ifBlank { "📷 Фото" }
            is TdApi.MessageVideo -> content.caption.text.ifBlank { "▶ Видео" }
            is TdApi.MessageDocument -> content.caption.text.ifBlank { "📎 " + content.document.fileName }
            is TdApi.MessageSticker -> "Стикер"
            else -> "Сообщение"
        }
        val preview = MessagePreview(message.id, text, message.isOutgoing, message.date, media?.first, media?.second, null, media?.third)
        if (!message.isOutgoing) resolveSenderName(message)
        return preview
    }

    private fun resolveSenderName(message: TdApi.Message) {
        when (val sender = message.senderId) {
            is TdApi.MessageSenderUser -> client?.send(TdApi.GetUser(sender.userId)) { result ->
                if (result is TdApi.User && currentState.selectedChatId == message.chatId) {
                    val name = listOf(result.firstName, result.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { result.username }
                    if (name.isNotBlank()) {
                        val updated = currentState.messages.map { if (it.id == message.id) it.copy(senderName = name) else it }
                        if (updated != currentState.messages) publish(currentState.copy(messages = updated))
                    }
                }
            }
            is TdApi.MessageSenderChat -> client?.send(TdApi.GetChat(sender.chatId)) { result ->
                if (result is TdApi.Chat && currentState.selectedChatId == message.chatId) {
                    val updated = currentState.messages.map { if (it.id == message.id) it.copy(senderName = result.title) else it }
                    if (updated != currentState.messages) publish(currentState.copy(messages = updated))
                }
            }
        }
    }

    private fun upsertMessage(message: TdApi.Message) {
        if (currentState.selectedChatId != message.chatId) return
        val preview = toPreview(message) ?: return
        val updated = (currentState.messages.filterNot { it.id == preview.id } + preview)
            .sortedByDescending { it.date }
        publish(currentState.copy(messages = updated))
    }

    private fun updateLastMessage(chatId: Long) {
        client?.send(TdApi.GetChat(chatId)) { result ->
            if (result is TdApi.Chat) upsertChat(result)
        }
    }

    private fun upsertChat(chat: TdApi.Chat) {
        val last = chat.lastMessage
        val lastText = last?.let { toPreview(it)?.text }.orEmpty()
        val preview = ChatPreview(chat.id, chat.title, chat.unreadCount, lastText, last?.date ?: 0)
        val updated = (currentState.chats.filterNot { it.id == chat.id } + preview)
            .sortedWith(compareByDescending<ChatPreview> { it.lastMessageDate }.thenBy { it.title.lowercase(Locale.getDefault()) })
        publish(currentState.copy(chats = updated))
    }

    private fun updateChatTitle(chatId: Long, title: String) {
        val updated = currentState.chats.map { if (it.id == chatId) it.copy(title = title) else it }
        publish(currentState.copy(chats = updated))
    }

    fun submitPhone(phone: String) {
        if (phone.isBlank()) return
        send(TdApi.SetAuthenticationPhoneNumber(phone.trim(), null))
    }

    fun submitCode(code: String) {
        if (code.isBlank()) return
        send(TdApi.CheckAuthenticationCode(code.trim()))
    }

    fun submitEmailAddress(email: String) {
        if (email.isBlank()) return
        send(TdApi.SetAuthenticationEmailAddress(email.trim()))
    }

    fun submitEmailCode(code: String) {
        if (code.isBlank()) return
        send(TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(code.trim())))
    }

    fun register(firstName: String, lastName: String) {
        if (firstName.isBlank()) return
        send(TdApi.RegisterUser(firstName.trim(), lastName.trim(), false))
    }

    fun submitPassword(password: String) {
        if (password.isBlank()) return
        send(TdApi.CheckAuthenticationPassword(password))
    }

    private fun send(request: TdApi.Function<*>) {
        val activeClient = client
        if (activeClient == null) {
            publish(currentState.copy(error = "Сначала настройте подключение"))
            return
        }
        activeClient.send(request) { result ->
            if (result is TdApi.Error) {
                publish(currentState.copy(error = result.message))
            }
        }
    }

    fun close() {
        client?.send(TdApi.Close()) { }
        client = null
        publish(UiState("Не подключено", "closed"))
    }
}
