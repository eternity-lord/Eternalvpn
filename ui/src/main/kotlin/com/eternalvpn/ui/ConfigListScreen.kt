package com.eternalvpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eternalvpn.data.ConfigSummary
import com.eternalvpn.parser.Protocol

enum class ConfigSort { SCORE, DOWNLOAD, UPLOAD, PING, NAME }

@Composable
fun ConfigListScreen(
    summaries: List<ConfigSummary>,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onImportClick: () -> Unit = {},
    onConfigClick: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
    onTogglePin: (String, Boolean) -> Unit = { _, _ -> },
    onToggleBlacklist: (String, Boolean) -> Unit = { _, _ -> },
) {
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(ConfigSort.SCORE) }
    var protocolFilter by remember { mutableStateOf<Protocol?>(null) }
    var aliveOnly by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }

    val visible = remember(summaries, query, sort, protocolFilter, aliveOnly) {
        summaries
            .filter { item ->
                val matchesQuery = query.isBlank() || listOf(
                    item.name,
                    item.serverHost,
                    item.countryCode.orEmpty(),
                    item.protocol.name,
                ).any { it.contains(query, ignoreCase = true) }
                val matchesProtocol = protocolFilter == null || item.protocol == protocolFilter
                val matchesAlive = !aliveOnly || item.alive == true
                matchesQuery && matchesProtocol && matchesAlive
            }
            .sortedWith(configComparator(sort))
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text(tr("جستجو", "Search")) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { SortChip(ConfigSort.SCORE, tr("امتیاز", "Score"), sort) { sort = it } }
                item { SortChip(ConfigSort.DOWNLOAD, "↓", sort) { sort = it } }
                item { SortChip(ConfigSort.UPLOAD, "↑", sort) { sort = it } }
                item { SortChip(ConfigSort.PING, tr("تأخیر", "Ping"), sort) { sort = it } }
                item { SortChip(ConfigSort.NAME, tr("نام", "Name"), sort) { sort = it } }
                item {
                    FilterChip(
                        selected = aliveOnly,
                        onClick = { aliveOnly = !aliveOnly },
                        label = { Text(tr("فقط فعال", "Alive only")) },
                    )
                }
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = protocolFilter == null,
                        onClick = { protocolFilter = null },
                        label = { Text(tr("همه", "All")) },
                    )
                }
                items(Protocol.entries) { protocol ->
                    FilterChip(
                        selected = protocolFilter == protocol,
                        onClick = { protocolFilter = if (protocolFilter == protocol) null else protocol },
                        label = { Text(protocol.name) },
                    )
                }
            }

            when {
                isLoading -> LoadingState(Modifier.weight(1f))
                errorMessage != null -> EmptyState(
                    title = tr("خطا در بارگذاری", "Could not load configs"),
                    message = errorMessage,
                    modifier = Modifier.weight(1f),
                )
                summaries.isEmpty() -> EmptyState(
                    title = tr("هنوز کانفیگی ندارید", "No configs yet"),
                    message = tr("با دکمه مثبت یک لینک، اشتراک یا فایل اضافه کنید.", "Use + to add a link, subscription, or file."),
                    modifier = Modifier.weight(1f),
                )
                visible.isEmpty() -> Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(tr("نتیجه‌ای پیدا نشد", "No matching configs"))
                    TextButton(onClick = {
                        query = ""
                        protocolFilter = null
                        aliveOnly = false
                    }) { Text(tr("پاک کردن فیلترها", "Clear filters")) }
                }
                else -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(visible, key = { it.fingerprint }) { item ->
                        ConfigRow(
                            summary = item,
                            selected = item.fingerprint in selected,
                            onClick = { onConfigClick(item.fingerprint) },
                            onLongClick = {
                                selected = if (item.fingerprint in selected) selected - item.fingerprint else selected + item.fingerprint
                            },
                        )
                    }
                }
            }

            if (selected.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        tr("${selected.size} انتخاب شده", "${selected.size} selected"),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    IconButton(onClick = {
                        selected.forEach { fingerprint ->
                            val item = summaries.firstOrNull { it.fingerprint == fingerprint } ?: return@forEach
                            onTogglePin(fingerprint, !item.pinned)
                        }
                        selected = emptySet()
                    }) {
                        Icon(Icons.Rounded.PushPin, contentDescription = tr("سنجاق", "Pin"))
                    }
                    IconButton(onClick = {
                        selected.forEach { fingerprint ->
                            val item = summaries.firstOrNull { it.fingerprint == fingerprint } ?: return@forEach
                            onToggleBlacklist(fingerprint, !item.blacklisted)
                        }
                        selected = emptySet()
                    }) {
                        Icon(Icons.Rounded.Block, contentDescription = tr("ممنوع", "Blacklist"))
                    }
                    IconButton(onClick = {
                        selected.forEach(onDelete)
                        selected = emptySet()
                    }) {
                        Icon(Icons.Rounded.Delete, contentDescription = tr("حذف", "Delete"), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = onImportClick,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = tr("افزودن کانفیگ", "Add config"))
        }
    }
}

@Composable
private fun SortChip(type: ConfigSort, label: String, current: ConfigSort, onSelect: (ConfigSort) -> Unit) {
    FilterChip(selected = current == type, onClick = { onSelect(type) }, label = { Text(label) })
}

private fun configComparator(sort: ConfigSort): Comparator<ConfigSummary> {
    val byScore = compareByDescending<ConfigSummary> { it.score ?: -1 }
    val byDownload = compareByDescending<ConfigSummary> { it.lastDownloadBytesPerSecond ?: -1.0 }
    val byUpload = compareByDescending<ConfigSummary> { it.lastUploadBytesPerSecond ?: -1.0 }
    val byPing = compareBy<ConfigSummary> { it.lastPingMs ?: Long.MAX_VALUE }
    val byName = compareBy<ConfigSummary> { it.name.lowercase() }
    val primary = when (sort) {
        ConfigSort.SCORE -> byScore
        ConfigSort.DOWNLOAD -> byDownload
        ConfigSort.UPLOAD -> byUpload
        ConfigSort.PING -> byPing
        ConfigSort.NAME -> byName
    }
    return Comparator { a, b ->
        val pinnedComparison = b.pinned.compareTo(a.pinned)
        if (pinnedComparison != 0) {
            pinnedComparison
        } else {
            val primaryComparison = primary.compare(a, b)
            if (primaryComparison != 0) primaryComparison else a.name.lowercase().compareTo(b.name.lowercase())
        }
    }
}
