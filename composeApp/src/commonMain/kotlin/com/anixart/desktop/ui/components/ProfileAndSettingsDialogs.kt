package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.anixart.desktop.data.model.UserSession
import com.anixart.desktop.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun NotificationsDialog(
    apiClient: com.anixart.desktop.data.api.AnixartApiClient,
    isLoggedIn: Boolean,
    onOpenRelease: (Long) -> Unit = {},
    onOpenProfile: (Long) -> Unit = {},
    onDismiss: () -> Unit
) {
    var items by remember { mutableStateOf<List<com.anixart.desktop.data.model.AppNotification>>(emptyList()) }
    var isLoading by remember { mutableStateOf(isLoggedIn) }
    var page by remember { mutableStateOf(0) }
    var canLoadMore by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (!isLoggedIn) return@LaunchedEffect
        items = apiClient.getNotifications(0)
        canLoadMore = items.size >= 25
        isLoading = false
        apiClient.markNotificationsRead()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = AnixSurface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.width(480.dp).heightIn(max = 620.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Уведомления", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (items.isNotEmpty()) {
                        TextButton(onClick = {
                            scope.launch {
                                if (apiClient.deleteAllNotifications()) items = emptyList()
                            }
                        }) { Text("Очистить", color = AnixTextSecondary, fontSize = 13.sp) }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                when {
                    !isLoggedIn || (!isLoading && items.isEmpty()) -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Outlined.NotificationsOff, null, tint = AnixTextSecondary, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                if (isLoggedIn) "Уведомлений нет" else "Войдите в аккаунт",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Здесь будут отображаться новые серии и ответы на комментарии", color = AnixTextSecondary, fontSize = 13.sp)
                        }
                    }
                    isLoading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AnixLavender)
                    }
                    else -> {
                        androidx.compose.foundation.lazy.LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            items(items.size) { idx ->
                                val n = items[idx]
                                if (idx == items.size - 1 && canLoadMore) {
                                    LaunchedEffect(idx) {
                                        val next = apiClient.getNotifications(page + 1)
                                        page += 1
                                        canLoadMore = next.size >= 25
                                        items = items + next
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (n.isNew) AnixActiveIndicator.copy(alpha = 0.35f) else AnixSurfaceElevated)
                                        .clickable(enabled = n.releaseId != null || n.profileId != null) {
                                            if (n.profileId != null) onOpenProfile(n.profileId)
                                            else n.releaseId?.let { onOpenRelease(it) }
                                        }
                                        .padding(10.dp)
                                ) {
                                    if (n.image != null) {
                                        AsyncImage(
                                            model = n.image,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(width = 44.dp, height = 60.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(n.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                        if (n.text.isNotBlank()) {
                                            Text(n.text, color = AnixTextSecondary, fontSize = 12.sp, maxLines = 3)
                                        }
                                        if (n.timestamp > 0) {
                                            Text(
                                                java.text.SimpleDateFormat("dd.MM.yyyy HH:mm").format(java.util.Date(n.timestamp * 1000)),
                                                color = AnixTextSecondary.copy(alpha = 0.7f), fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = AnixSurfaceElevated),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Закрыть", color = Color.White) }
                }
            }
        }
    }
}
