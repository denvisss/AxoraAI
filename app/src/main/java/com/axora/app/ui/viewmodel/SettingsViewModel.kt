package com.axora.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import android.net.Uri
import com.axora.app.BuildConfig
import com.axora.app.data.local.dao.ChatDao
import com.axora.app.data.local.entity.ChatMessageEntity
import com.axora.app.data.network.ConnectionCheckClient
import com.axora.app.data.network.GitHubRelease
import com.axora.app.data.network.ProxyEntry
import com.axora.app.data.repository.BackupData
import com.axora.app.data.repository.BackupMessage
import com.axora.app.data.repository.BackupSettings
import com.axora.app.data.repository.MediaStorage
import com.axora.app.data.repository.SettingsRepository
import com.axora.app.data.repository.TemplateStore
import com.axora.app.data.repository.UpdateManager
import com.axora.app.di.NetworkModule
import com.axora.app.domain.model.ChatMessage
import com.axora.app.domain.model.GenerationStats
import com.axora.app.domain.model.GenerationType
import com.axora.app.domain.model.ImageFormat
import com.axora.app.domain.model.ProxyConfig
import com.axora.app.util.ChatExport
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private const val MAX_BACKUP_BYTES = 50L * 1024 * 1024
private const val REFRESH_DEBOUNCE_MS = 1_000L

data class SettingsUiState(
    val groqApiKey: String = "",
    val cfAccountId: String = "",
    val cfApiToken: String = "",
    val autoSave: Boolean = false,
    val autoTranslate: Boolean = true,
    val darkTheme: Boolean? = null,
    val dynamicColor: Boolean = true,
    val amoled: Boolean = false,
    val textModel: String = SettingsRepository.DEFAULT_TEXT_MODEL,
    val language: String = SettingsRepository.DEFAULT_LANGUAGE,
    val mediaSize: Long = 0L,
    val keyStorageEncrypted: Boolean = true,
    val availableUpdateTag: String = "",
    val proxy: ProxyConfig? = null,
    val stats: GenerationStats = GenerationStats(),
    val update: UpdateUiState = UpdateUiState()
)

enum class UpdateStatus { Idle, Checking, UpToDate, Available, Downloading, Ready, Error }

/** Состояние живой проверки ключей провайдера. */
sealed interface ProviderCheck {
    data object Idle : ProviderCheck
    data object Checking : ProviderCheck
    data class Ok(val latencyMs: Long, val models: Int) : ProviderCheck
    data object NoKeys : ProviderCheck
    data object InvalidKey : ProviderCheck
    data object Forbidden : ProviderCheck
    data object NotFound : ProviderCheck
    data object Offline : ProviderCheck
    data class Failure(val detail: String) : ProviderCheck
}

data class UpdateUiState(
    val status: UpdateStatus = UpdateStatus.Idle,
    val version: String = "",
    val progress: Int = 0,
    val release: GitHubRelease? = null,
    val filePath: String? = null,
    val error: String? = null
)

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val mediaStorage: MediaStorage,
    private val updateManager: UpdateManager,
    private val chatDao: ChatDao,
    private val templateStore: TemplateStore,
    private val connectionCheck: ConnectionCheckClient
) : ViewModel() {

    private val gson = Gson()

    // Результаты «Проверить подключение»: по одному состоянию на провайдера.
    private val _groqCheck = MutableStateFlow<ProviderCheck>(ProviderCheck.Idle)
    val groqCheck: StateFlow<ProviderCheck> = _groqCheck.asStateFlow()

    private val _cloudflareCheck = MutableStateFlow<ProviderCheck>(ProviderCheck.Idle)
    val cloudflareCheck: StateFlow<ProviderCheck> = _cloudflareCheck.asStateFlow()

    private val _pendingImport = MutableStateFlow<BackupData?>(null)
    val pendingImport: StateFlow<BackupData?> = _pendingImport.asStateFlow()

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    // ViewModel создаётся вместе с Activity (тема читается сразу), а экран настроек
    // зовёт refresh() при каждом открытии. Без этого флага первый показ делал бы
    // двойной поход в БД за статистикой и размером медиа.
    @Volatile private var lastRefreshAt = 0L

    fun refresh() {
        val now = System.currentTimeMillis()
        if (now - lastRefreshAt < REFRESH_DEBOUNCE_MS) return
        lastRefreshAt = now
        _uiState.update {
            it.copy(
                groqApiKey = settings.getGroqApiKey(),
                cfAccountId = settings.getCfAccountId(),
                cfApiToken = settings.getCfApiToken(),
                autoSave = settings.isAutoSaveEnabled(),
                autoTranslate = settings.isAutoTranslateEnabled(),
                darkTheme = settings.isDarkThemeEnabled(),
                dynamicColor = settings.isDynamicColorEnabled(),
                amoled = settings.isAmoledEnabled(),
                textModel = settings.getTextModel(),
                language = settings.getAppLanguage(),
                keyStorageEncrypted = settings.isKeyStorageEncrypted,
                availableUpdateTag = settings.getAvailableUpdateTag()
                    ?.takeIf { UpdateManager.isNewerVersion(it, BuildConfig.VERSION_NAME) }
                    .orEmpty(),
                proxy = settings.getProxy()
            )
        }
        viewModelScope.launch {
            val size = mediaStorage.generatedMediaSize()
            _uiState.update { it.copy(mediaSize = size) }
        }
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { loadStats() }
            _uiState.update { it.copy(stats = stats) }
        }
    }

    private suspend fun loadStats(): GenerationStats {
        val dayStart = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        val weekStart = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        return GenerationStats(
            imagesToday = chatDao.countAssistantMessages(GenerationType.IMAGE.name, dayStart),
            imagesWeek = chatDao.countAssistantMessages(GenerationType.IMAGE.name, weekStart),
            imagesTotal = chatDao.countAssistantMessagesTotal(GenerationType.IMAGE.name),
            textsToday = chatDao.countAssistantMessages(GenerationType.TEXT.name, dayStart),
            textsWeek = chatDao.countAssistantMessages(GenerationType.TEXT.name, weekStart),
            textsTotal = chatDao.countAssistantMessagesTotal(GenerationType.TEXT.name)
        )
    }

    private fun BackupMessage.toEntity() = ChatMessageEntity(
        role = role,
        text = text,
        imageUrl = imageUrl,
        videoUrl = videoUrl,
        audioUrl = audioUrl,
        textContent = textContent,
        originalPrompt = originalPrompt,
        translatedPrompt = translatedPrompt,
        generationType = generationType,
        timestamp = timestamp,
        isError = isError
    )

    fun setGroqApiKey(key: String) {
        settings.setGroqApiKey(key)
        _uiState.update { it.copy(groqApiKey = key.trim()) }
        // Ключ поменялся — прошлый результат проверки больше не про него.
        _groqCheck.value = ProviderCheck.Idle
    }

    /**
     * Проверка ключей в один тап. Сеть и разбор ошибок — в ConnectionCheckClient,
     * здесь только состояние для UI и перевод в понятный текст.
     *
     * Проверяем именно переданные значения (черновик из поля), а не сохранённые:
     * ключ сохраняется при закрытии экрана, и раньше кнопка «Проверить» отвечала
     * «Сначала введите ключи» сразу после ввода.
     */
    fun checkGroq(apiKey: String = settings.getGroqApiKey()) {
        if (_groqCheck.value == ProviderCheck.Checking) return
        _groqCheck.value = ProviderCheck.Checking
        viewModelScope.launch {
            _groqCheck.value = when (val result = connectionCheck.checkGroq(apiKey)) {
                is ConnectionCheckClient.Result.Ok -> ProviderCheck.Ok(result.latencyMs, result.models)
                ConnectionCheckClient.Result.NoKeys -> ProviderCheck.NoKeys
                ConnectionCheckClient.Result.InvalidKey -> ProviderCheck.InvalidKey
                ConnectionCheckClient.Result.Forbidden -> ProviderCheck.Forbidden
                ConnectionCheckClient.Result.NotFound -> ProviderCheck.NotFound
                ConnectionCheckClient.Result.Offline -> ProviderCheck.Offline
                is ConnectionCheckClient.Result.Failure -> ProviderCheck.Failure(result.detail)
            }
        }
    }

    fun checkCloudflare(
        accountId: String = settings.getCfAccountId(),
        token: String = settings.getCfApiToken()
    ) {
        if (_cloudflareCheck.value == ProviderCheck.Checking) return
        _cloudflareCheck.value = ProviderCheck.Checking
        viewModelScope.launch {
            val result = connectionCheck.checkCloudflare(accountId, token)
            _cloudflareCheck.value = when (result) {
                is ConnectionCheckClient.Result.Ok -> ProviderCheck.Ok(result.latencyMs, result.models)
                ConnectionCheckClient.Result.NoKeys -> ProviderCheck.NoKeys
                ConnectionCheckClient.Result.InvalidKey -> ProviderCheck.InvalidKey
                ConnectionCheckClient.Result.Forbidden -> ProviderCheck.Forbidden
                ConnectionCheckClient.Result.NotFound -> ProviderCheck.NotFound
                ConnectionCheckClient.Result.Offline -> ProviderCheck.Offline
                is ConnectionCheckClient.Result.Failure -> ProviderCheck.Failure(result.detail)
            }
        }
    }

    fun setCfAccountId(id: String) {
        settings.setCfAccountId(id)
        _uiState.update { it.copy(cfAccountId = id.trim()) }
    }

    fun setCfApiToken(token: String) {
        settings.setCfApiToken(token)
        _uiState.update { it.copy(cfApiToken = token.trim()) }
    }

    fun setAutoSave(enabled: Boolean) {
        settings.setAutoSaveEnabled(enabled)
        _uiState.update { it.copy(autoSave = enabled) }
    }

    fun setAutoTranslate(enabled: Boolean) {
        settings.setAutoTranslateEnabled(enabled)
        _uiState.update { it.copy(autoTranslate = enabled) }
    }

    fun setDarkTheme(enabled: Boolean?) {
        settings.setDarkThemeEnabled(enabled)
        _uiState.update { it.copy(darkTheme = enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        settings.setDynamicColorEnabled(enabled)
        _uiState.update { it.copy(dynamicColor = enabled) }
    }

    fun setAmoled(enabled: Boolean) {
        settings.setAmoledEnabled(enabled)
        _uiState.update { it.copy(amoled = enabled) }
    }

    fun setTextModel(model: String) {
        settings.setTextModel(model)
        _uiState.update { it.copy(textModel = model) }
    }

    fun setAppLanguage(language: String) {
        settings.setAppLanguage(language)
        _uiState.update { it.copy(language = language) }
    }

    fun setProxy(config: ProxyConfig?) {
        settings.setProxy(config)
        NetworkModule.proxyConfig.value = config
        _uiState.update { it.copy(proxy = config) }
    }

    suspend fun loadProxyList(protocol: String): List<ProxyEntry> =
        NetworkModule.proxyListClient.load(protocol)

    suspend fun testProxy(config: ProxyConfig, timeoutMs: Long = 10_000L): Result<Long> =
        runCatching { NetworkModule.testProxy(config, timeoutMs) }

    fun checkForUpdate() {
        val status = _uiState.value.update.status
        if (status == UpdateStatus.Checking || status == UpdateStatus.Downloading) return
        _uiState.update { it.copy(update = UpdateUiState(status = UpdateStatus.Checking)) }
        viewModelScope.launch {
            val result = runCatching { updateManager.findUpdate(BuildConfig.VERSION_NAME) }
            result.onSuccess { settings.setAvailableUpdateTag(it?.tagName) }
            _uiState.update { state ->
                state.copy(
                    availableUpdateTag = if (result.isSuccess) {
                        result.getOrNull()?.tagName.orEmpty()
                    } else {
                        state.availableUpdateTag
                    },
                    update = result.fold(
                        onSuccess = { release ->
                            if (release == null) {
                                UpdateUiState(status = UpdateStatus.UpToDate)
                            } else {
                                UpdateUiState(
                                    status = UpdateStatus.Available,
                                    version = release.tagName,
                                    release = release
                                )
                            }
                        },
                        onFailure = { e ->
                            UpdateUiState(status = UpdateStatus.Error, error = e.message)
                        }
                    )
                )
            }
        }
    }

    fun downloadUpdate() {
        val current = _uiState.value.update
        val release = current.release ?: return
        if (current.status == UpdateStatus.Downloading) return
        _uiState.update { it.copy(update = it.update.copy(status = UpdateStatus.Downloading, progress = 0)) }
        viewModelScope.launch {
            val result = runCatching {
                updateManager.download(release) { progress ->
                    _uiState.update { it.copy(update = it.update.copy(progress = progress)) }
                }
            }
            _uiState.update { state ->
                state.copy(
                    update = result.fold(
                        onSuccess = { file ->
                            state.update.copy(
                                status = UpdateStatus.Ready,
                                filePath = file.absolutePath,
                                progress = 100
                            )
                        },
                        onFailure = { e ->
                            state.update.copy(status = UpdateStatus.Error, error = e.message)
                        }
                    )
                )
            }
        }
    }

    fun clearMedia() {
        viewModelScope.launch {
            mediaStorage.clearGeneratedMedia()
            _uiState.update { it.copy(mediaSize = mediaStorage.generatedMediaSize()) }
        }
    }

    // ===== Резервная копия (без API-ключей и медиафайлов) =====

    fun shareChatExportAs(
        type: GenerationType,
        format: ChatExportFormat,
        context: Context,
        onEmpty: () -> Unit,
        onError: () -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                val messages = withContext(Dispatchers.IO) {
                    chatDao.getAllMessagesOnce(type.name).map { entity ->
                        ChatMessage(
                            role = if (entity.role == "user") com.axora.app.domain.model.Role.USER else com.axora.app.domain.model.Role.ASSISTANT,
                            text = entity.text,
                            imageUrl = entity.imageUrl,
                            videoUrl = entity.videoUrl,
                            audioUrl = entity.audioUrl,
                            textContent = entity.textContent,
                            originalPrompt = entity.originalPrompt,
                            translatedPrompt = entity.translatedPrompt,
                            generationType = GenerationType.valueOf(entity.generationType),
                            timestamp = entity.timestamp,
                            isError = entity.isError
                        )
                    }
                }
                // Тяжёлую часть (текст/PDF) готовим в IO, а startActivity —
                // только на главном потоке: chooser запускается из UI-потока.
                val action: ((Context) -> Unit)? = withContext(Dispatchers.IO) {
                    when (format) {
                        ChatExportFormat.TEXT -> ChatExport.buildBody(context, messages)?.let { body ->
                            { ctx: Context -> ChatExport.share(ctx, body) }
                        }
                        ChatExportFormat.MARKDOWN -> ChatExport.buildMarkdown(context, messages)?.let { body ->
                            { ctx: Context -> ChatExport.shareMarkdown(ctx, body) }
                        }
                        ChatExportFormat.PDF -> ChatExport.buildPdf(context, messages)?.let { file ->
                            { ctx: Context -> ChatExport.sharePdf(ctx, file) }
                        }
                    }
                }
                if (action == null) false else {
                    action(context)
                    true
                }
            }
            result.fold(
                onSuccess = { shared -> if (!shared) onEmpty() },
                onFailure = { onError() }
            )
        }
    }

    fun exportBackup(uri: Uri, context: Context, onError: (String) -> Unit, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = gson.toJson(buildBackup())
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IOException("Cannot open output stream")
                }
            }
            if (result.isSuccess) onSuccess()
            else onError(result.exceptionOrNull()?.message.orEmpty())
        }
    }

    fun readBackupForImport(uri: Uri, context: Context, onError: (String) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val size = context.contentResolver.openFileDescriptor(uri, "r")
                        ?.use { it.statSize } ?: -1L
                    if (size > MAX_BACKUP_BYTES) {
                        throw IOException(context.getString(com.axora.app.R.string.backup_incompatible))
                    }
                    val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IOException("Cannot open input stream")
                    val backup = gson.fromJson(json, BackupData::class.java)
                        ?: throw IOException("Empty backup")
                    if (!isCompatibleBackup(backup, json)) {
                        throw IOException(context.getString(com.axora.app.R.string.backup_incompatible))
                    }
                    backup
                }
            }
            result.onSuccess { backup ->
                _pendingImport.value = backup
            }.onFailure { onError(it.message.orEmpty()) }
        }
    }

    fun cancelImport() {
        _pendingImport.value = null
    }

    fun confirmImport(onDone: () -> Unit, onError: (String) -> Unit) {
        val backup = _pendingImport.value ?: return
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val knownTypes = GenerationType.entries.map { it.name }.toSet()
                    chatDao.restoreMessages(
                        backup.messages.filter { it.generationType in knownTypes }.map { it.toEntity() }
                    )
                    templateStore.save(backup.templates)
                    val s = backup.settings
                    settings.setDarkThemeEnabled(s.darkTheme)
                    settings.setTextModel(s.textModel)
                    settings.setAppLanguage(s.language)
                    settings.setAutoSaveEnabled(s.autoSave)
                    settings.setAutoTranslateEnabled(s.autoTranslate)
                    ImageFormat.entries.firstOrNull { it.name == s.imageFormat }
                        ?.let { settings.setImageFormat(it) }
                    if (s.imageModel.isNotBlank()) settings.setImageModel(s.imageModel)
                    settings.setProxy(s.proxy)
                    NetworkModule.proxyConfig.value = s.proxy
                }
            }
            if (result.isSuccess) {
                _pendingImport.value = null
                refresh()
                onDone()
            } else {
                onError(result.exceptionOrNull()?.message.orEmpty())
            }
        }
    }

    // Бэкапы старого формата писались с обфусцированными R8 ключами (a/b/c) —
    // такой файл нельзя применять: восстановление затрёт чат пустыми данными.
    private fun isCompatibleBackup(backup: BackupData, rawJson: String): Boolean = when (backup.version) {
        BackupData.CURRENT_VERSION -> backup.format == BackupData.BACKUP_FORMAT
        1 -> rawJson.contains("\"messages\"") && rawJson.contains("\"settings\"")
        else -> false
    }

    private suspend fun buildBackup(): BackupData = withContext(Dispatchers.IO) {
        val messages = GenerationType.entries.flatMap { type ->
            chatDao.getAllMessagesOnce(type.name)
        }
        BackupData(
            version = BackupData.CURRENT_VERSION,
            exportedAt = System.currentTimeMillis(),
            settings = BackupSettings(
                darkTheme = settings.isDarkThemeEnabled(),
                textModel = settings.getTextModel(),
                language = settings.getAppLanguage(),
                autoSave = settings.isAutoSaveEnabled(),
                autoTranslate = settings.isAutoTranslateEnabled(),
                imageFormat = settings.getImageFormat().name,
                imageModel = settings.getImageModel(),
                proxy = settings.getProxy()
            ),
            messages = messages.map { entity ->
                BackupMessage(
                    role = entity.role,
                    text = entity.text,
                    imageUrl = entity.imageUrl,
                    videoUrl = entity.videoUrl,
                    audioUrl = entity.audioUrl,
                    textContent = entity.textContent,
                    originalPrompt = entity.originalPrompt,
                    translatedPrompt = entity.translatedPrompt,
                    generationType = entity.generationType,
                    timestamp = entity.timestamp,
                    isError = entity.isError
                )
            },
            templates = templateStore.load()
        )
    }
}