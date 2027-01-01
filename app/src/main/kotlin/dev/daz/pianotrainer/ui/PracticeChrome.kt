package dev.daz.pianotrainer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.audio.PianoVoice
import dev.daz.pianotrainer.midi.MidiConstants
import dev.daz.pianotrainer.score.ChordDetector
import dev.daz.pianotrainer.score.DurationSummary
import dev.daz.pianotrainer.score.NotationMapper
import dev.daz.pianotrainer.score.NoteEvent
import dev.daz.pianotrainer.score.PracticeHandFilter
import dev.daz.pianotrainer.score.PracticeSnapshot
import dev.daz.pianotrainer.score.RhythmSummary

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun PracticeTopBar(
    scoreTitle: String,
    handFilter: PracticeHandFilter,
    snapshot: PracticeSnapshot,
    isSelectingLoop: Boolean,
    pendingLoopRange: IntRange?,
    activeLoopRange: IntRange?,
    isTempoPlaying: Boolean,
    isRecording: Boolean,
    recordingElapsedSec: Int,
    connectedDeviceLabel: String?,
    onBackToLibrary: () -> Unit,
    onOpenRename: () -> Unit,
    onConfirmLoop: () -> Unit,
    onCancelLoop: () -> Unit,
    onPreviousMeasure: () -> Unit,
    onStartLoopSelection: () -> Unit,
    onClearLoop: () -> Unit,
    onNextMeasure: () -> Unit,
    onResetBar: () -> Unit,
    onResetAll: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenGlobalSettings: () -> Unit,
    onOpenMidiSheet: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 900.dp

        val titleBlock: @Composable (Modifier) -> Unit = { mod ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = mod,
            ) {
                TextButton(onClick = onBackToLibrary) {
                    Icon(
                        imageVector = AppIcons.ArrowBack,
                        contentDescription = "Back to Scores",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scores", color = MaterialTheme.colorScheme.primary)
                }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onOpenRename)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = scoreTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = AppIcons.Edit,
                            contentDescription = "Rename score",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val handSuffix = when (handFilter) {
                        PracticeHandFilter.BOTH -> ""
                        PracticeHandFilter.RIGHT -> " · Right"
                        PracticeHandFilter.LEFT -> " · Left"
                    }
                    val progressText = if (snapshot.isComplete) {
                        "Finished"
                    } else {
                        "Bar ${snapshot.currentMeasure} · ${snapshot.stepIndex + 1}/${snapshot.totalSteps}$handSuffix"
                    }
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (snapshot.isComplete) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val transportControls: @Composable () -> Unit = {
            if (isSelectingLoop) {
                val rangeLabel = pendingLoopRange?.let { r ->
                    if (r.first == r.last) "Bar ${r.first}" else "Bars ${r.first}–${r.last}"
                } ?: "Tap bars"
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Button(
                    onClick = onConfirmLoop,
                    enabled = pendingLoopRange != null,
                ) {
                    Text("Confirm")
                }
                OutlinedButton(onClick = onCancelLoop) {
                    Text("Cancel")
                }
            } else {
                // Connected segmented pill: [ ◀ | Repeat | ▶ ]
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onPreviousMeasure,
                        shape = RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50),
                    ) {
                        Icon(
                            imageVector = AppIcons.ChevronLeft,
                            contentDescription = "Previous bar",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    TextButton(
                        onClick = onStartLoopSelection,
                        shape = RoundedCornerShape(0.dp),
                    ) {
                        Text(
                            text = activeLoopRange?.let { r ->
                                if (r.first == r.last) "Loop ${r.first}" else "Loop ${r.first}–${r.last}"
                            } ?: "Repeat",
                            color = if (activeLoopRange != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (activeLoopRange != null) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                    if (activeLoopRange != null) {
                        TextButton(onClick = onClearLoop) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Clear loop",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    TextButton(
                        onClick = onNextMeasure,
                        shape = RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50),
                    ) {
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = "Next bar",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                // Reset button: tap = start of current bar (or repeat start if looping), double-tap = start of piece (or repeat start).
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics {
                            contentDescription = if (activeLoopRange != null) {
                                "Reset to start of loop"
                            } else {
                                "Reset to start of bar. Double tap to reset to beginning of piece."
                            }
                            role = Role.Button
                        }
                        .combinedClickable(
                            onClick = onResetBar,
                            onDoubleClick = onResetAll,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                val playCorner by animateDpAsState(
                    targetValue = if (isTempoPlaying) 12.dp else 24.dp,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "playCorner",
                )
                FilterChip(
                    selected = isTempoPlaying,
                    onClick = onTogglePlay,
                    shape = RoundedCornerShape(playCorner),
                    leadingIcon = {
                        Icon(
                            imageVector = if (isTempoPlaying) AppIcons.Stop else AppIcons.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (isTempoPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    },
                    label = {
                        Text(
                            if (isTempoPlaying) "Stop" else "Play",
                            color = if (isTempoPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    },
                )
                val recCorner by animateDpAsState(
                    targetValue = if (isRecording) 12.dp else 24.dp,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "recCorner",
                )
                FilterChip(
                    selected = isRecording,
                    onClick = onToggleRecord,
                    shape = RoundedCornerShape(recCorner),
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.RecordDot,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    label = {
                        Text(
                            if (isRecording) formatDuration(recordingElapsedSec) else "Rec",
                            color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
                OutlinedButton(
                    onClick = onOpenTools,
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Tools")
                }
            }
        }

        if (isCompact) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    titleBlock(Modifier.weight(1f))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsGearButton(onClick = onOpenGlobalSettings)
                        MidiStatusPill(
                            connectedName = connectedDeviceLabel,
                            onClick = onOpenMidiSheet,
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    transportControls()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                titleBlock(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    transportControls()
                    SettingsGearButton(onClick = onOpenGlobalSettings)
                    MidiStatusPill(
                        connectedName = connectedDeviceLabel,
                        onClick = onOpenMidiSheet,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PracticeTempoBar(
    isTempoPlaying: Boolean,
    synthAudioEnabled: Boolean,
    pianoVoice: PianoVoice,
    metronomeClickEnabled: Boolean,
    canSendMidi: Boolean,
    sendToPiano: Boolean,
    beatPulseOn: Boolean,
    tempoPercent: Int,
    initialBpm: Double,
    rhythmSummary: RhythmSummary,
    durationSummary: DurationSummary = DurationSummary(),
    durationTrackingEnabled: Boolean = false,
    onToggleTempoPlaying: () -> Unit,
    onToggleSynthAudio: () -> Unit,
    onTogglePianoVoice: () -> Unit,
    onToggleMetronomeClick: () -> Unit,
    onToggleSendToPiano: () -> Unit,
    onTempoPercentChange: (Int) -> Unit,
    onDismiss: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val tempoSliderState = remember {
        SliderState(
            value = tempoPercent.toFloat(),
            trackRange = 25f..120f,
        )
    }
    LaunchedEffect(tempoPercent) {
        val target = tempoPercent.toFloat()
        if (tempoSliderState.value != target) {
            tempoSliderState.value = target
        }
    }
    val onTempoSliderChange: (Float) -> Unit = { raw ->
        val snapped = if (raw in 96f..104f) {
            100
        } else {
            (kotlin.math.round(raw / 5f).toInt() * 5).coerceIn(25, 120)
        }
        tempoSliderState.value = if (snapped == 100) 100f else raw
        if (snapped != tempoPercent) {
            if (snapped == 100) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onTempoPercentChange(snapped)
        }
    }

    val tempoButtons: @Composable () -> Unit = {
        Button(
            onClick = onToggleTempoPlaying,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(if (isTempoPlaying) "Pause" else "Play")
        }
        FilterChip(
            selected = synthAudioEnabled,
            onClick = onToggleSynthAudio,
            label = { Text(if (synthAudioEnabled) "Sound On" else "Sound Off") },
        )
        if (synthAudioEnabled && !(sendToPiano && canSendMidi)) {
            OutlinedButton(
                onClick = onTogglePianoVoice,
                shape = RoundedCornerShape(50),
            ) {
                Text(pianoVoice.displayName)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = AppIcons.ArrowDropDown,
                    contentDescription = "Choose instrument voice",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        FilterChip(
            selected = metronomeClickEnabled,
            onClick = onToggleMetronomeClick,
            label = { Text("Click") },
        )
        if (synthAudioEnabled && canSendMidi) {
            FilterChip(
                selected = sendToPiano,
                onClick = onToggleSendToPiano,
                label = { Text(if (sendToPiano) "Out: FP-10" else "Out: Tablet") },
            )
        }
    }

    val tempoReadouts: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (beatPulseOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (tempoPercent == 100) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable {
                    if (tempoPercent != 100) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTempoPercentChange(100)
                    }
                }
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = "$tempoPercent% · ${(initialBpm * tempoPercent / 100.0).toInt()} BPM",
                style = MaterialTheme.typography.labelLarge,
                color = if (tempoPercent == 100) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (rhythmSummary.sampleCount > 0) {
            Text(
                text = rhythmSummary.formatCompact(),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (durationTrackingEnabled && durationSummary.sampleCount > 0) {
            Text(
                text = durationSummary.formatCompact(),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        if (maxWidth < 900.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tempoButtons()
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Hide tempo bar",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    tempoReadouts()
                    Slider(
                        state = tempoSliderState,
                        onValueChange = onTempoSliderChange,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                tempoButtons()
                tempoReadouts()
                Slider(
                    state = tempoSliderState,
                    onValueChange = onTempoSliderChange,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Hide tempo bar",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PracticeBottomReadout(
    snapshot: PracticeSnapshot,
    activePitches: Set<Int> = emptySet(),
    sustainPedal: Int,
    sharpsFlats: Int = 0,
    isMinor: Boolean = false,
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
    showAllNoteLabels: Boolean = false,
    onToggleShowAllNoteLabels: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val expectedText = if (snapshot.expectedPitches.isEmpty()) {
            "Complete"
        } else {
            "Expected: " + snapshot.expectedPitches.sorted().joinToString(" ") {
                NotationMapper.formatNoteName(it, sharpsFlats, isMinor, noteNamingOptions)
            }
        }
        val wrongText = if (snapshot.wrongPitches.isEmpty()) {
            ""
        } else {
            "   ·   Wrong: " + snapshot.wrongPitches.sorted().joinToString(" ") {
                NotationMapper.formatNoteName(it, sharpsFlats, isMinor, noteNamingOptions)
            }
        }
        val heldLabel = if (activePitches.size >= 2) {
            ChordDetector.detect(activePitches, sharpsFlats, isMinor, noteNamingOptions)
        } else {
            null
        }
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = expectedText,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
            if (onToggleShowAllNoteLabels != null) {
                Text(
                    text = if (showAllNoteLabels) "Hide answers" else "Show answers",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (showAllNoteLabels) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleShowAllNoteLabels)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            if (wrongText.isNotEmpty()) {
                Text(
                    text = wrongText.trimStart(' ', '·'),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (heldLabel != null) {
                Text(
                    text = "Held: $heldLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))
        SustainPedalIndicator(sustainPedal = sustainPedal)
    }
}

@Composable
internal fun SustainPedalIndicator(
    sustainPedal: Int,
    modifier: Modifier = Modifier,
) {
    val pedalActive = sustainPedal >= 32
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (pedalActive) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                .padding(horizontal = 10.dp, vertical = 2.dp),
        ) {
            Text(
                text = "Ped.",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (pedalActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { sustainPedal / 127f },
            modifier = Modifier
                .width(96.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
internal fun EditFingeringDialog(
    note: NoteEvent,
    currentFingering: Int?,
    sharpsFlats: Int = 0,
    isMinor: Boolean = false,
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
    onSelectFingering: (Int) -> Unit,
    onClearFingering: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                "Edit Fingering · ${NotationMapper.formatNoteName(note.pitch, sharpsFlats, isMinor, noteNamingOptions)}",
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Tip: Long-press any note on the sheet to set or clear its finger number.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (f in 1..5) {
                        FilterChip(
                            selected = currentFingering == f,
                            onClick = { onSelectFingering(f) },
                            label = { Text(f.toString(), fontWeight = FontWeight.Bold) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClearFingering) {
                Text("Clear", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
internal fun RenameScoreDialog(
    scoreId: String,
    currentTitle: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editedTitle by remember(scoreId, currentTitle) { mutableStateOf(currentTitle) }
    val trimmed = editedTitle.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Score") },
        text = {
            OutlinedTextField(
                value = editedTitle,
                onValueChange = { editedTitle = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(trimmed) },
                enabled = trimmed.isNotEmpty() && trimmed != currentTitle,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
internal fun QuickPracticeSettingsDialog(
    handFilter: PracticeHandFilter,
    tempoMode: Boolean,
    isTempoPlaying: Boolean,
    simpleMode: Boolean,
    darkSheetMusic: Boolean,
    autoFingering: Boolean,
    hasActiveLoop: Boolean,
    onHandFilterChange: (PracticeHandFilter) -> Unit,
    onToggleTempoMode: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleSimpleMode: () -> Unit,
    onToggleDarkSheetMusic: () -> Unit,
    onToggleAutoFingering: () -> Unit,
    onStartLoopSelection: () -> Unit,
    onResetToBeginning: () -> Unit,
    onOpenFullTools: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val popProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        popProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = popProgress.value }
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .padding(20.dp)
                .widthIn(min = 320.dp, max = 400.dp)
                .graphicsLayer {
                    val s = 0.94f + 0.06f * popProgress.value
                    scaleX = s
                    scaleY = s
                    alpha = popProgress.value
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Quick Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenFullTools()
                        },
                    ) {
                        Text("All Tools…")
                    }
                }

                val hands = PracticeHandFilter.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    hands.forEachIndexed { idx, option ->
                        val label = when (option) {
                            PracticeHandFilter.BOTH -> "Both"
                            PracticeHandFilter.RIGHT -> "Right"
                            PracticeHandFilter.LEFT -> "Left"
                        }
                        SegmentedButton(
                            selected = handFilter == option,
                            onClick = { onHandFilterChange(option) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = hands.size),
                            label = { Text(label) },
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickToggleChip(
                            label = "Tempo",
                            selected = tempoMode,
                            onClick = onToggleTempoMode,
                            modifier = Modifier.weight(1f),
                        )
                        QuickToggleChip(
                            label = if (isTempoPlaying) "Stop" else "Play",
                            selected = isTempoPlaying,
                            onClick = onTogglePlay,
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isTempoPlaying) AppIcons.Stop else AppIcons.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickToggleChip(
                            label = "Simple",
                            selected = simpleMode,
                            onClick = onToggleSimpleMode,
                            modifier = Modifier.weight(1f),
                        )
                        QuickToggleChip(
                            label = "Dark Sheet",
                            selected = darkSheetMusic,
                            onClick = onToggleDarkSheetMusic,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickToggleChip(
                            label = "Auto-Finger",
                            selected = autoFingering,
                            onClick = onToggleAutoFingering,
                            modifier = Modifier.weight(1f),
                        )
                        QuickToggleChip(
                            label = if (hasActiveLoop) "Edit Loop" else "Repeat Bars",
                            selected = hasActiveLoop,
                            onClick = {
                                onDismiss()
                                onStartLoopSelection()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            onResetToBeginning()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Reset")
                    }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val corner by animateDpAsState(
        targetValue = if (selected) 12.dp else 20.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "quickToggleCorner",
    )
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        leadingIcon = leadingIcon,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
    )
}
