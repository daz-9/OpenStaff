package dev.daz.pianotrainer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.midi.MidiConnectionManager
import dev.daz.pianotrainer.score.FolderRepository
import dev.daz.pianotrainer.score.FolderState
import dev.daz.pianotrainer.score.FolderTree
import dev.daz.pianotrainer.score.Score
import dev.daz.pianotrainer.score.ScorePrefsRepository
import dev.daz.pianotrainer.score.ScoreRepository
import dev.daz.pianotrainer.score.StoredScoreEntry
import dev.daz.pianotrainer.ui.GlobalSettingsSheet
import dev.daz.pianotrainer.ui.MidiConnectionSheet
import dev.daz.pianotrainer.ui.PianoTrainerTheme
import dev.daz.pianotrainer.ui.PracticeScreen
import dev.daz.pianotrainer.ui.ScoreLibraryScreen
import dev.daz.pianotrainer.ui.ThemeMode
import dev.daz.pianotrainer.ui.ThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var midiManager: MidiConnectionManager
    private lateinit var scoreRepository: ScoreRepository
    private lateinit var prefsRepository: ScorePrefsRepository
    private lateinit var folderRepository: FolderRepository
    private val pendingIncomingUri = MutableStateFlow<Uri?>(null)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        midiManager = MidiConnectionManager(this)
        midiManager.startMonitoringUsb()
        scoreRepository = ScoreRepository(this)
        prefsRepository = ScorePrefsRepository(this)
        folderRepository = FolderRepository(this)
        extractIncomingUri(intent)?.let { pendingIncomingUri.value = it }

        setContent {
            val scope = rememberCoroutineScope()
            var isInitialLoading by remember { mutableStateOf(true) }
            var isRefreshingLibrary by remember { mutableStateOf(false) }
            var loadingMessage by remember { mutableStateOf<String?>(null) }
            var scores by remember { mutableStateOf<List<StoredScoreEntry>>(emptyList()) }
            var folderState by remember { mutableStateOf(FolderState()) }
            var currentFolderId by remember { mutableStateOf<String?>(null) }
            var activeScore by remember { mutableStateOf<Pair<String, Score>?>(null) }
            var scoreOpenOrigin by remember { mutableStateOf(TransformOrigin.Center) }
            var importStatus by remember { mutableStateOf<String?>(null) }
            var showMidiSheet by remember { mutableStateOf(false) }
            var showGlobalSettings by remember { mutableStateOf(false) }
            var themeMode by remember {
                mutableStateOf(
                    runCatching { ThemeMode.valueOf(prefsRepository.loadThemeMode()) }
                        .getOrDefault(ThemeMode.DARK),
                )
            }
            var themePalette by remember {
                mutableStateOf(
                    runCatching { ThemePalette.valueOf(prefsRepository.loadThemePalette()) }
                        .getOrDefault(ThemePalette.SLATE),
                )
            }
            var darkSheetMusic by remember { mutableStateOf(prefsRepository.loadDarkSheetMusic()) }
            var minHitVelocity by remember { mutableStateOf(prefsRepository.loadMinHitVelocity()) }
            var durationTrackingEnabled by remember { mutableStateOf(prefsRepository.loadDurationTracking()) }
            var showPedalInSimpleMode by remember { mutableStateOf(prefsRepository.loadShowPedalInSimpleMode()) }

            LaunchedEffect(Unit) {
                val loadedScores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                val loadedFolders = withContext(Dispatchers.IO) { folderRepository.load() }
                scores = loadedScores
                folderState = loadedFolders
                isInitialLoading = false
            }

            fun updateFolders(newState: FolderState) {
                folderState = newState
                scope.launch(Dispatchers.IO) { folderRepository.save(newState) }
            }

            val incomingUri by pendingIncomingUri.collectAsState()
            LaunchedEffect(incomingUri) {
                val uri = incomingUri ?: return@LaunchedEffect
                pendingIncomingUri.value = null
                val pillJob = scope.launch {
                    delay(180L)
                    loadingMessage = "Importing score…"
                }
                try {
                    val imported = withContext(Dispatchers.IO) { scoreRepository.importFromUri(uri) }
                    imported.onSuccess { entry ->
                        scores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                        val loaded = withContext(Dispatchers.IO) { runCatching { scoreRepository.loadScore(entry.id) } }
                        loaded.onSuccess { score ->
                            activeScore = entry.id to score
                            importStatus = "Imported \"${entry.title}\""
                        }.onFailure { err ->
                            importStatus = "Imported but could not open: ${err.message}"
                        }
                    }.onFailure { err ->
                        importStatus = "Import failed: ${err.message ?: "unsupported score file"}"
                    }
                } finally {
                    pillJob.cancel()
                    loadingMessage = null
                }
            }

            PianoTrainerTheme(
                themeMode = themeMode,
                themePalette = themePalette,
            ) {
                // Handle Android system back gesture/button cleanly instead of finishing the Activity.
                BackHandler(enabled = showMidiSheet || showGlobalSettings || activeScore != null || currentFolderId != null) {
                    when {
                        showMidiSheet -> showMidiSheet = false
                        showGlobalSettings -> showGlobalSettings = false
                        activeScore != null -> activeScore = null
                        currentFolderId != null -> {
                            currentFolderId = folderState.folders
                                .firstOrNull { it.id == currentFolderId }
                                ?.parentId
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = if (isInitialLoading) "splash" else activeScore?.first ?: "library",
                        transitionSpec = {
                            val openingScore = initialState == "library" && targetState != "library" && targetState != "splash"
                            val returningToLibrary = targetState == "library" && initialState != "splash"
                            when {
                                // Tactile zoom-in / waterdrop bloom originating from the tapped score card
                                openingScore -> {
                                    (scaleIn(
                                        initialScale = 0.28f,
                                        transformOrigin = scoreOpenOrigin,
                                        animationSpec = spring(
                                            dampingRatio = 0.82f,
                                            stiffness = 340f,
                                        ),
                                    ) + fadeIn(animationSpec = tween(110))) togetherWith
                                        (scaleOut(
                                            targetScale = 1.06f,
                                            transformOrigin = scoreOpenOrigin,
                                            animationSpec = tween(160),
                                        ) + fadeOut(animationSpec = tween(130)))
                                }
                                // Snappy, near-instant return to the library
                                returningToLibrary -> {
                                    fadeIn(animationSpec = tween(55)) togetherWith
                                        fadeOut(animationSpec = tween(65))
                                }
                                else -> {
                                    fadeIn(animationSpec = tween(100)) togetherWith
                                        fadeOut(animationSpec = tween(80))
                                }
                            }
                        },
                        label = "rootScreenTransition",
                    ) { screenKey ->
                        if (screenKey == "splash") {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
                                ) {
                                    ContainedLoadingIndicator(modifier = Modifier.size(64.dp))
                                    Text(
                                        text = "Piano Trainer",
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = "Loading score library…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else if (screenKey == "library" || activeScore == null) {
                            ScoreLibraryScreen(
                                midiManager = midiManager,
                                scores = scores,
                                folderState = folderState,
                                currentFolderId = currentFolderId,
                                importStatus = importStatus,
                                onConsumeImportStatus = { importStatus = null },
                                isRefreshing = isRefreshingLibrary,
                                onRefresh = {
                                    if (!isRefreshingLibrary) {
                                        scope.launch {
                                            isRefreshingLibrary = true
                                            val refreshedScores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                                            val refreshedFolders = withContext(Dispatchers.IO) { folderRepository.load() }
                                            delay(420L)
                                            scores = refreshedScores
                                            folderState = refreshedFolders
                                            isRefreshingLibrary = false
                                        }
                                    }
                                },
                                onNavigateFolder = { targetId -> currentFolderId = targetId },
                                onCreateFolder = { name, parentId ->
                                    val next = FolderTree.createFolder(
                                        state = folderState,
                                        id = folderRepository.newFolderId(),
                                        rawName = name,
                                        parentId = parentId,
                                        createdAtMs = System.currentTimeMillis(),
                                    )
                                    updateFolders(next)
                                    importStatus = "Created folder \"$name\""
                                },
                                onRenameFolder = { folderId, newName ->
                                    updateFolders(FolderTree.renameFolder(folderState, folderId, newName))
                                    importStatus = "Renamed to \"$newName\""
                                },
                                onDeleteFolder = { folderId ->
                                    val parentOfDeleted = folderState.folders.firstOrNull { it.id == folderId }?.parentId
                                    if (currentFolderId == folderId) currentFolderId = parentOfDeleted
                                    updateFolders(FolderTree.deleteFolderPromotingChildren(folderState, folderId))
                                    importStatus = "Deleted folder (contents moved up)"
                                },
                                onMoveScore = { scoreId, targetFolderId ->
                                    updateFolders(FolderTree.moveScore(folderState, scoreId, targetFolderId))
                                    val destName = folderState.folders.firstOrNull { it.id == targetFolderId }?.name ?: "Library"
                                    importStatus = "Moved to \"$destName\""
                                },
                                onMoveFolder = { folderId, targetParentId ->
                                    val next = FolderTree.moveFolder(folderState, folderId, targetParentId)
                                    updateFolders(next)
                                    val destName = next.folders.firstOrNull { it.id == targetParentId }?.name ?: "Library"
                                    importStatus = "Moved folder to \"$destName\""
                                },
                                onImportUri = { uri ->
                                    scope.launch {
                                        val pillJob = scope.launch {
                                            delay(180L)
                                            loadingMessage = "Importing score…"
                                        }
                                        try {
                                            val result = withContext(Dispatchers.IO) {
                                                scoreRepository.importFromUri(uri)
                                            }
                                            result.onSuccess { entry ->
                                                scores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                                                // Import directly into the currently open folder.
                                                if (currentFolderId != null) {
                                                    updateFolders(FolderTree.moveScore(folderState, entry.id, currentFolderId))
                                                }
                                                importStatus = "Imported \"${entry.title}\""
                                            }.onFailure { err ->
                                                importStatus = "Import failed: ${err.message ?: "invalid score file"}"
                                            }
                                        } finally {
                                            pillJob.cancel()
                                            loadingMessage = null
                                        }
                                    }
                                },
                                onScoreOpenOrigin = { origin -> scoreOpenOrigin = origin },
                                onOpenScore = { entry: StoredScoreEntry ->
                                    scope.launch {
                                        val pillJob = scope.launch {
                                            delay(180L)
                                            loadingMessage = "Opening ${entry.title}…"
                                        }
                                        try {
                                            val loaded = withContext(Dispatchers.IO) {
                                                runCatching { scoreRepository.loadScore(entry.id) }
                                            }
                                            loaded.onSuccess { score ->
                                                prefsRepository.markScoreOpened(entry.id)
                                                activeScore = entry.id to score
                                                scores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                                            }.onFailure { err ->
                                                importStatus = "Could not open score: ${err.message}"
                                            }
                                        } finally {
                                            pillJob.cancel()
                                            loadingMessage = null
                                        }
                                    }
                                },
                                onDeleteScore = { entry ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { scoreRepository.deleteScore(entry.id) }
                                        val updatedScores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                                        scores = updatedScores
                                        val existingIds = updatedScores.map { it.id }.toSet()
                                        updateFolders(FolderTree.pruneMissingScores(folderState, existingIds))
                                        importStatus = "Removed \"${entry.title}\""
                                    }
                                },
                                onOpenMidiSheet = { showMidiSheet = true },
                                onOpenGlobalSettings = { showGlobalSettings = true },
                                onStartDrill = { drillScore ->
                                    activeScore = "__drill_${drillScore.title.hashCode()}__" to drillScore
                                },
                            )
                        } else {
                            val (scoreId, scoreObj) = activeScore!!
                            val initialPrefs = remember(scoreId) { prefsRepository.load(scoreId) }
                            PracticeScreen(
                                scoreId = scoreId,
                                score = scoreObj,
                                initialPrefs = initialPrefs,
                                onSavePrefs = { prefsRepository.save(scoreId, it) },
                                onRenameScore = { newTitle ->
                                    val clean = newTitle.trim()
                                    if (clean.isNotEmpty()) {
                                        scoreRepository.renameScore(scoreId, clean)
                                        activeScore = scoreId to scoreObj.copy(title = clean)
                                        scope.launch {
                                            scores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                                        }
                                    }
                                },
                                midiManager = midiManager,
                                minHitVelocity = minHitVelocity,
                                durationTrackingEnabled = durationTrackingEnabled,
                                showPedalInSimpleMode = showPedalInSimpleMode,
                                darkSheetMusic = darkSheetMusic,
                                onToggleDarkSheetMusic = {
                                    val next = !darkSheetMusic
                                    darkSheetMusic = next
                                    prefsRepository.saveDarkSheetMusic(next)
                                },
                                onBackToLibrary = { activeScore = null },
                                onOpenMidiSheet = { showMidiSheet = true },
                                onOpenGlobalSettings = { showGlobalSettings = true },
                            )
                        }
                    }

                    // Expressive M3E floating loading pill for score opening & import
                    AnimatedVisibility(
                        visible = loadingMessage != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.92f),
                        exit = fadeOut() + scaleOut(targetScale = 0.92f),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(28.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ContainedLoadingIndicator(modifier = Modifier.size(44.dp))
                            Text(
                                text = loadingMessage.orEmpty(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                if (showMidiSheet) {
                    MidiConnectionSheet(
                        midiManager = midiManager,
                        onDismiss = { showMidiSheet = false },
                    )
                }

                if (showGlobalSettings) {
                    GlobalSettingsSheet(
                        minHitVelocity = minHitVelocity,
                        durationTrackingEnabled = durationTrackingEnabled,
                        showPedalInSimpleMode = showPedalInSimpleMode,
                        themeMode = themeMode,
                        themePalette = themePalette,
                        darkSheetMusic = darkSheetMusic,
                        onMinHitVelocityChange = { next ->
                            minHitVelocity = next
                            prefsRepository.saveMinHitVelocity(next)
                        },
                        onDurationTrackingChange = { next ->
                            durationTrackingEnabled = next
                            prefsRepository.saveDurationTracking(next)
                        },
                        onShowPedalInSimpleModeChange = { next ->
                            showPedalInSimpleMode = next
                            prefsRepository.saveShowPedalInSimpleMode(next)
                        },
                        onThemeModeChange = { next ->
                            themeMode = next
                            prefsRepository.saveThemeMode(next.name)
                        },
                        onThemePaletteChange = { next ->
                            themePalette = next
                            prefsRepository.saveThemePalette(next.name)
                        },
                        onDarkSheetMusicChange = { next ->
                            darkSheetMusic = next
                            prefsRepository.saveDarkSheetMusic(next)
                        },
                        onDismiss = { showGlobalSettings = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUri(intent)?.let { pendingIncomingUri.value = it }
    }

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::midiManager.isInitialized) {
            midiManager.release()
        }
    }
}
