package com.eternalvpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eternalvpn.data.ConfigSummary

/** Status always has both an icon and text; color is never the only signal. */
@Composable
fun StatusBadge(status: ConnectionStatus, modifier: Modifier = Modifier) {
    val (icon, label, color) = when (status) {
        ConnectionStatus.IDLE -> Triple(Icons.Rounded.Public, tr("آماده", "Idle"), MaterialTheme.colorScheme.onSurfaceVariant)
        ConnectionStatus.TESTING -> Triple(Icons.Rounded.Sync, tr("در حال تست", "Testing"), MaterialTheme.colorScheme.secondary)
        ConnectionStatus.CONNECTING -> Triple(Icons.Rounded.Sync, tr("در حال اتصال", "Connecting"), MaterialTheme.colorScheme.secondary)
        ConnectionStatus.CONNECTED -> Triple(Icons.Rounded.CheckCircle, tr("متصل", "Connected"), MaterialTheme.colorScheme.primary)
        ConnectionStatus.DEGRADED -> Triple(Icons.Rounded.Error, tr("ناپایدار", "Degraded"), MaterialTheme.colorScheme.tertiary)
        ConnectionStatus.SWITCHING -> Triple(Icons.Rounded.Sync, tr("در حال تعویض", "Switching"), MaterialTheme.colorScheme.secondary)
        ConnectionStatus.PERMISSION_DENIED -> Triple(Icons.Rounded.Error, tr("اجازه VPN لازم است", "VPN permission required"), MaterialTheme.colorScheme.error)
        ConnectionStatus.FAILED -> Triple(Icons.Rounded.Error, tr("ناموفق", "Failed"), MaterialTheme.colorScheme.error)
    }
    Row(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

enum class ConnectionStatus { IDLE, TESTING, CONNECTING, CONNECTED, DEGRADED, SWITCHING, PERMISSION_DENIED, FAILED }

@Composable
fun ConfigRow(
    summary: ConfigSummary,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
) {
    Card(
        modifier = modifier.fillMaxWidth().combinedClickable(onLongClick = onLongClick, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CountryFlag(summary.countryCode)
                Column(Modifier.weight(1f)) {
                    Text(summary.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        "${summary.protocol.name} · ${summary.serverHost}:${summary.serverPort}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (summary.pinned) Text("📌", fontSize = 18.sp)
                if (summary.blacklisted) Text(tr("ممنوع", "Blocked"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Metric(label = tr("تأخیر", "Ping"), value = summary.lastPingMs?.let { "${it} ms" } ?: "—")
                Metric(label = "↓", value = formatRate(summary.lastDownloadBytesPerSecond))
                Metric(label = "↑", value = formatRate(summary.lastUploadBytesPerSecond))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("امتیاز", "Score"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.outline),
                ) {
                    val fraction = (summary.score ?: 0).coerceIn(0, 100) / 100f
                    if (summary.score != null) {
                        Box(Modifier.fillMaxWidth(fraction).height(6.dp).background(MaterialTheme.colorScheme.primary))
                    }
                }
                Text(summary.score?.toString() ?: tr("تست نشده", "Not tested"), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun CountryFlag(countryCode: String?) {
    if (countryCode == null) {
        Icon(Icons.Rounded.Public, contentDescription = tr("کشور نامشخص", "Unknown country"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Text(flagEmoji(countryCode), fontSize = 26.sp)
    }
}

fun flagEmoji(countryCode: String): String = countryCode.uppercase()
    .filter { it in 'A'..'Z' }
    .take(2)
    .map { code -> String(Character.toChars(0x1F1E6 + (code - 'A'))) }
    .joinToString("")

fun formatRate(bytesPerSecond: Double?): String {
    if (bytesPerSecond == null) return "—"
    return when {
        bytesPerSecond >= 1_000_000 -> "%.1f MB/s".format(bytesPerSecond / 1_000_000)
        bytesPerSecond >= 1_000 -> "%.1f kB/s".format(bytesPerSecond / 1_000)
        else -> "%.0f B/s".format(bytesPerSecond)
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
