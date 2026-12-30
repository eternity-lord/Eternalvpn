package com.eternalvpn.app

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.viewModelScope
import com.eternalvpn.data.AppLanguage
import com.eternalvpn.data.AppSettings
import com.eternalvpn.data.AppSettingsStore
import com.eternalvpn.data.ConfigDetail
import com.eternalvpn.data.ConfigRepository
import com.eternalvpn.data.ConfigSummary
import com.eternalvpn.data.SaveResult
import com.eternalvpn.data.ThemeMode
import com.eternalvpn.parser.ConfigImporter
import com.eternalvpn.parser.ImportResult
import com.eternalvpn.parser.ParseIssue
import com.eternalvpn.parser.VpnConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppError { LOAD_FAILED, IMPORT_FAILED, NETWORK_FAILED, INVALID_URL, FILE_READ_FAILED, DETAIL_FAILED }

data class ImportIssueUi(
    val lineNumber: Int,
    val preview: String,
    val reasonEnglish: String,
    val reasonPersian: String,
    val detail: String?,
)

data class ImportOutcomeUi(
    val parsed: Int,
    val inserted: Int,
    val updated: Int,
    val duplicates: Int,
    val issues: List<ImportIssueUi>,
)

data class AppUiState(
    val configs: List<ConfigSummary> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val isImporting: Boolean = false,
    val importOutcome: ImportOutcomeUi? = null,
    val importError: AppError? = null,
    val selectedDetail: ConfigDetail? = null,
    val detailError: AppError? = null,
)

@HiltViewModel
class AppViewModel @Inject constructor(
    private val repository: ConfigRepository,
    private val settingsStore: AppSettingsStore,
    @ApplicationContext private val context: Context,
    private val connectionStates: VpnConnectionStateStore,
) : ViewModel() {

    private val importer = ConfigImporter()
    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()
    val connectionState: StateFlow<VpnConnectionState> = connectionStates.state

    init {
        viewModelScope.launch {
            try {
                repository.observeSummaries().collect { configs ->
                    _uiState.update { it.copy(configs = configs, isLoading = false, error = null) }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, error = AppError.LOAD_FAILED) }
            }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    fun importText(text: String) {
        viewModelScope.launch { importTextInternal(text) }
    }

    fun importFile(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, importError = null, importOutcome = null) }
            try {
                val text = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
                importTextInternal(text)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _uiState.update { it.copy(isImporting = false, importError = AppError.FILE_READ_FAILED) }
            }
        }
    }

    fun fetchSubscription(url: String) {
        val value = url.trim()
        if (!value.startsWith("http://", ignoreCase = true) && !value.startsWith("https://", ignoreCase = true)) {
            _uiState.update { it.copy(importError = AppError.INVALID_URL, isImporting = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, importError = null, importOutcome = null) }
            try {
                val body = withContext(Dispatchers.IO) { download(value) }
                importTextInternal(body, subscriptionId = subscriptionKey(value))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _uiState.update { it.copy(isImporting = false, importError = AppError.NETWORK_FAILED) }
            }
        }
    }

    private suspend fun importTextInternal(text: String, subscriptionId: String? = null) {
        _uiState.update { it.copy(isImporting = true, importError = null, importOutcome = null) }
        try {
            val result = importer.import(text, subscriptionId)
            val (configs, issues) = when (result) {
                is ImportResult.Parsed -> result.configs to emptyList()
                is ImportResult.Partial -> result.configs to result.issues
                is ImportResult.Failed -> emptyList<VpnConfig>() to result.issues
            }
            val saved: SaveResult = repository.saveAll(configs)
            _uiState.update {
                it.copy(
                    isImporting = false,
                    importOutcome = ImportOutcomeUi(
                        parsed = configs.size,
                        inserted = saved.inserted,
                        updated = saved.updated,
                        duplicates = result.duplicates,
                        issues = issues.map(::toIssueUi),
                    ),
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            _uiState.update { it.copy(isImporting = false, importError = AppError.IMPORT_FAILED) }
        }
    }

    private fun toIssueUi(issue: ParseIssue) = ImportIssueUi(
        lineNumber = issue.lineIndex + 1,
        preview = issue.preview,
        reasonEnglish = issue.reason.english,
        reasonPersian = issue.reason.persian,
        detail = issue.extra,
    )

    fun selectConfig(fingerprint: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(selectedDetail = null, detailError = null) }
            try {
                val detail = repository.getDetail(fingerprint)
                _uiState.update { it.copy(selectedDetail = detail, detailError = if (detail == null) AppError.DETAIL_FAILED else null) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _uiState.update { it.copy(detailError = AppError.DETAIL_FAILED) }
            }
        }
    }

    fun clearDetail() {
        _uiState.update { it.copy(selectedDetail = null, detailError = null) }
    }

    fun deleteConfig(fingerprint: String) {
        viewModelScope.launch {
            repository.delete(fingerprint)
            if (_uiState.value.selectedDetail?.summary?.fingerprint == fingerprint) clearDetail()
        }
    }

    fun togglePin(fingerprint: String, pinned: Boolean) {
        viewModelScope.launch { repository.setPinned(fingerprint, pinned) }
    }

    fun toggleBlacklist(fingerprint: String, blacklisted: Boolean) {
        viewModelScope.launch { repository.setBlacklisted(fingerprint, blacklisted) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsStore.setLanguage(language) }
    }

    fun connect(fingerprint: String) {
        val intent = Intent(context, EternalVpnService::class.java)
            .setAction(EternalVpnService.ACTION_CONNECT)
            .putExtra(EternalVpnService.EXTRA_FINGERPRINT, fingerprint)
        ContextCompat.startForegroundService(context, intent)
    }

    fun disconnect() {
        val intent = Intent(context, EternalVpnService::class.java)
            .setAction(EternalVpnService.ACTION_STOP)
        ContextCompat.startForegroundService(context, intent)
    }

    fun permissionDenied(fingerprint: String) {
        connectionStates.permissionDenied(fingerprint)
    }

    fun clearImportFeedback() {
        _uiState.update { it.copy(importOutcome = null, importError = null) }
    }

    private fun download(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        try {
            val response = connection.responseCode
            if (response !in 200..299) throw java.io.IOException("Subscription request failed")
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_SUBSCRIPTION_BYTES) throw java.io.IOException("Subscription too large")
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            return String(bytes, Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun subscriptionKey(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_SUBSCRIPTION_BYTES = 2 * 1024 * 1024
    }
}
