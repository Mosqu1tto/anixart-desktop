package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.anixart.desktop.data.api.AnixartApiClient
import com.anixart.desktop.data.model.*
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun ProfileEditDialog(
    apiClient: AnixartApiClient,
    session: UserSession,
    onDismiss: () -> Unit,
    onSessionChanged: (UserSession) -> Unit
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(session) }
    var prefs by remember { mutableStateOf<ProfilePreferences?>(null) }
    var social by remember { mutableStateOf(SocialPages()) }
    var loginInfo by remember { mutableStateOf<LoginChangeInfo?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var section by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun update(s: UserSession) { current = s; onSessionChanged(s) }
    fun ok(text: String) { message = true to text }
    fun fail(text: String?) { message = false to (text ?: apiClient.lastError ?: "Не удалось сохранить") }

    LaunchedEffect(Unit) {
        prefs = apiClient.getPreferences()
        social = apiClient.getSocialPages() ?: SocialPages()
        loginInfo = apiClient.getLoginChangeInfo()
        isLoading = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.width(720.dp).heightIn(max = 760.dp)) {
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Редактирование профиля", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Закрыть", tint = AnixTextSecondary) }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Профиль", "Соцсети", "Приватность", "Аккаунт").forEachIndexed { i, t ->
                        val active = i == section
                        Box(
                            Modifier.clip(RoundedCornerShape(18.dp)).background(if (active) AnixActiveIndicator else AnixSurfaceElevated)
                                .clickable { section = i; message = null }.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) { Text(t, color = if (active) AnixLavender else AnixTextSecondary, fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    if (isLoading) {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AnixLavender) }
                    } else when (section) {
                        0 -> ProfileSection(apiClient, current, prefs, loginInfo, ::update, ::ok, ::fail) { loginInfo = it }
                        1 -> SocialSection(social, { social = it }) {
                            scope.launch { if (apiClient.editSocialPages(social)) ok("Соцсети сохранены") else fail(null) }
                        }
                        2 -> prefs?.let { p -> PrivacySection(apiClient, p, { prefs = it }, ::ok, ::fail) }
                            ?: Text("Не удалось загрузить настройки", color = AnixTextSecondary)
                        3 -> AccountSection(apiClient, current, prefs, ::update, ::ok, ::fail)
                    }
                }
                message?.let { (success, text) ->
                    Text(text, color = if (success) Color(0xFF8BD18F) else Color(0xFFF2A7A5), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
    }
}

private fun formatDate(sec: Long): String = if (sec <= 0) "" else SimpleDateFormat("dd.MM.yyyy HH:mm").format(Date(sec * 1000))

@Composable
private fun ProfileSection(
    apiClient: AnixartApiClient,
    session: UserSession,
    prefs: ProfilePreferences?,
    loginInfo: LoginChangeInfo?,
    update: (UserSession) -> Unit,
    ok: (String) -> Unit,
    fail: (String?) -> Unit,
    onLoginInfo: (LoginChangeInfo?) -> Unit
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(prefs?.status ?: session.status.orEmpty()) }
    var login by remember { mutableStateOf(session.login) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(AnixActiveIndicator), contentAlignment = Alignment.Center) {
            if (!session.avatar.isNullOrBlank()) AsyncImage(session.avatar, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(session.login.take(1).uppercase(), color = AnixLavender, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(18.dp))
        Column {
            if (prefs?.isChangeAvatarBanned == true) {
                Text("Смена аватара заблокирована до ${formatDate(prefs.banChangeAvatarExpires)}", color = Color(0xFFF2A7A5), fontSize = 13.sp)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = {
                        val f = pickImageFile("Новый аватар") ?: return@Button
                        busy = true
                        scope.launch {
                            val url = apiClient.editAvatar(f)
                            if (url != null) { update(session.copy(avatar = url)); ok("Аватар обновлён") } else fail("Не удалось загрузить аватар")
                            busy = false
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) { Text("Сменить аватар", color = AnixLavender) }
                    if (!session.avatar.isNullOrBlank()) {
                        OutlinedButton(enabled = !busy, onClick = {
                            scope.launch { if (apiClient.deleteAvatar()) { update(session.copy(avatar = null)); ok("Аватар удалён") } else fail(null) }
                        }) { Text("Удалить", color = AnixTextSecondary) }
                    }
                }
                Text("JPG, PNG, WEBP или GIF", color = AnixTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }

    Spacer(Modifier.height(20.dp))
    Text("Статус", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = status, onValueChange = { if (it.length <= 80) status = it }, singleLine = true,
            placeholder = { Text("Расскажите о себе", color = AnixTextSecondary) }, colors = editorFieldColors(), modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Button(onClick = {
            scope.launch { if (apiClient.editStatus(status.trim())) { update(session.copy(status = status.trim())); ok("Статус сохранён") } else fail(null) }
        }, colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) { Text("Сохранить", color = AnixLavender) }
    }

    Spacer(Modifier.height(20.dp))
    Text("Никнейм", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    val canChange = (loginInfo?.isChangeAvailable ?: true) && prefs?.isChangeLoginBanned != true
    when {
        prefs?.isChangeLoginBanned == true -> Text("Смена никнейма заблокирована до ${formatDate(prefs.banChangeLoginExpires)}", color = Color(0xFFF2A7A5), fontSize = 13.sp)
        loginInfo != null && !loginInfo.isChangeAvailable -> Text(
            "Следующая смена будет доступна ${formatDate(loginInfo.nextChangeAvailableAt)}" +
                (loginInfo.lastChangeAt.takeIf { it > 0 }?.let { " (последняя: ${formatDate(it)})" } ?: ""),
            color = AnixTextSecondary, fontSize = 13.sp
        )
        else -> Text("Никнейм можно менять ограниченное число раз — выбирайте внимательно", color = AnixTextSecondary, fontSize = 12.sp)
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = login, onValueChange = { if (it.length <= 20) login = it.trim() }, singleLine = true, enabled = canChange,
            colors = editorFieldColors(), modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Button(enabled = canChange && login.isNotBlank() && login != session.login, onClick = {
            scope.launch {
                val r = apiClient.changeLogin(login)
                if (r.code == 0) {
                    update(session.copy(login = login)); suggestions = emptyList(); ok("Никнейм изменён")
                    onLoginInfo(apiClient.getLoginChangeInfo())
                } else { suggestions = r.suggestedLogins; fail(r.message) }
            }
        }, colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) { Text("Изменить", color = AnixLavender) }
    }
    if (suggestions.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Свободны:", color = AnixTextSecondary, fontSize = 12.sp)
            suggestions.take(5).forEach { s ->
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(AnixSurfaceElevated).clickable { login = s }.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(s, color = AnixLavender, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SocialSection(social: SocialPages, onChange: (SocialPages) -> Unit, onSave: () -> Unit) {
    Text("Ссылки отображаются в вашем профиле", color = AnixTextSecondary, fontSize = 13.sp)
    Spacer(Modifier.height(10.dp))
    @Composable
    fun field(label: String, value: String, set: (String) -> Unit) {
        OutlinedTextField(
            value = value, onValueChange = { if (it.length <= 120) set(it.trim()) }, singleLine = true,
            label = { Text(label) }, colors = editorFieldColors(), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        )
    }
    field("ВКонтакте", social.vk) { onChange(social.copy(vk = it)) }
    field("Telegram", social.tg) { onChange(social.copy(tg = it)) }
    field("Instagram", social.inst) { onChange(social.copy(inst = it)) }
    field("TikTok", social.tt) { onChange(social.copy(tt = it)) }
    field("Discord", social.discord) { onChange(social.copy(discord = it)) }
    Button(onClick = onSave, colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)) { Text("Сохранить", color = AnixLavender) }
}

@Composable
private fun PrivacySection(
    apiClient: AnixartApiClient,
    prefs: ProfilePreferences,
    onPrefs: (ProfilePreferences) -> Unit,
    ok: (String) -> Unit,
    fail: (String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val three = listOf("Все пользователи", "Только друзья", "Только я")
    val two = listOf("Все пользователи", "Никто")

    @Composable
    fun row(title: String, hint: String, options: List<String>, value: Int, kind: String, apply: (Int) -> ProfilePreferences) {
        Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(hint, color = AnixTextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEachIndexed { i, o ->
                    val active = i == value
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(if (active) AnixActiveIndicator else AnixSurfaceElevated)
                            .clickable(enabled = !active) {
                                val old = prefs
                                onPrefs(apply(i))
                                scope.launch { if (apiClient.editPrivacy(kind, i)) ok("Сохранено") else { onPrefs(old); fail(null) } }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text(o, color = if (active) AnixLavender else AnixTextSecondary, fontSize = 12.sp) }
                }
            }
        }
    }

    row("Статистика, оценки и история просмотра", "Кто видит мою статистику, оценки и историю просмотра", three, prefs.privacyStats, "stats") { prefs.copy(privacyStats = it) }
    row("Комментарии, коллекции, видео и друзья", "Кто видит в профиле мои комментарии, коллекции, видео и друзей", three, prefs.privacyCounts, "counts") { prefs.copy(privacyCounts = it) }
    row("Социальные сети", "Кто видит мои социальные сети", three, prefs.privacySocial, "social") { prefs.copy(privacySocial = it) }
    row("Заявки в друзья", "Кто может отправлять мне заявки в друзья", two, prefs.privacyFriendRequests, "friendRequests") { prefs.copy(privacyFriendRequests = it) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AnixSurfaceElevated).padding(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text("Режим инкогнито", color = Color.White, fontSize = 14.sp)
            Text("Скрывает ваш онлайн-статус и активность", color = AnixTextSecondary, fontSize = 12.sp)
        }
        Switch(
            checked = prefs.isIncognito,
            onCheckedChange = { v ->
                val old = prefs
                onPrefs(prefs.copy(isIncognito = v))
                scope.launch { if (apiClient.toggleIncognito()) ok("Сохранено") else { onPrefs(old); fail("Инкогнито доступно не всем аккаунтам") } }
            },
            colors = SwitchDefaults.colors(checkedTrackColor = AnixActiveIndicator, checkedThumbColor = AnixLavender)
        )
    }
}

@Composable
private fun AccountSection(
    apiClient: AnixartApiClient,
    session: UserSession,
    prefs: ProfilePreferences?,
    update: (UserSession) -> Unit,
    ok: (String) -> Unit,
    fail: (String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    var currentPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var repeatPwd by remember { mutableStateOf("") }

    prefs?.emailHint?.takeIf { it.isNotBlank() }?.let {
        Text("Почта", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(it, color = AnixTextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
    }

    Text("Смена пароля", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    @Composable
    fun pwd(label: String, v: String, set: (String) -> Unit) = OutlinedTextField(
        value = v, onValueChange = set, singleLine = true, label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        colors = editorFieldColors(), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    )
    pwd("Текущий пароль", currentPwd) { currentPwd = it }
    pwd("Новый пароль", newPwd) { newPwd = it }
    pwd("Повторите новый пароль", repeatPwd) { repeatPwd = it }
    Button(
        enabled = currentPwd.isNotEmpty() && newPwd.isNotEmpty(),
        onClick = {
            if (newPwd != repeatPwd) { fail("Пароли не совпадают"); return@Button }
            scope.launch {
                val r = apiClient.changePassword(currentPwd, newPwd)
                if (r.code == 0) {
                    r.token?.takeIf { it.isNotBlank() }?.let { t -> apiClient.token = t; update(session.copy(token = t)) }
                    currentPwd = ""; newPwd = ""; repeatPwd = ""
                    ok("Пароль изменён")
                } else fail(r.message)
            }
        },
        colors = ButtonDefaults.buttonColors(containerColor = AnixActiveIndicator)
    ) { Text("Изменить пароль", color = AnixLavender) }

    prefs?.let { p ->
        val bound = listOfNotNull(
            "ВКонтакте".takeIf { p.isVkBound }, "Telegram".takeIf { p.isTelegramBound },
            "Google".takeIf { p.isGoogleBound }, "Яндекс".takeIf { p.isYandexBound }
        )
        Spacer(Modifier.height(16.dp))
        Text("Привязанные сервисы", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(if (bound.isEmpty()) "Нет привязанных сервисов" else bound.joinToString(", "), color = AnixTextSecondary, fontSize = 13.sp)
    }
}
