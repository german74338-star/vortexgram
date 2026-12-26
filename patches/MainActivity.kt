package com.vortexgram.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import android.graphics.BlurMaskFilter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VortexgramApp() }
    }
}

private enum class VortexTab(val title: String, val symbol: String) {
    Chats("Чаты", "▤"), Music("Музыка", "♫"), Settings("Настройки", "⚙")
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
    var telegramState by remember { mutableStateOf(TelegramController.state()) }
    var apiId by remember { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var messageDraft by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val subscription = TelegramController.observe { telegramState = it }
        onDispose { subscription.close() }
    }

    MaterialTheme(colorScheme = colors) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("vortexgram", fontWeight = FontWeight.SemiBold)
                            Text("ТВОЁ ОБЩЕНИЕ · ТВОЙ СТИЛЬ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    VortexTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Text(item.symbol, style = MaterialTheme.typography.titleLarge) },
                            label = { Text(item.title) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MotionBlurStrip(Modifier.fillMaxWidth().height(18.dp))
                when (tab) {
                    VortexTab.Chats -> {
                        if (telegramState.selectedChatId != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilledTonalButton(onClick = { TelegramController.closeChat() }) { Text("← Назад") }
                                Text(telegramState.selectedChatTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            }
                            if (telegramState.messages.isEmpty()) {
                                Text("Сообщений пока нет или они загружаются.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                telegramState.messages.forEach { message ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.outgoing) Arrangement.End else Arrangement.Start) {
                                        Surface(
                                            color = if (message.outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shape = MaterialTheme.shapes.large
                                        ) {
                                            Text(message.text, modifier = Modifier.padding(12.dp), color = if (message.outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = messageDraft,
                                onValueChange = { messageDraft = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Сообщение") }
                            )
                            Button(
                                onClick = {
                                    TelegramController.sendMessage(messageDraft)
                                    messageDraft = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Отправить") }
                        } else {
                        Text("Привет!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Всё важное — в одном месте.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("ТВОЙ TELEGRAM", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(telegramState.status, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(
                                    if (telegramState.isReady) "Соединение установлено." else "Подключи аккаунт, чтобы начать работу с чатами.",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                FilledTonalButton(onClick = { tab = VortexTab.Settings }) { Text(if (telegramState.isReady) "Открыть настройки" else "Настроить подключение") }
                            }
                        }
                        Text("Недавние чаты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        if (telegramState.chats.isEmpty()) {
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("V", color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Column {
                                        Text("Здесь появятся твои чаты", fontWeight = FontWeight.SemiBold)
                                        Text("Список загрузится после подключения Telegram", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        } else {
                            telegramState.chats.forEach { chat ->
                                ElevatedCard(modifier = Modifier.fillMaxWidth().clickable { TelegramController.openChat(chat.id) }) {
                                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.size(44.dp)) {
                                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(chat.title.take(1).uppercase(), color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(chat.title, fontWeight = FontWeight.SemiBold)
                                            Text("Telegram · чат", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (chat.unreadCount > 0) {
                                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                                Text(chat.unreadCount.toString(), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                    VortexTab.Music -> {
                        Text("Музыка", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("ТВОЙ ПЛЕЕР", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Музыка будет здесь", style = MaterialTheme.typography.titleLarge)
                                Text("Экран плеера подготовлен. Воспроизведение и плейлисты ещё предстоит подключить.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AssistChip(onClick = {}, label = { Text("Скоро") })
                            }
                        }
                    }
                    VortexTab.Settings -> {
                        Text("Настройки", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Подключение аккаунта", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(telegramState.status, style = MaterialTheme.typography.titleMedium)
                                telegramState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                localError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                when (telegramState.authorizationStep) {
                                    "credentials", "initializing", "closed" -> {
                                        OutlinedTextField(
                                            value = apiId,
                                            onValueChange = { apiId = it.filter(Char::isDigit); localError = null },
                                            label = { Text("Telegram API ID") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                        )
                                        OutlinedTextField(
                                            value = apiHash,
                                            onValueChange = { apiHash = it; localError = null },
                                            label = { Text("Telegram API Hash") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation()
                                        )
                                        Button(
                                            onClick = {
                                                try {
                                                    TelegramController.start(context, apiId.toIntOrNull() ?: 0, apiHash)
                                                    localError = null
                                                } catch (error: Exception) {
                                                    localError = error.message ?: "Проверьте API ID и API Hash"
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("Подключить Telegram") }
                                    }
                                    "phone" -> {
                                        OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("Номер телефона") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                                        Button(onClick = { TelegramController.submitPhone(input); input = "" }, modifier = Modifier.fillMaxWidth()) { Text("Продолжить") }
                                    }
                                    "email" -> {
                                        OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("Электронная почта") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                                        Button(onClick = { TelegramController.submitEmailAddress(input); input = "" }, modifier = Modifier.fillMaxWidth()) { Text("Продолжить") }
                                    }
                                    "code", "email_code" -> {
                                        OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text(if (telegramState.authorizationStep == "code") "Код из Telegram" else "Код из письма") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                        Button(onClick = {
                                            if (telegramState.authorizationStep == "code") TelegramController.submitCode(input) else TelegramController.submitEmailCode(input)
                                            input = ""
                                        }, modifier = Modifier.fillMaxWidth()) { Text("Подтвердить") }
                                    }
                                    "registration" -> {
                                        OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("Имя") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                        OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Фамилия (необязательно)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                        Button(onClick = { TelegramController.register(firstName, lastName) }, modifier = Modifier.fillMaxWidth()) { Text("Завершить регистрацию") }
                                    }
                                    "password" -> {
                                        OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("Пароль двухэтапной проверки") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                                        Button(onClick = { TelegramController.submitPassword(input); input = "" }, modifier = Modifier.fillMaxWidth()) { Text("Подтвердить") }
                                    }
                                    "ready" -> {
                                        Text("Аккаунт авторизован.")
                                        FilledTonalButton(onClick = { TelegramController.close() }, modifier = Modifier.fillMaxWidth()) { Text("Отключиться") }
                                    }
                                    else -> Text("Следуйте подсказкам для завершения авторизации.")
                                }
                            }
                        }
                        Text("Оформление", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Цвета Material You автоматически подстраиваются под палитру Android 12+ и системную светлую или тёмную тему.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Безопасность", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("API Hash скрыт при вводе. Не публикуй его и не отправляй коды входа другим людям.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}


@Composable
private fun MotionBlurStrip(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "motion-blur")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "motion-blur-phase"
    )
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f).toArgb()
    Canvas(modifier = modifier) {
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = tint
                strokeCap = android.graphics.Paint.Cap.ROUND
                style = android.graphics.Paint.Style.STROKE
                maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
            }
            repeat(4) { index ->
                val y = size.height * (0.18f + index * 0.22f)
                val width = size.width * (0.12f + (index % 2) * 0.08f)
                val x = ((phase + index * 0.29f) % 1.35f) * (size.width + width) - width
                paint.strokeWidth = 2.5f + index * 0.35f
                paint.alpha = 65 + index * 16
                canvas.nativeCanvas.drawLine(x, y, x + width, y, paint)
            }
        }
    }
}
