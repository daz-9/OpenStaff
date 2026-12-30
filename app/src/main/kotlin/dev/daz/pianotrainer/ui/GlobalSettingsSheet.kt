package dev.daz.pianotrainer.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.score.MovableDoMinorMode
import dev.daz.pianotrainer.score.NoteNamingOptions
import dev.daz.pianotrainer.score.NoteNamingScheme
import dev.daz.pianotrainer.score.SolfegeAccidentalStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Crisp vector gear icon button (zero extra icon-pack dependencies) for opening Global Settings.
 */
@Composable
fun SettingsGearButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .semantics {
                contentDescription = "Global settings"
                role = Role.Button
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AppIcons.Settings,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = tint,
        )
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun GlobalSettingsSheet(
    minHitVelocity: Int,
    chordWindowMs: Int = 250,
    durationTrackingEnabled: Boolean,
    showPedalInSimpleMode: Boolean = false,
    twoFingerQuickSettingsEnabled: Boolean = true,
    longPressQuickSettingsEnabled: Boolean = true,
    longPressFingeringEnabled: Boolean = true,
    themeMode: ThemeMode,
    themePalette: ThemePalette,
    darkSheetMusic: Boolean,
    noteNamingOptions: NoteNamingOptions = NoteNamingOptions(),
    onMinHitVelocityChange: (Int) -> Unit,
    onChordWindowMsChange: (Int) -> Unit = {},
    onDurationTrackingChange: (Boolean) -> Unit,
    onShowPedalInSimpleModeChange: (Boolean) -> Unit = {},
    onTwoFingerQuickSettingsChange: (Boolean) -> Unit = {},
    onLongPressQuickSettingsChange: (Boolean) -> Unit = {},
    onLongPressFingeringChange: (Boolean) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onThemePaletteChange: (ThemePalette) -> Unit,
    onDarkSheetMusicChange: (Boolean) -> Unit,
    onNoteNamingOptionsChange: (NoteNamingOptions) -> Unit = {},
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
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            // Piano Input Sensitivity / Velocity Cutoff
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Minimum Hit Velocity (Cutoff)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (minHitVelocity <= 1) "1 (Off)" else "$minHitVelocity / 127",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                val velocitySliderState = remember {
                    SliderState(
                        value = minHitVelocity.toFloat(),
                        trackRange = 1f..64f,
                    )
                }
                LaunchedEffect(minHitVelocity) {
                    val target = minHitVelocity.toFloat()
                    if (velocitySliderState.value != target) {
                        velocitySliderState.value = target
                    }
                }
                Slider(
                    state = velocitySliderState,
                    onValueChange = {
                        velocitySliderState.value = it
                        onMinHitVelocityChange(it.toInt().coerceIn(1, 64))
                    },
                )
                Text(
                    text = if (minHitVelocity <= 1) {
                        "Accepts every MIDI note hit (velocity 1–127). Raise this to ignore accidental light key brushes."
                    } else {
                        "Hits softer than velocity $minHitVelocity are ignored on the sheet music (still shown on the keyboard)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Chord Simultaneity Window
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Chord Timing Window",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (chordWindowMs <= 0) "Off" else "$chordWindowMs ms",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                val chordSliderState = remember {
                    SliderState(
                        value = chordWindowMs.toFloat(),
                        trackRange = 0f..500f,
                    )
                }
                LaunchedEffect(chordWindowMs) {
                    val target = chordWindowMs.toFloat()
                    if (chordSliderState.value != target) {
                        chordSliderState.value = target
                    }
                }
                Slider(
                    state = chordSliderState,
                    onValueChange = {
                        chordSliderState.value = it
                        val snapped = ((it / 25f).toInt() * 25).coerceIn(0, 500)
                        onChordWindowMsChange(snapped)
                    },
                )
                Text(
                    text = if (chordWindowMs <= 0) {
                        "Allows completing chords one note at a time with no time limit."
                    } else {
                        "All notes in a chord must be struck within $chordWindowMs ms of each other to advance in Wait-for-Note mode."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Note-Duration Tracking Toggle (M3 Switch)
            SettingSwitchRow(
                title = "Note Duration Tracking",
                subtitle = "Measures how long you hold each note compared to its written value (respecting sustain pedal CC 64).",
                checked = durationTrackingEnabled,
                onCheckedChange = onDurationTrackingChange,
            )

            // Pedal Indicator in Simple Mode Toggle (M3 Switch)
            SettingSwitchRow(
                title = "Pedal Indicator in Simple Mode",
                subtitle = "Keeps a compact sustain pedal (Ped.) indicator visible beneath the sheet while in Simple Mode.",
                checked = showPedalInSimpleMode,
                onCheckedChange = onShowPedalInSimpleModeChange,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Appearance: Mode (M3 SingleChoiceSegmentedButtonRow)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                val modes = ThemeMode.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                            label = { Text(mode.label) },
                        )
                    }
                }
            }

            // Material 3 Theme Palette
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Material 3 Theme",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                val availablePalettes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ThemePalette.entries
                } else {
                    ThemePalette.entries.filter { it != ThemePalette.DYNAMIC }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    availablePalettes.forEach { palette ->
                        val selected = themePalette == palette
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                )
                                .clickable { onThemePaletteChange(palette) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(palette.swatch),
                            )
                            Text(
                                text = palette.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
            }

            // Sheet Music Paper (M3 SingleChoiceSegmentedButtonRow)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sheet Music Paper",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !darkSheetMusic,
                        onClick = { onDarkSheetMusicChange(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("White Paper") },
                    )
                    SegmentedButton(
                        selected = darkSheetMusic,
                        onClick = { onDarkSheetMusicChange(true) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("Dark Paper") },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Note Naming Scheme (Anglo / Fixed Do / Movable Do)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Note Naming",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                val schemes = NoteNamingScheme.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    schemes.forEachIndexed { idx, scheme ->
                        SegmentedButton(
                            selected = noteNamingOptions.scheme == scheme,
                            onClick = { onNoteNamingOptionsChange(noteNamingOptions.copy(scheme = scheme)) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = schemes.size),
                            label = { Text(scheme.label) },
                        )
                    }
                }
                val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
                val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                AnimatedVisibility(
                    visible = noteNamingOptions.scheme == NoteNamingScheme.MOVABLE_DO,
                    enter = expandVertically(animationSpec = spatialSpec) +
                        fadeIn(animationSpec = effectsSpec),
                    exit = shrinkVertically(animationSpec = spatialSpec) +
                        fadeOut(animationSpec = effectsSpec),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Minor Key Tonic",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val minorModes = MovableDoMinorMode.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            minorModes.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = noteNamingOptions.minorMode == mode,
                                    onClick = { onNoteNamingOptionsChange(noteNamingOptions.copy(minorMode = mode)) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = minorModes.size),
                                    label = { Text(mode.label) },
                                )
                            }
                        }
                        Text(
                            text = "Solfège Accidentals",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val accStyles = SolfegeAccidentalStyle.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            accStyles.forEachIndexed { idx, style ->
                                SegmentedButton(
                                    selected = noteNamingOptions.accidentalStyle == style,
                                    onClick = { onNoteNamingOptionsChange(noteNamingOptions.copy(accidentalStyle = style)) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = accStyles.size),
                                    label = { Text(style.label) },
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Sheet Music Gestures
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sheet Music Gestures",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                SettingSwitchRow(
                    title = "Two-finger tap",
                    subtitle = "Tap anywhere with two fingers to open Quick Settings.",
                    checked = twoFingerQuickSettingsEnabled,
                    onCheckedChange = onTwoFingerQuickSettingsChange,
                )
                SettingSwitchRow(
                    title = "Long-press empty paper",
                    subtitle = "Hold blank sheet space to open Quick Settings.",
                    checked = longPressQuickSettingsEnabled,
                    onCheckedChange = onLongPressQuickSettingsChange,
                )
                SettingSwitchRow(
                    title = "Long-press note fingering",
                    subtitle = "Hold a note to edit or clear its finger number (1–5).",
                    checked = longPressFingeringEnabled,
                    onCheckedChange = onLongPressFingeringChange,
                )
                Text(
                    text = "Single-tap measure jump fires immediately (no sequential-tap wait).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
