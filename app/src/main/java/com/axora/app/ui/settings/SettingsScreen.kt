package com.axora.app.ui.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.axora.app.R
import com.axora.app.domain.model.GenerationType
import com.axora.app.ui.components.getGenerationTypeName
import com.axora.app.ui.viewmodel.ChatExportFormat
import com.axora.app.ui.viewmodel.SettingsViewModel
import com.axora.app.ui.viewmodel.TemplateViewModel
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private enum class SettingsLevel { Main, Connection, Proxy }

// Дата в имени файла бэкапа: формат стабилен независимо от локали.
private val backupStampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel,
    templateViewModel: TemplateViewModel,
    onLanguageChange: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val templates by templateViewModel.templates.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val pendingImport by viewModel.pendingImport.collectAsState()
    val groqCheck by viewModel.groqCheck.collectAsState()
    val cloudflareCheck by viewModel.cloudflareCheck.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { target ->
        viewModel.exportBackup(
            target, context,
            onError = { message ->
                Toast.makeText(context, resources.getString(R.string.backup_error, message), Toast.LENGTH_LONG).show()
            },
            onSuccess = { Toast.makeText(context, R.string.export_done, Toast.LENGTH_SHORT).show() }
        )
    } }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { target ->
        viewModel.readBackupForImport(
            target, context,
            onError = { message ->
                Toast.makeText(context, resources.getString(R.string.backup_error, message), Toast.LENGTH_LONG).show()
            }
        )
    } }
    var level by rememberSaveable { mutableStateOf(SettingsLevel.Main) }
    var pendingShareChatType by remember { mutableStateOf<GenerationType?>(null) }
    var showShareFormatDialog by remember { mutableStateOf(false) }

    fun shareFormat(format: ChatExportFormat) {
        val type = pendingShareChatType
        showShareFormatDialog = false
        pendingShareChatType = null
        if (type == null) return
        viewModel.shareChatExportAs(
            type, format, context,
            onEmpty = { Toast.makeText(context, R.string.export_empty, Toast.LENGTH_SHORT).show() },
            onError = { Toast.makeText(context, R.string.share_error, Toast.LENGTH_SHORT).show() }
        )
    }
    val scheme = MaterialTheme.colorScheme

    LaunchedEffect(Unit) { viewModel.refresh() }

    BackHandler(enabled = level != SettingsLevel.Main) { level = SettingsLevel.Main }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            when (level) {
                                SettingsLevel.Connection -> R.string.connection_title
                                SettingsLevel.Proxy -> R.string.proxy_title
                                SettingsLevel.Main -> R.string.settings_title
                            }
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (level != SettingsLevel.Main) level = SettingsLevel.Main else onBack()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surface,
                    titleContentColor = scheme.onSurface,
                    navigationIconContentColor = scheme.onSurface
                )
            )
        },
        containerColor = scheme.background
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            AnimatedContent(
                targetState = level,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 6 })
                        .togetherWith(fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 6 })
                },
                label = "settingsLevel"
            ) { currentLevel ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                Spacer(modifier = Modifier.height(8.dp))
                when (currentLevel) {
                    SettingsLevel.Connection -> ConnectionSettings(
                        groqApiKey = state.groqApiKey,
                        onGroqKeySave = viewModel::setGroqApiKey,
                        cfAccountId = state.cfAccountId,
                        onCfAccountIdSave = viewModel::setCfAccountId,
                        cfApiToken = state.cfApiToken,
                        onCfApiTokenSave = viewModel::setCfApiToken,
                        keyStorageEncrypted = state.keyStorageEncrypted,
                        groqCheck = groqCheck,
                        onCheckGroq = viewModel::checkGroq,
                        cloudflareCheck = cloudflareCheck,
                        onCheckCloudflare = viewModel::checkCloudflare
                    )
                    SettingsLevel.Proxy -> ProxySection(
                        proxy = state.proxy,
                        onSetProxy = viewModel::setProxy,
                        onLoadList = viewModel::loadProxyList,
                        onTest = viewModel::testProxy
                    )
                    SettingsLevel.Main -> MainSettings(
                        autoSave = state.autoSave,
                        onAutoSaveChange = viewModel::setAutoSave,
                        autoTranslate = state.autoTranslate,
                        onAutoTranslateChange = viewModel::setAutoTranslate,
                        darkTheme = state.darkTheme,
                        onThemeChange = viewModel::setDarkTheme,
                        dynamicColor = state.dynamicColor,
                        onDynamicColorChange = viewModel::setDynamicColor,
                        amoled = state.amoled,
                        onAmoledThemeSelected = {
                            viewModel.setDarkTheme(true)
                            viewModel.setAmoled(true)
                        },
                        onAmoledOff = { viewModel.setAmoled(false) },
                        templates = templates,
                        onAddTemplate = templateViewModel::addTemplate,
                        onDeleteTemplate = templateViewModel::deleteTemplate,
                        stats = state.stats,
                        pendingImport = pendingImport,
                        onExportPick = {
                            val stamp = backupStampFormatter.format(LocalDateTime.now())
                            exportLauncher.launch("axora_backup_$stamp.json")
                        },
                        onImportPick = { importLauncher.launch(arrayOf("application/json")) },
                        onConfirmImport = {
                            viewModel.confirmImport(
                                onDone = { Toast.makeText(context, R.string.backup_done, Toast.LENGTH_SHORT).show() },
                                onError = { message ->
                                    Toast.makeText(context, resources.getString(R.string.backup_error, message), Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        onCancelImport = { viewModel.cancelImport() },
                        onShareChat = { type ->
                            pendingShareChatType = type
                            showShareFormatDialog = true
                        },
                        language = state.language,
                        onLanguageChange = onLanguageChange,
                        update = state.update,
                        updateTag = state.availableUpdateTag,
                        onCheckUpdate = viewModel::checkForUpdate,
                        onDownloadUpdate = viewModel::downloadUpdate,
                        mediaSize = state.mediaSize,
                        onClearMedia = viewModel::clearMedia,
                        allKeysConnected = state.groqApiKey.isNotBlank() &&
                            state.cfAccountId.isNotBlank() &&
                            state.cfApiToken.isNotBlank(),
                        onOpenConnection = { level = SettingsLevel.Connection },
                        onOpenProxy = { level = SettingsLevel.Proxy }
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }

    if (showShareFormatDialog) {
        val type = pendingShareChatType
        AlertDialog(
            onDismissRequest = { showShareFormatDialog = false; pendingShareChatType = null },
            title = {
                Text(
                    text = if (type != null) {
                        stringResource(R.string.export_format_title, getGenerationTypeName(type))
                    } else {
                        stringResource(R.string.export_format_title_plain)
                    }
                )
            },
            text = {
                Column {
                    LanguageOption(
                        title = stringResource(R.string.export_format_text),
                        selected = false,
                        onClick = { shareFormat(ChatExportFormat.TEXT) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LanguageOption(
                        title = stringResource(R.string.export_format_markdown),
                        selected = false,
                        onClick = { shareFormat(ChatExportFormat.MARKDOWN) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LanguageOption(
                        title = stringResource(R.string.export_format_pdf),
                        selected = false,
                        onClick = { shareFormat(ChatExportFormat.PDF) }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showShareFormatDialog = false; pendingShareChatType = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
