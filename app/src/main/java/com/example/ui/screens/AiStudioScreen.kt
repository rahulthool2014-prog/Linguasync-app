package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AiToolType
import com.example.data.model.FlashcardItem
import com.example.data.model.QuizQuestionItem
import com.example.data.model.UiState
import com.example.ui.components.FeaturePausedBanner
import com.example.ui.components.LanguagePickerSheet
import com.example.viewmodel.LinguaViewModel
import java.io.File

@Composable
fun AiStudioScreen(
    viewModel: LinguaViewModel,
    initialSubTab: Int = 0,
    prefillAssistantQuestion: String? = null,
    onConsumedPrefill: () -> Unit = {}
) {
    var selectedSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }

    LaunchedEffect(prefillAssistantQuestion) {
        if (!prefillAssistantQuestion.isNullOrBlank()) {
            selectedSubTab = 2
            viewModel.askAiAssistant(prefillAssistantQuestion)
            onConsumedPrefill()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("10 AI Tools", "Camera & Files", "AI Tutor").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedSubTab == idx,
                    onClick = { selectedSubTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                    modifier = Modifier.testTag("ai_studio_subtab_$idx")
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        when (selectedSubTab) {
            0 -> TenAiToolsSection(viewModel)
            1 -> CameraAndFileScannerSection(viewModel)
            else -> AiAssistantSection(viewModel)
        }
    }
}

@Composable
private fun TenAiToolsSection(viewModel: LinguaViewModel) {
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val selectedTool by viewModel.selectedAiTool.collectAsStateWithLifecycle()
    val targetLang by viewModel.aiToolTargetLang.collectAsStateWithLifecycle()
    val extraOption by viewModel.aiToolExtraOption.collectAsStateWithLifecycle()
    val textState by viewModel.aiToolTextState.collectAsStateWithLifecycle()
    val flashcardsState by viewModel.flashcardsState.collectAsStateWithLifecycle()
    val quizState by viewModel.quizState.collectAsStateWithLifecycle()

    var inputText by remember(selectedTool) { mutableStateOf("") }
    var showLangPicker by remember { mutableStateOf(false) }

    val availableTools = remember(appConfig.enabledAiTools) {
        if (appConfig.enabledAiTools.isEmpty()) AiToolType.entries
        else AiToolType.entries.filter { it.id in appConfig.enabledAiTools }
    }

    if (availableTools.isEmpty()) {
        FeaturePausedBanner("10 AI Studio Tools")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableTools, key = { it.id }) { tool ->
                    FilterChip(
                        selected = selectedTool == tool,
                        onClick = { viewModel.selectAiTool(tool) },
                        leadingIcon = {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = { Text(tool.title) },
                        modifier = Modifier.testTag("ai_tool_chip_${tool.id}")
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(selectedTool.title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                selectedTool.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${selectedTool.creditCost} cr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLangPicker = true }
                            .testTag("ai_tool_lang_picker")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Output / Study Language: ${targetLang.displayName}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Choose language")
                        }
                    }

                    if (selectedTool == AiToolType.FORMALITY_CONVERTER || selectedTool == AiToolType.MESSAGE_WRITER) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("Casual", "Friendly", "Professional", "Academic", "Diplomatic")) { style ->
                                FilterChip(
                                    selected = extraOption == style,
                                    onClick = { viewModel.setAiToolExtraOption(style) },
                                    label = { Text(style) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text(selectedTool.placeholder) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_tool_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val isBusy = textState is UiState.Loading ||
                        flashcardsState is UiState.Loading ||
                        quizState is UiState.Loading

                    Button(
                        onClick = { viewModel.runSelectedAiTool(inputText) },
                        enabled = inputText.isNotBlank() && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ai_tool_run_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Running ${selectedTool.title}...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Run ${selectedTool.title}")
                        }
                    }
                }
            }
        }

        // Render Output based on Tool Type
        when (selectedTool) {
            AiToolType.SMART_FLASHCARDS -> {
                when (val state = flashcardsState) {
                    is UiState.Success -> {
                        val (cards, fromCache) = state.data
                        item {
                            Text(
                                text = if (fromCache) "Smart Flashcards (Cached · 0 credits) — Tap card to flip"
                                else "Smart Flashcards — Tap any card to flip",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        itemsIndexed(cards) { index, card ->
                            InteractiveFlashcard(card = card, index = index)
                        }
                    }
                    is UiState.Error -> item { ErrorBox(state.message) }
                    else -> Unit
                }
            }

            AiToolType.AI_QUIZ_MAKER -> {
                when (val state = quizState) {
                    is UiState.Success -> {
                        val (questions, fromCache) = state.data
                        item {
                            InteractiveQuizDeck(questions = questions, fromCache = fromCache)
                        }
                    }
                    is UiState.Error -> item { ErrorBox(state.message) }
                    else -> Unit
                }
            }

            else -> {
                when (val state = textState) {
                    is UiState.Streaming -> item {
                        AiResultCard(text = state.partial, badge = "STREAMING")
                    }
                    is UiState.Success -> item {
                        val (result, fromCache) = state.data
                        AiResultCard(
                            text = result,
                            badge = if (fromCache) "CACHED · 0 CR" else "GEMINI AI"
                        )
                    }
                    is UiState.Error -> item { ErrorBox(state.message) }
                    else -> Unit
                }
            }
        }
    }

    if (showLangPicker) {
        LanguagePickerSheet(
            title = "Select AI Tool Language",
            selectedDisplayName = targetLang.displayName,
            customLanguages = appConfig.customLanguages,
            onSelect = { viewModel.setAiToolTargetLang(it) },
            onDismiss = { showLangPicker = false }
        )
    }
}

@Composable
private fun InteractiveFlashcard(card: FlashcardItem, index: Int) {
    var flipped by remember { mutableStateOf(false) }
    Card(
        onClick = { flipped = !flipped },
        colors = CardDefaults.cardColors(
            containerColor = if (flipped) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("flashcard_$index")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (flipped) "ANSWER · CARD ${index + 1}" else "FRONT · CARD ${index + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.Flip, contentDescription = "Flip flashcard", modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (!flipped) {
                Text(card.front, style = MaterialTheme.typography.headlineSmall)
                if (card.pronunciation.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = card.pronunciation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(card.back, style = MaterialTheme.typography.titleLarge)
                if (card.example.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Example: ${card.example}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveQuizDeck(questions: List<QuizQuestionItem>, fromCache: Boolean) {
    val answers = remember(questions) { mutableStateMapOf<Int, Int>() }
    val correctCount = answers.entries.count { (idx, chosen) ->
        questions.getOrNull(idx)?.correctIndex == chosen
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Quiz Score: $correctCount / ${questions.size}" +
                    if (fromCache) " · Cached (0 cr)" else "",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp)
            )
        }

        questions.forEachIndexed { qIdx, q ->
            val picked = answers[qIdx]
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Q${qIdx + 1}. ${q.question}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    q.options.forEachIndexed { oIdx, optText ->
                        val isChosen = picked == oIdx
                        val isCorrect = oIdx == q.correctIndex
                        val bg = when {
                            picked == null -> MaterialTheme.colorScheme.surfaceVariant
                            isCorrect -> MaterialTheme.colorScheme.primaryContainer
                            isChosen -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable(enabled = picked == null) { answers[qIdx] = oIdx }
                        ) {
                            Text(
                                text = optText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                    if (picked != null && q.explanation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = q.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraAndFileScannerSection(viewModel: LinguaViewModel) {
    val context = LocalContext.current
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val targetLang by viewModel.scannerTargetLang.collectAsStateWithLifecycle()
    val scanState by viewModel.scannerResult.collectAsStateWithLifecycle()

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedSourceLabel by remember { mutableStateOf<String?>(null) }
    var showLangPicker by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    if (!appConfig.cameraScannerEnabled) {
        FeaturePausedBanner("Camera & File Translator")
        return
    }

    fun decodeUriToBitmap(uri: Uri): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

    // 1. Dedicated Camera Capture Launcher (ONLY used by "Take Photo")
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            decodeUriToBitmap(uri)?.let { bmp ->
                previewBitmap = bmp
                selectedSourceLabel = "Camera Capture"
                viewModel.translateCapturedOrPickedImage(bmp, "CAMERA")
            }
        }
    }

    fun launchCameraCapture() {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
    }

    // 2. Dedicated Photo Picker Launcher (FIXED: opens Gallery/Photos directly, NEVER opens Camera!)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            decodeUriToBitmap(uri)?.let { bmp ->
                previewBitmap = bmp
                selectedSourceLabel = "Chosen Image"
                viewModel.translateCapturedOrPickedImage(bmp, "FILE")
            }
        }
    }

    // 3. Dedicated Document File Picker Launcher (FIXED: opens Files directly, NEVER opens Camera!)
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                previewBitmap = null
                selectedSourceLabel = uri.lastPathSegment ?: "Selected File"
                viewModel.translatePickedDocumentText(text, selectedSourceLabel ?: "Document")
            } catch (_: Exception) {
                viewModel.translatePickedDocumentText("", "Unreadable File")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Visual & File Translator", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Take a live photo OR choose an image/document from your files directly (2 credits per scan).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLangPicker = true }
                            .testTag("scanner_target_lang_picker")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Translate To: ${targetLang.displayName}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Pick target language")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Distinct Camera vs Choose Image vs Choose File buttons (Fixes Choose File bug completely!)
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) launchCameraCapture()
                            else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("scanner_take_photo_button")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Take Photo with Camera")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("scanner_choose_image_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Choose Image")
                        }
                        OutlinedButton(
                            onClick = {
                                documentPickerLauncher.launch(arrayOf("text/*", "application/json"))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("scanner_choose_file_button")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Choose File")
                        }
                    }
                }
            }
        }

        previewBitmap?.let { bmp ->
            item {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = selectedSourceLabel ?: "Selected image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
        }

        when (val state = scanState) {
            is UiState.Loading -> item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Extracting & translating ${selectedSourceLabel ?: "content"}...")
                }
            }
            is UiState.Success -> item {
                val out = state.data
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Detected: ${out.detectedSource} → ${targetLang.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(out.translatedText, style = MaterialTheme.typography.bodyLarge)
                        if (out.pronunciation.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Pronunciation: ${out.pronunciation}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (out.culturalNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = out.culturalNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = { viewModel.audioManager.speak(out.translatedText, targetLang.bcp47) }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Speak Translation")
                        }
                    }
                }
            }
            is UiState.Error -> item { ErrorBox(state.message) }
            else -> Unit
        }
    }

    if (showLangPicker) {
        LanguagePickerSheet(
            title = "Translate Image / File Into",
            selectedDisplayName = targetLang.displayName,
            customLanguages = appConfig.customLanguages,
            onSelect = { viewModel.setScannerTargetLang(it) },
            onDismiss = { showLangPicker = false }
        )
    }
}

@Composable
private fun AiAssistantSection(viewModel: LinguaViewModel) {
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val messages by viewModel.assistantMessages.collectAsStateWithLifecycle()
    val streamState by viewModel.assistantStreamingState.collectAsStateWithLifecycle()
    val explainLang by viewModel.assistantExplainLang.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    var showLangPicker by remember { mutableStateOf(false) }

    if (!appConfig.aiAssistantEnabled) {
        FeaturePausedBanner("Personal AI Language Tutor")
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showLangPicker = true }
                .testTag("assistant_lang_picker")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Filled.SmartToy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Explain in: ${explainLang.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Change explanation language")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Surface(
                    color = if (msg.isUser) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (msg.isUser) "You · ${msg.timestampLabel}" else "LinguaSync AI Tutor · ${msg.timestampLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (streamState is UiState.Loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("AI Tutor is thinking...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (streamState is UiState.Streaming) {
                item {
                    AiResultCard(text = (streamState as UiState.Streaming).partial, badge = "AI TUTOR")
                }
            } else if (streamState is UiState.Error) {
                item { ErrorBox((streamState as UiState.Error).message) }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask AI to explain any word, Pali script, or idiom...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("assistant_input")
            )
            FilledIconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        val q = input
                        input = ""
                        viewModel.askAiAssistant(q)
                    }
                },
                enabled = input.isNotBlank() && streamState !is UiState.Loading,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("assistant_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question to AI Tutor")
            }
        }
    }

    if (showLangPicker) {
        LanguagePickerSheet(
            title = "AI Tutor Explanation Language",
            selectedDisplayName = explainLang.displayName,
            customLanguages = appConfig.customLanguages,
            onSelect = { viewModel.setAssistantExplainLang(it) },
            onDismiss = { showLangPicker = false }
        )
    }
}

@Composable
private fun AiResultCard(text: String, badge: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ErrorBox(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
}
