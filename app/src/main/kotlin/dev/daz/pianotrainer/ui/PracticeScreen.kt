package dev.daz.pianotrainer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import dev.daz.pianotrainer.audio.PianoVoice
import dev.daz.pianotrainer.audio.SimplePianoSynth
import dev.daz.pianotrainer.midi.FinishedRecording
import dev.daz.pianotrainer.midi.MidiConnectionManager
import dev.daz.pianotrainer.midi.MidiRecorder
import dev.daz.pianotrainer.midi.MidiRecordingRepository
import dev.daz.pianotrainer.midi.StoredRecording
import dev.daz.pianotrainer.score.AutoFingering
import dev.daz.pianotrainer.score.DurationSummary
import dev.daz.pianotrainer.score.DurationTracker
import dev.daz.pianotrainer.score.NotationMapper
import dev.daz.pianotrainer.score.NoteEvent
import dev.daz.pianotrainer.score.PracticeCoach
import dev.daz.pianotrainer.score.PracticeEngine
import dev.daz.pianotrainer.score.PracticeHandFilter
import dev.daz.pianotrainer.score.PracticeHistoryRepository
import dev.daz.pianotrainer.score.PracticeSessionCoordinator
import dev.daz.pianotrainer.score.RhythmSummary
import dev.daz.pianotrainer.score.RhythmTracker
import dev.daz.pianotrainer.score.SavedScorePrefs
import dev.daz.pianotrainer.score.Score
import dev.daz.pianotrainer.score.ScorePrefsRepository
import dev.daz.pianotrainer.score.TempoMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PracticeScreen(
    scoreId: String,
    score: Score,
    initialPrefs: SavedScorePrefs,
    onSavePrefs: (SavedScorePrefs) -> Unit,
    onRenameScore: (String) -> Unit = {},
    darkSheetMusic: Boolean = false,
    onToggleDarkSheetMusic: () -> Unit = {},
    minHitVelocity: Int = 1,
    chordWindowMs: Int = PracticeEngine.DEFAULT_CHORD_WINDOW_MS.toInt(),
    durationTrackingEnabled: Boolean = true,
    showPedalInSimpleMode: Boolean = false,
    twoFingerQuickSettingsEnabled: Boolean = true,
    longPressQuickSettingsEnabled: Boolean = true,
    longPressFingeringEnabled: Boolean = true,
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
    midiManager: MidiConnectionManager,
    onBackToLibrary: () -> Unit,
    onOpenMidiSheet: () -> Unit,
    onOpenGlobalSettings: () -> Unit = {},
) {
    val currentMinHitVelocity by rememberUpdatedState(minHitVelocity)
    val currentDurationTracking by rememberUpdatedState(durationTrackingEnabled)
    val connectedDevice by midiManager.connectedDevice.collectAsState()
    val canSendMidi by midiManager.canSendMidi.collectAsState()

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val recordingRepository = remember(context) { MidiRecordingRepository(context) }
    val historyRepository = remember(context) { PracticeHistoryRepository(context) }
    val globalPrefs = remember(context) { ScorePrefsRepository(context) }

    var trackAssignments by remember(scoreId) { mutableStateOf(initialPrefs.trackAssignments) }
    var splitPoint by remember(scoreId) { mutableStateOf(initialPrefs.splitPoint) }
    var tempoPercent by remember(scoreId) { mutableStateOf(initialPrefs.tempoPercent) }

    var showTracksSheet by remember(scoreId) { mutableStateOf(false) }
    var showInsightsSheet by remember(scoreId) { mutableStateOf(false) }
    var showToolsSheet by remember(scoreId) { mutableStateOf(false) }
    var showRenameDialog by remember(scoreId) { mutableStateOf(false) }
    var showRecordingsSheet by remember { mutableStateOf(false) }

    var tempoMode by remember(scoreId) { mutableStateOf(false) }
    var isTempoPlaying by remember(scoreId) { mutableStateOf(false) }
    var synthAudioEnabled by remember(scoreId) { mutableStateOf(false) }
    var sendToPiano by remember(scoreId) { mutableStateOf(false) }
    var metronomeClickEnabled by remember(scoreId) { mutableStateOf(false) }
    var beatPulseOn by remember { mutableStateOf(false) }
    var showAllNoteLabels by remember(scoreId) { mutableStateOf(false) }

    val rhythmTracker = remember(scoreId) { RhythmTracker() }
    var rhythmSummary by remember(scoreId) { mutableStateOf(RhythmSummary()) }
    val durationTracker = remember(scoreId) { DurationTracker() }
    var durationSummary by remember(scoreId) { mutableStateOf(DurationSummary()) }
    var expectedStepAtMs by remember(scoreId) { mutableStateOf(0L) }
    val currentTempoPercent by rememberUpdatedState(tempoPercent)
    val currentTempoMode by rememberUpdatedState(tempoMode)
    val currentIsTempoPlaying by rememberUpdatedState(isTempoPlaying)
    val currentExpectedStepAtMs by rememberUpdatedState(expectedStepAtMs)

    var pianoVoice by remember {
        mutableStateOf(
            runCatching { PianoVoice.valueOf(globalPrefs.loadPianoVoice()) }.getOrDefault(PianoVoice.PF_SALAMANDER),
        )
    }
    var reverbEnabled by remember { mutableStateOf(globalPrefs.loadReverbEnabled()) }
    var showVoicePicker by remember { mutableStateOf(false) }
    val synth = remember { SimplePianoSynth(context = context, initialVoice = pianoVoice) }
    LaunchedEffect(pianoVoice) { synth.voice = pianoVoice }
    LaunchedEffect(reverbEnabled) { synth.reverbEnabled = reverbEnabled }
    DisposableEffect(synth, coroutineScope) {
        synth.onAudioFocusLost = {
            coroutineScope.launch(Dispatchers.Main.immediate) {
                isTempoPlaying = false
            }
        }
        onDispose {
            synth.onAudioFocusLost = null
            synth.release()
        }
    }

    // Pause playback and silence audio cleanly whenever the app goes to background so Android
    // process throttling / AudioTrack underruns never cause burst catch-up notes or stuck audio.
    DisposableEffect(context, synth, midiManager) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isTempoPlaying = false
                synth.silenceImmediately()
                midiManager.sendAllNotesOff()
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    var simpleMode by remember { mutableStateOf(globalPrefs.loadSimpleMode()) }
    var autoFingering by remember(scoreId) { mutableStateOf(false) }
    var fingeringOverrides by remember(scoreId) { mutableStateOf(globalPrefs.loadFingeringOverrides(scoreId)) }
    var editingFingeringNote by remember(scoreId) { mutableStateOf<NoteEvent?>(null) }

    val recorder = remember { MidiRecorder() }
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedSec by remember { mutableStateOf(0) }
    var pendingSave by remember { mutableStateOf<Pair<FinishedRecording, String>?>(null) }
    var recordings by remember { mutableStateOf<List<StoredRecording>>(emptyList()) }
    var recordingStatus by remember { mutableStateOf<String?>(null) }

    val insightsTracker = remember(scoreId, historyRepository) { historyRepository.loadTracker(scoreId) }
    var insightsVersion by remember(scoreId) { mutableStateOf(0) }

    // Quiet visual metronome pulse (+ optional click sound) synchronized to the active Tempo Mode BPM.
    LaunchedEffect(tempoMode, isTempoPlaying, score.initialBpm, metronomeClickEnabled) {
        if (!tempoMode || !isTempoPlaying) {
            beatPulseOn = false
            return@LaunchedEffect
        }
        val beatsPerBar = score.initialTimeSignature.numerator.coerceAtLeast(1)
        var beatIndex = 0
        while (tempoMode && isTempoPlaying) {
            val effectiveBpm = (score.initialBpm * currentTempoPercent / 100.0).coerceIn(20.0, 260.0)
            val beatMs = (60_000.0 / effectiveBpm).toLong().coerceAtLeast(200L)
            if (metronomeClickEnabled) {
                synth.playClick(accent = (beatIndex % beatsPerBar == 0))
            }
            beatIndex++
            beatPulseOn = true
            delay(110L)
            beatPulseOn = false
            delay((beatMs - 110L).coerceAtLeast(80L))
        }
    }

    // Update live recording timer while recording.
    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recordingElapsedSec = 0
            return@LaunchedEffect
        }
        while (isRecording) {
            recordingElapsedSec = (recorder.elapsedMs() / 1000L).toInt()
            delay(500L)
        }
    }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val baseMeasuresPerSystem = when {
        screenWidthDp >= 900 -> 4
        screenWidthDp >= 600 -> 3
        else -> 2
    }
    // Wide bars (e.g. 12/8, 9/8, 6/4 = 4.5–6 quarter-beats/bar) get fewer bars per system
    // so dense compound rhythms breathe like printed editions instead of cramming 48 eighth-notes per line.
    val quarterBeatsPerBar = score.initialTimeSignature.numerator *
        (4.0 / score.initialTimeSignature.denominator.coerceAtLeast(1))
    val measuresPerSystem = if (quarterBeatsPerBar >= 4.5) {
        (baseMeasuresPerSystem - 1).coerceAtLeast(2)
    } else {
        baseMeasuresPerSystem
    }
    val prepared = remember(scoreId, trackAssignments, splitPoint) {
        NotationMapper.prepare(score, handAssignments = trackAssignments, splitPoint = splitPoint)
    }
    val autoFingeringOverlay = remember(scoreId, autoFingering, splitPoint) {
        if (autoFingering) AutoFingering.overlayFor(score, splitPoint) else emptyMap()
    }
    val engine = remember(prepared) {
        PracticeEngine(prepared, chordWindowMs = chordWindowMs.toLong())
    }
    LaunchedEffect(engine, chordWindowMs) {
        engine.chordWindowMs = chordWindowMs.toLong()
    }
    var snapshot by remember(engine) { mutableStateOf(engine.snapshot()) }
    var handFilter by remember(engine) { mutableStateOf(PracticeHandFilter.BOTH) }
    var isSelectingLoop by remember(engine) { mutableStateOf(false) }
    var pendingLoopRange by remember(engine) { mutableStateOf<IntRange?>(null) }
    var showQuickSettings by remember { mutableStateOf(false) }

    val activeLoopRange: IntRange? = run {
        val s = snapshot.loopStartMeasure
        val e = snapshot.loopEndMeasure
        if (s != null && e != null && s <= e) s..e else null
    }

    fun jumpToMeasure(measureNum: Int) {
        val idx = engine.steps().indexOfFirst { it.measureNumber == measureNum }
        if (idx >= 0) engine.jumpToStep(idx)
        snapshot = engine.snapshot()
    }

    fun handleMeasureTap(tappedMeasure: Int) {
        if (!isSelectingLoop) {
            jumpToMeasure(tappedMeasure)
            return
        }
        val current = pendingLoopRange
        pendingLoopRange = when {
            current == null -> tappedMeasure..tappedMeasure
            current.first == current.last && tappedMeasure != current.first -> {
                minOf(current.first, tappedMeasure)..maxOf(current.first, tappedMeasure)
            }
            else -> tappedMeasure..tappedMeasure
        }
    }

    // Persist per-score practice preferences whenever track mapping, split point, or tempo changes.
    LaunchedEffect(scoreId, trackAssignments, splitPoint, tempoPercent) {
        onSavePrefs(
            SavedScorePrefs(
                trackAssignments = trackAssignments,
                splitPoint = splitPoint,
                tempoPercent = tempoPercent,
            ),
        )
    }

    // Subscribe to live MIDI NoteOn / NoteOff events to drive verification + practice insights.
    LaunchedEffect(engine, midiManager) {
        val coordinator = PracticeSessionCoordinator(initialTimeMs = System.currentTimeMillis())

        midiManager.events.collect { event ->
            recorder.record(event)
            val outcome = coordinator.onMidiEvent(
                event = event,
                nowMs = System.currentTimeMillis(),
                nowNanos = System.nanoTime(),
                engine = engine,
                minHitVelocity = currentMinHitVelocity,
                durationTrackingEnabled = currentDurationTracking,
                tempoModeActive = currentTempoMode && currentIsTempoPlaying,
                tempoPercent = currentTempoPercent,
                expectedStepAtMs = currentExpectedStepAtMs,
                durationTracker = durationTracker,
                rhythmTracker = rhythmTracker,
                insightsTracker = insightsTracker,
            )
            outcome.durationSummary?.let { durationSummary = it }
            outcome.rhythmSummary?.let { rhythmSummary = it }
            if (outcome.insightsChanged) {
                insightsVersion++
                // Snapshot on Main before crossing to IO so HashMaps are never mutated during iteration.
                val historySnap = insightsTracker.exportState()
                coroutineScope.launch(Dispatchers.IO) {
                    historyRepository.saveSnapshot(scoreId, historySnap)
                }
            }
            snapshot = outcome.snapshot
        }
    }

    // Optional tempo-guided visual + audio playhead (scaled by live currentTempoPercent, honoring A–B loops).
    LaunchedEffect(engine, tempoMode, isTempoPlaying, synthAudioEnabled, sendToPiano, canSendMidi) {
        if (!tempoMode || !isTempoPlaying) {
            synth.allNotesOff()
            synth.abandonAudioFocus()
            if (canSendMidi) midiManager.sendAllNotesOff()
            return@LaunchedEffect
        }
        if (engine.steps().isEmpty()) {
            isTempoPlaying = false
            return@LaunchedEffect
        }
        if (engine.snapshot().isComplete) {
            engine.reset()
            snapshot = engine.snapshot()
        }
        rhythmTracker.reset()
        rhythmSummary = RhythmSummary()
        val usePianoOut = synthAudioEnabled && sendToPiano && canSendMidi
        val useTabletSynth = synthAudioEnabled && !usePianoOut
        if (useTabletSynth) synth.start()
        var soundingPitches = emptySet<Int>()
        try {
            while (tempoMode && isTempoPlaying) {
                val liveSteps = engine.steps()
                if (liveSteps.isEmpty()) {
                    isTempoPlaying = false
                    break
                }
                val idx = engine.snapshot().stepIndex
                val curStep = liveSteps.getOrNull(idx) ?: break
                val nextStep = liveSteps.getOrNull(idx + 1)
                expectedStepAtMs = System.currentTimeMillis()
                if (synthAudioEnabled) {
                    if (usePianoOut) {
                        for (p in soundingPitches) midiManager.sendNoteOff(p)
                        for (n in curStep.notes) midiManager.sendNoteOn(n.event.pitch, n.event.velocity)
                    } else {
                        for (p in soundingPitches) synth.noteOff(p)
                        for (n in curStep.notes) synth.noteOn(n.event.pitch, n.event.velocity)
                    }
                    soundingPitches = curStep.pitches
                }
                val baseWaitMs = if (nextStep != null) {
                    val curMs = TempoMap.tickToMs(curStep.startTick, score.tempoChanges, score.ticksPerQuarter)
                    val nextMs = TempoMap.tickToMs(nextStep.startTick, score.tempoChanges, score.ticksPerQuarter)
                    (nextMs - curMs).coerceAtLeast(80.0)
                } else {
                    500.0
                }
                val scaledDelay = (baseWaitMs * 100.0 / currentTempoPercent.coerceIn(25, 120)).toLong().coerceAtLeast(60L)
                delay(scaledDelay)
                val nextSnap = engine.advanceForPlayback()
                snapshot = nextSnap
                if (nextSnap.isComplete) {
                    isTempoPlaying = false
                    break
                }
            }
        } finally {
            synth.allNotesOff()
            synth.abandonAudioFocus()
            if (usePianoOut) midiManager.sendAllNotesOff()
        }
    }

    // Close sub-modes (Quick Settings / Tools / Tracks / Insights / Recordings sheet / bar loop selection) on back before exiting PracticeScreen.
    BackHandler(enabled = showQuickSettings || showToolsSheet || showTracksSheet || showInsightsSheet || showRecordingsSheet || isSelectingLoop) {
        when {
            showQuickSettings -> showQuickSettings = false
            showToolsSheet -> showToolsSheet = false
            showTracksSheet -> showTracksSheet = false
            showInsightsSheet -> showInsightsSheet = false
            showRecordingsSheet -> showRecordingsSheet = false
            isSelectingLoop -> {
                isSelectingLoop = false
                pendingLoopRange = null
            }
        }
    }

    val haptic = LocalHapticFeedback.current
    val practiceFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { practiceFocusRequester.requestFocus() }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(practiceFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || showRenameDialog || pendingSave != null) {
                    return@onPreviewKeyEvent false
                }
                when (event.key) {
                    Key.Spacebar -> {
                        if (isTempoPlaying) {
                            isTempoPlaying = false
                        } else {
                            tempoMode = true
                            synthAudioEnabled = true
                            isTempoPlaying = true
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        engine.previousMeasure()
                        snapshot = engine.snapshot()
                        true
                    }
                    Key.DirectionRight -> {
                        engine.nextMeasure()
                        snapshot = engine.snapshot()
                        true
                    }
                    Key.R -> {
                        if (activeLoopRange != null) {
                            val currentBar = snapshot.currentMeasure
                            engine.setMeasureLoop(null, null)
                            pendingLoopRange = null
                            jumpToMeasure(currentBar)
                        } else {
                            pendingLoopRange = snapshot.currentMeasure..snapshot.currentMeasure
                            isSelectingLoop = true
                        }
                        true
                    }
                    Key.S -> {
                        val next = !simpleMode
                        simpleMode = next
                        globalPrefs.saveSimpleMode(next)
                        true
                    }
                    Key.Escape -> {
                        when {
                            showQuickSettings -> showQuickSettings = false
                            showToolsSheet -> showToolsSheet = false
                            showTracksSheet -> showTracksSheet = false
                            showInsightsSheet -> showInsightsSheet = false
                            showRecordingsSheet -> showRecordingsSheet = false
                            isSelectingLoop -> {
                                isSelectingLoop = false
                                pendingLoopRange = null
                            }
                            else -> onBackToLibrary()
                        }
                        true
                    }
                    else -> false
                }
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PracticeTopBar(
                scoreTitle = score.title,
                handFilter = handFilter,
                snapshot = snapshot,
                isSelectingLoop = isSelectingLoop,
                pendingLoopRange = pendingLoopRange,
                activeLoopRange = activeLoopRange,
                isTempoPlaying = isTempoPlaying,
                isRecording = isRecording,
                recordingElapsedSec = recordingElapsedSec,
                connectedDeviceLabel = connectedDevice?.let { "${it.name} · ${it.transport.name}" },
                onBackToLibrary = onBackToLibrary,
                onOpenRename = { showRenameDialog = true },
                onConfirmLoop = {
                    val r = pendingLoopRange
                    if (r != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        engine.setMeasureLoop(r.first, r.last)
                        snapshot = engine.snapshot()
                    }
                    isSelectingLoop = false
                },
                onCancelLoop = {
                    isSelectingLoop = false
                    pendingLoopRange = null
                },
                onPreviousMeasure = {
                    engine.previousMeasure()
                    snapshot = engine.snapshot()
                },
                onStartLoopSelection = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    pendingLoopRange = activeLoopRange ?: (snapshot.currentMeasure..snapshot.currentMeasure)
                    isSelectingLoop = true
                },
                onClearLoop = {
                    val currentBar = snapshot.currentMeasure
                    engine.setMeasureLoop(null, null)
                    pendingLoopRange = null
                    jumpToMeasure(currentBar)
                },
                onNextMeasure = {
                    engine.nextMeasure()
                    snapshot = engine.snapshot()
                },
                onResetBar = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (activeLoopRange != null) {
                        engine.reset()
                        snapshot = engine.snapshot()
                    } else {
                        jumpToMeasure(snapshot.currentMeasure)
                    }
                },
                onResetAll = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    engine.reset()
                    snapshot = engine.snapshot()
                },
                onTogglePlay = {
                    if (isTempoPlaying) {
                        isTempoPlaying = false
                    } else {
                        tempoMode = true
                        synthAudioEnabled = true
                        isTempoPlaying = true
                    }
                },
                onToggleRecord = {
                    if (isRecording) {
                        val finished = recorder.stop()
                        isRecording = false
                        val defaultName = MidiRecorder.defaultRecordingName(score.title)
                        pendingSave = finished to defaultName
                    } else {
                        recorder.start()
                        isRecording = true
                    }
                },
                onOpenTools = { showToolsSheet = true },
                onOpenGlobalSettings = onOpenGlobalSettings,
                onOpenMidiSheet = onOpenMidiSheet,
            )

            AnimatedVisibility(
                visible = tempoMode,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                ) + fadeIn(),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                ) + fadeOut(),
            ) {
                PracticeTempoBar(
                    isTempoPlaying = isTempoPlaying,
                    synthAudioEnabled = synthAudioEnabled,
                    pianoVoice = pianoVoice,
                    metronomeClickEnabled = metronomeClickEnabled,
                    canSendMidi = canSendMidi,
                    sendToPiano = sendToPiano,
                    beatPulseOn = beatPulseOn,
                    tempoPercent = tempoPercent,
                    initialBpm = score.initialBpm,
                    rhythmSummary = rhythmSummary,
                    durationSummary = durationSummary,
                    durationTrackingEnabled = durationTrackingEnabled,
                    onToggleTempoPlaying = { isTempoPlaying = !isTempoPlaying },
                    onToggleSynthAudio = { synthAudioEnabled = !synthAudioEnabled },
                    onTogglePianoVoice = {
                        showVoicePicker = true
                    },
                    onToggleMetronomeClick = { metronomeClickEnabled = !metronomeClickEnabled },
                    onToggleSendToPiano = { sendToPiano = !sendToPiano },
                    onTempoPercentChange = { tempoPercent = it },
                    onDismiss = {
                        isTempoPlaying = false
                        tempoMode = false
                    },
                )
            }

            // Grand-staff sheet music stage (keep full stationary page even when repeating one bar)
            val displaySteps = remember(engine, handFilter, autoFingeringOverlay, fingeringOverrides) {
                PracticeSessionCoordinator.applyFingeringOverlays(
                    baseSteps = engine.allHandSteps(),
                    autoFingeringOverlay = autoFingeringOverlay,
                    fingeringOverrides = fingeringOverrides,
                )
            }
            val activeTick = engine.steps().getOrNull(snapshot.stepIndex)?.startTick
            val displayIdx = activeTick?.let { tick -> displaySteps.indexOfFirst { it.startTick == tick } }
                ?.takeIf { it >= 0 }
                ?: 0
            SheetMusicView(
                prepared = prepared,
                steps = displaySteps,
                snapshot = snapshot.copy(stepIndex = displayIdx),
                measuresPerSystem = measuresPerSystem,
                darkSheet = darkSheetMusic,
                isSelectingLoop = isSelectingLoop,
                pendingLoopRange = pendingLoopRange,
                activeLoopRange = activeLoopRange,
                onMeasureTapped = { bar ->
                    if (isSelectingLoop) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    handleMeasureTap(bar)
                },
                onNoteLongPressed = { noteEvent -> editingFingeringNote = noteEvent },
                onOpenQuickSettings = {
                    if (!isSelectingLoop) showQuickSettings = true
                },
                twoFingerQuickSettingsEnabled = twoFingerQuickSettingsEnabled,
                longPressQuickSettingsEnabled = longPressQuickSettingsEnabled,
                longPressFingeringEnabled = longPressFingeringEnabled,
                showNoteLabels = showAllNoteLabels,
                noteNamingOptions = noteNamingOptions,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .border(
                        width = if (isSelectingLoop) 2.dp else 1.dp,
                        color = if (isSelectingLoop) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(14.dp),
                    ),
            )

            // Bottom readout + 88-key visualizer (collects live MIDI/pedal in an isolated scope so
            // continuous CC 64 pedal ticks and note holds never recompose SheetMusicView or top bars).
            AnimatedVisibility(
                visible = !simpleMode,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                ) + fadeIn(),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                ) + fadeOut(),
            ) {
                val activeKeySig = remember(score, activeTick) {
                    val t = activeTick ?: 0L
                    score.keySignatures.lastOrNull { it.tick <= t } ?: score.initialKeySignature
                }
                PracticeLiveBottomDock(
                    midiManager = midiManager,
                    snapshot = snapshot,
                    sharpsFlats = activeKeySig.sharpsFlats,
                    isMinor = activeKeySig.isMinor,
                    noteNamingOptions = noteNamingOptions,
                    showAllNoteLabels = showAllNoteLabels,
                    onToggleShowAllNoteLabels = { showAllNoteLabels = !showAllNoteLabels },
                )
            }
            AnimatedVisibility(
                visible = simpleMode && showPedalInSimpleMode,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                SimpleModePedalStrip(midiManager = midiManager)
            }
        }
    }

    if (showQuickSettings) {
        QuickPracticeSettingsDialog(
            handFilter = handFilter,
            tempoMode = tempoMode,
            isTempoPlaying = isTempoPlaying,
            simpleMode = simpleMode,
            darkSheetMusic = darkSheetMusic,
            autoFingering = autoFingering,
            hasActiveLoop = activeLoopRange != null,
            onHandFilterChange = { option ->
                handFilter = option
                engine.setHandFilter(option)
                snapshot = engine.snapshot()
            },
            onToggleTempoMode = {
                tempoMode = !tempoMode
                if (!tempoMode) isTempoPlaying = false
            },
            onTogglePlay = {
                if (isTempoPlaying) {
                    isTempoPlaying = false
                } else {
                    tempoMode = true
                    synthAudioEnabled = true
                    isTempoPlaying = true
                }
            },
            onToggleSimpleMode = {
                val next = !simpleMode
                simpleMode = next
                globalPrefs.saveSimpleMode(next)
            },
            onToggleDarkSheetMusic = onToggleDarkSheetMusic,
            onToggleAutoFingering = { autoFingering = !autoFingering },
            onStartLoopSelection = {
                pendingLoopRange = activeLoopRange ?: (snapshot.currentMeasure..snapshot.currentMeasure)
                isSelectingLoop = true
            },
            onResetToBeginning = {
                engine.reset()
                snapshot = engine.snapshot()
            },
            onOpenFullTools = { showToolsSheet = true },
            onDismiss = { showQuickSettings = false },
        )
    }

    if (showToolsSheet) {
        PracticeToolsSheet(
            handFilter = handFilter,
            tempoMode = tempoMode,
            tempoPercent = tempoPercent,
            simpleMode = simpleMode,
            darkSheetMusic = darkSheetMusic,
            autoFingering = autoFingering,
            onHandFilterChange = { option ->
                handFilter = option
                engine.setHandFilter(option)
                snapshot = engine.snapshot()
            },
            onToggleTempoMode = {
                tempoMode = !tempoMode
                if (!tempoMode) isTempoPlaying = false
            },
            onToggleSimpleMode = {
                val next = !simpleMode
                simpleMode = next
                globalPrefs.saveSimpleMode(next)
            },
            onToggleDarkSheetMusic = onToggleDarkSheetMusic,
            onToggleAutoFingering = { autoFingering = !autoFingering },
            onOpenTracks = { showTracksSheet = true },
            onOpenInsights = { showInsightsSheet = true },
            onOpenTakes = {
                recordingStatus = null
                coroutineScope.launch {
                    recordings = withContext(Dispatchers.IO) { recordingRepository.listRecordings() }
                }
                showRecordingsSheet = true
            },
            onReset = {
                engine.reset()
                snapshot = engine.snapshot()
            },
            onDismiss = { showToolsSheet = false },
        )
    }

    if (showTracksSheet) {
        TrackAssignmentSheet(
            score = score,
            assignments = trackAssignments,
            splitPoint = splitPoint,
            noteNamingOptions = noteNamingOptions,
            onAssign = { trackIdx, hand ->
                trackAssignments = trackAssignments + (trackIdx to hand)
            },
            onSplitPointChange = { newSplit -> splitPoint = newSplit },
            onDismiss = { showTracksSheet = false },
        )
    }

    if (showInsightsSheet) {
        val summary = remember(insightsVersion) { insightsTracker.summary() }
        val crossPiece = remember(insightsVersion) { historyRepository.loadCrossPieceSummary() }
        val coachReport = remember(summary, score, noteNamingOptions) {
            PracticeCoach.analyze(summary, score.initialKeySignature, noteNamingOptions)
        }
        TroubleSpotsSheet(
            summary = summary,
            crossPiece = crossPiece,
            coachReport = coachReport,
            sharpsFlats = score.initialKeySignature.sharpsFlats,
            isMinor = score.initialKeySignature.isMinor,
            noteNamingOptions = noteNamingOptions,
            onApplyPrescription = { rx ->
                handFilter = rx.suggestedHand
                engine.setHandFilter(rx.suggestedHand)
                engine.setMeasureLoop(rx.loopRange.first, rx.loopRange.last)
                tempoPercent = rx.suggestedTempoPercent
                tempoMode = true
                isTempoPlaying = false
                snapshot = engine.snapshot()
                showInsightsSheet = false
            },
            onLoopRange = { range ->
                engine.setMeasureLoop(range.first, range.last)
                snapshot = engine.snapshot()
                showInsightsSheet = false
            },
            onClearStats = {
                insightsTracker.clear()
                insightsVersion++
                coroutineScope.launch(Dispatchers.IO) {
                    historyRepository.saveTracker(scoreId, insightsTracker)
                }
            },
            onDismiss = { showInsightsSheet = false },
        )
    }

    pendingSave?.let { (finished, defaultName) ->
        SaveRecordingDialog(
            defaultName = defaultName,
            noteCount = finished.noteCount,
            durationSec = (finished.durationMs / 1000L).toInt(),
            onSave = { customName ->
                pendingSave = null
                coroutineScope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        recordingRepository.saveRecording(finished, customName, score.title)
                    }
                    recordingStatus = "Saved ${saved.fileName}"
                    recordings = withContext(Dispatchers.IO) { recordingRepository.listRecordings() }
                }
            },
            onDiscard = { pendingSave = null },
        )
    }

    if (showRecordingsSheet) {
        RecordingsSheet(
            recordings = recordings,
            statusMessage = recordingStatus,
            onLoadBytes = { rec -> recordingRepository.loadRecordingBytes(rec.id) },
            canSendToPiano = canSendMidi,
            onSendNoteOn = { pitch, vel -> midiManager.sendNoteOn(pitch, vel) },
            onSendNoteOff = { pitch -> midiManager.sendNoteOff(pitch) },
            onSendAllNotesOff = { midiManager.sendAllNotesOff() },
            initialVoice = pianoVoice,
            noteNamingOptions = noteNamingOptions,
            onVoiceChange = { next ->
                pianoVoice = next
                globalPrefs.savePianoVoice(next.name)
            },
            onRename = { rec, newName ->
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) { recordingRepository.renameRecording(rec.id, newName) }
                    recordings = withContext(Dispatchers.IO) { recordingRepository.listRecordings() }
                    recordingStatus = if (res.isSuccess) {
                        "Renamed to ${res.getOrNull()?.fileName}"
                    } else {
                        "Rename failed: ${res.exceptionOrNull()?.message}"
                    }
                }
            },
            onExport = { rec, destUri ->
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) { recordingRepository.exportToUri(rec.id, destUri) }
                    recordingStatus = if (res.isSuccess) "Exported ${rec.fileName}" else "Export failed"
                }
            },
            onDelete = { rec ->
                coroutineScope.launch {
                    withContext(Dispatchers.IO) { recordingRepository.deleteRecording(rec.id) }
                    recordings = withContext(Dispatchers.IO) { recordingRepository.listRecordings() }
                    recordingStatus = "Deleted ${rec.fileName}"
                }
            },
            onDismiss = { showRecordingsSheet = false },
        )
    }

    editingFingeringNote?.let { note ->
        val overrideKey = "${note.trackIndex}:${note.startTick}:${note.pitch}"
        val currentOverride = fingeringOverrides[overrideKey] ?: note.fingering
        val noteKeySig = score.keySignatures.lastOrNull { it.tick <= note.startTick } ?: score.initialKeySignature
        EditFingeringDialog(
            note = note,
            currentFingering = currentOverride,
            sharpsFlats = noteKeySig.sharpsFlats,
            isMinor = noteKeySig.isMinor,
            noteNamingOptions = noteNamingOptions,
            onSelectFingering = { f ->
                val updated = fingeringOverrides + (overrideKey to f)
                fingeringOverrides = updated
                globalPrefs.saveFingeringOverrides(scoreId, updated)
                editingFingeringNote = null
            },
            onClearFingering = {
                val updated = fingeringOverrides - overrideKey
                fingeringOverrides = updated
                globalPrefs.saveFingeringOverrides(scoreId, updated)
                editingFingeringNote = null
            },
            onDismiss = { editingFingeringNote = null },
        )
    }

    if (showVoicePicker) {
        VoicePickerSheet(
            currentVoice = pianoVoice,
            reverbEnabled = reverbEnabled,
            onSelectVoice = { next ->
                pianoVoice = next
                globalPrefs.savePianoVoice(next.name)
            },
            onToggleReverb = { enabled ->
                reverbEnabled = enabled
                globalPrefs.saveReverbEnabled(enabled)
            },
            onAuditionVoice = { next ->
                synth.voice = next
                synth.reverbEnabled = reverbEnabled
                synth.playAuditionChord()
            },
            onDismiss = { showVoicePicker = false },
        )
    }

    if (showRenameDialog) {
        RenameScoreDialog(
            scoreId = scoreId,
            currentTitle = score.title,
            onSave = { trimmed ->
                onRenameScore(trimmed)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false },
        )
    }
}

@Composable
private fun PracticeLiveBottomDock(
    midiManager: MidiConnectionManager,
    snapshot: dev.daz.pianotrainer.score.PracticeSnapshot,
    sharpsFlats: Int = 0,
    isMinor: Boolean = false,
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
    showAllNoteLabels: Boolean = false,
    onToggleShowAllNoteLabels: (() -> Unit)? = null,
) {
    val activeNotes by midiManager.activeNotes.collectAsState()
    val sustainPedal by midiManager.sustainPedal.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PracticeBottomReadout(
            snapshot = snapshot,
            activePitches = activeNotes.keys,
            sustainPedal = sustainPedal,
            sharpsFlats = sharpsFlats,
            isMinor = isMinor,
            noteNamingOptions = noteNamingOptions,
            showAllNoteLabels = showAllNoteLabels,
            onToggleShowAllNoteLabels = onToggleShowAllNoteLabels,
        )

        PianoKeyboardView(
            activeNotes = activeNotes,
            expectedNotes = snapshot.expectedPitches,
            wrongNotes = snapshot.wrongPitches,
            noteNamingOptions = noteNamingOptions,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
    }
}

@Composable
private fun SimpleModePedalStrip(
    midiManager: MidiConnectionManager,
) {
    val sustainPedal by midiManager.sustainPedal.collectAsState()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SustainPedalIndicator(sustainPedal = sustainPedal)
    }
}
