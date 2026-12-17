package com.anixart.desktop.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.anixart.desktop.auth.TelegramOAuth
import com.anixart.desktop.auth.openTelegramLoginWindow
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.UserSession
import com.anixart.desktop.data.model.sessionFrom
import com.anixart.desktop.data.model.resendMessage
import com.anixart.desktop.data.session.DeviceIdentity
import com.anixart.desktop.data.session.SessionManager
import com.anixart.desktop.ui.theme.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val errorColor = Color(0xFFFF6B6B)

@Composable
fun AuthDialog(
    apiClient: AnixartApiClient,
    onDismiss: () -> Unit,
    onSuccess: (UserSession) -> Unit
) {
    var tab by remember { mutableStateOf(0) }

    fun complete(session: UserSession) {
        SessionManager.saveSession(session)
        apiClient.token = session.token
        onSuccess(session)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = AnixSurface, modifier = Modifier.width(460.dp)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Вход в профиль Anixart", color = AnixTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Пароль", "QR-код").forEachIndexed { i, t ->
                        val active = i == tab
                        Box(
                            Modifier.clip(RoundedCornerShape(16.dp)).background(if (active) AnixActiveIndicator else AnixSurfaceElevated)
                                .clickable { tab = i }.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) { Text(t, color = if (active) AnixLavender else AnixTextSecondary, fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.height(18.dp))
                when (tab) {
                    0 -> PasswordSignIn(apiClient, ::complete)
                    else -> QrSignIn(apiClient, ::complete)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Закрыть", color = Color.Gray) }
                }
            }
        }
    }
}

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedBorderColor = AnixPrimary, unfocusedBorderColor = AnixActiveChip
)

@Composable
private fun PasswordSignIn(apiClient: AnixartApiClient, onDone: (UserSession) -> Unit) {
    val scope = rememberCoroutineScope()
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (login.isBlank() || password.isBlank()) { errorMessage = "Заполните логин и пароль"; return }
        scope.launch {
            isLoading = true
            errorMessage = null
            val response = apiClient.signIn(login.trim(), password)
            isLoading = false
            val session = if (response?.code == 0) sessionFrom(response.profile, response.profileToken?.token, login.trim()) else null
            if (session != null) onDone(session)
            else errorMessage = when (response?.code) {
                2 -> "Неверный логин"
                3 -> "Неверный пароль"
                null -> apiClient.lastError ?: "Нет связи с сервером"
                else -> "Ошибка авторизации. Проверьте данные."
            }
        }
    }

    errorMessage?.let { Text(it, color = errorColor, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp)) }
    OutlinedTextField(
        value = login, onValueChange = { login = it }, label = { Text("Логин или Email") }, singleLine = true,
        colors = authFieldColors(), modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        value = password, onValueChange = { password = it }, label = { Text("Пароль") }, singleLine = true,
        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                Icon(if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, tint = Color.Gray)
            }
        },
        colors = authFieldColors(), modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(20.dp))
    Button(
        onClick = { submit() }, enabled = !isLoading, modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = AnixPrimary), shape = RoundedCornerShape(10.dp)
    ) {
        if (isLoading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
        else Text("Войти", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun QrCodeImage(content: String, size: Int = 220) {
    val matrix = remember(content) {
        QRCodeWriter().encode(
            content, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
        )
    }
    Canvas(Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
        val cell = this.size.width / matrix.width
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (matrix.get(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

@Composable
private fun QrSignIn(apiClient: AnixartApiClient, onDone: (UserSession) -> Unit) {
    var attempt by remember { mutableStateOf(0) }
    var qrUrl by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf<String?>(null) }
    var scanned by remember { mutableStateOf(false) }
    var expired by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(attempt) {
        expired = false
        var renewals = 0
        val device = DeviceIdentity.name()
        while (isActive) {
            qrUrl = null; pin = null; scanned = false; error = null
            val created = apiClient.createQrAuth(device)
            val key = created?.key; val secret = created?.secret
            if (created == null || created.code != 0 || key == null || secret == null || created.pin == null) {
                error = when {
                    created?.code == 6 -> "Слишком много запросов. Попробуйте позже"
                    created == null -> apiClient.lastError ?: "Нет связи с сервером"
                    else -> "Не удалось создать QR-код (код ${created.code})"
                }
                return@LaunchedEffect
            }
            qrUrl = "https://anixart-app.com/sign-in/qr?key=" + java.net.URLEncoder.encode(key, "UTF-8")
            pin = created.pin
            val interval = (created.pollInterval ?: 3).coerceAtLeast(2) * 1000L
            val expiresAt = System.currentTimeMillis() + ((created.expiresIn?.takeIf { it > 0 } ?: 600L) * 1000L) + 2 * interval
            var renew = false
            while (isActive && !renew) {
                delay(interval)
                if (System.currentTimeMillis() >= expiresAt) { renew = true; break }
                val st = apiClient.qrAuthStatus(key, secret) ?: continue
                when (st.code) {
                    0 -> when (st.status) {
                        2 -> {
                            val s = sessionFrom(st.profile, st.profileToken?.token)
                            if (s != null) { onDone(s); return@LaunchedEffect } else renew = true
                        }
                        1 -> scanned = true
                    }
                    2 -> renew = true
                    3 -> { notice = "Вход отклонён на телефоне"; renew = true; renewals = 0 }
                    4 -> { notice = "Слишком много неверных попыток ввода PIN"; renew = true; renewals = 0 }
                }
            }
            renewals++
            if (renewals >= 3) { expired = true; qrUrl = null; return@LaunchedEffect }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        notice?.let { Text(it, color = errorColor, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp)) }
        when {
            error != null || expired -> {
                Text(error ?: "QR-код устарел", color = AnixTextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { notice = null; attempt++ }, colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) {
                    Text("Получить новый код", color = AnixLavender)
                }
            }
            qrUrl == null -> Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) }
            else -> {
                QrCodeImage(qrUrl!!)
                Spacer(Modifier.height(14.dp))
                if (!scanned) {
                    Text(
                        "Откройте Anixart на телефоне, где вы уже вошли, и отсканируйте код камерой или через «Вход по QR» в профиле.",
                        color = AnixTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center
                    )
                } else {
                    Text("Код отсканирован. Введите на телефоне PIN:", color = AnixLavender, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(8.dp))
                pin?.let {
                    Text(
                        it.chunked(1).joinToString(" "), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text("PIN для подтверждения", color = AnixTextSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun TelegramSignIn(apiClient: AnixartApiClient, onDone: (UserSession) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var idToken by remember { mutableStateOf<String?>(null) }
    var needSignUp by remember { mutableStateOf(false) }
    var login by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var info by remember { mutableStateOf<String?>(null) }

    fun start() {
        if (!TelegramOAuth.isConfigured) { error = "Вход через Telegram не настроен в этой сборке"; return }
        busy = true; error = null
        scope.launch {
            try {
                val (verifier, challenge) = TelegramOAuth.newPkce()
                val redirect = openTelegramLoginWindow(TelegramOAuth.authUrl(challenge), TelegramOAuth.REDIRECT_HOST)
                if (redirect == null) { error = "Окно входа закрыто"; return@launch }
                val authCode = TelegramOAuth.parseRedirect(redirect).getOrElse { error = it.message; return@launch }
                val token = apiClient.exchangeTelegramCode(TelegramOAuth.CLIENT_ID, authCode, TelegramOAuth.REDIRECT_URI, verifier)
                    .getOrElse { error = "Telegram: ${it.message}"; return@launch }
                idToken = token
                val r = apiClient.signInWithTelegram(token)
                when {
                    r == null -> error = apiClient.lastError ?: "Нет связи с сервером"
                    r.code == 0 -> sessionFrom(r.profile, r.profileToken?.token)?.let(onDone) ?: run { error = "Сервер не вернул токен" }
                    r.code == 3 -> { needSignUp = true; info = "Аккаунт Anixart для этого Telegram не найден — зарегистрируйтесь" }
                    else -> error = r.signUpMessage
                }
            } finally { busy = false }
        }
    }

    error?.let { Text(it, color = errorColor, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 10.dp)) }
    if (!needSignUp) {
        Text(
            "Откроется окно Telegram: войдите по номеру телефона и подтвердите вход в приложении Telegram.",
            color = AnixTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { start() }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2AABEE)), shape = RoundedCornerShape(10.dp)
        ) {
            if (busy) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
            else Text("Войти через Telegram", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
        return
    }

    info?.let { Text(it, color = AnixLavender, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 10.dp)) }
    val tok = idToken ?: return
    if (hash == null) {
        OutlinedTextField(value = login, onValueChange = { login = it.trim() }, label = { Text("Никнейм") }, singleLine = true, colors = authFieldColors(), modifier = Modifier.fillMaxWidth())
        if (suggestions.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                suggestions.take(4).forEach { s ->
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(AnixSurfaceElevated).clickable { login = s }.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(s, color = AnixLavender, fontSize = 12.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = email, onValueChange = { email = it.trim() }, label = { Text("Email") }, singleLine = true, colors = authFieldColors(), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !busy && login.isNotBlank() && email.isNotBlank(), modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AnixPrimary), shape = RoundedCornerShape(10.dp),
            onClick = {
                busy = true; error = null
                scope.launch {
                    val r = apiClient.signUpWithTelegram(login, email, tok)
                    busy = false
                    when {
                        r == null -> error = apiClient.lastError ?: "Нет связи с сервером"
                        r.code == 0 && r.hash.isNotBlank() -> { hash = r.hash; info = "Код отправлен на $email" }
                        r.code == 0 -> sessionFrom(r.profile, r.profileToken?.token)?.let(onDone) ?: run { error = "Сервер не вернул код подтверждения" }
                        else -> { error = r.signUpMessage; suggestions = r.suggestedLogins }
                    }
                }
            }
        ) { Text("Получить код на почту", fontWeight = FontWeight.SemiBold) }
    } else {
        OutlinedTextField(
            value = code, onValueChange = { v -> code = v.filter { it.isDigit() }.take(8) }, label = { Text("Код из письма") }, singleLine = true,
            colors = authFieldColors(), modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !busy && code.isNotBlank(), modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AnixPrimary), shape = RoundedCornerShape(10.dp),
            onClick = {
                busy = true; error = null
                scope.launch {
                    val r = apiClient.verifyTelegramSignUp(login, email, tok, hash!!, code)
                    busy = false
                    when {
                        r == null -> error = apiClient.lastError ?: "Нет связи с сервером"
                        r.code == 0 -> sessionFrom(r.profile, r.profileToken?.token, login)?.let(onDone) ?: run { error = "Сервер не вернул токен" }
                        r.code == 9 -> { error = r.message; hash = null }
                        else -> error = r.message
                    }
                }
            }
        ) { Text("Подтвердить и войти", fontWeight = FontWeight.SemiBold) }
        TextButton(onClick = {
            scope.launch {
                val c = apiClient.resendTelegramSignUpCode(login, email, tok, hash!!)
                if (c == 0) { info = resendMessage(c); error = null } else error = resendMessage(c)
            }
        }) { Text("Отправить код ещё раз", color = AnixTextSecondary) }
    }
}
