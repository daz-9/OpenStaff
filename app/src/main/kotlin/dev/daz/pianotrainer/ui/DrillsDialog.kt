package dev.daz.pianotrainer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.score.DrillConfig
import dev.daz.pianotrainer.score.DrillGenerator
import dev.daz.pianotrainer.score.DrillHands
import dev.daz.pianotrainer.score.DrillMode
import dev.daz.pianotrainer.score.DrillPattern
import dev.daz.pianotrainer.score.NoteNamingOptions
import dev.daz.pianotrainer.score.NoteNamingScheme
import dev.daz.pianotrainer.score.Score
import dev.daz.pianotrainer.score.SightReadingConfig
import dev.daz.pianotrainer.score.SightReadingGenerator
import dev.daz.pianotrainer.score.SightReadingLevel

private enum class DrillDialogTab(val label: String) {
    SCALES("Scales & Chords"),
    SIGHT_READING("Sight Reading"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DrillsDialog(
    noteNamingOptions: NoteNamingOptions = NoteNamingOptions(),
    onStartDrill: (Score) -> Unit,
    onDismiss: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(DrillDialogTab.SCALES) }
    var rootPc by remember { mutableStateOf(0) }
    var mode by remember { mutableStateOf(DrillMode.MAJOR) }
    var pattern by remember { mutableStateOf(DrillPattern.SCALE) }
    var octaves by remember { mutableStateOf(1) }
    var hands by remember { mutableStateOf(DrillHands.BOTH) }
    var sightLevel by remember { mutableStateOf(SightReadingLevel.LEVEL_1) }
    var sightBars by remember { mutableStateOf(8) }
    var sightHands by remember { mutableStateOf(DrillHands.RIGHT) }
    var sightKeySf by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(
                text = if (activeTab == DrillDialogTab.SCALES) "Scales, Arpeggios & Chords" else "Sight Reading & Solfège",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val tabs = DrillDialogTab.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }

                if (activeTab == DrillDialogTab.SIGHT_READING) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Level", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SightReadingLevel.entries.forEach { lvl ->
                                FilterChip(
                                    selected = sightLevel == lvl,
                                    onClick = {
                                        sightLevel = lvl
                                        if (sightKeySf != null && kotlin.math.abs(sightKeySf!!) > lvl.maxSharpsFlats) {
                                            sightKeySf = null
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(lvl.shortLabel) },
                                )
                            }
                        }
                        Text(
                            text = sightLevel.subtitleFor(noteNamingOptions),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (sightLevel.maxSharpsFlats > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Key", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            val keyChoices = listOf(
                                0 to 0,   // C
                                1 to 7,   // G
                                -1 to 5,  // F
                                2 to 2,   // D
                                -2 to 10, // Bb
                                3 to 9,   // A
                                -3 to 3,  // Eb
                                4 to 4,   // E
                                -4 to 8,  // Ab
                            ).filter { (sf, _) -> kotlin.math.abs(sf) <= sightLevel.maxSharpsFlats }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = sightKeySf == null,
                                    onClick = { sightKeySf = null },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text("Random") },
                                )
                                keyChoices.forEach { (sf, pc) ->
                                    val label = if (noteNamingOptions.scheme == NoteNamingScheme.FIXED_DO) {
                                        dev.daz.pianotrainer.score.NotationMapper
                                            .formatNoteName(60 + pc, sf, false, noteNamingOptions)
                                            .trimEnd { it.isDigit() || it == '-' }
                                    } else {
                                        when (sf) {
                                            -4 -> "Ab"
                                            -3 -> "Eb"
                                            -2 -> "Bb"
                                            -1 -> "F"
                                            0 -> "C"
                                            1 -> "G"
                                            2 -> "D"
                                            3 -> "A"
                                            4 -> "E"
                                            else -> "C"
                                        }
                                    }
                                    FilterChip(
                                        selected = sightKeySf == sf,
                                        onClick = { sightKeySf = sf },
                                        shape = RoundedCornerShape(14.dp),
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Bars", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(4, 8, 16).forEach { b ->
                                    FilterChip(
                                        selected = sightBars == b,
                                        onClick = { sightBars = b },
                                        shape = RoundedCornerShape(14.dp),
                                        label = { Text("$b") },
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Hands", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DrillHands.entries.forEach { h ->
                                    FilterChip(
                                        selected = sightHands == h,
                                        onClick = { sightHands = h },
                                        shape = RoundedCornerShape(14.dp),
                                        label = { Text(h.label) },
                                    )
                                }
                            }
                        }
                    }

                    val namingLabel = when (noteNamingOptions.scheme) {
                        NoteNamingScheme.ANGLO -> "Letter (C / D / E)"
                        NoteNamingScheme.FIXED_DO -> "Fixed Do (Do = C)"
                        NoteNamingScheme.MOVABLE_DO -> "Movable Do (${noteNamingOptions.minorMode.label}, ${noteNamingOptions.accidentalStyle.label})"
                    }
                    Text(
                        text = "Note naming: $namingLabel (change in Global Settings)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Root", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DrillGenerator.ROOT_NAMES.forEachIndexed { idx, name ->
                            val chipLabel = if (noteNamingOptions.scheme == dev.daz.pianotrainer.score.NoteNamingScheme.FIXED_DO) {
                                dev.daz.pianotrainer.score.NotationMapper
                                    .formatNoteName(60 + idx, if (idx in setOf(1, 3, 8, 10)) -1 else 0, false, noteNamingOptions)
                                    .trimEnd { it.isDigit() || it == '-' }
                            } else {
                                name
                            }
                            FilterChip(
                                selected = rootPc == idx,
                                onClick = { rootPc = idx },
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(chipLabel) },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DrillMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(m.label) },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Pattern", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DrillPattern.entries.forEach { p ->
                            FilterChip(
                                selected = pattern == p,
                                onClick = { pattern = p },
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(p.label) },
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (pattern != DrillPattern.TRIADS) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Octaves", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 2).forEach { o ->
                                    FilterChip(
                                        selected = octaves == o,
                                        onClick = { octaves = o },
                                        shape = RoundedCornerShape(14.dp),
                                        label = { Text("$o") },
                                    )
                                }
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Hands", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DrillHands.entries.forEach { h ->
                                FilterChip(
                                    selected = hands == h,
                                    onClick = { hands = h },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(h.label) },
                                )
                            }
                        }
                    }
                }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val generatedScore = if (activeTab == DrillDialogTab.SIGHT_READING) {
                        SightReadingGenerator.build(
                            config = SightReadingConfig(
                                level = sightLevel,
                                hands = sightHands,
                                bars = sightBars,
                                keySharpsFlats = sightKeySf,
                            ),
                            noteNamingOptions = noteNamingOptions,
                        )
                    } else {
                        DrillGenerator.build(
                            config = DrillConfig(
                                rootPitchClass = rootPc,
                                mode = mode,
                                pattern = pattern,
                                octaves = octaves,
                                hands = hands,
                            ),
                            noteNamingOptions = noteNamingOptions,
                        )
                    }
                    onStartDrill(generatedScore)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(if (activeTab == DrillDialogTab.SIGHT_READING) "Generate" else "Start Drill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
