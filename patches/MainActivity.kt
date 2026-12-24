package com.vortexgram.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VortexgramApp() }
    }
}

@Composable
private fun VortexgramApp() {
    val context = LocalContext.current
    var telegramState by remember { mutableStateOf(TelegramController.state()) }
    var apiId by remember { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val subscription = TelegramController.observe { telegramState = it }
        onDispose { subscription.close() }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Vortexgram", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                Text("Сообщения в одном пространстве", style = MaterialTheme.typography.bodyLarge)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Подключение Telegram", style = MaterialTheme.typography.titleLarge)
                        Text(telegramState.status, style = MaterialTheme.typography.bodyLarge)
                        telegramState.error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error)
                        }
                        localError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error)
                        }

                        when (telegramState.authorizationStep) {
                            "credentials", "initializing", "closed" -> {
                                OutlinedTextField(
                                    value = apiId,
                                    onValueChange = { apiId = it.filter { character -> character.isDigit() }; localError = null },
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
                                ) { Text("Подключить") }
                            }
                            "phone" -> {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    label = { Text("Номер телефона") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                                )
                                Button(onClick = { TelegramController.submitPhone(input); input = "" }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Продолжить")
                                }
                            }
                            "code", "email_code" -> {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    label = { Text(if (telegramState.authorizationStep == "code") "Код Telegram" else "Код из письма") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                                Button(onClick = { TelegramController.submitCode(input); input = "" }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Подтвердить")
                                }
                            }
                            "password" -> {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    label = { Text("Пароль двухэтапной проверки") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation()
                                )
                                Button(onClick = { TelegramController.submitPassword(input); input = "" }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Подтвердить")
                                }
                            }
                            "ready" -> {
                                Text("Аккаунт авторизован. Подключение TDLib активно.")
                                Button(onClick = { TelegramController.close() }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Отключиться")
                                }
                            }
                            else -> {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Следуйте подсказке выше. Данные авторизации обрабатываются на устройстве.")
                            }
                        }
                    }
                }
                Text(
                    "Для входа используются собственные Telegram API ID и API Hash. Не отправляйте их другим людям.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
