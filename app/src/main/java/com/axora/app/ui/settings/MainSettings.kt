package com.axora.app.ui.settings

import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.axora.app.BuildConfig
import com.axora.app.R
import com.axora.app.data.repository.BackupData
import com.axora.app.data.repository.SettingsRepository
import com.axora.app.domain.model.GenerationStats
import com.axora.app.domain.model.GenerationType
import com.axora.app.domain.model.PromptTemplate
import com.axora.app.ui.components.getGenerationTypeName
import com.axora.app.ui.theme.AxoraGradient
import com.axora.app.ui.viewmodel.ChatExportFormat
import com.axora.app.ui.viewmodel.UpdateStatus
import com.axora.app.ui.viewmodel.UpdateUiState
import java.io.File

// Главный экран настроек: тема, язык, генерация, шаблоны, статистика, бэкап,
// хранилище и «О приложении». Раздел «Подключение» и «Прокси» — в соседних файлах.

private const val FEEDBACK_URL = "https://github.com/denvisss/AxoraAI/discussions/1"
private const val REPO_URL = "https://github.com/denvisss/AxoraAI"
private const val SUPPORT_URL = "https://dalink.to/denvisss"
@Composable
internal fun MainSettings(
    autoSave: Boolean,
    onAutoSaveChange: (Boolean) -> Unit,
    autoTranslate: Boolean,
    onAutoTranslateChange: (Boolean) -> Unit,
    darkTheme: Boolean?,
    onThemeChange: (Boolean?) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    amoled: Boolean,
    onAmoledThemeSelected: () -> Unit,
    onAmoledOff: () -> Unit,
    templates: List<PromptTemplate>,
    onAddTemplate: (String) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
    stats: GenerationStats,
    pendingImport: BackupData?,
    onExportPick: () -> Unit,
    onImportPick: () -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    onShareChat: (GenerationType) -> Unit,
    language: String,
    onLanguageChange: (String) -> Unit,
    update: UpdateUiState,
    updateTag: String,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    mediaSize: Long,
    onClearMedia: () -> Unit,
    allKeysConnected: Boolean,
    onOpenConnection: () -> Unit,
    onOpenProxy: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    var showClearMediaDialog by remember { mutableStateOf(false) }
    var themeMenuExpanded by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showAddTemplateDialog by remember { mutableStateOf(false) }
    var newTemplateText by remember { mutableStateOf("") }
    var showShareChatDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    pendingImport?.let { backup ->
        AlertDialog(
            onDismissRequest = onCancelImport,
            title = { Text(stringResource(R.string.backup_confirm_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.backup_confirm_text,
                        backup.messages.size,
                        backup.templates.size
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmImport) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = onCancelImport) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    val shareTitle = stringResource(R.string.about_share)
    val shareText = stringResource(R.string.about_share_text)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AxoraGradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
        Column {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface
            )
            Text(
                text = stringResource(R.string.footer),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
    }


    SectionLabel(stringResource(R.string.section_connection))
    Surface(
        onClick = onOpenConnection,
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TonalIcon(Icons.Rounded.Key)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.connection_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(
                        if (allKeysConnected) R.string.connection_all_set else R.string.connection_subtitle
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Surface(
        onClick = onOpenProxy,
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TonalIcon(Icons.Rounded.Lan)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.proxy_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(R.string.proxy_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant
            )
        }
    }

    SectionLabel(stringResource(R.string.section_app))
    SettingsCard {
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { themeMenuExpanded = true },
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TonalIcon(Icons.Rounded.Palette)
                        Column {
                            Text(
                                text = stringResource(R.string.theme_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    when {
                                        darkTheme == null -> R.string.theme_system
                                        darkTheme == false -> R.string.theme_light
                                        amoled -> R.string.theme_amoled_title
                                        else -> R.string.theme_dark
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = themeMenuExpanded,
                onDismissRequest = { themeMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.theme_system)) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (darkTheme == null) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (darkTheme == null) scheme.primary else scheme.outlineVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        themeMenuExpanded = false
                        onThemeChange(null)
                        onAmoledOff()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.theme_light)) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (darkTheme == false) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (darkTheme == false) scheme.primary else scheme.outlineVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        themeMenuExpanded = false
                        onThemeChange(false)
                        onAmoledOff()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.theme_dark)) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (darkTheme == true && !amoled) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (darkTheme == true && !amoled) scheme.primary else scheme.outlineVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        themeMenuExpanded = false
                        onThemeChange(true)
                        onAmoledOff()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.theme_amoled_title)) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (darkTheme == true && amoled) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (darkTheme == true && amoled) scheme.primary else scheme.outlineVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        themeMenuExpanded = false
                        onAmoledThemeSelected()
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        SwitchRow(
            icon = Icons.Rounded.Palette,
            title = stringResource(R.string.theme_dynamic_title),
            subtitle = stringResource(R.string.theme_dynamic_subtitle),
            checked = dynamicColor,
            onCheckedChange = onDynamicColorChange
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            onClick = { showLanguageDialog = true },
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TonalIcon(Icons.Rounded.Language)
                    Column {
                        Text(
                            text = stringResource(R.string.language_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                if (language == SettingsRepository.DEFAULT_LANGUAGE) {
                                    R.string.language_ru
                                } else {
                                    R.string.language_en
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    SectionLabel(stringResource(R.string.section_generation))
    SettingsCard {
        SwitchRow(
            icon = Icons.Rounded.SaveAlt,
            title = stringResource(R.string.auto_save_title),
            subtitle = stringResource(R.string.auto_save_subtitle),
            checked = autoSave,
            onCheckedChange = onAutoSaveChange
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(12.dp))
        SwitchRow(
            icon = Icons.Rounded.Translate,
            title = stringResource(R.string.auto_translate_title),
            subtitle = stringResource(R.string.auto_translate_subtitle),
            checked = autoTranslate,
            onCheckedChange = onAutoTranslateChange
        )
    }

    Spacer(modifier = Modifier.height(20.dp))

    SectionLabel(stringResource(R.string.templates_section))
    SettingsCard {
        if (templates.isEmpty()) {
            Text(
                text = stringResource(R.string.templates_empty),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            templates.forEachIndexed { index, template ->
                if (index > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = template.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (template.placeholders.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.templates_placeholders, template.placeholders.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onDeleteTemplate(template.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        GradientButton(
            icon = Icons.Rounded.Add,
            text = stringResource(R.string.templates_add),
            onClick = {
                newTemplateText = ""
                showAddTemplateDialog = true
            }
        )
    }

    Spacer(modifier = Modifier.height(20.dp))

    SectionLabel(stringResource(R.string.stats_section))
    SettingsCard {
        StatsRow(
            icon = Icons.Rounded.Image,
            title = stringResource(R.string.stats_images),
            today = stats.imagesToday,
            week = stats.imagesWeek,
            total = stats.imagesTotal
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(12.dp))
        StatsRow(
            icon = Icons.Rounded.TextFields,
            title = stringResource(R.string.stats_texts),
            today = stats.textsToday,
            week = stats.textsWeek,
            total = stats.textsTotal
        )
    }

    Spacer(modifier = Modifier.height(20.dp))

    SectionLabel(stringResource(R.string.backup_section))
    SettingsCard {
        LinkRow(
            icon = Icons.Rounded.IosShare,
            title = stringResource(R.string.share_chat_title),
            trailingIcon = Icons.Rounded.ChevronRight,
            onClick = { showShareChatDialog = true }
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinkRow(
            icon = Icons.Rounded.IosShare,
            title = stringResource(R.string.backup_export),
            trailingIcon = Icons.Rounded.ChevronRight,
            onClick = onExportPick
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinkRow(
            icon = Icons.Rounded.Download,
            title = stringResource(R.string.backup_import),
            trailingIcon = Icons.Rounded.ChevronRight,
            onClick = onImportPick
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.backup_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    }

    Spacer(modifier = Modifier.height(20.dp))

    SectionLabel(stringResource(R.string.section_storage))
    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TonalIcon(Icons.Rounded.CleaningServices)
                Column {
                    Text(
                        text = stringResource(R.string.storage_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = if (mediaSize > 0) {
                            stringResource(R.string.storage_used, Formatter.formatFileSize(context, mediaSize))
                        } else {
                            stringResource(R.string.storage_empty)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            TextButton(
                onClick = { showClearMediaDialog = true },
                enabled = mediaSize > 0
            ) {
                Text(
                    text = stringResource(R.string.storage_clear),
                    color = if (mediaSize > 0) scheme.error else scheme.onSurfaceVariant
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    Spacer(modifier = Modifier.height(16.dp))



    Spacer(modifier = Modifier.height(20.dp))
    SectionLabel(stringResource(R.string.section_about))
    SettingsCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TonalIcon(Icons.Rounded.Info)
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        LinkRow(
            icon = Icons.Rounded.SystemUpdateAlt,
            title = stringResource(R.string.update_title),
            subtitle = (if (update.status == UpdateStatus.Available) update.version else updateTag)
                .takeIf { it.isNotEmpty() }
                ?.let { stringResource(R.string.update_available, it) },
            trailingIcon = Icons.Rounded.ChevronRight,
            onClick = {
                val status = update.status
                if (status == UpdateStatus.Idle || status == UpdateStatus.UpToDate || status == UpdateStatus.Error) {
                    onCheckUpdate()
                }
                showUpdateDialog = true
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinkRow(
            icon = Icons.Rounded.Public,
            title = stringResource(R.string.about_repo),
            trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
            onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, REPO_URL.toUri()))
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinkRow(
            icon = Icons.Rounded.Share,
            title = shareTitle,
            trailingIcon = Icons.Rounded.ChevronRight,
            onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(intent, shareTitle))
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinkRow(
            icon = Icons.Rounded.Forum,
            title = stringResource(R.string.about_feedback),
            trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
            onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, FEEDBACK_URL.toUri()))
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinkRow(
            icon = Icons.Rounded.VolunteerActivism,
            title = stringResource(R.string.about_support),
            trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
            onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, SUPPORT_URL.toUri()))
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.about_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.about_license),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant
        )
    }

    if (showClearMediaDialog) {
        AlertDialog(
            onDismissRequest = { showClearMediaDialog = false },
            title = { Text(stringResource(R.string.storage_clear_title)) },
            text = { Text(stringResource(R.string.storage_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearMediaDialog = false
                        onClearMedia()
                        Toast.makeText(context, R.string.storage_cleared, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.storage_clear), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearMediaDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.language_title)) },
            text = {
                Column {
                    LanguageOption(
                        title = stringResource(R.string.language_ru),
                        selected = language == SettingsRepository.DEFAULT_LANGUAGE,
                        onClick = {
                            showLanguageDialog = false
                            onLanguageChange(SettingsRepository.DEFAULT_LANGUAGE)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LanguageOption(
                        title = stringResource(R.string.language_en),
                        selected = language == SettingsRepository.LANGUAGE_EN,
                        onClick = {
                            showLanguageDialog = false
                            onLanguageChange(SettingsRepository.LANGUAGE_EN)
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showShareChatDialog) {
        AlertDialog(
            onDismissRequest = { showShareChatDialog = false },
            title = { Text(stringResource(R.string.chat_pick_title)) },
            text = {
                Column {
                    GenerationType.entries.forEach { type ->
                        LanguageOption(
                            title = getGenerationTypeName(type),
                            selected = false,
                            onClick = {
                                showShareChatDialog = false
                                onShareChat(type)
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showShareChatDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAddTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showAddTemplateDialog = false },
            title = { Text(stringResource(R.string.templates_add_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newTemplateText,
                        onValueChange = { newTemplateText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        placeholder = { Text(stringResource(R.string.templates_add_hint)) },
                        shape = RoundedCornerShape(16.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.templates_add_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newTemplateText.isNotBlank(),
                    onClick = {
                        onAddTemplate(newTemplateText)
                        showAddTemplateDialog = false
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTemplateDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showUpdateDialog) {
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                when (update.status) {
                    UpdateStatus.Checking, UpdateStatus.Idle -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        Text(stringResource(R.string.update_checking))
                    }
                    UpdateStatus.UpToDate -> Text(
                        stringResource(R.string.update_up_to_date, BuildConfig.VERSION_NAME)
                    )
                    UpdateStatus.Available -> Column {
                        Text(stringResource(R.string.update_available, update.version))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.update_available_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    UpdateStatus.Downloading -> Column {
                        Text(
                            if (update.progress > 0) {
                                stringResource(R.string.update_download, update.progress)
                            } else {
                                stringResource(R.string.update_download_indeterminate)
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { update.progress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    UpdateStatus.Ready -> Text(stringResource(R.string.update_ready))
                    UpdateStatus.Error -> Text(
                        update.error ?: stringResource(R.string.update_error_check)
                    )
                }
            },
            confirmButton = {
                when (update.status) {
                    UpdateStatus.Available -> TextButton(onClick = onDownloadUpdate) {
                        Text(stringResource(R.string.update_action_download))
                    }
                    UpdateStatus.Ready -> TextButton(
                        onClick = {
                            update.filePath?.let { installUpdate(context, File(it)) }
                        }
                    ) {
                        Text(stringResource(R.string.update_install))
                    }
                    UpdateStatus.Error -> TextButton(onClick = onCheckUpdate) {
                        Text(stringResource(R.string.update_retry))
                    }
                    else -> {}
                }
            },
            dismissButton = {
                if (update.status != UpdateStatus.Checking && update.status != UpdateStatus.Downloading) {
                    TextButton(onClick = { showUpdateDialog = false }) {
                        Text(
                            stringResource(
                                if (update.status == UpdateStatus.UpToDate) R.string.update_ok else R.string.update_later
                            )
                        )
                    }
                }
            }
        )
    }
}