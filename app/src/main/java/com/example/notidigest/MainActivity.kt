package com.example.notidigest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

private enum class Tab(val label: String) { Notifications("Notifications"), Apps("Apps"), Favorites("Favorites"), Settings("Settings") }
private enum class Chip(val label: String) { All("All"), Apps("Apps"), System("System"), Today("Today"), Unread("Unread") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { NotiDigestApp() } }
    }
}

@Composable
private fun NotiDigestApp() {
    val ctx = LocalContext.current
    var logs by remember { mutableStateOf(NotificationStore.loadAll(ctx)) }
    var enabled by remember { mutableStateOf(NotificationStore.isListenerEnabled(ctx)) }
    var query by remember { mutableStateOf("") }
    var chip by remember { mutableStateOf(Chip.All) }
    var tab by remember { mutableStateOf(Tab.Notifications) }
    var expanded by remember { mutableStateOf<String?>(null) }

    fun refresh() { logs = NotificationStore.loadAll(ctx); enabled = NotificationStore.isListenerEnabled(ctx) }

    val todayStart = remember {
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }

    val filtered = logs.filter { item ->
        (query.isBlank() || item.appName.contains(query, true) || item.title.contains(query, true) || item.text.contains(query, true)) &&
            when (chip) { Chip.All -> true; Chip.Apps -> !item.isSystem; Chip.System -> item.isSystem; Chip.Today -> item.timestamp >= todayStart; Chip.Unread -> !item.isRead } &&
            (tab != Tab.Favorites || item.isFavorite)
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(selected = tab == t, onClick = { tab = t }, icon = { Box(Modifier.size(10.dp).clip(CircleShape).background(if (tab == t) Color(0xFF3B82F6) else Color(0xFF94A3B8))) }, label = { Text(t.label, fontSize = 11.sp) })
                }
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().background(Color(0xFFF6F8FC)).padding(bottom = pad.calculateBottomPadding())) {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF5B8DEF), Color(0xFF8FB3FF)))).padding(top = 36.dp, start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Column {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column {
                            Text("${logs.count { it.timestamp >= todayStart }} new", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            Text("notifications today (no OTPs)", color = Color.White.copy(0.9f), fontSize = 14.sp)
                        }
                        TextButton(onClick = { refresh() }) { Text("Refresh", color = Color.White) }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(value = query, onValueChange = { query = it }, placeholder = { Text("Search notifications...") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                }
            }

            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Chip.entries) { c -> FilterChip(selected = chip == c, onClick = { chip = c }, label = { Text(c.label) }) }
            }

            if (!enabled) {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), colors = CardDefaults.cardColors(Color(0xFFFFF3CD))) {
                    Row(Modifier.padding(12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Notification access is off.", Modifier.weight(1f))
                        Button(onClick = { ctx.startActivity(NotificationStore.openListenerSettingsIntent()) }) { Text("Enable") }
                    }
                }
            }

            when (tab) {
                Tab.Settings -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Saved: ${logs.size} notifications")
                    Button(onClick = { ctx.startActivity(NotificationStore.openListenerSettingsIntent()) }, Modifier.fillMaxWidth()) { Text("Notification Access") }
                    OutlinedButton(onClick = { NotificationStore.clearAll(ctx); refresh() }, Modifier.fillMaxWidth()) { Text("Clear Logs") }
                }
                Tab.Apps -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(logs.groupBy { it.packageName }.entries.toList()) { (pkg, items) ->
                        Card(colors = CardDefaults.cardColors(pastel(pkg)), modifier = Modifier.fillMaxWidth().clickable { NotificationStore.markAllReadForPackage(ctx, pkg); refresh() }) {
                            Row(Modifier.padding(16.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
                                Text(items.first().appName, fontWeight = FontWeight.Bold)
                                Text("${items.count { !it.isRead }} unread")
                            }
                        }
                    }
                }
                Tab.Notifications, Tab.Favorites -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(filtered.groupBy { it.packageName }.entries.sortedByDescending { it.value.maxOf { m -> m.timestamp } }, key = { it.key }) { (pkg, items) ->
                        val open = expanded == pkg
                        Card(colors = CardDefaults.cardColors(pastel(pkg)), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().clickable { expanded = if (open) null else pkg; NotificationStore.markAllReadForPackage(ctx, pkg); logs = NotificationStore.loadAll(ctx) }) {
                            Column(Modifier.padding(16.dp)) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                    Text("${items.first().appName}  ${items.count { !it.isRead }}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    Text(fmtTime(items.maxOf { it.timestamp }, todayStart))
                                }
                                Spacer(Modifier.height(8.dp))
                                (if (open) items else items.take(3)).forEach { m ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(m.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(m.text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(if (m.isFavorite) "★" else "☆", Modifier.clickable { NotificationStore.toggleFavorite(ctx, m.id); refresh() })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun pastel(pkg: String) = when {
    pkg.contains("whatsapp", true) -> Color(0xFFDDF6E4)
    pkg.contains("discord", true) -> Color(0xFFE7E8FB)
    pkg.contains("gmail", true) -> Color(0xFFE2EEFC)
    pkg.contains("instagram", true) -> Color(0xFFFBE3EC)
    pkg.startsWith("com.android.") || pkg == "android" -> Color(0xFFFCF0CE)
    else -> Color(0xFFEDF2F7)
}

private fun fmtTime(ts: Long, todayStart: Long) =
    if (ts >= todayStart) SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts)) else "Yesterday"
