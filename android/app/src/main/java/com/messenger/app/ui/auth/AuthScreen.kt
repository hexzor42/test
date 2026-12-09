package com.messenger.app.ui.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.messenger.app.data.local.CryptoManager
import com.messenger.app.data.remote.ApiService
import com.messenger.app.ui.theme.CaduceiColors
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(api: ApiService, onLoggedIn: (token: String, userId: Int) -> Unit) {
    val ctx = LocalContext.current
    var isLogin by remember { mutableStateOf(true) }
    var login by remember { mutableStateOf("") } // email или username
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Логотип Caducei
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), color = CaduceiColors.Indigo, modifier = Modifier.size(72.dp)) {
            Box(contentAlignment = Alignment.Center) { Text("☤", style = MaterialTheme.typography.headlineLarge, color = androidx.compose.ui.graphics.Color.White) }
        }
        Spacer(Modifier.height(12.dp))
        Text("Caducei", style = MaterialTheme.typography.headlineMedium, color = CaduceiColors.Indigo)
        Text("Твой мир. Твоя связь.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(if (isLogin) "Вход в аккаунт" else "Создать аккаунт", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))

        if (isLogin) {
            OutlinedTextField(
                value = login, onValueChange = { login = it },
                label = { Text("Email или username") },
                leadingIcon = { Icon(Icons.Default.Person, null) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
        } else {
            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (латиница, ≥3)") },
                leadingIcon = { Icon(Icons.Default.Badge, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email (необязательно)") },
                leadingIcon = { Icon(Icons.Default.AlternateEmail, null) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                supportingText = { Text("На email придёт восстановление доступа") })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Отображаемое имя") },
                leadingIcon = { Icon(Icons.Default.Person, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Пароль (≥6)") }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Lock, null) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.errorContainer), modifier=Modifier.fillMaxWidth()){
                Text(error!!, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier=Modifier.padding(10.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                scope.launch {
                    loading = true; error = null
                    try {
                        val res = if (isLogin) {
                            api.login(mapOf("login" to login.trim(), "username" to login.trim(), "email" to login.trim(), "password" to password))
                        } else {
                            val map = mutableMapOf("username" to username.trim(), "displayName" to displayName.trim().ifEmpty { username.trim() }, "password" to password)
                            if (email.isNotBlank()) map["email"] = email.trim()
                            api.register(map)
                        }
                        try {
                            val crypto = CryptoManager(ctx)
                            val pub = crypto.publicKey()
                            api.uploadPublicKey(mapOf("publicKey" to pub))
                        } catch (_: Exception) {}
                        onLoggedIn(res.token, res.user.id)
                    } catch (e: Exception) {
                        error = e.message ?: "Ошибка сети. Проверьте сервер (npm run dev) и API_BASE_URL."
                    } finally { loading = false }
                }
            },
            enabled = !loading && password.length >= 6 && (if(isLogin) login.length>=3 else username.length>=3),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (loading) "Загрузка..." else if (isLogin) "Войти" else "Создать аккаунт") }

        TextButton(onClick = { isLogin = !isLogin; error = null }) {
            Text(if (isLogin) "Нет аккаунта? Зарегистрироваться" else "Есть аккаунт? Войти")
        }
        Spacer(Modifier.height(8.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Caducei • Безопасно. Быстро. Твоё.", style = MaterialTheme.typography.labelMedium, color=CaduceiColors.Indigo)
                Text("• Регистрация по username или email • вход по email/username", style = MaterialTheme.typography.bodySmall)
                Text("• E2E-шифрование, папки, боты, stories, SFU-звонки", style = MaterialTheme.typography.bodySmall)
                Text("Сервер: caducei.yourdomain.ru • Android: RuStore + Google Play", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Продолжая, вы принимаете Условия и Политику конфиденциальности Caducei", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
