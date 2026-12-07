package com.axora.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.axora.app.R
import com.axora.app.data.network.ProxyEntry
import com.axora.app.domain.model.ProxyConfig
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// Раздел «Прокси-сервер»: свой сервер и бесплатный список с пинг-проверкой.
// Вынесен отдельно: здесь вся сетевая логика экрана настроек.

private const val PROXY_AUTO_REFRESH_MS = 5 * 60 * 1000L
private const val PROXY_AUTO_TEST_TIMEOUT_MS = 6_000L
private const val PROXY_AUTO_TEST_CONCURRENCY = 6
private val ProxyEntry.key: String get() = "$ip:$port"

@Composable
internal fun ProxySection(
    proxy: ProxyConfig?,
    onSetProxy: (ProxyConfig?) -> Unit,
    onLoadList: suspend (String) -> List<ProxyEntry>,
    onTest: suspend (ProxyConfig, Long) -> Result<Long>
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    var protocol by rememberSaveable { mutableStateOf(ProxyConfig.SCHEMES.first()) }
    var refreshKey by rememberSaveable { mutableIntStateOf(0) }
    var entries by remember(protocol) { mutableStateOf<List<ProxyEntry>?>(null) }
    var loading by remember(protocol) { mutableStateOf(true) }
    var loadError by remember(protocol) { mutableStateOf(false) }
    var visibleCount by rememberSaveable(protocol) { mutableIntStateOf(10) }
    val results = remember(protocol) { mutableStateMapOf<String, Long>() }
    val failed = remember(protocol) { mutableStateSetOf<String>() }
    val testingKeys = remember(protocol) { mutableStateSetOf<String>() }

    var ownScheme by rememberSaveable { mutableStateOf(ProxyConfig.SCHEMES.first()) }
    var hostDraft by rememberSaveable { mutableStateOf("") }
    var portDraft by rememberSaveable { mutableStateOf("") }
    val portValue = portDraft.trim().toIntOrNull()
    val ownValid = hostDraft.isNotBlank() && portValue != null && portValue in 1..65535

    var testingCurrent by remember { mutableStateOf(false) }
    var currentTest by remember { mutableStateOf<Result<Long>?>(null) }

    LaunchedEffect(protocol, refreshKey) {
        loading = true
        loadError = false
        // Новый список — новые проверки: старые замеры не должны «прилипать» к чужим адресам.
        results.clear()
        failed.clear()
        testingKeys.clear()
        entries = try {
            onLoadList(protocol)
        } catch (_: Exception) {
            loadError = true
            null
        }
        loading = false
    }

    // Пинг-проверка идёт только для видимых строк (по умолчанию 10, дальше — по кнопке «ещё»).
    // Раньше проверялись все 150 адресов сразу: 150 запросов каждые 5 минут — это трафик,
    // батарея и лишние сокеты, хотя пользователь видит первые десять.
    LaunchedEffect(protocol, refreshKey, entries, visibleCount) {
        val list = entries ?: return@LaunchedEffect
        val pending = list.take(visibleCount).filter { entry ->
            val key = entry.key
            key !in results && key !in failed && key !in testingKeys
        }
        if (pending.isEmpty()) return@LaunchedEffect
        val semaphore = Semaphore(PROXY_AUTO_TEST_CONCURRENCY)
        coroutineScope {
            pending.forEach { entry ->
                launch {
                    semaphore.withPermit {
                        val key = entry.key
                        testingKeys.add(key)
                        val config = ProxyConfig(
                            enabled = true,
                            scheme = entry.protocol.ifBlank { protocol },
                            host = entry.ip,
                            port = entry.port
                        )
                        onTest(config, PROXY_AUTO_TEST_TIMEOUT_MS)
                            .onSuccess { results[key] = it }
                            .onFailure { failed.add(key) }
                        testingKeys.remove(key)
                    }
                }
            }
        }
    }

    LaunchedEffect(protocol) {
        while (true) {
            delay(PROXY_AUTO_REFRESH_MS)
            refreshKey++
        }
    }

    val connect: (ProxyEntry) -> Unit = { entry ->
        val key = entry.key
        val config = ProxyConfig(
            enabled = true,
            scheme = entry.protocol.ifBlank { protocol },
            host = entry.ip,
            port = entry.port
        )
        if (key !in testingKeys) {
            scope.launch {
                val latency = results[key] ?: run {
                    testingKeys.add(key)
                    val attempt = onTest(config, PROXY_AUTO_TEST_TIMEOUT_MS)
                    testingKeys.remove(key)
                    attempt.getOrNull()?.also { results[key] = it } ?: run {
                        failed.add(key)
                        return@launch
                    }
                }
                onSetProxy(config)
                Toast.makeText(
                    context,
                    resources.getString(R.string.proxy_connected_toast, latency),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    SettingsCard {
        ProviderHeader(
            icon = Icons.Rounded.Lan,
            title = stringResource(R.string.proxy_title),
            subtitle = stringResource(R.string.proxy_subtitle),
            connected = proxy?.enabled == true
        )
        Spacer(modifier = Modifier.height(12.dp))
        SwitchRow(
            icon = Icons.Rounded.SwapHoriz,
            title = stringResource(R.string.proxy_enable),
            subtitle = stringResource(R.string.proxy_enable_subtitle),
            checked = proxy?.enabled == true,
            onCheckedChange = { enabled ->
                proxy?.let { onSetProxy(it.copy(enabled = enabled)) }
            }
        )

        if (proxy != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TonalIcon(Icons.Rounded.Computer)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = proxy.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface
                    )
                    // При включённом прокси статус и так показывает чип в шапке — не дублируем.
                    if (!proxy.enabled) {
                        Text(
                            text = stringResource(R.string.proxy_disabled_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            val testResult = currentTest
            when {
                testingCurrent -> TestStatusLine(
                    color = scheme.onSurfaceVariant,
                    icon = null,
                    text = stringResource(R.string.proxy_testing),
                    loading = true
                )
                testResult != null -> testResult.fold(
                    onSuccess = { ms ->
                        TestStatusLine(
                            color = scheme.primary,
                            icon = Icons.Rounded.CheckCircle,
                            text = stringResource(R.string.proxy_ok, ms)
                        )
                    },
                    onFailure = {
                        TestStatusLine(
                            color = scheme.error,
                            icon = Icons.Rounded.WarningAmber,
                            text = stringResource(R.string.proxy_fail)
                        )
                    }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            testingCurrent = true
                            currentTest = null
                            currentTest = onTest(proxy, 10_000L)
                            testingCurrent = false
                        }
                    },
                    enabled = !testingCurrent,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.proxy_test))
                }
                OutlinedButton(
                    onClick = {
                        currentTest = null
                        onSetProxy(null)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.proxy_remove))
                }
            }
        } else {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.proxy_none_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.proxy_warning),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    SettingsCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TonalIcon(Icons.Rounded.Dns)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.proxy_own_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(R.string.proxy_own_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProxyConfig.SCHEMES.forEach { candidate ->
                FilterChip(
                    selected = ownScheme == candidate,
                    onClick = { ownScheme = candidate },
                    label = { Text(candidate.uppercase()) }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsField(
                label = stringResource(R.string.proxy_host_label),
                value = hostDraft,
                placeholder = stringResource(R.string.proxy_host_placeholder),
                hideText = false,
                onValueChange = { hostDraft = it },
                modifier = Modifier.weight(1f)
            )
            SettingsField(
                label = stringResource(R.string.proxy_port_label),
                value = portDraft,
                placeholder = stringResource(R.string.proxy_port_placeholder),
                hideText = false,
                keyboardType = KeyboardType.Number,
                onValueChange = { portDraft = it },
                modifier = Modifier.weight(0.6f)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        FilledTonalButton(
            onClick = {
                val port = portDraft.trim().toIntOrNull() ?: return@FilledTonalButton
                onSetProxy(
                    ProxyConfig(
                        enabled = proxy?.enabled ?: true,
                        scheme = ownScheme,
                        host = hostDraft.trim(),
                        port = port
                    )
                )
                hostDraft = ""
                portDraft = ""
                Toast.makeText(context, R.string.proxy_saved, Toast.LENGTH_SHORT).show()
            },
            enabled = ownValid,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.proxy_save))
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    SettingsCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TonalIcon(Icons.Rounded.Public)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.proxy_free_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(R.string.proxy_free_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { refreshKey++ }, enabled = !loading) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.proxy_refresh),
                    tint = scheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProxyConfig.SCHEMES.forEach { candidate ->
                FilterChip(
                    selected = protocol == candidate,
                    onClick = { protocol = candidate },
                    label = { Text(candidate.uppercase()) }
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        val list = entries
        val okList = list.orEmpty()
            .filter { results.containsKey(it.key) }
            .sortedBy { results[it.key] }
        val pendingList = list.orEmpty().filter {
            val key = it.key
            !results.containsKey(key) && key !in failed
        }
        val display = okList + pendingList
        when {
            loadError -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = scheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.proxy_load_fail),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error
                )
            }
            list == null && loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.proxy_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            list == null -> {}
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.proxy_count, list.size, okList.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (testingKeys.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                            Text(
                                text = stringResource(R.string.proxy_auto_testing),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (okList.isEmpty() && pendingList.isEmpty() && testingKeys.isEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.proxy_none_alive),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                display.take(visibleCount).forEach { entry ->
                    val key = entry.key
                    ProxyRow(
                        entry = entry,
                        fallbackProtocol = protocol,
                        testing = key in testingKeys,
                        latency = results[key],
                        onConnect = { connect(entry) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (display.size > visibleCount) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(onClick = { visibleCount += 20 }) {
                            Text(stringResource(R.string.proxy_more))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProxyRow(
    entry: ProxyEntry,
    fallbackProtocol: String,
    testing: Boolean,
    latency: Long?,
    onConnect: (ProxyConfig) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = {
            onConnect(
                ProxyConfig(
                    enabled = true,
                    scheme = entry.protocol.ifBlank { fallbackProtocol },
                    host = entry.ip,
                    port = entry.port
                )
            )
        },
        enabled = !testing,
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${entry.ip}:${entry.port}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface
                )
                val geo = listOfNotNull(
                    entry.country?.takeIf { it.isNotBlank() && it != "Unknown" },
                    entry.city?.takeIf { it.isNotBlank() && it != "Unknown" },
                    entry.anonymity?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (geo.isNotEmpty()) {
                    Text(
                        text = geo,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            when {
                testing -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                latency != null -> {
                    val dark = scheme.surface.luminance() < 0.5f
                    val pingColor = when {
                        latency < 300 -> if (dark) Color(0xFF8FDCA8) else Color(0xFF146C3A)
                        latency < 1000 -> if (dark) Color(0xFFF2C979) else Color(0xFF8A5A00)
                        else -> scheme.error
                    }
                    Text(
                        text = stringResource(R.string.proxy_latency_ms, latency),
                        style = MaterialTheme.typography.labelLarge,
                        color = pingColor
                    )
                }
            }
        }
    }
}
