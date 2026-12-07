package com.axora.app.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibility as StandaloneAnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.axora.app.R
import com.axora.app.domain.model.ChatMessage
import com.axora.app.domain.model.GenerationStats
import com.axora.app.domain.model.GenerationType
import com.axora.app.domain.model.ImageFormat
import com.axora.app.domain.model.ImageModel
import com.axora.app.domain.model.ImageStyle
import com.axora.app.domain.model.Persona
import com.axora.app.domain.model.TextModel
import com.axora.app.domain.model.PromptTemplate
import com.axora.app.ui.components.*
import com.axora.app.ui.theme.AxoraGradient
import com.axora.app.ui.theme.AxoraBlue
import com.axora.app.ui.theme.AxoraViolet
import com.axora.app.ui.viewmodel.ChatViewModel
import com.axora.app.ui.viewmodel.TemplateViewModel
import com.axora.app.util.ImageImport
import com.axora.app.util.SaveImageUtil
import com.axora.app.util.VoiceInputHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    templateViewModel: TemplateViewModel,
    onSettingsClick: () -> Unit,
    onGalleryClick: () -> Unit = {},
    requestInputFocus: Boolean = false,
    onRequestNotifications: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val templates by templateViewModel.templates.collectAsState()
    val imageModels by viewModel.imageModels.collectAsState()
    var inputText by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scheme = MaterialTheme.colorScheme
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val enhancingPrompt by viewModel.enhancingPrompt.collectAsState()
    // Тексты для snackbar берём из композиции: context.getString не обновляется при смене языка.
    val enhancedMessage = stringResource(R.string.prompt_enhanced)
    val enhancedFailedMessage = stringResource(R.string.prompt_enhance_failed)
    val undoLabel = stringResource(R.string.undo)
    val comingSoonVideo = stringResource(R.string.coming_soon_video)
    val comingSoonAudio = stringResource(R.string.coming_soon_audio)
    val isOffline = rememberIsOffline()

    var actionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editText by remember { mutableStateOf("") }
    var editImageMessage by remember { mutableStateOf<ChatMessage?>(null) }
    // Черновик своего системного промпта: null — диалог закрыт.
    var customPersonaDraft by remember { mutableStateOf<String?>(null) }
    var editImageText by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var searchDetail by remember { mutableStateOf<ChatMessage?>(null) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var pendingTemplate by remember { mutableStateOf<PromptTemplate?>(null) }
    var templateValues by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    var isListening by remember { mutableStateOf(false) }
    val activity = context as Activity
    val voiceHelper = remember { VoiceInputHelper(activity) }
    val focusRequester = remember { FocusRequester() }

    val noMicPermission = stringResource(R.string.no_mic_permission)
    val voiceUnavailable = stringResource(R.string.voice_unavailable)

    val recordAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) Toast.makeText(context, noMicPermission, Toast.LENGTH_SHORT).show()
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val file = withContext(Dispatchers.IO) { ImageImport.copyToImported(context, uri) }
            if (file != null) {
                if (uiState.selectedType == GenerationType.TEXT) {
                    viewModel.attachImageForText(file)
                } else {
                    viewModel.importImageFile(file)
                    Toast.makeText(context, R.string.imported_hint, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LaunchedEffect(requestInputFocus) {
        if (requestInputFocus) {
            // Поле ввода появляется вместе с остальным контентом — даём композиции завершиться.
            delay(400)
            runCatching { focusRequester.requestFocus() }
        }
    }

    DisposableEffect(voiceHelper) {
        voiceHelper.initialize(object : VoiceInputHelper.VoiceInputListener {
            override fun onRecordingStarted() { isListening = true }
            override fun onSpeechResult(text: String) {
                isListening = false
                viewModel.handleVoiceResult(text)
            }
            override fun onError(message: String) {
                isListening = false
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
            override fun onRecordingStopped() { isListening = false }
        })
        onDispose { voiceHelper.destroy() }
    }

    fun startVoiceInput() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!voiceHelper.isAvailable()) {
            Toast.makeText(context, voiceUnavailable, Toast.LENGTH_SHORT).show()
            return
        }
        isListening = true
        voiceHelper.startListening()
    }

    fun stopVoiceInput() {
        voiceHelper.stopListening()
        isListening = false
    }

    val saveMedia = rememberMediaSaver()

    // Фильтр по картинкам нужен только для просмотрщика: считаем его при изменении
    // истории, а не на каждый кадр, и держим карту id→индекс вместо indexOf по списку.
    val imageMessages = remember(uiState.messages) {
        uiState.messages.filter { it.isImageMessage() }
    }
    val imageIndexById = remember(imageMessages) {
        imageMessages.withIndex().associate { (index, message) -> message.id to index }
    }

    // Стабильный набор колбэков: все баблы получают один и тот же объект, поэтому при
    // стриминге (меняется только streamingText) Compose пропускает их перекомпоновку.
    val messageActions = remember(viewModel, context, saveMedia, imageIndexById) {
        MessageActions(
            onRetry = { viewModel.retry(it) },
            onClick = { actionMessage = it },
            onImageClick = { message -> imageIndexById[message.id]?.let { viewerIndex = it } },
            onDownload = { saveMedia(it) },
            onShare = { shareMedia(context, it) },
            onEditImage = { message ->
                editImageMessage = message
                editImageText = ""
            },
            onRegenerate = { viewModel.regenerate(it) }
        )
    }

    val haptic = LocalHapticFeedback.current
    val generationCompleted by viewModel.generationCompleted.collectAsState()
    LaunchedEffect(generationCompleted) {
        if (generationCompleted > 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val lastMessageId = uiState.messages.lastOrNull()?.id
    val bannerVisible = uiState.error != null && uiState.errorType == uiState.selectedType
    val streamingVisible = uiState.selectedType == GenerationType.TEXT &&
        uiState.streamingText != null && uiState.isGenerating

    // Автоскролл только когда пользователь у низа списка; если прокрутил историю —
    // не тащим насильно, вместо этого показываем кнопку «вниз».
    var autoScrollTarget by remember { mutableIntStateOf(0) }
    // derivedStateOf вместо ручного состояния из snapshotFlow: значение пересчитывается
    // только при смене видимого диапазона, без лишних записей состояния на каждый кадр скролла.
    val userScrolledUp by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount > 0 && last < info.totalItemsCount - 1
        }
    }
    // Смена вкладки: мгновенный переход к последнему сообщению без анимации.
    var initialJumpDone by remember(uiState.selectedType) { mutableStateOf(false) }
    LaunchedEffect(uiState.selectedType) {
        initialJumpDone = false
    }
    LaunchedEffect(uiState.messages.size, initialJumpDone) {
        if (!initialJumpDone && uiState.messages.isNotEmpty()) {
            initialJumpDone = true
            listState.scrollToItem(uiState.messages.size - 1)
        }
    }
    LaunchedEffect(lastMessageId, uiState.isGenerating, bannerVisible) {
        var count = uiState.messages.size
        if (streamingVisible) count += 1
        if (uiState.isGenerating) count += 1
        if (count > 0) {
            autoScrollTarget = count - 1
            if (!userScrolledUp) listState.animateScrollToItem(count - 1)
        }
    }
    // Во время стриминга тихо следим за низом, только если пользователь у него остался.
    LaunchedEffect(uiState.streamingText) {
        if (streamingVisible && !userScrolledUp && autoScrollTarget > 0) {
            listState.scrollToItem(autoScrollTarget)
        }
    }

    fun scrollToBottom() {
        scope.launch {
            listState.animateScrollToItem(
                (uiState.messages.size - 1).coerceAtLeast(0)
            )
        }
    }

    // Пагинация: у верхней границы списка подгружаем ещё страницу.
    val historyHasMore by viewModel.historyHasMore.collectAsState()
    var adjustScrollOnGrow by remember { mutableStateOf(false) }
    var lastSeenCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
            if (index <= 4 && historyHasMore && !uiState.isGenerating) {
                adjustScrollOnGrow = true
                viewModel.loadMoreHistory()
            }
        }
    }
    LaunchedEffect(uiState.messages.size) {
        val previous = lastSeenCount
        lastSeenCount = uiState.messages.size
        val added = uiState.messages.size - previous
        if (adjustScrollOnGrow && added > 1) {
            listState.scrollToItem(
                (listState.firstVisibleItemIndex + added).coerceAtMost(uiState.messages.size - 1)
            )
        }
        if (added > 1) adjustScrollOnGrow = false
    }

    LaunchedEffect(searchQuery, showSearchDialog) {
        if (!showSearchDialog) return@LaunchedEffect
        delay(300)
        if (searchQuery.length >= 2) {
            searchResults = viewModel.searchHistory(searchQuery)
        } else {
            searchResults = emptyList()
        }
    }

    Scaffold(
        topBar = {
            Column {
                ChatTopBar(
                    onTemplatesClick = { showTemplatesDialog = true },
                    onSearchClick = { showSearchDialog = true },
                    onSettingsClick = onSettingsClick,
                    onClearChatClick = { showClearDialog = true },
                    onGalleryClick = onGalleryClick,
                    galleryVisible = uiState.selectedType == GenerationType.IMAGE
                )
                GenerationTabs(
                    selectedType = uiState.selectedType,
                    unavailableTypes = setOf(GenerationType.VIDEO, GenerationType.AUDIO),
                    onTypeSelected = { type ->
                        when (type) {
                            GenerationType.VIDEO -> scope.launch { snackbarHostState.showSnackbar(comingSoonVideo) }
                            GenerationType.AUDIO -> scope.launch { snackbarHostState.showSnackbar(comingSoonAudio) }
                            else -> viewModel.setGenerationType(type)
                        }
                    }
                )
            }
        },
        containerColor = scheme.background
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.messages.isEmpty() && !uiState.isGenerating) {
                        val examples = when (uiState.selectedType) {
                            GenerationType.IMAGE -> listOf(
                                stringResource(R.string.example_image_1),
                                stringResource(R.string.example_image_2),
                                stringResource(R.string.example_image_3)
                            )
                            GenerationType.TEXT -> listOf(
                                stringResource(R.string.example_text_1),
                                stringResource(R.string.example_text_2),
                                stringResource(R.string.example_text_3)
                            )
                            else -> emptyList()
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            EmptyChatPlaceholder(
                                text = stringResource(
                                    when (uiState.selectedType) {
                                        GenerationType.IMAGE -> R.string.empty_image
                                        GenerationType.VIDEO -> R.string.empty_video
                                        GenerationType.AUDIO -> R.string.empty_audio
                                        GenerationType.TEXT -> R.string.empty_text
                                    }
                                ),
                                type = uiState.selectedType,
                                examples = examples,
                                onExampleClick = { inputText = it }
                            )
                        }
                    } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        itemsIndexed(
                            uiState.messages,
                            key = { _, message -> message.id }
                        ) { index, message ->
                            // Разделитель дней: сообщение первое в списке или от другого дня.
                            val newDay = index == 0 || isDifferentDay(
                                previous = if (index > 0) uiState.messages[index - 1] else null,
                                current = message
                            )
                            if (newDay) {
                                Column {
                                    DaySeparator(timestamp = message.timestamp)
                                }
                            }
                            MessageBubble(
                                modifier = Modifier.animateItem(),
                                message = message,
                                actions = messageActions
                            )
                        }
                        if (streamingVisible) {
                            item(key = "streaming") { StreamingBubble(text = uiState.streamingText!!) }
                        }
                        if (uiState.isGenerating) {
                            item { LoadingIndicator(onCancel = { viewModel.cancelGeneration() }) }
                        }
                    }
                }
            }

            // Кнопка «вниз»: видна, когда пользователь прокрутил историю вверх от низа.
            Box(modifier = Modifier.fillMaxWidth()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = userScrolledUp && uiState.messages.isNotEmpty(),
                    enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.7f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.7f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 110.dp)
                ) {
                    Surface(
                        onClick = { scrollToBottom() },
                        shape = RoundedCornerShape(20.dp),
                        color = scheme.surfaceContainerHigh.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            scheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_scroll_down),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            StandaloneAnimatedVisibility(
                visible = isOffline,
                enter = fadeIn(tween(150)) + expandVertically(tween(150)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
            ) {
                OfflineBanner()
            }

            StandaloneAnimatedVisibility(
                visible = uiState.errorType == uiState.selectedType && uiState.error != null,
                enter = fadeIn(tween(150)) + expandVertically(tween(150)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
            ) {
                ErrorBanner(
                    error = uiState.error.orEmpty(),
                    onDismiss = { viewModel.clearError() },
                    // «Повторить» в баннере: перезапускаем последнюю ошибочную генерацию этой вкладки.
                    onRetry = {
                        uiState.messages.lastOrNull { it.isError }?.let { viewModel.retry(it) }
                        viewModel.clearError()
                    }
                )
            }

            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RocketLaunch,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            StandaloneAnimatedVisibility(
                visible = uiState.selectedType == GenerationType.IMAGE || uiState.selectedType == GenerationType.TEXT,
                enter = fadeIn(tween(150)) + expandVertically(tween(150)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
            ) {
                Row(
                    // Три чипа в строке уже не помещаются на узких экранах — прокрутка по горизонтали.
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.selectedType == GenerationType.IMAGE) {
                        PickerChip(
                            label = stringResource(R.string.picker_format),
                            value = uiState.imageFormat.label,
                            items = ImageFormat.entries.map {
                                PickerItem(id = it.name, title = it.label)
                            },
                            selectedId = uiState.imageFormat.name,
                            onSelect = {
                                ImageFormat.valueOf(it.id).let(viewModel::setImageFormat)
                            }
                        )
                        val modelItems = remember(imageModels) {
                            imageModels.map {
                                PickerItem(id = it.id, title = it.displayName, subtitle = it.description)
                            }
                        }
                        PickerChip(
                            label = stringResource(R.string.picker_model),
                            value = imageModels.firstOrNull { it.id == uiState.imageModel }?.displayName
                                ?: ImageModel.byId(uiState.imageModel)?.displayName
                                ?: ImageModel.DEFAULT.displayName,
                            items = modelItems,
                            selectedId = uiState.imageModel,
                            onSelect = { viewModel.setImageModel(it.id) }
                        )
                        PickerChip(
                            label = stringResource(R.string.picker_style),
                            value = stringResource(uiState.imageStyle.titleRes),
                            items = ImageStyle.entries.map {
                                PickerItem(id = it.name, title = stringResource(it.titleRes))
                            },
                            selectedId = uiState.imageStyle.name,
                            onSelect = { ImageStyle.byName(it.id).let(viewModel::setImageStyle) }
                        )
                    } else {
                        PickerChip(
                            label = stringResource(R.string.picker_model),
                            value = textModelDisplayName(uiState.textModel),
                            items = TextModel.catalog.map {
                                PickerItem(id = it.id, title = it.displayName, subtitle = it.description)
                            },
                            selectedId = uiState.textModel,
                            onSelect = { viewModel.setTextModel(it.id) }
                        )
                        val persona = Persona.byId(uiState.personaId) ?: Persona.ASSISTANT
                        PickerChip(
                            label = stringResource(R.string.picker_persona),
                            value = stringResource(persona.titleRes),
                            items = Persona.catalog.map {
                                PickerItem(id = it.id, title = stringResource(it.titleRes), subtitle = stringResource(it.descriptionRes))
                            },
                            selectedId = persona.id,
                            onSelect = { item ->
                                if (item.id == Persona.ID_CUSTOM) {
                                    customPersonaDraft = viewModel.customSystemPrompt()
                                } else {
                                    viewModel.setPersona(item.id)
                                }
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                AxoraBlue.copy(alpha = 0.45f),
                                AxoraViolet.copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        )
                    )
            )

            if (uiState.selectedType == GenerationType.TEXT) {
                val pendingAttachment by viewModel.pendingTextAttachment.collectAsState()
                pendingAttachment?.let { attachment ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = scheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = attachment.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp)
                                )
                                IconButton(onClick = { viewModel.clearPendingTextAttachment() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.close),
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            BottomInputBar(
                value = inputText,
                onValueChange = { inputText = it },
                onSend = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRequestNotifications()
                    viewModel.sendMessage(inputText)
                    inputText = ""
                },
                attachImages = uiState.selectedType == GenerationType.IMAGE ||
                    uiState.selectedType == GenerationType.TEXT,
                onAttachImage = {
                    pickImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onStartVoice = { startVoiceInput() },
                onStopVoice = { stopVoiceInput() },
                isGenerating = uiState.isGenerating,
                isListening = isListening,
                focusRequester = focusRequester,
                canEnhancePrompt = uiState.selectedType == GenerationType.IMAGE,
                enhancingPrompt = enhancingPrompt,
                onEnhancePrompt = {
                    val original = inputText
                    scope.launch {
                        val improved = viewModel.enhancePrompt(original)
                        if (improved == null) {
                            snackbarHostState.showSnackbar(enhancedFailedMessage)
                        } else {
                            inputText = improved
                            val result = snackbarHostState.showSnackbar(
                                message = enhancedMessage,
                                actionLabel = undoLabel,
                                withDismissAction = true
                            )
                            if (result == SnackbarResult.ActionPerformed) inputText = original
                        }
                    }
                }
            )
        }
        }
    }

    actionMessage?.let { message ->
        ModalBottomSheet(
            onDismissRequest = { actionMessage = null },
            containerColor = scheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = getGenerationTypeName(message.generationType),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                if (message.hasMedia()) {
                    SheetAction(Icons.Rounded.Download, stringResource(R.string.action_save)) {
                        saveMedia(message); actionMessage = null
                    }
                    SheetAction(Icons.Rounded.Share, stringResource(R.string.action_share)) {
                        shareMedia(context, message); actionMessage = null
                    }
                }
                if ((message.hasMedia() || message.generationType == GenerationType.TEXT) && message.originalPrompt != null) {
                    SheetAction(Icons.Rounded.Refresh, stringResource(R.string.action_regenerate)) {
                        viewModel.regenerate(message); actionMessage = null
                    }
                }
                if (message.text.isNotBlank()) {
                    SheetAction(Icons.Rounded.ContentCopy, stringResource(R.string.action_copy)) {
                        copyToClipboard(context, message.textContent ?: message.text)
                        actionMessage = null
                    }
                }
                if (message.isImageMessage()) {
                    SheetAction(Icons.Rounded.AutoAwesome, stringResource(R.string.action_edit_image)) {
                        editImageMessage = message
                        editImageText = ""
                        actionMessage = null
                    }
                }
                if (message.isUser()) {
                    SheetAction(Icons.Rounded.Edit, stringResource(R.string.action_edit)) {
                        editMessage = message
                        editText = message.text
                        actionMessage = null
                    }
                }
                SheetAction(Icons.Rounded.Delete, stringResource(R.string.action_delete), tint = scheme.error) {
                    viewModel.deleteMessage(message.id)
                    actionMessage = null
                }
            }
        }
    }

    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text(stringResource(R.string.search_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        when {
                            searchQuery.length < 2 -> {}
                            searchResults.isEmpty() -> Text(
                                text = stringResource(R.string.search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            else -> searchResults.forEach { message ->
                                Surface(
                                    onClick = { searchDetail = message },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = getGenerationTypeName(message.generationType) +
                                                " · " + formatDate(message.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = message.textContent ?: message.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSearchDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    searchDetail?.let { message ->
        AlertDialog(
            onDismissRequest = { searchDetail = null },
            title = {
                Text(
                    text = getGenerationTypeName(message.generationType) + " · " + formatDate(message.timestamp),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = message.textContent ?: message.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    copyToClipboard(context, message.textContent ?: message.text)
                }) { Text(stringResource(R.string.action_copy)) }
            },
            dismissButton = {
                TextButton(onClick = { searchDetail = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.clear_chat_title)) },
            text = { Text(stringResource(R.string.clear_chat_message)) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearChat(); showClearDialog = false }) { Text(stringResource(R.string.clear)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showTemplatesDialog) {
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            title = { Text(stringResource(R.string.templates_title)) },
            text = {
                if (templates.isEmpty()) {
                    Text(
                        text = stringResource(R.string.templates_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column {
                        templates.forEach { template ->
                            Surface(
                                onClick = {
                                    showTemplatesDialog = false
                                    if (template.placeholders.isEmpty()) {
                                        inputText = template.text
                                    } else {
                                        templateValues = emptyMap()
                                        pendingTemplate = template
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = template.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTemplatesDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    pendingTemplate?.let { template ->
        AlertDialog(
            onDismissRequest = { pendingTemplate = null },
            title = { Text(stringResource(R.string.templates_fill_title)) },
            text = {
                Column {
                    template.placeholders.forEach { placeholder ->
                        OutlinedTextField(
                            value = templateValues[placeholder].orEmpty(),
                            onValueChange = { templateValues = templateValues + (placeholder to it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            label = { Text(placeholder) },
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = template.placeholders.all { templateValues[it]?.isNotBlank() == true },
                    onClick = {
                        inputText = template.fill(templateValues)
                        pendingTemplate = null
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingTemplate = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    editMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { editMessage = null },
            title = { Text(stringResource(R.string.edit_title)) },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.editMessage(message.id, editText)
                    editMessage = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { editMessage = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Свой системный промпт: диалог открывается при выборе персоны «Свой».
    customPersonaDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { customPersonaDraft = null },
            title = { Text(stringResource(R.string.persona_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { customPersonaDraft = it },
                    label = { Text(stringResource(R.string.persona_custom_label)) },
                    placeholder = { Text(stringResource(R.string.persona_custom_hint)) },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = draft.isNotBlank(),
                    onClick = {
                        viewModel.setCustomSystemPrompt(draft)
                        viewModel.setPersona(Persona.ID_CUSTOM)
                        customPersonaDraft = null
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { customPersonaDraft = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    editImageMessage?.let { message ->
        val presetSimilar = stringResource(R.string.edit_preset_similar)
        val presetStyle = stringResource(R.string.edit_preset_style)
        AlertDialog(
            onDismissRequest = { editImageMessage = null },
            title = { Text(stringResource(R.string.edit_image_title)) },
            text = {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AssistChip(
                            onClick = { editImageText = presetSimilar },
                            label = { Text(stringResource(R.string.edit_preset_similar_short)) }
                        )
                        AssistChip(
                            onClick = { editImageText = presetStyle },
                            label = { Text(stringResource(R.string.edit_preset_style_short)) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editImageText,
                        onValueChange = { editImageText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.edit_image_hint)) },
                        minLines = 2,
                        shape = RoundedCornerShape(16.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.edit_image_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.editImage(message, editImageText)
                        editImageMessage = null
                    },
                    enabled = editImageText.isNotBlank()
                ) { Text(stringResource(R.string.action_edit)) }
            },
            dismissButton = {
                TextButton(onClick = { editImageMessage = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    viewerIndex?.let { index ->
        ImageViewerDialog(
            messages = imageMessages,
            initialIndex = index,
            onDismiss = { viewerIndex = null },
            onSave = { saveMedia(it) },
            onShare = { shareMedia(context, it) },
            onEdit = { message ->
                viewerIndex = null
                editImageMessage = message
                editImageText = ""
            }
        )
    }
}

@Composable
private fun rememberIsOffline(): Boolean {
    val context = LocalContext.current
    val connectivityManager = remember {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    var offline by remember { mutableStateOf(!connectivityManager.isOnline()) }
    DisposableEffect(connectivityManager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { offline = false }
            override fun onLost(network: Network) { offline = !connectivityManager.isOnline() }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        connectivityManager.registerNetworkCallback(request, callback)
        onDispose { connectivityManager.unregisterNetworkCallback(callback) }
    }
    return offline
}

private fun ConnectivityManager.isOnline(): Boolean {
    val network = activeNetwork ?: return false
    return getNetworkCapabilities(network)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
}

private fun mediaFile(context: Context, message: ChatMessage): File? {
    val path = message.imageUrl ?: message.videoUrl ?: message.audioUrl ?: return null
    return File(path).takeIf { it.exists() } ?: run {
        Toast.makeText(context, context.getString(R.string.file_unavailable), Toast.LENGTH_SHORT).show()
        null
    }
}

fun performSave(context: Context, scope: kotlinx.coroutines.CoroutineScope, message: ChatMessage) {
    val file = mediaFile(context, message) ?: return
    scope.launch {
        val result = runCatching {
            withContext(Dispatchers.IO) { SaveImageUtil.saveToGallery(context, file, message.generationType) }
        }
        if (result.isSuccess) {
            Toast.makeText(context, R.string.saved_to_gallery, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.save_error, result.exceptionOrNull()?.message.orEmpty()),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

// Общий flow сохранения с правами WRITE_EXTERNAL_STORAGE (Android 9-): нужно место,
// где экран запрашивает разрешение и сохраняет после ответа системы.
@Composable
fun rememberMediaSaver(): (ChatMessage) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noStoragePermission = stringResource(R.string.no_storage_permission)
    var pendingSave by remember { mutableStateOf<ChatMessage?>(null) }
    val storageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val message = pendingSave
        pendingSave = null
        if (granted && message != null) performSave(context, scope, message)
        else Toast.makeText(context, noStoragePermission, Toast.LENGTH_SHORT).show()
    }
    // Одна и та же лямбда между кадрами: иначе её новая идентичность тянула бы за собой
    // перекомпоновку всех баблов (она входит в MessageActions).
    return remember(context, scope, noStoragePermission, storageLauncher) {
        { message ->
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                pendingSave = message
                storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                performSave(context, scope, message)
            }
        }
    }
}

fun shareMedia(context: Context, message: ChatMessage) {
    val file = mediaFile(context, message) ?: return
    if (!SaveImageUtil.share(context, file, message.generationType)) {
        Toast.makeText(context, R.string.share_error, Toast.LENGTH_SHORT).show()
    }
}

fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Axora", text))
    Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
}
// Форматтер один на процесс: раньше SimpleDateFormat создавался на каждый вызов,
// то есть на каждую строку поиска при каждом кадре.
private val searchDateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

private fun formatDate(timestamp: Long): String =
    searchDateFormatter.format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))

private fun textModelDisplayName(modelId: String): String =
    TextModel.byId(modelId)?.displayName ?: TextModel.catalog.first().displayName

@Composable
private fun StreamingBubble(text: String) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = adaptiveBubbleWidth())
                .clip(shape)
                .background(scheme.surfaceContainerHigh, shape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            MarkdownText(markdown = "$text ▍", color = scheme.onSurface)
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}

@Composable
fun BottomInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    attachImages: Boolean,
    onAttachImage: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    isGenerating: Boolean,
    isListening: Boolean,
    focusRequester: FocusRequester? = null,
    canEnhancePrompt: Boolean = false,
    enhancingPrompt: Boolean = false,
    onEnhancePrompt: () -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = scheme.surface,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VoiceButton(
                isListening = isListening,
                isGenerating = isGenerating,
                onStartVoice = onStartVoice,
                onStopVoice = onStopVoice
            )

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = focusRequester
                    ?.let { Modifier.weight(1f).focusRequester(it) }
                    ?: Modifier.weight(1f),
                placeholder = {
                    Text(
                        stringResource(R.string.input_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    // На вкладке изображений — цветная кнопка прикрепления внутри поля,
                    // на остальных — декоративная искра.
                    if (attachImages) {
                        // Визуально 32dp, но зона касания расширяется до 48dp кликом с паддингом.
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(44.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !isGenerating) { onAttachImage() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .alpha(if (isGenerating) 0.5f else 1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AxoraGradient),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = stringResource(R.string.cd_attach),
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(32.dp)
                                .alpha(if (isGenerating) 0.5f else 1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(AxoraGradient),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                },
                maxLines = 4,
                enabled = !isGenerating,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                    cursorColor = scheme.primary
                ),
                shape = RoundedCornerShape(28.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface)
            )

            AnimatedVisibility(
                visible = canEnhancePrompt && value.isNotBlank() && !isGenerating,
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.7f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.7f)
            ) {
                EnhanceButton(enabled = !enhancingPrompt, loading = enhancingPrompt, onClick = onEnhancePrompt)
            }

            AnimatedVisibility(
                visible = value.isNotBlank(),
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.7f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.7f)
            ) {
                SendButton(
                    enabled = !isGenerating,
                    onSend = onSend
                )
            }
        }
    }
}

// «Улучшить промпт»: тихая кнопка рядом с отправкой, чтобы не спорить с главным действием.
@Composable
private fun EnhanceButton(enabled: Boolean, loading: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = scheme.primary
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = stringResource(R.string.cd_enhance_prompt),
                tint = scheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

// Кнопка отправки: градиентный круг с мягким свечением и отдачей при нажатии.
@Composable
private fun SendButton(
    enabled: Boolean,
    onSend: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = tween(120),
        label = "sendScale"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(scale)
            .shadow(
                elevation = 6.dp,
                shape = CircleShape,
                ambientColor = AxoraBlue.copy(alpha = 0.35f),
                spotColor = AxoraViolet.copy(alpha = 0.35f)
            )
            .clip(CircleShape)
            .background(AxoraGradient)
    ) {
        IconButton(
            onClick = onSend,
            enabled = enabled,
            interactionSource = interaction,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(R.string.cd_send),
                tint = Color.White,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { translationX = 1.dp.toPx() }
            )
        }
    }
}

@Composable
private fun VoiceButton(
    isListening: Boolean,
    isGenerating: Boolean,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val startVoice by rememberUpdatedState(onStartVoice)
    val stopVoice by rememberUpdatedState(onStopVoice)

    val pulse = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "micPulseScale"
    )

    Box(
        modifier = Modifier
            .size(52.dp)
            .semantics {
                // TalkBack не умеет «удерживать» — двойной тап работает как переключатель.
                onClick {
                    if (isGenerating) return@onClick false
                    if (isListening) stopVoice() else startVoice()
                    true
                }
            }
            .pointerInput(isGenerating) {
                if (isGenerating) return@pointerInput
                detectTapGestures(
                    onPress = {
                        startVoice()
                        try {
                            awaitRelease()
                        } finally {
                            stopVoice()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    val s = if (isListening) pulseScale else 1f
                    scaleX = s
                    scaleY = s
                }
                .alpha(if (isGenerating) 0.4f else 1f)
                .clip(CircleShape)
                .background(AxoraGradient),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(if (isListening) AxoraGradient else SolidColor(scheme.surface)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.cd_mic),
                    tint = if (isListening) Color.White else scheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}