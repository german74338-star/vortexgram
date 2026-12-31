package com.vortexgram.app

import android.os.Build
import android.os.Bundle
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.graphics.BitmapFactory
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.scaleIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.graphics.BlurMaskFilter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VortexgramApp() }
    }
}

private enum class VortexTab(val title: String, val symbol: String) {
    Chats("Чаты", "▤"), Contacts("Контакты", "◉"), Settings("Настройки", "⚙"), Calls("Звонки", "☎"), Profile("Профиль", "●"), Music("Музыка", "♫")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VortexgramApp() {
    val context = LocalContext.current
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    var tab by remember { mutableStateOf(VortexTab.Chats) }
    var chatSearch by remember { mutableStateOf("") }
    var settingsPage by remember { mutableStateOf("main") }
    var telegramState by remember { mutableStateOf(TelegramController.state()) }
    var apiId by remember { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var messageDraft by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val preferences = remember { context.getSharedPreferences("vortexgram_settings", Context.MODE_PRIVATE) }
    var ghostMode by remember { mutableStateOf(preferences.getBoolean("ghost_mode", false)) }
    var deletedJournal by remember { mutableStateOf(preferences.getBoolean("deleted_journal", false)) }
    var compactChats by remember { mutableStateOf(preferences.getBoolean("compact_chats", false)) }
    var motionBlur by remember { mutableStateOf(preferences.getBoolean("motion_blur", true)) }
    var showStories by remember { mutableStateOf(preferences.getBoolean("show_stories", true)) }
    var saveMediaToGallery by remember { mutableStateOf(preferences.getBoolean("save_media", false)) }
    var inAppSounds by remember { mutableStateOf(preferences.getBoolean("in_app_sounds", true)) }
    var messagePreview by remember { mutableStateOf(preferences.getBoolean("message_preview", true)) }

    DisposableEffect(Unit) {
        val subscription = TelegramController.observe { telegramState = it }
        onDispose { subscription.close() }
    }

    MaterialTheme(colorScheme = colors) {
        Scaffold(
            topBar = {
                if (telegramState.selectedChatId != null || tab == VortexTab.Settings || tab == VortexTab.Music) {
                    TopAppBar(
                        title = { Text(if (telegramState.selectedChatId != null) telegramState.selectedChatTitle else if (tab == VortexTab.Music) "Музыка" else "Настройки", fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            if (telegramState.selectedChatId != null) TextButton(onClick = { TelegramController.closeChat() }) { Text("‹") }
                            else if (tab == VortexTab.Settings && settingsPage == "vortex") TextButton(onClick = { settingsPage = "main" }) { Text("‹") }
                        }
                    )
                } else {
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 18.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                                Box(contentAlignment = Alignment.Center) { Text("V", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                            }
                            Text("Vortexgram", Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { chatSearch = "" }) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = chatSearch, onValueChange = { chatSearch = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Поиск чатов и сообщений") },
                            leadingIcon = { Text("⌕", style = MaterialTheme.typography.headlineSmall) },
                            singleLine = true,
                            shape = CircleShape
                        )
                    }
                }
            },
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 5.dp,
                    shadowElevation = 8.dp
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        listOf(VortexTab.Chats, VortexTab.Contacts, VortexTab.Settings, VortexTab.Calls, VortexTab.Profile).forEach { item ->
                            val selected = tab == item
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.weight(1f).padding(horizontal = 2.dp).clickable { tab = item; if (item == VortexTab.Settings) settingsPage = "main"; if (item == VortexTab.Chats) TelegramController.closeChat() }
                            ) {
                                Column(Modifier.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.symbol, style = MaterialTheme.typography.titleLarge, color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(item.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            when (tab) {
                VortexTab.Chats -> {
                    if (telegramState.selectedChatId != null) {
                        ConversationScreen(
                            state = telegramState,
                            draft = messageDraft,
                            onDraftChange = { messageDraft = it },
                            onSend = { TelegramController.sendMessage(messageDraft); messageDraft = "" },
                            onLoadOlder = { TelegramController.loadOlderMessages() },
                            onSendMedia = { path, kind, name -> TelegramController.sendMedia(path, kind, name) },
                            modifier = Modifier.fillMaxSize().padding(padding)
                        )
                    } else {
                        ChatListScreen(
                            state = telegramState,
                            showStories = showStories,
                            compact = compactChats,
                            searchQuery = chatSearch,
                            onSearchChange = { chatSearch = it },
                            onOpenChat = { TelegramController.openChat(it) },
                            modifier = Modifier.fillMaxSize().padding(padding)
                        )
                    }
                }
                VortexTab.Music -> MusicScreen(Modifier.fillMaxSize().padding(padding))
                VortexTab.Contacts -> SimpleInfoScreen("Контакты", "Список контактов подключим через TDLib.")
                VortexTab.Calls -> SimpleInfoScreen("Звонки", "История и аудиозвонки требуют подключения вызовов TDLib и проверки на устройстве.")
                VortexTab.Profile -> MainSettingsScreen(state = telegramState, apiId = apiId, onApiId = { apiId = it }, apiHash = apiHash, onApiHash = { apiHash = it }, input = input, onInput = { input = it }, firstName = firstName, onFirstName = { firstName = it }, lastName = lastName, onLastName = { lastName = it }, localError = localError, onConnect = { runCatching { TelegramController.start(context, apiId.toIntOrNull() ?: 0, apiHash) }.onFailure { localError = it.message } }, onSubmitPhone = { TelegramController.submitPhone(input); input = "" }, onSubmitEmail = { TelegramController.submitEmailAddress(input); input = "" }, onSubmitCode = { if (telegramState.authorizationStep == "code") TelegramController.submitCode(input) else TelegramController.submitEmailCode(input); input = "" }, onRegister = { TelegramController.register(firstName, lastName) }, onPassword = { TelegramController.submitPassword(input); input = "" }, onDisconnect = { TelegramController.close() }, onOpenVortex = { settingsPage = "vortex" }, inAppSounds = inAppSounds, onInAppSounds = { inAppSounds = it; preferences.edit().putBoolean("in_app_sounds", it).apply() }, messagePreview = messagePreview, onMessagePreview = { messagePreview = it; preferences.edit().putBoolean("message_preview", it).apply() }, saveMedia = saveMediaToGallery, onSaveMedia = { saveMediaToGallery = it; preferences.edit().putBoolean("save_media", it).apply() }, modifier = Modifier.fillMaxSize().padding(padding))
                VortexTab.Settings -> {
                    if (settingsPage == "vortex") {
                        VortexSettingsScreen(
                            ghostMode = ghostMode, onGhostMode = { ghostMode = it; preferences.edit().putBoolean("ghost_mode", it).apply() },
                            deletedJournal = deletedJournal, onDeletedJournal = { deletedJournal = it; preferences.edit().putBoolean("deleted_journal", it).apply() },
                            compactChats = compactChats, onCompactChats = { compactChats = it; preferences.edit().putBoolean("compact_chats", it).apply() },
                            motionBlur = motionBlur, onMotionBlur = { motionBlur = it; preferences.edit().putBoolean("motion_blur", it).apply() },
                            showStories = showStories, onShowStories = { showStories = it; preferences.edit().putBoolean("show_stories", it).apply() },
                            modifier = Modifier.fillMaxSize().padding(padding)
                        )
                    } else {
                        MainSettingsScreen(
                            state = telegramState,
                            apiId = apiId, onApiId = { apiId = it.filter(Char::isDigit); localError = null },
                            apiHash = apiHash, onApiHash = { apiHash = it; localError = null },
                            input = input, onInput = { input = it },
                            firstName = firstName, onFirstName = { firstName = it },
                            lastName = lastName, onLastName = { lastName = it },
                            localError = localError,
                            onConnect = {
                                try {
                                    TelegramController.start(context, apiId.toIntOrNull() ?: 0, apiHash)
                                    localError = null
                                } catch (e: Exception) { localError = e.message ?: "Проверьте API ID и API Hash" }
                            },
                            onSubmitPhone = { TelegramController.submitPhone(input); input = "" },
                            onSubmitEmail = { TelegramController.submitEmailAddress(input); input = "" },
                            onSubmitCode = {
                                if (telegramState.authorizationStep == "code") TelegramController.submitCode(input)
                                else TelegramController.submitEmailCode(input)
                                input = ""
                            },
                            onRegister = { TelegramController.register(firstName, lastName) },
                            onPassword = { TelegramController.submitPassword(input); input = "" },
                            onDisconnect = { TelegramController.close() },
                            onOpenVortex = { settingsPage = "vortex" },
                            inAppSounds = inAppSounds, onInAppSounds = { inAppSounds = it },
                            messagePreview = messagePreview, onMessagePreview = { messagePreview = it },
                            saveMedia = saveMediaToGallery, onSaveMedia = { saveMediaToGallery = it },
                            modifier = Modifier.fillMaxSize().padding(padding)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatListScreen(
    state: TelegramController.UiState,
    showStories: Boolean,
    compact: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenChat: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleChats = state.chats.filter { it.title.contains(searchQuery, true) || it.lastMessage.contains(searchQuery, true) }
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 14.dp)) {
        if (showStories) {
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 14.dp, start = 14.dp, end = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    listOf("Моя история", "Контакты", "Обновления", "Каналы", "Друзья").forEachIndexed { index, name ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                            Surface(
                                modifier = Modifier.size(62.dp),
                                shape = CircleShape,
                                color = if (index == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                border = androidx.compose.foundation.BorderStroke(2.5.dp, if (index == 0) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary.copy(alpha = .82f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(if (index == 0) "+" else name.take(1), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(name, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        item {
            ListItem(
                headlineContent = { Text("Архив", fontWeight = FontWeight.SemiBold) },
                leadingContent = { Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(46.dp)) { Box(contentAlignment = Alignment.Center) { Text("▣") } } },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            HorizontalDivider()
        }
        if (!state.isReady) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Подключи Telegram", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("После входа здесь появятся все твои чаты и сообщения.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (visibleChats.isEmpty()) {
            item { Text(if (searchQuery.isNotBlank()) "Ничего не найдено" else "Загружаем чаты…", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(visibleChats, key = { it.id }) { chat ->
                Row(
                    Modifier.fillMaxWidth().animateContentSize().clickable { onOpenChat(chat.id) }.padding(horizontal = 14.dp, vertical = if (compact) 6.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.size(if (compact) 46.dp else 54.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(chat.title.take(1).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(chat.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(chat.lastMessage.ifBlank { "Нет сообщений" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            if (chat.lastMessageDate > 0) java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(chat.lastMessageDate * 1000L)) else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (chat.unreadCount > 0) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                Text(chat.unreadCount.toString(), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(start = 80.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .35f))
            }
        }
    }
}

@Composable
private fun SenderAvatar(name: String, modifier: Modifier = Modifier) {
    val initials = name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "?" }
    val palette = listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
    val color = palette[name.hashCode().ushr(1) % palette.size]
    Surface(modifier.size(34.dp), shape = CircleShape, color = color) {
        Box(contentAlignment = Alignment.Center) {
            Text(initials, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ConversationScreen(
    state: TelegramController.UiState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onLoadOlder: () -> Unit,
    onSendMedia: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var attachMenu by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) copyPickedMedia(context, uri, "photo")?.let { onSendMedia(it.first, it.second, it.third) }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) copyPickedMedia(context, uri, "video")?.let { onSendMedia(it.first, it.second, it.third) }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) copyPickedMedia(context, uri, "document")?.let { onSendMedia(it.first, it.second, it.third) }
    }
    val historyListState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(historyListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index, historyListState.layoutInfo.totalItemsCount, state.hasOlderMessages, state.loadingOlderMessages) {
        val lastVisible = historyListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        val total = historyListState.layoutInfo.totalItemsCount
        if (total > 0 && lastVisible >= total - 3 && state.hasOlderMessages && !state.loadingOlderMessages) {
            onLoadOlder()
        }
    }
    Column(modifier) {
        state.error?.let { error ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(error, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
        LazyColumn(state = historyListState, reverseLayout = true, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.loadingOlderMessages) item { Text("Загружаем предыдущие сообщения…", Modifier.fillMaxWidth().padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (state.messages.isEmpty()) item { Text("Сообщения загружаются…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(state.messages, key = { it.id }) { message ->
                AnimatedVisibility(visible = true, enter = fadeIn(tween(220)) + slideInVertically(initialOffsetY = { it / 10 }, animationSpec = tween(260)) + scaleIn(initialScale = .97f, animationSpec = tween(220)) + expandVertically(animationSpec = tween(220))) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.outgoing) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
                    if (!message.outgoing) SenderAvatar(message.senderName.ifBlank { state.selectedChatTitle }, Modifier.padding(end = 7.dp, bottom = 2.dp))
                    Surface(
                        color = if (message.outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = if (message.outgoing) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large,
                        tonalElevation = 2.dp,
                        shadowElevation = 1.dp
                    ) {
                        Column(Modifier.widthIn(max = 300.dp).padding(horizontal = 11.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (!message.outgoing && message.senderName.isNotBlank()) Text(message.senderName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            when (message.mediaKind) {
                                "photo" -> {
                                    val bitmap = remember(message.localPath) { message.localPath?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() } }
                                    if (bitmap != null) {
                                        Image(bitmap, contentDescription = "Фото из сообщения", modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp), contentScale = ContentScale.Crop)
                                    } else {
                                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().height(150.dp)) {
                                            Box(contentAlignment = Alignment.Center) { Text("Загружаем фото…") }
                                        }
                                    }
                                }
                                "video" -> {
                                    if (message.localPath != null) {
                                        AndroidView(
                                            factory = { viewContext ->
                                                VideoView(viewContext).apply {
                                                    setVideoPath(message.localPath)
                                                    setMediaController(MediaController(viewContext))
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().height(210.dp)
                                        )
                                    } else {
                                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().height(120.dp)) {
                                            Box(contentAlignment = Alignment.Center) { Text("▶ Загружаем видео…") }
                                        }
                                    }
                                }
                                "document" -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("📎", style = MaterialTheme.typography.headlineMedium)
                                        Text(message.fileName ?: "Файл", style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                    }
                                }
                            }
                            if (message.text.isNotBlank() && message.text !in listOf("📷 Фото", "▶ Видео") && !message.text.startsWith("📎 ")) {
                                Text(message.text, color = if (message.outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                IconButton(onClick = { attachMenu = true }) { Text("＋", style = MaterialTheme.typography.headlineSmall) }
                DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                    DropdownMenuItem(text = { Text("Фото") }, onClick = { attachMenu = false; photoPicker.launch(arrayOf("image/*")) })
                    DropdownMenuItem(text = { Text("Видео") }, onClick = { attachMenu = false; videoPicker.launch(arrayOf("video/*")) })
                    DropdownMenuItem(text = { Text("Файл") }, onClick = { attachMenu = false; filePicker.launch(arrayOf("*/*")) })
                }
            }
            OutlinedTextField(value = draft, onValueChange = onDraftChange, modifier = Modifier.weight(1f), placeholder = { Text("Сообщение") }, maxLines = 4)
            FilledIconButton(onClick = onSend, enabled = draft.isNotBlank()) { Text("➤") }
        }
    }
}


private fun copyPickedMedia(context: Context, uri: Uri, kind: String): Triple<String, String, String>? {
    return runCatching<Triple<String, String, String>?> {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor: android.database.Cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: "attachment"
        val safeName = name.substringAfterLast('/').substringAfterLast('\\')
        val target = java.io.File(context.cacheDir, "vortex_${System.currentTimeMillis()}_${safeName}")
        context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
            ?: return null
        Triple(target.absolutePath, kind, safeName)
    }.getOrNull()
}

@Composable
private fun MainSettingsScreen(
    state: TelegramController.UiState,
    apiId: String, onApiId: (String) -> Unit,
    apiHash: String, onApiHash: (String) -> Unit,
    input: String, onInput: (String) -> Unit,
    firstName: String, onFirstName: (String) -> Unit,
    lastName: String, onLastName: (String) -> Unit,
    localError: String?,
    onConnect: () -> Unit, onSubmitPhone: () -> Unit, onSubmitEmail: () -> Unit,
    onSubmitCode: () -> Unit, onRegister: () -> Unit, onPassword: () -> Unit,
    onDisconnect: () -> Unit, onOpenVortex: () -> Unit,
    inAppSounds: Boolean, onInAppSounds: (Boolean) -> Unit,
    messagePreview: Boolean, onMessagePreview: (Boolean) -> Unit,
    saveMedia: Boolean, onSaveMedia: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            ListItem(
                headlineContent = { Text(if (state.isReady) "Аккаунт Telegram подключён" else "Мой профиль", fontWeight = FontWeight.Bold) },
                supportingContent = { Text(if (state.isReady) state.status else "Войди в Telegram, чтобы синхронизировать чаты") },
                leadingContent = { Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(58.dp)) { Box(contentAlignment = Alignment.Center) { Text("V", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) } } }
            )
            HorizontalDivider()
            SettingsHeader("Аккаунт")
            SettingsRow("Устройства", "Управление активными сеансами", "›")
            SettingsRow("Папки с чатами", "Организация списка диалогов", "›")
            SettingsHeader("Настройки")
            SettingsRow("Уведомления и звуки", "Звуки, вибрация и уведомления", "›")
            SettingsRow("Конфиденциальность", "Последняя активность, блокировки", "›")
            SettingsRow("Данные и память", "Использование сети и хранилища", "›")
            SettingsRow("Оформление", "Тема и размер текста", "›")
            SettingsRow("Язык", "Русский", "›")
            SettingsHeader("Быстрые параметры")
        }
        item {
            SettingSwitch("Звуки в приложении", "Звук отправки и получения сообщений", inAppSounds, onInAppSounds)
            SettingSwitch("Предпросмотр сообщений", "Показывать текст в уведомлениях", messagePreview, onMessagePreview)
            SettingSwitch("Сохранять медиа в галерею", "Автоматическое сохранение фото и видео", saveMedia, onSaveMedia)
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Vortexgram", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                supportingContent = { Text("Призрачный режим, журнал удалённых сообщений и кастомизация") },
                trailingContent = { Text("›", style = MaterialTheme.typography.headlineSmall) },
                modifier = Modifier.clickable(onClick = onOpenVortex)
            )
            HorizontalDivider()
            SettingsHeader("Подключение TDLib")
            Text(state.status, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), fontWeight = FontWeight.SemiBold)
            state.error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
            localError?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
        }
        item {
            when (state.authorizationStep) {
                "credentials", "initializing", "closed" -> {
                    OutlinedTextField(apiId, onApiId, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("Telegram API ID") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(apiHash, onApiHash, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), label = { Text("Telegram API Hash") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Button(onClick = onConnect, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("Подключить Telegram") }
                }
                "phone" -> AuthInput(input, onInput, "Номер телефона", "Продолжить", onSubmitPhone, KeyboardType.Phone)
                "email" -> AuthInput(input, onInput, "Электронная почта", "Продолжить", onSubmitEmail, KeyboardType.Email)
                "code", "email_code" -> AuthInput(input, onInput, if (state.authorizationStep == "code") "Код из Telegram" else "Код из письма", "Подтвердить", onSubmitCode, KeyboardType.Number)
                "registration" -> {
                    OutlinedTextField(firstName, onFirstName, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("Имя") })
                    OutlinedTextField(lastName, onLastName, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), label = { Text("Фамилия (необязательно)") })
                    Button(onClick = onRegister, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("Завершить регистрацию") }
                }
                "password" -> AuthInput(input, onInput, "Пароль двухэтапной проверки", "Подтвердить", onPassword, KeyboardType.Password, true)
                "ready" -> OutlinedButton(onClick = onDisconnect, Modifier.fillMaxWidth().padding(16.dp)) { Text("Отключить аккаунт") }
                else -> Text("Следуйте подсказкам Telegram для авторизации.", Modifier.padding(16.dp))
            }
            Text("Коды входа и пароль не передавай другим людям.", Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun VortexSettingsScreen(
    ghostMode: Boolean, onGhostMode: (Boolean) -> Unit,
    deletedJournal: Boolean, onDeletedJournal: (Boolean) -> Unit,
    compactChats: Boolean, onCompactChats: (Boolean) -> Unit,
    motionBlur: Boolean, onMotionBlur: (Boolean) -> Unit,
    showStories: Boolean, onShowStories: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text("Дополнительные функции Vortexgram", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            SettingsHeader("Приватность")
            SettingSwitch("Режим призрака", "Локальные настройки приватности интерфейса. Не гарантирует скрытие статуса или прочтения на стороне Telegram.", ghostMode, onGhostMode)
            SettingSwitch("Журнал удалённых сообщений", "Сохранять локально только сообщения, которые приложение успело получить до удаления.", deletedJournal, onDeletedJournal)
            SettingsHeader("Внешний вид")
            SettingSwitch("Компактный список чатов", "Уменьшить высоту строк, чтобы помещалось больше диалогов.", compactChats, onCompactChats)
            SettingSwitch("Motion Blur", "Ненавязчивые эффекты движения интерфейса.", motionBlur, onMotionBlur)
            SettingSwitch("Показывать истории", "Строка историй над списком чатов.", showStories, onShowStories)
            SettingsHeader("О приложении")
            SettingsRow("Версия", "Vortexgram · экспериментальная сборка", "0.4")
            SettingsRow("Важно", "Некоторые функции требуют отдельной реализации в TDLib и Android.", "ⓘ")
        }
    }
}

@Composable
private fun MusicScreen(modifier: Modifier = Modifier) {
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Музыка", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        ElevatedCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ТВОЙ ПЛЕЕР", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("Музыкальный раздел", style = MaterialTheme.typography.titleLarge)
                Text("Экран плеера подготовлен. Воспроизведение и плейлисты будут подключены отдельно.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingsHeader(text: String) {
    Text(text.uppercase(), Modifier.padding(start = 16.dp, top = 18.dp, bottom = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
}

@Composable
private fun SettingsRow(title: String, subtitle: String, trailing: String, onClick: () -> Unit = {}) {
    var showInfo by remember { mutableStateOf(false) }
    ListItem(headlineContent = { Text(title) }, supportingContent = { Text(subtitle) }, trailingContent = { Text(trailing, color = MaterialTheme.colorScheme.onSurfaceVariant) }, modifier = Modifier.clickable { onClick(); showInfo = true })
    if (showInfo) AlertDialog(onDismissRequest = { showInfo = false }, title = { Text(title) }, text = { Text(subtitle) }, confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Понятно") } })
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChecked) }
    )
}

@Composable
private fun AuthInput(value: String, onValue: (String) -> Unit, label: String, button: String, action: () -> Unit, keyboard: KeyboardType, password: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onValue,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None
    )
    Button(onClick = action, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Text(button) }
}

@Composable
private fun MotionBlurStrip(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "motion-blur")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "motion-blur-phase")
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = .42f).toArgb()
    Canvas(modifier) {
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = tint
                strokeCap = android.graphics.Paint.Cap.ROUND
                style = android.graphics.Paint.Style.STROKE
                maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
            }
            repeat(4) { i ->
                val y = size.height * (.18f + i * .22f)
                val width = size.width * (.12f + (i % 2) * .08f)
                val x = ((phase + i * .29f) % 1.35f) * (size.width + width) - width
                paint.strokeWidth = 2.5f + i * .35f
                paint.alpha = 65 + i * 16
                canvas.nativeCanvas.drawLine(x, y, x + width, y, paint)
            }
        }
    }
}


@Composable
private fun SimpleInfoScreen(title: String, message: String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
