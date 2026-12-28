package dev.daz.pianotrainer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.midi.MidiConstants
import dev.daz.pianotrainer.score.HandAssignment
import dev.daz.pianotrainer.score.Score

/**
 * Lets the user assign each track in a multi-track MuseScore .mid / MusicXML file
 * to Right Hand, Left Hand, Both (split at splitPoint), or Mute.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackAssignmentSheet(
    score: Score,
    assignments: Map<Int, HandAssignment>,
    splitPoint: Int,
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
    onAssign: (trackIndex: Int, hand: HandAssignment) -> Unit,
    onSplitPointChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    LaunchedEffect(Unit) { sheetState.expand() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text(
                    text = "Track & Hand Assignment",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Map each score track to Right, Left, Both (split), or Mute.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(score.parts, key = { it.trackIndex }) { part ->
                    val current = assignments[part.trackIndex] ?: part.defaultHand
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = part.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${part.noteCount} notes" + if (part.isPercussion) " · Drums" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val hands = HandAssignment.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            hands.forEachIndexed { idx, hand ->
                                val label = when (hand) {
                                    HandAssignment.RIGHT -> "Right"
                                    HandAssignment.LEFT -> "Left"
                                    HandAssignment.BOTH -> "Both"
                                    HandAssignment.MUTE -> "Mute"
                                }
                                SegmentedButton(
                                    selected = current == hand,
                                    onClick = { onAssign(part.trackIndex, hand) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = hands.size),
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Split point control for SMF Type 0 / "Both" tracks
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Hand Split Point (for \"Both\" tracks)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val splitOpts = if (noteNamingOptions.scheme == dev.daz.pianotrainer.score.NoteNamingScheme.MOVABLE_DO) {
                        noteNamingOptions.copy(scheme = dev.daz.pianotrainer.score.NoteNamingScheme.FIXED_DO)
                    } else {
                        noteNamingOptions
                    }
                    Text(
                        text = dev.daz.pianotrainer.score.NotationMapper.formatNoteName(splitPoint, 0, false, splitOpts),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val splitSliderState = remember {
                    SliderState(
                        value = splitPoint.toFloat(),
                        steps = 23,
                        trackRange = 48f..72f, // C3..C5
                    )
                }
                LaunchedEffect(splitPoint) {
                    val target = splitPoint.toFloat()
                    if (splitSliderState.value != target) {
                        splitSliderState.value = target
                    }
                }
                Slider(
                    state = splitSliderState,
                    onValueChange = {
                        splitSliderState.value = it
                        onSplitPointChange(it.toInt())
                    },
                )
            }
        }
    }
}
