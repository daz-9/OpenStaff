package dev.daz.pianotrainer.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.audio.PianoVoice
import dev.daz.pianotrainer.midi.MidiConstants
import dev.daz.pianotrainer.score.ChordDetector
import dev.daz.pianotrainer.score.DurationSummary
import dev.daz.pianotrainer.score.NoteEvent
import dev.daz.pianotrainer.score.PracticeHandFilter
import dev.daz.pianotrainer.score.PracticeSnapshot
import dev.daz.pianotrainer.score.RhythmSummary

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
    onTogglePlay: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenGlobalSettings: () -> Unit,
    onOpenMidiSheet: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            TextButton(onClick = onBackToLibrary) {
                Text("← Scores", color = MaterialTheme.colorScheme.primary)
            }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenRename)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "$scoreTitle ✎",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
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
                    color = if (snapshot.isComplete) Color(0xFF7CD49B) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSelectingLoop) {
                val rangeLabel = pendingLoopRange?.let { r ->
                    if (r.first == r.last) "Bar ${r.first}" else "Bars ${r.first}–${r.last}"
                } ?: "Tap bars"
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFF0C35E),
                )
                Button(
                    onClick = onConfirmLoop,
                    enabled = pendingLoopRange != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF5BD187),
                        contentColor = Color(0xFF0A1A12),
                    ),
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
                        Text("◀", color = MaterialTheme.colorScheme.onSurface)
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
                            Text("×", color = Color(0xFFE09F9F))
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
                        Text("▶", color = MaterialTheme.colorScheme.onSurface)
                    }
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
                    label = {
                        Text(
                            if (isTempoPlaying) "■ Stop" else "Play",
                            color = if (isTempoPlaying) MaterialTheme.colorScheme.error else Color(0xFF5BD187),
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
                    label = {
                        Text(
                            if (isRecording) "● ${formatDuration(recordingElapsedSec)}" else "● Rec",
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
                SettingsGearButton(onClick = onOpenGlobalSettings)
                MidiStatusPill(
                    connectedName = connectedDeviceLabel,
                    onClick = onOpenMidiSheet,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                Text("${pianoVoice.displayName} ▾")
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
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (beatPulseOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Text(
            text = "Speed: $tempoPercent% (${(initialBpm * tempoPercent / 100.0).toInt()} BPM)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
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
        Slider(
            state = tempoSliderState,
            onValueChange = {
                tempoSliderState.value = it
                onTempoPercentChange(((it.toInt() / 5) * 5).coerceIn(25, 120))
            },
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
            Text(
                text = "✕",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun PracticeBottomReadout(
    snapshot: PracticeSnapshot,
    activePitches: Set<Int> = emptySet(),
    sustainPedal: Int,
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
            "Expected: " + snapshot.expectedPitches.sorted().joinToString(" ") { MidiConstants.noteName(it) }
        }
        val wrongText = if (snapshot.wrongPitches.isEmpty()) {
            ""
        } else {
            "   ·   Wrong: " + snapshot.wrongPitches.sorted().joinToString(" ") { MidiConstants.noteName(it) }
        }
        val heldLabel = if (activePitches.size >= 2) ChordDetector.detect(activePitches) else null
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = expectedText,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF8CC0FF),
            )
            if (wrongText.isNotEmpty()) {
                Text(
                    text = wrongText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFE86C6C),
                )
            }
            if (heldLabel != null) {
                Text(
                    text = "   ·   Held: $heldLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF9BE7B7),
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
    onSelectFingering: (Int) -> Unit,
    onClearFingering: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text("Edit Fingering · ${MidiConstants.noteName(note.pitch)}") },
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
                Text("Clear", color = Color(0xFFE08C8C))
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
        containerColor = Color(0xFF1A1F28),
        titleContentColor = Color(0xFFF3F5F8),
        textContentColor = Color(0xFFD6DAE2),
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
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF5BA4FC),
                    contentColor = Color(0xFF07111C),
                ),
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(
                text = "Quick Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Hands",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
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
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Pacing & Display",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = tempoMode,
                            onClick = onToggleTempoMode,
                            label = { Text("Tempo") },
                        )
                        FilterChip(
                            selected = isTempoPlaying,
                            onClick = onTogglePlay,
                            label = { Text(if (isTempoPlaying) "■ Stop" else "▶ Play") },
                        )
                        FilterChip(
                            selected = simpleMode,
                            onClick = onToggleSimpleMode,
                            label = { Text("Simple") },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = darkSheetMusic,
                            onClick = onToggleDarkSheetMusic,
                            label = { Text("Dark Sheet") },
                        )
                        FilterChip(
                            selected = autoFingering,
                            onClick = onToggleAutoFingering,
                            label = { Text("Auto-Fingering") },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onStartLoopSelection()
                        },
                    ) {
                        Text(if (hasActiveLoop) "Edit Loop" else "Repeat Bars")
                    }
                    OutlinedButton(
                        onClick = {
                            onResetToBeginning()
                            onDismiss()
                        },
                    ) {
                        Text("Reset")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onOpenFullTools()
                },
            ) {
                Text("All Tools…")
            }
        },
    )
}
