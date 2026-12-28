package dev.daz.pianotrainer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.audio.SimplePianoSynth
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var midiManager: MidiConnectionManager
    private lateinit var scoreRepository: ScoreRepository
    private lateinit var prefsRepository: ScorePrefsRepository
    private lateinit var folderRepository: FolderRepository
    private val pendingIncomingUris = MutableStateFlow<List<Uri>>(emptyList())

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
        extractIncomingUris(intent).takeIf { it.isNotEmpty() }?.let { pendingIncomingUris.value = it }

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
            var chordWindowMs by remember { mutableStateOf(prefsRepository.loadChordWindowMs()) }
            var durationTrackingEnabled by remember { mutableStateOf(prefsRepository.loadDurationTracking()) }
            var showPedalInSimpleMode by remember { mutableStateOf(prefsRepository.loadShowPedalInSimpleMode()) }
            var twoFingerQuickSettings by remember { mutableStateOf(prefsRepository.loadGestureTwoFingerQuickSettings()) }
            var longPressQuickSettings by remember { mutableStateOf(prefsRepository.loadGestureLongPressQuickSettings()) }
            var longPressFingering by remember { mutableStateOf(prefsRepository.loadGestureLongPressFingering()) }
            var noteNamingOptions by remember {
                mutableStateOf(
                    dev.daz.pianotrainer.score.NoteNamingOptions(
                        scheme = runCatching {
                            dev.daz.pianotrainer.score.NoteNamingScheme.valueOf(prefsRepository.loadNoteNamingScheme())
                        }.getOrDefault(dev.daz.pianotrainer.score.NoteNamingScheme.ANGLO),
                        minorMode = runCatching {
                            dev.daz.pianotrainer.score.MovableDoMinorMode.valueOf(prefsRepository.loadMovableDoMinorMode())
                        }.getOrDefault(dev.daz.pianotrainer.score.MovableDoMinorMode.LA_BASED),
                        accidentalStyle = runCatching {
                            dev.daz.pianotrainer.score.SolfegeAccidentalStyle.valueOf(prefsRepository.loadSolfegeAccidentalStyle())
                        }.getOrDefault(dev.daz.pianotrainer.score.SolfegeAccidentalStyle.SYMBOLS),
                    ),
                )
            }

            LaunchedEffect(Unit) {
                val loadedScores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                val loadedFolders = withContext(Dispatchers.IO) { folderRepository.load() }
                scores = loadedScores
                folderState = loadedFolders
                isInitialLoading = false
                // Pre-warm bundled synth patches & PCM samples in the background for instant first-tap Play.
                launch(Dispatchers.IO) { SimplePianoSynth.prewarm(this@MainActivity) }
            }

            fun updateFolders(newState: FolderState) {
                folderState = newState
                scope.launch(Dispatchers.IO) { folderRepository.save(newState) }
            }

            val incomingUris by pendingIncomingUris.collectAsState()
            LaunchedEffect(incomingUris) {
                if (incomingUris.isEmpty()) return@LaunchedEffect
                val uris = incomingUris
                pendingIncomingUris.value = emptyList()
                // Run the import on `scope` (not this LaunchedEffect's scope) so clearing
                // `pendingIncomingUris` on the next frame never cancels the in-flight import.
                scope.launch {
                    val pillJob = launch {
                        delay(350L)
                        loadingMessage = if (uris.size == 1) "Importing score…" else "Importing ${uris.size} scores…"
                    }
                    try {
                        if (uris.size == 1) {
                            val imported = withContext(Dispatchers.IO) { scoreRepository.importFromUri(uris.first()) }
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
                        } else {
                            var importedCount = 0
                            var firstError: String? = null
                            withContext(Dispatchers.IO) {
                                uris.forEachIndexed { idx, uri ->
                                    withContext(Dispatchers.Main) {
                                        if (loadingMessage != null) loadingMessage = "Importing ${idx + 1} / ${uris.size}…"
                                    }
                                    scoreRepository.importFromUri(uri)
                                        .onSuccess { importedCount++ }
                                        .onFailure { err ->
                                            if (firstError == null) firstError = err.message ?: "unsupported score file"
                                        }
                                }
                            }
                            if (importedCount > 0) {
                                scores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                            }
                            val failedCount = uris.size - importedCount
                            importStatus = when {
                                importedCount == 0 -> "Import failed: ${firstError ?: "unsupported score file"}"
                                failedCount == 0 -> "Imported $importedCount scores"
                                else -> "Imported $importedCount scores ($failedCount failed)"
                            }
                        }
                    } finally {
                        pillJob.cancel()
                        loadingMessage = null
                    }
                }
            }

            PianoTrainerTheme(
                themeMode = themeMode,
                themePalette = themePalette,
            ) {
                val predictiveBackProgress = remember { Animatable(0f) }
                val folderBackProgress = remember { Animatable(0f) }

                // Live interactive predictive back while viewing a score (reveals mounted Library underneath).
                PredictiveBackHandler(enabled = activeScore != null && !showMidiSheet && !showGlobalSettings) { progress ->
                    try {
                        progress.collect { backEvent ->
                            predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
                        }
                        activeScore = null
                        predictiveBackProgress.snapTo(0f)
                    } catch (_: CancellationException) {
                        predictiveBackProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                        )
                    }
                }

                // Live interactive predictive back while inside a folder (gently shrinks & fades the grid).
                PredictiveBackHandler(enabled = activeScore == null && currentFolderId != null && !showMidiSheet && !showGlobalSettings) { progress ->
                    try {
                        progress.collect { backEvent ->
                            folderBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
                        }
                        currentFolderId = folderState.folders
                            .firstOrNull { it.id == currentFolderId }
                            ?.parentId
                        folderBackProgress.snapTo(0f)
                    } catch (_: CancellationException) {
                        folderBackProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                        )
                    }
                }

                // Handle Android system back gesture/button for global sheets.
                BackHandler(enabled = showMidiSheet || showGlobalSettings) {
                    when {
                        showMidiSheet -> showMidiSheet = false
                        showGlobalSettings -> showGlobalSettings = false
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (isInitialLoading) {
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
                                    text = "OpenStaff",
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
                    } else {
                        // Keep ScoreLibraryScreen mounted so returning from a score is instantaneous (zero grid recomposition).
                        ScoreLibraryScreen(
                            midiManager = midiManager,
                            scores = scores,
                            folderState = folderState,
                            currentFolderId = currentFolderId,
                            folderBackProgress = { folderBackProgress.value },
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
                            onImportUris = { uris ->
                                scope.launch {
                                    val targetFolderId = currentFolderId
                                    val pillJob = scope.launch {
                                        delay(350L)
                                        loadingMessage = if (uris.size == 1) "Importing score…" else "Importing ${uris.size} scores…"
                                    }
                                    try {
                                        val importedEntries = mutableListOf<StoredScoreEntry>()
                                        var firstError: String? = null
                                        withContext(Dispatchers.IO) {
                                            uris.forEachIndexed { idx, uri ->
                                                if (uris.size > 1) {
                                                    withContext(Dispatchers.Main) {
                                                        if (loadingMessage != null) loadingMessage = "Importing ${idx + 1} / ${uris.size}…"
                                                    }
                                                }
                                                scoreRepository.importFromUri(uri)
                                                    .onSuccess { entry -> importedEntries.add(entry) }
                                                    .onFailure { err ->
                                                        if (firstError == null) firstError = err.message ?: "invalid score file"
                                                    }
                                            }
                                        }
                                        if (importedEntries.isNotEmpty()) {
                                            scores = withContext(Dispatchers.IO) { scoreRepository.listScores() }
                                            // Import directly into the currently open folder.
                                            if (targetFolderId != null) {
                                                var nextFolders = folderState
                                                importedEntries.forEach { entry ->
                                                    nextFolders = FolderTree.moveScore(nextFolders, entry.id, targetFolderId)
                                                }
                                                updateFolders(nextFolders)
                                            }
                                        }
                                        val failedCount = uris.size - importedEntries.size
                                        importStatus = when {
                                            importedEntries.isEmpty() -> "Import failed: ${firstError ?: "invalid score file"}"
                                            uris.size == 1 -> "Imported \"${importedEntries.first().title}\""
                                            failedCount == 0 -> "Imported ${importedEntries.size} scores"
                                            else -> "Imported ${importedEntries.size} scores ($failedCount failed)"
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
                            noteNamingOptions = noteNamingOptions,
                            onStartDrill = { drillScore ->
                                scoreOpenOrigin = TransformOrigin.Center
                                activeScore = "__drill_${drillScore.title.hashCode()}__" to drillScore
                            },
                        )

                        // Overlay PracticeScreen with a fast GPU zoom-in from the tapped card; instant unmount on back.
                        activeScore?.let { (scoreId, scoreObj) ->
                            val initialPrefs = remember(scoreId) { prefsRepository.load(scoreId) }
                            val enterProgress = remember(scoreId) { Animatable(0f) }
                            LaunchedEffect(scoreId) {
                                enterProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = enterProgress.value
                                        val backP = predictiveBackProgress.value
                                        val openScale = 0.84f + 0.16f * p
                                        val backScale = 1f - 0.12f * backP
                                        scaleX = openScale * backScale
                                        scaleY = openScale * backScale
                                        alpha = p * (1f - 0.18f * backP)
                                        if (backP > 0f) {
                                            shape = RoundedCornerShape((28f * backP).dp)
                                            clip = true
                                            transformOrigin = TransformOrigin.Center
                                        } else {
                                            transformOrigin = scoreOpenOrigin
                                        }
                                    },
                            ) {
                                androidx.compose.runtime.key(scoreId) {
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
                                    chordWindowMs = chordWindowMs,
                                    durationTrackingEnabled = durationTrackingEnabled,
                                    showPedalInSimpleMode = showPedalInSimpleMode,
                                    twoFingerQuickSettingsEnabled = twoFingerQuickSettings,
                                    longPressQuickSettingsEnabled = longPressQuickSettings,
                                    longPressFingeringEnabled = longPressFingering,
                                    noteNamingOptions = noteNamingOptions,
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
                        chordWindowMs = chordWindowMs,
                        durationTrackingEnabled = durationTrackingEnabled,
                        showPedalInSimpleMode = showPedalInSimpleMode,
                        twoFingerQuickSettingsEnabled = twoFingerQuickSettings,
                        longPressQuickSettingsEnabled = longPressQuickSettings,
                        longPressFingeringEnabled = longPressFingering,
                        themeMode = themeMode,
                        themePalette = themePalette,
                        darkSheetMusic = darkSheetMusic,
                        onMinHitVelocityChange = { next ->
                            minHitVelocity = next
                            prefsRepository.saveMinHitVelocity(next)
                        },
                        onChordWindowMsChange = { next ->
                            chordWindowMs = next
                            prefsRepository.saveChordWindowMs(next)
                        },
                        onDurationTrackingChange = { next ->
                            durationTrackingEnabled = next
                            prefsRepository.saveDurationTracking(next)
                        },
                        onShowPedalInSimpleModeChange = { next ->
                            showPedalInSimpleMode = next
                            prefsRepository.saveShowPedalInSimpleMode(next)
                        },
                        onTwoFingerQuickSettingsChange = { next ->
                            twoFingerQuickSettings = next
                            prefsRepository.saveGestureTwoFingerQuickSettings(next)
                        },
                        onLongPressQuickSettingsChange = { next ->
                            longPressQuickSettings = next
                            prefsRepository.saveGestureLongPressQuickSettings(next)
                        },
                        onLongPressFingeringChange = { next ->
                            longPressFingering = next
                            prefsRepository.saveGestureLongPressFingering(next)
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
                        noteNamingOptions = noteNamingOptions,
                        onNoteNamingOptionsChange = { next ->
                            noteNamingOptions = next
                            prefsRepository.saveNoteNamingScheme(next.scheme.name)
                            prefsRepository.saveMovableDoMinorMode(next.minorMode.name)
                            prefsRepository.saveSolfegeAccidentalStyle(next.accidentalStyle.name)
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
        extractIncomingUris(intent).takeIf { it.isNotEmpty() }?.let { pendingIncomingUris.value = it }
    }

    private fun extractIncomingUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        return when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
            }
            else -> emptyList()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::midiManager.isInitialized) {
            midiManager.release()
        }
    }
}
