package com.eternalvpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eternalvpn.data.ConfigDetail

@Composable
fun ConfigDetailScreen(
    detail: ConfigDetail?,
    errorMessage: String? = null,
    onBack: () -> Unit,
    connectionStatus: ConnectionStatus = ConnectionStatus.IDLE,
    onConnect: () -> Unit = {},
    onDisconnect: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = tr("بازگشت", "Back"))
            }
            Text(tr("جزئیات کانفیگ", "Config detail"), style = MaterialTheme.typography.titleLarge)
        }
        if (detail == null) {
            EmptyState(
                title = if (errorMessage == null) tr("در حال بارگذاری", "Loading") else tr("خطا", "Error"),
                message = errorMessage ?: tr("لطفاً صبر کنید.", "Please wait."),
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ConfigRow(summary = detail.summary)
            Button(
                onClick = if (connectionStatus == ConnectionStatus.CONNECTED) onDisconnect else onConnect,
                enabled = connectionStatus != ConnectionStatus.CONNECTING,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when (connectionStatus) {
                        ConnectionStatus.CONNECTED -> tr("قطع اتصال", "Disconnect")
                        ConnectionStatus.CONNECTING -> tr("در حال اتصال", "Connecting")
                        else -> tr("اتصال", "Connect")
                    },
                )
            }
            DetailRow(tr("آدرس", "Server"), "${detail.summary.serverHost}:${detail.summary.serverPort}")
            DetailRow(tr("پروتکل", "Protocol"), detail.summary.protocol.name)
            DetailRow(tr("انتقال", "Transport"), detail.summary.transport.name)
            DetailRow(tr("امنیت", "Security"), detail.summary.security.name)
            DetailRow(tr("اعتبار (ماسک‌شده)", "Credential (masked)"), detail.credentialMasked)
            DetailRow(tr("مسیر", "Path"), detail.path)
            DetailRow(tr("میزبان هدر", "Host header"), detail.hostHeader)
            DetailRow(tr("سرویس gRPC", "gRPC service"), detail.serviceName)
            DetailRow("SNI", detail.sni)
            DetailRow("ALPN", detail.alpn)
            DetailRow(tr("اثر انگشت TLS", "TLS fingerprint"), detail.streamFingerprint)
            DetailRow(tr("کلید عمومی", "Public key"), detail.publicKey)
            DetailRow(tr("شناسه کوتاه", "Short ID"), detail.shortId)
            DetailRow(tr("alterId", "alterId"), detail.alterId.toString())
            DetailRow(tr("نوع هدر", "Header type"), detail.headerType)
            Text(
                tr("جزئیات امتیاز پس از اجرای تست واقعی نمایش داده می‌شود.", "Score breakdown appears after a real test."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value ?: "—", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 16.dp))
    }
}
