package com.axora.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.axora.app.R
import com.axora.app.data.repository.ChatRepository
import com.axora.app.domain.model.ChatMessage
import com.axora.app.domain.model.ChatUiState
import com.axora.app.domain.model.GenerationType
import com.axora.app.domain.model.ImageFormat
import com.axora.app.domain.model.ImageModel
import com.axora.app.domain.model.ImageStyle
import com.axora.app.domain.model.Persona
import com.axora.app.domain.model.Role
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ChatViewModel(
    private val repository: ChatRepository,
    private val strings: StringResolver
) : ViewModel() {

    // Правила «какой текст показать» и «повторять ли» — отдельный класс без состояния.
    private val errors = GenerationErrorMapper(strings)

    // Живой каталог моделей картинок. Именно StateFlow, а не чтение поля из композиции:
    // список приходит из сети уже после первого кадра, и селектор должен обновиться сам.
    private val _imageModels = MutableStateFlow(ImageModel.catalog)
    val imageModels: StateFlow<List<ImageModel>> = _imageModels.asStateFlow()

    private val _uiState = MutableStateFlow(
        ChatUiState(
            imageFormat = repository.getImageFormat(),
            imageStyle = repository.getImageStyle(),
            imageModel = repository.getImageModel(),
            textModel = repository.getTextModel(),
            personaId = repository.getPersonaId()
        )
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    // Пока идёт переписывание промпта — на кнопке «Улучшить» крутится прогресс.
    private val _enhancingPrompt = MutableStateFlow(false)
    val enhancingPrompt: StateFlow<Boolean> = _enhancingPrompt.asStateFlow()

    // Инкремент при каждом успешном завершении генерации — для виброотклика в UI.
    private val _generationCompleted = MutableStateFlow(0L)
    val generationCompleted: StateFlow<Long> = _generationCompleted.asStateFlow()

    // Одноразовое событие: генерация закончилась, когда приложение было в фоне.
    private val _completedInBackground = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val completedInBackground: SharedFlow<Boolean> = _completedInBackground.asSharedFlow()

    // Уведомление нужно только когда пользователь ушёл из приложения во время генерации.
    // AtomicBoolean: lifecycle-callback и генерирующая корутина — разные потоки.
    val appInForeground = java.util.concurrent.atomic.AtomicBoolean(true)

    val galleryImages: StateFlow<List<ChatMessage>> = repository.getAllImages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var historyJob: Job? = null
    private val generationJobs = mutableMapOf<GenerationType, Job>()

    // Подгружается по странице при прокрутке вверх; Flow-запрос с LIMIT пересдаёт и новые сообщения.
    private val historyLimit = MutableStateFlow(HISTORY_PAGE)
    private val _historyHasMore = MutableStateFlow(false)
    val historyHasMore: StateFlow<Boolean> = _historyHasMore.asStateFlow()

    // Вложение для следующего текстового промпта (vision). StateFlow: превью в UI
    // должно обновляться при установке/снятии, в т.ч. после поворота экрана.
    private val _pendingTextAttachment = MutableStateFlow<File?>(null)
    val pendingTextAttachment: StateFlow<File?> = _pendingTextAttachment.asStateFlow()

    init {
        viewModelScope.launch {
            repository.fetchImageModels()
                ?.takeIf { it.isNotEmpty() }
                ?.let { _imageModels.value = it }
        }
        loadHistory(GenerationType.IMAGE)
    }

    private fun loadHistory(type: GenerationType) {
        historyJob?.cancel()
        historyLimit.value = HISTORY_PAGE
        historyJob = viewModelScope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            historyLimit.flatMapLatest { limit -> repository.getChatHistory(type, limit) }.collect { messages ->
                _historyHasMore.value = messages.size >= historyLimit.value
                _uiState.update { it.copy(messages = messages) }
            }
        }
    }

    fun loadMoreHistory() {
        if (!_historyHasMore.value || _uiState.value.generatingTypes.isNotEmpty()) return
        historyLimit.value += HISTORY_PAGE
    }

    suspend fun searchHistory(query: String): List<ChatMessage> {
        val sanitized = query.trim()
        if (sanitized.isEmpty()) return emptyList()
        // Кавычка — синтаксис FTS: экранируем удвоением и всегда шлём фразой,
        // иначе запрос вида "a OR ( b" роняет MATCH с SQLiteException.
        val escaped = sanitized.replace("\"", "\"\"")
        return try {
            repository.searchHistory("\"$escaped\"")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setGenerationType(type: GenerationType) {
        if (type == _uiState.value.selectedType) return
        _uiState.update { it.copy(selectedType = type, error = null, errorType = null, streamingText = null) }
        loadHistory(type)
    }

    fun setTextModel(modelId: String) {
        if (modelId == _uiState.value.textModel) return
        _uiState.update { it.copy(textModel = modelId) }
        repository.setTextModel(modelId)
    }

    // id строкой, а не ImageModel: в живом каталоге Cloudflare есть модели,
    // которых нет в статическом списке — их тоже нужно уметь выбрать.
    fun setImageModel(modelId: String) {
        if (modelId == _uiState.value.imageModel) return
        _uiState.update { it.copy(imageModel = modelId) }
        repository.setImageModel(modelId)
    }

    fun setImageFormat(format: ImageFormat) {
        if (format == _uiState.value.imageFormat) return
        _uiState.update { it.copy(imageFormat = format) }
        repository.setImageFormat(format)
    }

    fun setImageStyle(style: ImageStyle) {
        if (style == _uiState.value.imageStyle) return
        _uiState.update { it.copy(imageStyle = style) }
        repository.setImageStyle(style)
    }

    fun setPersona(id: String) {
        if (id == _uiState.value.personaId) return
        _uiState.update { it.copy(personaId = id) }
        repository.setPersonaId(id)
    }

    /** Свой системный промпт для персоны «Свой»: применяется со следующего запроса. */
    fun setCustomSystemPrompt(prompt: String) {
        repository.setCustomSystemPrompt(prompt)
    }

    fun customSystemPrompt(): String = repository.getCustomSystemPrompt()

    /**
     * Переписывает промпт в подробный. Возвращает null, если провайдеры недоступны —
     * UI в этом случае оставляет исходный текст и показывает подсказку.
     */
    suspend fun enhancePrompt(prompt: String): String? {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _enhancingPrompt.value) return null
        _enhancingPrompt.value = true
        return try {
            repository.enhancePrompt(trimmed).takeIf { it.isNotBlank() && it != trimmed }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            _enhancingPrompt.value = false
        }
    }

    fun sendMessage(prompt: String, type: GenerationType = _uiState.value.selectedType) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || type in _uiState.value.generatingTypes) return
        val textHistory = textHistorySnapshot()
        val attachment = _pendingTextAttachment.value
        _pendingTextAttachment.value = null
        startGeneration(
            trimmed,
            type,
            before = {
                repository.insertMessage(
                    ChatMessage(
                        role = Role.USER,
                        text = trimmed,
                        imageUrl = attachment?.absolutePath,
                        originalPrompt = trimmed,
                        generationType = type
                    )
                )
            },
            produce = { generate(trimmed, type, textHistory, attachment) }
        )
    }

    fun regenerate(message: ChatMessage) {
        val prompt = message.originalPrompt ?: return
        val type = message.generationType
        if (type in _uiState.value.generatingTypes) return
        // Снапшот до регенерации включает сам ответ — исключаем, иначе модель
        // видит свой прошлый ответ как часть диалога до промпта.
        val textHistory = textHistorySnapshot().filter { it.id != message.id }
        val attachment = message.imageUrl?.let { File(it) }
        startGeneration(prompt, type, before = {}, produce = { generate(prompt, type, textHistory, attachment) })
    }

    fun cancelGeneration(type: GenerationType = _uiState.value.selectedType) {
        generationJobs.remove(type)?.cancel()
        _uiState.update { it.copy(generatingTypes = it.generatingTypes - type) }
    }

    private fun startGeneration(
        prompt: String,
        type: GenerationType,
        before: suspend () -> Unit,
        insertErrorMessage: Boolean = true,
        produce: suspend () -> ChatMessage
    ) {
        _uiState.update {
            it.copy(generatingTypes = it.generatingTypes + type, error = null, errorType = null)
        }
        val job = viewModelScope.launch {
            var produced: ChatMessage? = null
            try {
                before()
                produced = produceWithRetry(produce)
                repository.insertMessage(produced)
                repository.autoSaveToGallery(produced)
                _generationCompleted.value += 1
                _completedInBackground.emit(!appInForeground.get())
            } catch (e: CancellationException) {
                produced?.let { message ->
                    withContext(NonCancellable) { repository.deleteMediaOf(message) }
                }
                throw e
            } catch (e: Exception) {
                val message = errors.message(e)
                if (insertErrorMessage) {
                    repository.insertMessage(
                        ChatMessage(
                            role = Role.ASSISTANT,
                            text = message,
                            originalPrompt = prompt,
                            generationType = type,
                            isError = true
                        )
                    )
                }
                _uiState.update { it.copy(error = message, errorType = type) }
            } finally {
                _uiState.update { it.copy(generatingTypes = it.generatingTypes - type, streamingText = null) }
                generationJobs.remove(type)
            }
        }
        generationJobs[type] = job
    }

    // Бесплатные тарифы часто троттлят (429) или отдают 503/таймаут — пару тихих
    // повторов с паузой спасают от ручного «Повторить». Перед повтором сбрасываем
    // streamingText: дельты первой попытки могли уйти в UI, иначе текст «отматывается».
    private suspend fun produceWithRetry(produce: suspend () -> ChatMessage): ChatMessage {
        repeat(GENERATION_ATTEMPTS - 1) { attempt ->
            try {
                return produce()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!errors.isTransient(e)) throw e
                _uiState.update { it.copy(streamingText = null) }
                delay(RETRY_DELAY_MS * (attempt + 1))
            }
        }
        return produce()
    }

    // Снимок истории берётся до вставки сообщения: иначе при смене вкладки
    // во время генерации контекст текста собирался бы из чужого чата.
    private fun textHistorySnapshot(): List<ChatMessage> =
        _uiState.value.messages.filter { !it.isError }

    private suspend fun generate(
        prompt: String,
        type: GenerationType,
        textHistory: List<ChatMessage>,
        attachedImage: File? = null
    ): ChatMessage {
        if (type == GenerationType.TEXT) {
            val content = repository.generateTextStreamed(
                prompt,
                textHistory,
                // Пишем partial только когда открыта текстовая вкладка: иначе каждый
                // токен перерисовывал бы чужой экран (сгенерировали текст, ушли в картинки).
                onDelta = { partial ->
                    _uiState.update { state ->
                        if (state.selectedType == GenerationType.TEXT) {
                            state.copy(streamingText = partial)
                        } else {
                            state
                        }
                    }
                },
                attachedImage = attachedImage
            )
            return ChatMessage(
                role = Role.ASSISTANT,
                text = content,
                textContent = content,
                originalPrompt = prompt,
                generationType = type
            )
        }
        val translated = repository.translateToEnglish(prompt)
        val path = repository.generateContent(translated, type, _uiState.value.imageModel).absolutePath
        return ChatMessage(
            role = Role.ASSISTANT,
            text = strings.get(
                when (type) {
                    GenerationType.VIDEO -> R.string.video_ready
                    GenerationType.AUDIO -> R.string.audio_ready
                    else -> R.string.image_ready
                }
            ),
            imageUrl = path.takeIf { type == GenerationType.IMAGE },
            videoUrl = path.takeIf { type == GenerationType.VIDEO },
            audioUrl = path.takeIf { type == GenerationType.AUDIO },
            originalPrompt = prompt,
            translatedPrompt = translated,
            generationType = type
        )
    }

    fun editImage(message: ChatMessage, instruction: String) {
        val trimmed = instruction.trim()
        val sourcePath = message.imageUrl ?: return
        val type = GenerationType.IMAGE
        if (trimmed.isEmpty() || type in _uiState.value.generatingTypes) return
        startGeneration(
            prompt = trimmed,
            type = type,
            before = {
                repository.insertMessage(
                    ChatMessage(role = Role.USER, text = trimmed, originalPrompt = trimmed, generationType = type)
                )
            },
            // «Повторить» в бабле ошибки сгенерировал бы новую картинку вместо правки исходной.
            insertErrorMessage = false
        ) {
            val translated = repository.translateToEnglish(trimmed)
            val edited = repository.editImage(File(sourcePath), translated, _uiState.value.imageModel)
            ChatMessage(
                role = Role.ASSISTANT,
                text = strings.get(R.string.image_edited),
                imageUrl = edited.absolutePath,
                originalPrompt = trimmed,
                translatedPrompt = translated,
                generationType = type
            )
        }
    }

    fun retry(message: ChatMessage) {
        val prompt = message.originalPrompt ?: return
        val type = message.generationType
        if (type in _uiState.value.generatingTypes) return
        val textHistory = textHistorySnapshot()
        startGeneration(
            prompt,
            type,
            before = { repository.deleteMessage(message.id) },
            produce = { generate(prompt, type, textHistory) }
        )
    }

    fun attachImageForText(file: File) {
        _pendingTextAttachment.value = file
    }

    fun clearPendingTextAttachment() {
        _pendingTextAttachment.value = null
    }

    fun editMessage(messageId: Long, newText: String) {
        viewModelScope.launch { repository.updateMessage(messageId, newText, newText) }
    }

    fun deleteMessage(messageId: Long) {
        viewModelScope.launch { repository.deleteMessage(messageId) }
    }

    fun clearChat() {
        viewModelScope.launch { repository.clearChat(_uiState.value.selectedType) }
    }

    fun handleVoiceResult(text: String) {
        if (text.isNotBlank()) sendMessage(text)
    }

    // Изображение, пришедшее через «Поделиться»: попадает в чат как сообщение пользователя.
    fun importImageFile(file: File, type: GenerationType = GenerationType.IMAGE) {
        viewModelScope.launch {
            repository.insertMessage(
                ChatMessage(
                    role = Role.USER,
                    text = "",
                    imageUrl = file.absolutePath,
                    generationType = type
                )
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        const val HISTORY_PAGE = 50
        private const val GENERATION_ATTEMPTS = 3
        private const val RETRY_DELAY_MS = 2000L
    }
}
