package com.eternalvpn.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eternalvpn.ui.tr

@Composable
fun ImportDialog(
    isImporting: Boolean,
    outcome: ImportOutcomeUi?,
    error: AppError?,
    onImportText: (String) -> Unit,
    onFetchSubscription: (String) -> Unit,
    onUseClipboard: () -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var subscriptionUrl by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("افزودن کانفیگ", "Add config")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("لینک یا متن کانفیگ", "Config links or text")) },
                    minLines = 4,
                )
                Button(onClick = { onImportText(text) }, enabled = !isImporting && text.isNotBlank()) {
                    Text(tr("وارد کردن متن", "Import text"))
                }
                OutlinedTextField(
                    value = subscriptionUrl,
                    onValueChange = { subscriptionUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("نشانی اشتراک", "Subscription URL")) },
                    singleLine = true,
                )
                Button(onClick = { onFetchSubscription(subscriptionUrl) }, enabled = !isImporting && subscriptionUrl.isNotBlank()) {
                    Text(tr("دریافت اشتراک", "Fetch subscription"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onUseClipboard, enabled = !isImporting) {
                        Text(tr("استفاده از کلیپ‌بورد", "Use clipboard"))
                    }
                    TextButton(onClick = onPickFile, enabled = !isImporting) {
                        Text(tr("انتخاب فایل", "Choose file"))
                    }
                }
                if (isImporting) CircularProgressIndicator(Modifier.padding(8.dp))
                error?.let {
                    Text(appErrorText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                outcome?.let { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            tr(
                                "${result.parsed} کانفیگ، ${result.inserted} جدید، ${result.updated} به‌روزرسانی، ${result.duplicates} تکراری",
                                "${result.parsed} parsed, ${result.inserted} inserted, ${result.updated} updated, ${result.duplicates} duplicates",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        result.issues.forEach { issue ->
                            Text(
                                tr(
                                    "خط ${issue.lineNumber}: ${issue.reasonPersian} ${issue.preview}",
                                    "Line ${issue.lineNumber}: ${issue.reasonEnglish} ${issue.preview}",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("بستن", "Close")) }
        },
    )
}

@Composable
fun appErrorText(error: AppError): String = when (error) {
    AppError.LOAD_FAILED -> tr("بارگذاری کانفیگ‌ها ناموفق بود", "Could not load configs")
    AppError.IMPORT_FAILED -> tr("وارد کردن کانفیگ ناموفق بود", "Import failed")
    AppError.NETWORK_FAILED -> tr("دریافت اشتراک ناموفق بود", "Subscription download failed")
    AppError.INVALID_URL -> tr("نشانی اشتراک معتبر نیست", "Invalid subscription URL")
    AppError.FILE_READ_FAILED -> tr("خواندن فایل ناموفق بود", "Could not read file")
    AppError.DETAIL_FAILED -> tr("بارگذاری جزئیات ناموفق بود", "Could not load config detail")
}
