package dev.daz.pianotrainer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.score.PracticeHandFilter

/**
 * Houses secondary practice controls so the main sheet-music screen stays calm and uncluttered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeToolsSheet(
    handFilter: PracticeHandFilter,
    tempoMode: Boolean,
    tempoPercent: Int,
    simpleMode: Boolean,
    darkSheetMusic: Boolean,
    autoFingering: Boolean,
    onHandFilterChange: (PracticeHandFilter) -> Unit,
    onToggleTempoMode: () -> Unit,
    onToggleSimpleMode: () -> Unit,
    onToggleDarkSheetMusic: () -> Unit,
    onToggleAutoFingering: () -> Unit,
    onOpenTracks: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenTakes: () -> Unit,
    onReset: () -> Unit,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Practice Controls",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Hands (M3 SingleChoiceSegmentedButtonRow)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Hands",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                val hands = PracticeHandFilter.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    hands.forEachIndexed { idx, option ->
                        val label = when (option) {
                            PracticeHandFilter.BOTH -> "Both Hands"
                            PracticeHandFilter.RIGHT -> "Right Only"
                            PracticeHandFilter.LEFT -> "Left Only"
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

            // Pacing Mode (M3 SingleChoiceSegmentedButtonRow)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pacing Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !tempoMode,
                        onClick = { if (tempoMode) onToggleTempoMode() },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("Wait for Note") },
                    )
                    SegmentedButton(
                        selected = tempoMode,
                        onClick = { if (!tempoMode) onToggleTempoMode() },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("Tempo Guide ($tempoPercent%)") },
                    )
                }
            }

            // Display Layout (M3 SingleChoiceSegmentedButtonRow) + Binary Switches
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Display",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !simpleMode,
                        onClick = { if (simpleMode) onToggleSimpleMode() },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("Full (with Piano)") },
                    )
                    SegmentedButton(
                        selected = simpleMode,
                        onClick = { if (!simpleMode) onToggleSimpleMode() },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("Simple (Sheet Only)") },
                    )
                }
                SettingSwitchRow(
                    title = "Dark Sheet Paper",
                    subtitle = "Low-glare dark notation page for dim rooms",
                    checked = darkSheetMusic,
                    onCheckedChange = { if (it != darkSheetMusic) onToggleDarkSheetMusic() },
                )
                SettingSwitchRow(
                    title = "Auto-Fingering (.mid)",
                    subtitle = "Show computed finger numbers on MIDI scores",
                    checked = autoFingering,
                    onCheckedChange = { if (it != autoFingering) onToggleAutoFingering() },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Quick navigation into dedicated submenus
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolRow(
                    title = "Tracks & Hand Split",
                    subtitle = "Assign score tracks to Right, Left, Both, or Mute",
                    onClick = {
                        onDismiss()
                        onOpenTracks()
                    },
                )
                ToolRow(
                    title = "Insights & Practice Coach",
                    subtitle = "Trouble spots, diagnoses, and 1-tap suggested drills",
                    onClick = {
                        onDismiss()
                        onOpenInsights()
                    },
                )
                ToolRow(
                    title = "MIDI Recordings (Takes)",
                    subtitle = "Browse, export, or delete saved .mid takes",
                    onClick = {
                        onDismiss()
                        onOpenTakes()
                    },
                )
                ToolRow(
                    title = "Reset to Beginning",
                    subtitle = "Jump back to bar 1 and clear held-key state",
                    onClick = {
                        onReset()
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "›",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
