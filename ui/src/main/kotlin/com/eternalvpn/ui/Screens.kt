package com.eternalvpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eternalvpn.data.AppLanguage
import com.eternalvpn.data.AppSettings
import com.eternalvpn.data.ThemeMode

@Composable
fun HomeScreen(
    configCount: Int,
    onOpenConfigs: () -> Unit,
    connectionStatus: ConnectionStatus = ConnectionStatus.IDLE,
    activeConfigName: String? = null,
    onDisconnect: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        StatusBadge(connectionStatus)
        Text("EternalVPN", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
        Text(
            activeConfigName ?: tr("هیچ سروری فعال نیست", "No server is active"),
            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            tr("$configCount کانفیگ ذخیره شده", "$configCount configs stored"),
            modifier = Modifier.padding(top = 8.dp),
        )
        if (connectionStatus == ConnectionStatus.CONNECTED) {
            Button(onClick = onDisconnect, modifier = Modifier.padding(top = 24.dp)) {
                Text(tr("قطع اتصال", "Disconnect"))
            }
        } else {
            Button(onClick = onOpenConfigs, modifier = Modifier.padding(top = 24.dp)) {
                Text(tr("مدیریت کانفیگ‌ها", "Manage configs"))
            }
        }
    }
}

data class HistoryEntry(
    val id: String,
    val configName: String,
    val reasonPersian: String,
    val timestampEpochMs: Long,
)

@Composable
fun HistoryScreen(entries: List<HistoryEntry>, modifier: Modifier = Modifier) {
    if (entries.isEmpty()) {
        EmptyState(
            title = tr("هنوز سوابقی نیست", "No history yet"),
            message = tr("اتصالات و تصمیم‌های خودکار اینجا ثبت می‌شوند.", "Connections and automatic decisions will appear here."),
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(entries, key = { it.id }) { entry ->
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(entry.configName, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                Text(entry.reasonPersian, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                Text(entry.timestampEpochMs.toString(), style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(tr("تنظیمات", "Settings"), style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
        Text(tr("تم", "Theme"), style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeChip(ThemeMode.SYSTEM, tr("سیستم", "System"), settings.themeMode) { onThemeModeChange(it) }
            ThemeChip(ThemeMode.DARK, tr("تیره", "Dark"), settings.themeMode) { onThemeModeChange(it) }
            ThemeChip(ThemeMode.LIGHT, tr("روشن", "Light"), settings.themeMode) { onThemeModeChange(it) }
        }
        Text(tr("زبان", "Language"), style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageChip(AppLanguage.PERSIAN, "فارسی", settings.language, onLanguageChange)
            LanguageChip(AppLanguage.ENGLISH, "English", settings.language, onLanguageChange)
        }
        Text(
            tr("بدون تبلیغات، تحلیل یا سرور اختصاصی. اطلاعات حساب با Keystore رمز می‌شوند.", "No ads, analytics, or private backend. Credentials are encrypted with Android Keystore."),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ThemeChip(mode: ThemeMode, label: String, selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    FilterChip(selected = selected == mode, onClick = { onSelect(mode) }, label = { Text(label) })
}

@Composable
private fun LanguageChip(language: AppLanguage, label: String, selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    FilterChip(selected = selected == language, onClick = { onSelect(language) }, label = { Text(label) })
}

enum class Destination(val route: String) {
    HOME("home"),
    CONFIGS("configs"),
    HISTORY("history"),
    SETTINGS("settings"),
}

@Composable
fun EternalBottomBar(current: Destination, onNavigate: (Destination) -> Unit) {
    NavigationBar {
        BottomItem(Destination.HOME, tr("خانه", "Home"), Icons.Rounded.Home, current, onNavigate)
        BottomItem(Destination.CONFIGS, tr("کانفیگ‌ها", "Configs"), Icons.Rounded.List, current, onNavigate)
        BottomItem(Destination.HISTORY, tr("تاریخچه", "History"), Icons.Rounded.History, current, onNavigate)
        BottomItem(Destination.SETTINGS, tr("تنظیمات", "Settings"), Icons.Rounded.Settings, current, onNavigate)
    }
}

@Composable
private fun BottomItem(
    destination: Destination,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    current: Destination,
    onNavigate: (Destination) -> Unit,
) {
    val selectedColor = if (current == destination) {
        androidx.compose.material3.MaterialTheme.colorScheme.primary
    } else {
        androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconButton(onClick = { onNavigate(destination) }) {
            androidx.compose.material3.Icon(icon, contentDescription = label, tint = selectedColor)
        }
        Text(label, color = selectedColor, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
    }
}
