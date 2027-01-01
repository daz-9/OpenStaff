package dev.daz.pianotrainer.ui

import android.graphics.Paint
import kotlin.math.pow
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.score.MeasureInfo
import dev.daz.pianotrainer.score.MeasureRepeatInfo
import dev.daz.pianotrainer.score.MeasureRestPlanner
import dev.daz.pianotrainer.score.NotationMapper
import dev.daz.pianotrainer.score.NoteDurationClassifier
import dev.daz.pianotrainer.score.NoteEvent
import dev.daz.pianotrainer.score.NoteVisualDuration
import dev.daz.pianotrainer.score.PracticeSnapshot
import dev.daz.pianotrainer.score.PracticeStep
import dev.daz.pianotrainer.score.PreparedScore
import dev.daz.pianotrainer.score.StaffClef
import dev.daz.pianotrainer.score.StaffNote
import dev.daz.pianotrainer.score.StaffRest
import dev.daz.pianotrainer.score.SystemVerticalLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Vertically scrollable sheet-music view made of stationary 4-measure grand-staff systems.
 * Engraved with the bundled Bravura SMuFL font via [SheetMusicDrawing.kt] and themed via [SheetMusicStyle.kt].
 */
@Composable
fun SheetMusicView(
    prepared: PreparedScore,
    steps: List<PracticeStep>,
    snapshot: PracticeSnapshot,
    modifier: Modifier = Modifier,
    measuresPerSystem: Int = 4,
    darkSheet: Boolean = false,
    isSelectingLoop: Boolean = false,
    pendingLoopRange: IntRange? = null,
    activeLoopRange: IntRange? = null,
    onMeasureTapped: ((Int) -> Unit)? = null,
    onNoteLongPressed: ((NoteEvent) -> Unit)? = null,
    onOpenQuickSettings: (() -> Unit)? = null,
    twoFingerQuickSettingsEnabled: Boolean = true,
    longPressQuickSettingsEnabled: Boolean = true,
    longPressFingeringEnabled: Boolean = true,
    showNoteLabels: Boolean = false,
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
) {
    val palette = if (darkSheet) DarkSheetPalette else LightSheetPalette
    if (steps.isEmpty()) {
        Box(modifier = modifier.fillMaxSize().background(palette.background))
        return
    }

    val context = LocalContext.current
    val bravuraTypeface = remember(context) {
        runCatching { Typeface.createFromAsset(context.assets, "fonts/Bravura.otf") }.getOrNull()
    }

    val measureNumbers = remember(prepared, steps) {
        val lastStepMeasure = steps.maxOfOrNull { it.measureNumber }
        if (lastStepMeasure != null && prepared.measures.isNotEmpty()) {
            prepared.measures
                .map { it.number }
                .takeWhile { it <= lastStepMeasure }
                .ifEmpty { steps.map { it.measureNumber }.distinct() }
        } else {
            steps.map { it.measureNumber }.distinct()
        }
    }
    val stepsByMeasure = remember(steps) { steps.groupBy { it.measureNumber } }
    val systems = remember(measureNumbers, stepsByMeasure, measuresPerSystem) {
        packMeasuresIntoSystems(
            measureNumbers = measureNumbers,
            stepsByMeasure = stepsByMeasure,
            maxMeasuresPerSystem = measuresPerSystem.coerceAtLeast(1),
        )
    }
    val stepPositionByTick = remember(steps) {
        steps.withIndex().associate { (idx, s) -> s.startTick to idx }
    }
    val measureStartByNum = remember(prepared) {
        prepared.measures.associate { it.number to it.startTick }
    }
    val measureByNum = remember(prepared) {
        prepared.measures.associateBy { it.number }
    }
    val measureLenByNum = remember(prepared) {
        prepared.measures.associate { it.number to it.lengthTicks }
    }
    val repeatByNum = remember(prepared) {
        prepared.score.repeatInfos.associateBy { it.measureNumber }
    }
    val graceNotesByTick = remember(prepared) {
        prepared.steps.mapNotNull { s ->
            val grace = s.notes.filter { it.event.isGrace }
            if (grace.isEmpty()) null else s.startTick to grace
        }.toMap()
    }

    val activeIdx = snapshot.stepIndex.coerceIn(0, steps.lastIndex)
    val activeMeasure = steps[activeIdx].measureNumber
    val activeSystemIdx = remember(systems, activeMeasure) {
        systems.indexOfFirst { activeMeasure in it }.coerceAtLeast(0)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeSystemIdx, activeMeasure, isSelectingLoop) {
        if (!isSelectingLoop && systems.isNotEmpty() && !snapshot.isComplete) {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) return@LaunchedEffect
            val viewportStart = layoutInfo.viewportStartOffset
            val viewportEnd = layoutInfo.viewportEndOffset
            val fullyVisibleIndices = visibleItems
                .filter { it.offset >= viewportStart && (it.offset + it.size) <= viewportEnd }
                .map { it.index }
                .ifEmpty { visibleItems.map { it.index } }
            val targetSystem = computeSheetScrollTarget(
                systems = systems,
                activeSystemIdx = activeSystemIdx,
                activeMeasure = activeMeasure,
                fullyVisibleSystemIndices = fullyVisibleIndices,
            )
            if (targetSystem != null) {
                listState.animateScrollToItem(targetSystem)
            }
        }
    }

    val labelPaint = remember(palette) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.label.toArgb()
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
    }
    val timeSigPaint = remember(palette) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.ink.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }
    val musicPaint = remember(bravuraTypeface, palette) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.ink.toArgb()
            textAlign = Paint.Align.CENTER
            if (bravuraTypeface != null) typeface = bravuraTypeface
        }
    }
    val accidentalPaint = remember(bravuraTypeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            if (bravuraTypeface != null) typeface = bravuraTypeface
        }
    }
    val fingeringPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }
    val dynamicsPaint = remember(palette) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.dynamics.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        }
    }

    val sheetHaptic = LocalHapticFeedback.current
    val sheetOnOpenQuickSettings by rememberUpdatedState(onOpenQuickSettings)
    val sheetTwoFingerEnabled by rememberUpdatedState(twoFingerQuickSettingsEnabled)
    val sheetLongPressQuickEnabled by rememberUpdatedState(longPressQuickSettingsEnabled)
    val sheetSuppressSingleTapUntilMs = remember { longArrayOf(0L) }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(Unit) {
                // Sheet-wide 2-finger tap for Quick Settings (works on blank paper and across system rows).
                // Consumes multi-touch events and suppresses single-tap measure jumps so the bar never shifts.
                var twoFingerDownAt = 0L
                var sawTwoFingers = false
                var twoFingerFired = false
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedCount = event.changes.count { it.pressed }
                        if (!sheetTwoFingerEnabled) {
                            sawTwoFingers = false
                            twoFingerFired = false
                            continue
                        }
                        if (pressedCount == 2 && !sawTwoFingers) {
                            sawTwoFingers = true
                            twoFingerFired = false
                            twoFingerDownAt = System.currentTimeMillis()
                            sheetSuppressSingleTapUntilMs[0] = twoFingerDownAt + 600L
                            event.changes.forEach { it.consume() }
                        } else if (pressedCount > 2) {
                            sawTwoFingers = false
                            twoFingerFired = false
                            sheetSuppressSingleTapUntilMs[0] = System.currentTimeMillis() + 600L
                            event.changes.forEach { it.consume() }
                        } else if (sawTwoFingers) {
                            sheetSuppressSingleTapUntilMs[0] = System.currentTimeMillis() + 450L
                            event.changes.forEach { it.consume() }
                            if (!twoFingerFired && pressedCount < 2) {
                                twoFingerFired = true
                                if (System.currentTimeMillis() - twoFingerDownAt <= 350L) {
                                    sheetHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    sheetOnOpenQuickSettings?.invoke()
                                }
                            }
                            if (pressedCount == 0) {
                                sawTwoFingers = false
                                twoFingerFired = false
                            }
                        }
                    }
                }
            }
            .onSecondaryClick(pass = PointerEventPass.Main) {
                // Fallback right-click on blank paper outside any system row.
                sheetOnOpenQuickSettings?.invoke()
            }
            .pointerInput(Unit) {
                // Fallback long-press on blank paper outside any system row (e.g., below the last staff).
                detectTapGestures(
                    onLongPress = {
                        if (sheetLongPressQuickEnabled) {
                            sheetHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            sheetOnOpenQuickSettings?.invoke()
                        }
                    },
                )
            }
            .semantics {
                contentDescription = "Sheet music for ${prepared.score.title}, measure $activeMeasure"
            },
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(
            items = systems,
            key = { sysIdx, sysMeasures -> "${sysIdx}_${sysMeasures.firstOrNull() ?: 0}" },
            contentType = { _, _ -> "system" },
        ) { sysIdx, sysMeasures ->
            GrandStaffSystemRow(
                prepared = prepared,
                sysIdx = sysIdx,
                isLastSystem = sysIdx == systems.lastIndex,
                sysMeasures = sysMeasures,
                lastMeasureNumber = measureNumbers.last(),
                measuresPerSystem = measuresPerSystem,
                stepsByMeasure = stepsByMeasure,
                stepPositionByTick = stepPositionByTick,
                measureStartByNum = measureStartByNum,
                measureByNum = measureByNum,
                measureLenByNum = measureLenByNum,
                repeatByNum = repeatByNum,
                graceNotesByTick = graceNotesByTick,
                activeIdx = activeIdx,
                isScoreComplete = snapshot.isComplete,
                activeMatchedPitches = if (activeMeasure in sysMeasures) snapshot.matchedPitches else emptySet(),
                activeWrongPitches = if (activeMeasure in sysMeasures) snapshot.wrongPitches else emptySet(),
                palette = palette,
                hasBravura = bravuraTypeface != null,
                isSelectingLoop = isSelectingLoop,
                pendingLoopRange = pendingLoopRange,
                activeLoopRange = activeLoopRange,
                onMeasureTapped = { bar ->
                    if (System.currentTimeMillis() >= sheetSuppressSingleTapUntilMs[0]) {
                        onMeasureTapped?.invoke(bar)
                    }
                },
                onNoteLongPressed = onNoteLongPressed,
                onOpenQuickSettings = onOpenQuickSettings,
                longPressQuickSettingsEnabled = longPressQuickSettingsEnabled,
                longPressFingeringEnabled = longPressFingeringEnabled,
                showNoteLabels = showNoteLabels,
                noteNamingOptions = noteNamingOptions,
                labelPaint = labelPaint,
                timeSigPaint = timeSigPaint,
                musicPaint = musicPaint,
                accidentalPaint = accidentalPaint,
                fingeringPaint = fingeringPaint,
                dynamicsPaint = dynamicsPaint,
            )
        }
    }
}

/**
 * Computes the target system index for autoscrolling the vertical sheet-music view, or `null`
 * if no scroll is needed.
 *
 * - Scrolls immediately when [activeSystemIdx] is not fully visible in the viewport.
 * - Also scrolls when [activeMeasure] is the final bar of the last fully visible system (with
 *   more systems below), bringing that system to the top so upcoming bars are revealed ahead of
 *   the beat without hiding the bar currently being played.
 */
internal fun computeSheetScrollTarget(
    systems: List<List<Int>>,
    activeSystemIdx: Int,
    activeMeasure: Int,
    fullyVisibleSystemIndices: List<Int>,
): Int? {
    if (systems.isEmpty() || activeSystemIdx !in systems.indices) return null
    if (fullyVisibleSystemIndices.isEmpty()) return activeSystemIdx

    if (activeSystemIdx !in fullyVisibleSystemIndices) {
        return activeSystemIdx
    }

    val firstFullyVisible = fullyVisibleSystemIndices.first()
    val lastFullyVisible = fullyVisibleSystemIndices.last()
    val lastVisibleMeasure = systems.getOrNull(lastFullyVisible)?.lastOrNull()
    val hasMoreSystemsBelow = lastFullyVisible < systems.lastIndex

    return if (
        activeMeasure == lastVisibleMeasure &&
        hasMoreSystemsBelow &&
        activeSystemIdx > firstFullyVisible
    ) {
        activeSystemIdx
    } else {
        null
    }
}

@Composable
private fun GrandStaffSystemRow(
    prepared: PreparedScore,
    sysIdx: Int,
    isLastSystem: Boolean,
    sysMeasures: List<Int>,
    lastMeasureNumber: Int,
    measuresPerSystem: Int,
    stepsByMeasure: Map<Int, List<PracticeStep>>,
    stepPositionByTick: Map<Long, Int>,
    measureStartByNum: Map<Int, Long>,
    measureByNum: Map<Int, MeasureInfo>,
    measureLenByNum: Map<Int, Long>,
    repeatByNum: Map<Int, MeasureRepeatInfo>,
    graceNotesByTick: Map<Long, List<StaffNote>>,
    activeIdx: Int,
    isScoreComplete: Boolean,
    activeMatchedPitches: Set<Int>,
    activeWrongPitches: Set<Int>,
    palette: SheetMusicPalette,
    hasBravura: Boolean,
    isSelectingLoop: Boolean,
    pendingLoopRange: IntRange?,
    activeLoopRange: IntRange?,
    onMeasureTapped: ((Int) -> Unit)?,
    onNoteLongPressed: ((NoteEvent) -> Unit)?,
    onOpenQuickSettings: (() -> Unit)?,
    longPressQuickSettingsEnabled: Boolean = true,
    longPressFingeringEnabled: Boolean = true,
    showNoteLabels: Boolean = false,
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
    labelPaint: Paint,
    timeSigPaint: Paint,
    musicPaint: Paint,
    accidentalPaint: Paint,
    fingeringPaint: Paint,
    dynamicsPaint: Paint,
) {
    val octavaByMeasure = remember(sysMeasures, stepsByMeasure) {
        val map = HashMap<Pair<Int, StaffClef>, Int>()
        for (mNum in sysMeasures) {
            map.putAll(NotationMapper.planOctavaShifts(stepsByMeasure[mNum].orEmpty(), mNum))
        }
        map
    }
    val sysHasPedals = remember(sysMeasures, prepared, measureStartByNum, measureLenByNum) {
        val pedals = prepared.score.pedalMarkings
        if (pedals.isEmpty() || sysMeasures.isEmpty()) {
            false
        } else {
            val tpq = prepared.score.ticksPerQuarter.coerceAtLeast(1)
            val sysStart = measureStartByNum[sysMeasures.first()] ?: 0L
            val lastM = sysMeasures.last()
            val sysEnd = (measureStartByNum[lastM] ?: sysStart) + (measureLenByNum[lastM] ?: (tpq.toLong() * 4L))
            pedals.any { it.tick in sysStart until sysEnd }
        }
    }
    val verticalLayout = remember(sysMeasures, stepsByMeasure, octavaByMeasure, sysHasPedals) {
        val sysSteps = sysMeasures.flatMap { stepsByMeasure[it].orEmpty() }
        SystemVerticalLayout.compute(sysSteps, octavaByMeasure, hasPedals = sysHasPedals)
    }
    val restsByMeasure = remember(sysMeasures, stepsByMeasure, measureByNum, prepared) {
        val tpq = prepared.score.ticksPerQuarter.coerceAtLeast(1)
        val map = HashMap<Int, Pair<List<StaffRest>, List<StaffRest>>>(sysMeasures.size)
        for (mNum in sysMeasures) {
            val measureSteps = stepsByMeasure[mNum].orEmpty()
            if (measureSteps.isEmpty()) continue
            val mStartTick = measureStartByNum[mNum] ?: 0L
            val mTimeSig = prepared.score.timeSignatures.lastOrNull { it.tick <= mStartTick }
                ?: prepared.score.initialTimeSignature
            val mLen = (measureLenByNum[mNum]
                ?: ((tpq.toLong() * 4L * mTimeSig.numerator.toLong()) / mTimeSig.denominator.coerceAtLeast(1).toLong()))
                .coerceAtLeast(1L)
            val mInfo = measureByNum[mNum] ?: MeasureInfo(mNum, mStartTick, mLen, mTimeSig)
            map[mNum] = MeasureRestPlanner.planForMeasure(mInfo, measureSteps, StaffClef.TREBLE, tpq) to
                MeasureRestPlanner.planForMeasure(mInfo, measureSteps, StaffClef.BASS, tpq)
        }
        map
    }
    val density = LocalDensity.current
    val baseStaffSpacingPx = with(density) { 10.5.dp.toPx() }.coerceIn(11f, 22f)
    val rowHeightDp: Dp = with(density) {
        maxOf(216.dp.toPx(), verticalLayout.totalHeightSp * baseStaffSpacingPx).toDp()
    }
    val measureHitBoxes = remember { mutableListOf<Pair<Int, Rect>>() }
    val noteHitTargets = remember { mutableListOf<NoteHitTarget>() }
    var hoveredNote by remember { mutableStateOf<NoteEvent?>(null) }
    var pressedMeasure by remember { mutableStateOf<Int?>(null) }
    val haptic = LocalHapticFeedback.current
    val currentOnMeasureTapped by rememberUpdatedState(onMeasureTapped)
    val currentOnNoteLongPressed by rememberUpdatedState(onNoteLongPressed)
    val currentOnOpenQuickSettings by rememberUpdatedState(onOpenQuickSettings)
    val currentLongPressQuickEnabled by rememberUpdatedState(longPressQuickSettingsEnabled)
    val currentLongPressFingeringEnabled by rememberUpdatedState(longPressFingeringEnabled)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeightDp)
            .background(palette.background),
    ) {
        // Layer 1: Static engraving (cached in its own GPU RenderNode; never re-records during playhead/MIDI updates).
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(),
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val staffSpacing = baseStaffSpacingPx
            val halfStep = staffSpacing / 2f
            val staffHeight = staffSpacing * 4f
            val interStaffGap = verticalLayout.interStaffGapSp * staffSpacing
            val extraCenterOffset = ((h - verticalLayout.totalHeightSp * staffSpacing) / 2f).coerceAtLeast(0f)
            val trebleTopY = verticalLayout.topHeadroomSp * staffSpacing + extraCenterOffset
            val bassTopY = trebleTopY + staffHeight + interStaffGap
            val dynamicsY = trebleTopY + staffHeight + verticalLayout.dynamicsOffsetFromTrebleBottomSp * staffSpacing

            val leftMargin = (w * 0.03f).coerceIn(28f, 52f)
            val rightMargin = w - leftMargin
            val score = prepared.score
            val tpq = score.ticksPerQuarter.coerceAtLeast(1)

            val firstMeasureTick = measureStartByNum[sysMeasures.first()] ?: 0L
            val sysKeySig = score.keySignatures.lastOrNull { it.tick <= firstMeasureTick } ?: score.initialKeySignature
            val sysTimeSig = score.timeSignatures.lastOrNull { it.tick <= firstMeasureTick } ?: score.initialTimeSignature

            fun yForDiatonic(diatonicIndex: Int, clef: StaffClef): Float {
                return if (clef == StaffClef.TREBLE) {
                    (trebleTopY + staffHeight) - (diatonicIndex - NotationMapper.TREBLE_BOTTOM_LINE) * halfStep
                } else {
                    (bassTopY + staffHeight) - (diatonicIndex - NotationMapper.BASS_BOTTOM_LINE) * halfStep
                }
            }

            drawSystemFrameAndClefs(leftMargin, rightMargin, trebleTopY, bassTopY, staffSpacing, staffHeight, palette, hasBravura, musicPaint)

            val headerX = drawSystemKeyAndTimeHeader(
                leftMargin, trebleTopY, bassTopY, staffSpacing, sysIdx,
                sysKeySig, sysTimeSig, hasBravura, musicPaint, timeSigPaint, ::yForDiatonic,
            )

            val contentWidth = (rightMargin - headerX).coerceAtLeast(100f)
            val (measureStarts, measureWidths) = computeProportionalMeasureLayout(
                sysMeasures = sysMeasures,
                stepsByMeasure = stepsByMeasure,
                measuresPerSystem = measuresPerSystem,
                isLastSystem = isLastSystem,
                headerX = headerX,
                contentWidth = contentWidth,
            )

            var prevKeySig = sysKeySig
            var prevTimeSig = sysTimeSig
            val sharpGlyph = if (hasBravura) Smufl.SHARP else "♯"
            val flatGlyph = if (hasBravura) Smufl.FLAT else "♭"
            val yOffset = if (hasBravura) 0f else staffSpacing * 0.52f
            val pedalY = (bassTopY + staffHeight + (verticalLayout.bottomHeadroomSp - 0.65f).coerceAtLeast(2.55f) * staffSpacing)
                .coerceAtMost(h - staffSpacing * 0.45f)

            fun tickToSystemX(tick: Long): Float? {
                for (cIdx in sysMeasures.indices) {
                    val mn = sysMeasures[cIdx]
                    val ms = measureStartByNum[mn] ?: continue
                    val ml = (measureLenByNum[mn] ?: (tpq.toLong() * 4L)).coerceAtLeast(1L)
                    if (tick in ms..(ms + ml)) {
                        val mx = measureStarts[cIdx]
                        val mw = measureWidths[cIdx]
                        val frac = ((tick - ms).toDouble() / ml.toDouble()).toFloat().coerceIn(0f, 1f)
                        return mx + staffSpacing * 1.1f + frac * (mw - staffSpacing * 1.8f).coerceAtLeast(12f)
                    }
                }
                return null
            }

            for (mCol in sysMeasures.indices) {
                val mNum = sysMeasures[mCol]
                val mStartX = measureStarts[mCol]
                val measureWidth = measureWidths[mCol]
                val mEndX = mStartX + measureWidth
                val mStartTick = measureStartByNum[mNum] ?: 0L
                val mKeySig = score.keySignatures.lastOrNull { it.tick <= mStartTick } ?: score.initialKeySignature
                val mTimeSig = score.timeSignatures.lastOrNull { it.tick <= mStartTick } ?: score.initialTimeSignature

                labelPaint.textSize = (staffSpacing * 1.05f).coerceIn(15f, 22f)
                drawContext.canvas.nativeCanvas.drawText(mNum.toString(), mStartX + 6f, trebleTopY - staffSpacing * 0.55f, labelPaint)

                val repInfo = repeatByNum[mNum]
                drawMeasureBarlinesAndVolta(
                    mStartX, mEndX, mCol, mNum, lastMeasureNumber,
                    trebleTopY, bassTopY, staffSpacing, staffHeight, repInfo, palette, labelPaint,
                )

                var noteAreaStart = mStartX + staffSpacing * (if (repInfo?.repeatStart == true) 2.1f else 1.25f)
                if (mCol > 0 && mKeySig.sharpsFlats != prevKeySig.sharpsFlats) {
                    val inlineGlyph = if (mKeySig.sharpsFlats > 0) sharpGlyph else flatGlyph
                    musicPaint.textSize = if (hasBravura) staffSpacing * 3.4f else staffSpacing * 1.65f
                    val tk = NotationMapper.keySignaturePositions(mKeySig.sharpsFlats, StaffClef.TREBLE)
                    val bk = NotationMapper.keySignaturePositions(mKeySig.sharpsFlats, StaffClef.BASS)
                    for (k in tk.indices) {
                        val x = noteAreaStart + k * (staffSpacing * 0.68f)
                        drawContext.canvas.nativeCanvas.drawText(inlineGlyph, x, yForDiatonic(tk[k], StaffClef.TREBLE) + yOffset, musicPaint)
                        drawContext.canvas.nativeCanvas.drawText(inlineGlyph, x, yForDiatonic(bk[k], StaffClef.BASS) + yOffset, musicPaint)
                    }
                    noteAreaStart += tk.size * (staffSpacing * 0.68f) + staffSpacing * 0.6f
                }
                if (mCol > 0 && (mTimeSig.numerator != prevTimeSig.numerator || mTimeSig.denominator != prevTimeSig.denominator)) {
                    timeSigPaint.textSize = staffSpacing * 2.0f
                    for (topY in listOf(trebleTopY, bassTopY)) {
                        drawContext.canvas.nativeCanvas.drawText(mTimeSig.numerator.toString(), noteAreaStart, topY + staffSpacing * 1.78f, timeSigPaint)
                        drawContext.canvas.nativeCanvas.drawText(mTimeSig.denominator.toString(), noteAreaStart, topY + staffSpacing * 3.78f, timeSigPaint)
                    }
                    noteAreaStart += staffSpacing * 1.4f
                }
                prevKeySig = mKeySig
                prevTimeSig = mTimeSig

                val measureSteps = stepsByMeasure[mNum].orEmpty()
                val firstGraceCount = measureSteps.firstOrNull()?.let { graceNotesByTick[it.startTick]?.size } ?: 0
                if (firstGraceCount > 0) {
                    noteAreaStart += firstGraceCount * (staffSpacing * 1.15f) + staffSpacing * 0.4f
                }
                val midX = mStartX + measureWidth / 2f

                fun drawWholeMeasureRest(topY: Float, alpha: Float = 1f) {
                    if (hasBravura) {
                        musicPaint.textSize = staffSpacing * 3.9f
                        musicPaint.color = palette.ink.copy(alpha = alpha).toArgb()
                        drawContext.canvas.nativeCanvas.drawText(Smufl.REST_WHOLE, midX, topY + staffSpacing, musicPaint)
                        musicPaint.color = palette.ink.toArgb()
                    } else {
                        drawRect(palette.ink.copy(alpha = alpha), Offset(midX - staffSpacing * 0.58f, topY + staffSpacing), Size(staffSpacing * 1.15f, staffSpacing * 0.46f))
                    }
                }

                if (measureSteps.isEmpty()) {
                    drawWholeMeasureRest(trebleTopY)
                    drawWholeMeasureRest(bassTopY)
                    continue
                }

                val mLengthTicks = (measureLenByNum[mNum] ?: ((tpq.toLong() * 4L * mTimeSig.numerator.toLong()) / mTimeSig.denominator.coerceAtLeast(1).toLong())).coerceAtLeast(1L)
                val innerW = (mEndX - staffSpacing * 1.1f - noteAreaStart).coerceAtLeast(24f)
                val leftPad = (staffSpacing * 0.45f).coerceAtMost(innerW * 0.12f)
                val rightPad = (staffSpacing * 0.9f).coerceAtMost(innerW * 0.18f)
                val usableW = (innerW - leftPad - rightPad).coerceAtLeast(12f)

                fun tickToMeasureX(tick: Long): Float {
                    val frac = ((tick - mStartTick).toDouble() / mLengthTicks.toDouble()).toFloat().coerceIn(0f, 1f)
                    return noteAreaStart + leftPad + frac * usableW
                }

                val cachedRests = restsByMeasure[mNum]
                for (r in cachedRests?.first.orEmpty()) {
                    if (r.isWholeMeasure) drawWholeMeasureRest(trebleTopY, alpha = 0.85f)
                    else drawInlineRest(trebleTopY, staffSpacing, tickToMeasureX(r.startTick), hasBravura, musicPaint, palette.ink.copy(alpha = 0.68f), palette.ink, r.duration, r.dotted)
                }
                for (r in cachedRests?.second.orEmpty()) {
                    if (r.isWholeMeasure) drawWholeMeasureRest(bassTopY, alpha = 0.85f)
                    else drawInlineRest(bassTopY, staffSpacing, tickToMeasureX(r.startTick), hasBravura, musicPaint, palette.ink.copy(alpha = 0.68f), palette.ink, r.duration, r.dotted)
                }

                val trebleShift = octavaByMeasure[mNum to StaffClef.TREBLE] ?: 0
                val bassShift = octavaByMeasure[mNum to StaffClef.BASS] ?: 0
                drawOctavaBrackets(trebleShift, bassShift, noteAreaStart, mEndX, trebleTopY, bassTopY, staffSpacing, staffHeight, palette, labelPaint)

                val stepXs = computeMeasureStepXs(
                    measureSteps = measureSteps,
                    mStartTick = mStartTick,
                    mLengthTicks = mLengthTicks,
                    noteAreaStart = noteAreaStart,
                    leftPad = leftPad,
                    usableW = usableW,
                    staffSpacing = staffSpacing,
                )
                val drawnDynamics = HashSet<Long>()
                for (localIdx in measureSteps.indices) {
                    val step = measureSteps[localIdx]
                    val nextTick = measureSteps.getOrNull(localIdx + 1)?.startTick ?: (mStartTick + tpq * 16L)
                    val dyn = score.dynamics.firstOrNull { d -> d.tick >= step.startTick && d.tick < nextTick && d.tick !in drawnDynamics }
                    if (dyn != null) {
                        drawnDynamics.add(dyn.tick)
                        dynamicsPaint.textSize = (staffSpacing * 1.45f).coerceIn(18f, 26f)
                        drawContext.canvas.nativeCanvas.drawText(dyn.label, stepXs[localIdx], dynamicsY, dynamicsPaint)
                    }
                }
            }

            val sysStartTick = measureStartByNum[sysMeasures.first()] ?: 0L
            val lastM = sysMeasures.last()
            val sysEndTick = (measureStartByNum[lastM] ?: sysStartTick) + (measureLenByNum[lastM] ?: (tpq.toLong() * 4L))
            val systemRightX = if (measureStarts.isNotEmpty()) measureStarts.last() + measureWidths.last() else rightMargin
            drawHairpins(score.hairpins, sysStartTick, sysEndTick, headerX, systemRightX, dynamicsY, staffSpacing, palette, ::tickToSystemX)
            drawPedalMarkings(score.pedalMarkings, sysStartTick, sysEndTick, headerX, rightMargin, pedalY, staffSpacing, hasBravura, palette, musicPaint, ::tickToSystemX)
        }

        // Layer 2: Dynamic notes, playhead, loops & touch feedback (pointer input lives here).
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                // Mouse-only hover note highlight (ignore touch drags and 2-finger taps).
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull()
                        if (change?.type != PointerType.Mouse) {
                            if (hoveredNote != null) hoveredNote = null
                            continue
                        }
                        when (event.type) {
                            PointerEventType.Move -> {
                                val pos = change.position
                                hoveredNote = if (!change.pressed) {
                                    noteHitTargets
                                        .minByOrNull { (it.center - pos).getDistance() }
                                        ?.takeIf { (it.center - pos).getDistance() <= it.radius * 1.15f }
                                        ?.noteEvent
                                } else {
                                    null
                                }
                            }
                            PointerEventType.Exit -> hoveredNote = null
                            else -> Unit
                        }
                    }
                }
            }
            .onSecondaryClick { offset ->
                val nearest = noteHitTargets
                    .minByOrNull { (it.center - offset).getDistance() }
                    ?.takeIf { (it.center - offset).getDistance() <= it.radius }
                if (nearest != null) {
                    currentOnNoteLongPressed?.invoke(nearest.noteEvent)
                } else {
                    currentOnOpenQuickSettings?.invoke()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        val hit = measureHitBoxes.firstOrNull { (_, rect) -> rect.contains(offset) }
                        pressedMeasure = hit?.first
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressedMeasure = null
                        }
                    },
                    onTap = { offset ->
                        // Instant 0ms single-tap measure jump (no double-tap wait).
                        val hit = measureHitBoxes.firstOrNull { (_, rect) -> rect.contains(offset) }
                        if (hit != null) currentOnMeasureTapped?.invoke(hit.first)
                    },
                    onLongPress = { offset ->
                        val nearest = noteHitTargets
                            .minByOrNull { (it.center - offset).getDistance() }
                            ?.takeIf { (it.center - offset).getDistance() <= it.radius }
                        if (nearest != null) {
                            if (currentLongPressFingeringEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnNoteLongPressed?.invoke(nearest.noteEvent)
                            }
                        } else if (currentLongPressQuickEnabled) {
                            // Long-pressing empty sheet space opens Quick Settings (matches desktop right-click).
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnOpenQuickSettings?.invoke()
                        }
                    },
                )
            },
    ) {
        val w = size.width
        val h = size.height
        measureHitBoxes.clear()
        noteHitTargets.clear()
        if (w <= 0f || h <= 0f) return@Canvas

        val staffSpacing = baseStaffSpacingPx
        val halfStep = staffSpacing / 2f
        val staffHeight = staffSpacing * 4f
        val interStaffGap = verticalLayout.interStaffGapSp * staffSpacing
        val grandHeight = staffHeight * 2f + interStaffGap
        val extraCenterOffset = ((h - verticalLayout.totalHeightSp * staffSpacing) / 2f).coerceAtLeast(0f)
        val trebleTopY = verticalLayout.topHeadroomSp * staffSpacing + extraCenterOffset
        val bassTopY = trebleTopY + staffHeight + interStaffGap
        val dynamicsY = trebleTopY + staffHeight + interStaffGap * 0.54f

        val leftMargin = (w * 0.03f).coerceIn(28f, 52f)
        val rightMargin = w - leftMargin
        val score = prepared.score
        val tpq = score.ticksPerQuarter.coerceAtLeast(1)
        val noteRx = staffSpacing * 0.60f
        val noteRy = staffSpacing * 0.43f
        val stemHeight = staffSpacing * 3.15f

        val firstMeasureTick = measureStartByNum[sysMeasures.first()] ?: 0L
        val sysKeySig = score.keySignatures.lastOrNull { it.tick <= firstMeasureTick } ?: score.initialKeySignature
        val sysTimeSig = score.timeSignatures.lastOrNull { it.tick <= firstMeasureTick } ?: score.initialTimeSignature

        fun yForDiatonic(diatonicIndex: Int, clef: StaffClef): Float {
            return if (clef == StaffClef.TREBLE) {
                (trebleTopY + staffHeight) - (diatonicIndex - NotationMapper.TREBLE_BOTTOM_LINE) * halfStep
            } else {
                (bassTopY + staffHeight) - (diatonicIndex - NotationMapper.BASS_BOTTOM_LINE) * halfStep
            }
        }

        val headerX = computeSystemHeaderX(leftMargin, staffSpacing, sysIdx, sysKeySig)

        val contentWidth = (rightMargin - headerX).coerceAtLeast(100f)
        val (measureStarts, measureWidths) = computeProportionalMeasureLayout(
            sysMeasures = sysMeasures,
            stepsByMeasure = stepsByMeasure,
            measuresPerSystem = measuresPerSystem,
            isLastSystem = isLastSystem,
            headerX = headerX,
            contentWidth = contentWidth,
        )

        var prevKeySig = sysKeySig
        var prevTimeSig = sysTimeSig
        val systemCurves = mutableListOf<CurveAnchor>()
        val systemNotes = mutableListOf<SystemNoteAnchor>()
        val sharpGlyph = if (hasBravura) Smufl.SHARP else "♯"
        val flatGlyph = if (hasBravura) Smufl.FLAT else "♭"
        val naturalGlyph = if (hasBravura) Smufl.NATURAL else "♮"

        for (mCol in sysMeasures.indices) {
            val mNum = sysMeasures[mCol]
            val mStartX = measureStarts[mCol]
            val mEndX = mStartX + measureWidths[mCol]
            val mStartTick = measureStartByNum[mNum] ?: 0L
            val mKeySig = score.keySignatures.lastOrNull { it.tick <= mStartTick } ?: score.initialKeySignature
            val mTimeSig = score.timeSignatures.lastOrNull { it.tick <= mStartTick } ?: score.initialTimeSignature

            val mRect = Rect(
                left = mStartX,
                top = trebleTopY - staffSpacing * 1.15f,
                right = mEndX,
                bottom = bassTopY + staffHeight + staffSpacing * 1.15f,
            )
            measureHitBoxes.add(mNum to mRect)

            val isPendingBar = isSelectingLoop && pendingLoopRange != null && mNum in pendingLoopRange
            val isActiveLoopBar = !isSelectingLoop && activeLoopRange != null && mNum in activeLoopRange
            if (isPendingBar) {
                drawRect(palette.loopPendingFill, mRect.topLeft, mRect.size)
                drawRect(palette.loopPendingBorder, mRect.topLeft, mRect.size, style = Stroke(width = 3f))
            } else if (isActiveLoopBar) {
                drawRect(palette.loopActiveFill, mRect.topLeft, mRect.size)
                drawRect(palette.loopActiveBorder.copy(alpha = 0.65f), mRect.topLeft, mRect.size, style = Stroke(width = 2f))
            }

            val repInfo = repeatByNum[mNum]

            // Mirror inline mid-piece key / time signature width advance (drawn in static layer)
            var noteAreaStart = mStartX + staffSpacing * (if (repInfo?.repeatStart == true) 2.1f else 1.25f)
            if (mCol > 0 && mKeySig.sharpsFlats != prevKeySig.sharpsFlats) {
                val tkCount = NotationMapper.keySignaturePositions(mKeySig.sharpsFlats, StaffClef.TREBLE).size
                noteAreaStart += tkCount * (staffSpacing * 0.68f) + staffSpacing * 0.6f
            }
            if (mCol > 0 && (mTimeSig.numerator != prevTimeSig.numerator || mTimeSig.denominator != prevTimeSig.denominator)) {
                noteAreaStart += staffSpacing * 1.4f
            }
            prevKeySig = mKeySig
            prevTimeSig = mTimeSig

            val measureSteps = stepsByMeasure[mNum].orEmpty()
            if (measureSteps.isEmpty()) continue
            val firstGraceCount = graceNotesByTick[measureSteps.first().startTick]?.size ?: 0
            if (firstGraceCount > 0) {
                noteAreaStart += firstGraceCount * (staffSpacing * 1.15f) + staffSpacing * 0.4f
            }

            val mLengthTicks = (measureLenByNum[mNum] ?: ((tpq.toLong() * 4L * mTimeSig.numerator.toLong()) / mTimeSig.denominator.coerceAtLeast(1).toLong())).coerceAtLeast(1L)
            val innerW = (mEndX - staffSpacing * 1.1f - noteAreaStart).coerceAtLeast(24f)
            val leftPad = (staffSpacing * 0.45f).coerceAtMost(innerW * 0.12f)
            val rightPad = (staffSpacing * 0.9f).coerceAtMost(innerW * 0.18f)
            val usableW = (innerW - leftPad - rightPad).coerceAtLeast(12f)

            fun tickToMeasureX(tick: Long): Float {
                val frac = ((tick - mStartTick).toDouble() / mLengthTicks.toDouble()).toFloat().coerceIn(0f, 1f)
                return noteAreaStart + leftPad + frac * usableW
            }

            val stepXs = computeMeasureStepXs(
                measureSteps = measureSteps,
                mStartTick = mStartTick,
                mLengthTicks = mLengthTicks,
                noteAreaStart = noteAreaStart,
                leftPad = leftPad,
                usableW = usableW,
                staffSpacing = staffSpacing,
            )

            val beamAnchors = mutableListOf<StemAnchor>()
            val trebleShift = octavaByMeasure[mNum to StaffClef.TREBLE] ?: 0
            val bassShift = octavaByMeasure[mNum to StaffClef.BASS] ?: 0

            for (localIdx in measureSteps.indices) {
                val step = measureSteps[localIdx]
                val x = stepXs[localIdx]
                val stepPos = stepPositionByTick[step.startTick] ?: -1
                val isActive = stepPos == activeIdx && !isScoreComplete
                val isCompleted = stepPos < activeIdx || isScoreComplete
                if (isActive) {
                    val cursorW = (innerW / measureSteps.size.coerceAtLeast(2)).coerceIn(staffSpacing * 1.8f, staffSpacing * 3.0f)
                    drawRect(
                        color = palette.playheadBg,
                        topLeft = Offset(x - cursorW / 2f, trebleTopY - staffSpacing * 0.9f),
                        size = Size(cursorW, grandHeight + staffSpacing * 1.8f),
                    )
                }

                val beatTicks = if (mTimeSig.denominator == 8 && mTimeSig.numerator % 3 == 0) {
                    (tpq.toLong() * 3L) / 2L
                } else {
                    ((tpq.toLong() * 4L) / mTimeSig.denominator.coerceAtLeast(1)).coerceAtLeast(1L)
                }
                val beatBucket = ((step.startTick - mStartTick) / beatTicks).toInt()
                val shortNotesByClef = HashMap<StaffClef, MutableList<StemAnchor>>()
                val stemUpByClef = HashMap<StaffClef, Boolean>()
                val noteOffsetsByClef = HashMap<StaffClef, Map<Int, Float>>()
                val hasMultiVoiceByClef = HashMap<StaffClef, Boolean>()

                for (clef in listOf(StaffClef.TREBLE, StaffClef.BASS)) {
                    val clefNotes = step.notes.filter { it.clef == clef }
                    if (clefNotes.isEmpty()) continue
                    hasMultiVoiceByClef[clef] = clefNotes.map { it.event.voice }.distinct().size >= 2
                    val shift = if (clef == StaffClef.TREBLE) trebleShift else bassShift
                    val midLine = if (clef == StaffClef.TREBLE) NotationMapper.TREBLE_BOTTOM_LINE + 4 else NotationMapper.BASS_BOTTOM_LINE + 4
                    val diatonics = clefNotes.map { it.spelled.diatonicIndex + shift }
                    val clefStemUp = diatonics.map { it - midLine }.average() < 0.0
                    stemUpByClef[clef] = clefStemUp
                    noteOffsetsByClef[clef] = NotationMapper.computeChordNoteheadOffsets(diatonics, clefStemUp)
                }

                val graceNotesHere = graceNotesByTick[step.startTick].orEmpty()
                if (graceNotesHere.isNotEmpty()) {
                    drawGraceNotes(graceNotesHere, x, trebleShift, bassShift, staffSpacing, noteRx, noteRy, stemHeight, palette, ::yForDiatonic)
                }

                // Stagger accidentals within a chord using asymmetric glyph bounds
                // (flats extend upward more than downward; sharps/naturals extend both ways).
                val accidentalColByNote = HashMap<Pair<StaffClef, Int>, Int>()
                for (clef in listOf(StaffClef.TREBLE, StaffClef.BASS)) {
                    val shift = if (clef == StaffClef.TREBLE) trebleShift else bassShift
                    val accNotes = step.notes
                        .filter { it.clef == clef && it.spelled.showAccidental }
                        .map { (it.spelled.diatonicIndex + shift) to it.spelled.accidental }
                        .distinctBy { it.first }
                        .sortedByDescending { it.first }
                    val colMap = computeAccidentalColumns(accNotes)
                    for ((d, col) in colMap) {
                        accidentalColByNote[clef to d] = col
                    }
                }

                for (note in step.notes) {
                    val shift = if (note.clef == StaffClef.TREBLE) trebleShift else bassShift
                    val drawDiatonic = note.spelled.diatonicIndex + shift
                    val y = yForDiatonic(drawDiatonic, note.clef)
                    val noteOffsetUnits = noteOffsetsByClef[note.clef]?.get(drawDiatonic) ?: 0f
                    val noteX = x + noteOffsetUnits * noteRx * 1.85f
                    noteHitTargets.add(NoteHitTarget(note.event, Offset(noteX, y), radius = staffSpacing * 2.2f))
                    systemNotes.add(SystemNoteAnchor(note.clef, note.event.pitch, noteX, y))
                    val color = when {
                        isCompleted -> palette.noteCompleted
                        isActive && note.event.pitch in activeMatchedPitches -> palette.noteCorrect
                        isActive -> palette.noteExpected
                        else -> palette.ink
                    }

                    val shape = NoteDurationClassifier.classify(note.event.durationTicks, tpq)
                    for (lPos in NotationMapper.ledgerLinePositions(drawDiatonic, note.clef)) {
                        val ly = yForDiatonic(lPos, note.clef)
                        drawLine(if (isActive) color else palette.staffLine, Offset(noteX - noteRx * 1.55f, ly), Offset(noteX + noteRx * 1.55f, ly), strokeWidth = 1.9f)
                    }

                    if (note.spelled.showAccidental) {
                        val isCourtesy = note.spelled.isCourtesy
                        accidentalPaint.textSize = when {
                            hasBravura && isCourtesy -> staffSpacing * 3.35f
                            hasBravura -> staffSpacing * 3.7f
                            isCourtesy -> staffSpacing * 1.45f
                            else -> staffSpacing * 1.7f
                        }
                        accidentalPaint.color = color.toArgb()
                        val rawSym = when {
                            note.spelled.accidental > 0 -> sharpGlyph
                            note.spelled.accidental < 0 -> flatGlyph
                            else -> naturalGlyph
                        }
                        val sym = if (isCourtesy) {
                            if (hasBravura) "${Smufl.ACC_PARENS_LEFT}$rawSym${Smufl.ACC_PARENS_RIGHT}"
                            else "($rawSym)"
                        } else {
                            rawSym
                        }
                        val ayOff = if (hasBravura) 0f else staffSpacing * 0.5f
                        val accCol = accidentalColByNote[note.clef to drawDiatonic] ?: 0
                        val courtesyOffset = if (isCourtesy) staffSpacing * 0.35f else 0f
                        val accX = minOf(x, noteX) - noteRx * 1.95f - courtesyOffset - accCol * (staffSpacing * 0.95f)
                        drawContext.canvas.nativeCanvas.drawText(sym, accX, y + ayOff, accidentalPaint)
                    }

                    val headRx = if (shape.isHollow) noteRx * 1.08f else noteRx
                    drawNotehead(Offset(noteX, y), headRx, noteRy, color, palette.background, shape.isHollow, shape.hasStem)

                    if (shape.dotted) {
                        val dotY = augmentationDotY(
                            noteY = y,
                            drawDiatonic = drawDiatonic,
                            clef = note.clef,
                            voice = note.event.voice,
                            staffSpacing = staffSpacing,
                        )
                        drawCircle(
                            color,
                            radius = (staffSpacing * 0.16f).coerceAtLeast(2.5f),
                            center = Offset(maxOf(x, noteX) + noteRx * 1.75f, dotY),
                        )
                    }

                    val stemUp = if (hasMultiVoiceByClef[note.clef] == true) {
                        note.event.voice == 1
                    } else {
                        stemUpByClef[note.clef] ?: (drawDiatonic < (if (note.clef == StaffClef.TREBLE) NotationMapper.TREBLE_BOTTOM_LINE + 4 else NotationMapper.BASS_BOTTOM_LINE + 4))
                    }

                    if (note.event.tieStart || note.event.slurStart || note.event.slurEnd) {
                        systemCurves.add(CurveAnchor(note.clef, note.event.pitch, noteX, y, !stemUp, note.event.tieStart, note.event.slurStart, note.event.slurEnd))
                    }

                    if (shape.hasStem) {
                        val stemOffsetX = if (shape.isHollow) headRx * 0.96f else noteRx - 1.2f
                        val stemX = if (stemUp) x + stemOffsetX else x - stemOffsetX
                        val stemStartY = if (shape.isHollow) {
                            if (stemUp) y - noteRy * 0.25f else y + noteRy * 0.25f
                        } else {
                            y
                        }
                        if (shape.duration == NoteVisualDuration.EIGHTH || shape.duration == NoteVisualDuration.SIXTEENTH) {
                            shortNotesByClef.getOrPut(note.clef) { mutableListOf() }
                                .add(StemAnchor(stepPos, note.clef, x, stemX, stemStartY, stemUp, beatBucket, shape.duration, color, shape.triplet))
                        } else {
                            drawLine(color, Offset(stemX, stemStartY), Offset(stemX, if (stemUp) y - stemHeight else y + stemHeight), strokeWidth = 2.3f)
                        }
                    }
                }

                for ((_, list) in shortNotesByClef) {
                    val primary = if (list.first().stemUp) list.minBy { it.noteY } else list.maxBy { it.noteY }
                    beamAnchors.add(primary)
                    if (list.size > 1) {
                        drawLine(primary.color, Offset(primary.stemX, list.minOf { it.noteY }), Offset(primary.stemX, list.maxOf { it.noteY }), strokeWidth = 2.3f)
                    }
                }

                drawStepArticulationsAndOrnaments(
                    step, x, trebleShift, bassShift, trebleTopY, bassTopY, staffSpacing,
                    stemUpByClef, isActive, isCompleted, hasBravura, palette, musicPaint, labelPaint, ::yForDiatonic,
                )

                // Fingering numbers (1–5)
                val trebleFingerings = step.notes.filter { it.clef == StaffClef.TREBLE && it.event.fingering != null }.sortedByDescending { it.event.pitch }
                val bassFingerings = step.notes.filter { it.clef == StaffClef.BASS && it.event.fingering != null }.sortedBy { it.event.pitch }
                fingeringPaint.textSize = (staffSpacing * 1.15f).coerceIn(14f, 21f)
                fingeringPaint.color = when {
                    isActive -> palette.noteExpected.toArgb()
                    isCompleted -> palette.noteCompleted.toArgb()
                    else -> palette.fingeringDefault.toArgb()
                }
                val trebleTopNoteY = trebleFingerings.firstOrNull()?.let { yForDiatonic(it.spelled.diatonicIndex + trebleShift, StaffClef.TREBLE) } ?: trebleTopY
                val trebleBaseY = minOf(trebleTopY - staffSpacing * 0.65f, trebleTopNoteY - staffSpacing * 1.1f)
                trebleFingerings.forEachIndexed { fIdx, fn ->
                    drawContext.canvas.nativeCanvas.drawText(fn.event.fingering.toString(), x, trebleBaseY - fIdx * (staffSpacing * 1.1f), fingeringPaint)
                }
                val bassBottomNoteY = bassFingerings.firstOrNull()?.let { yForDiatonic(it.spelled.diatonicIndex + bassShift, StaffClef.BASS) } ?: (bassTopY + staffHeight)
                val bassBaseY = maxOf(bassTopY + staffHeight + staffSpacing * 1.45f, bassBottomNoteY + staffSpacing * 1.85f)
                bassFingerings.forEachIndexed { fIdx, fn ->
                    drawContext.canvas.nativeCanvas.drawText(fn.event.fingering.toString(), x, bassBaseY + fIdx * (staffSpacing * 1.1f), fingeringPaint)
                }

                // Optional revealed note/solfège labels for every note (piano-free reading mode).
                if (showNoteLabels) {
                    val trebleLabelNotes = step.notes.filter { it.clef == StaffClef.TREBLE }.sortedByDescending { it.event.pitch }
                    val bassLabelNotes = step.notes.filter { it.clef == StaffClef.BASS }.sortedBy { it.event.pitch }
                    fingeringPaint.textSize = (staffSpacing * 1.0f).coerceIn(11f, 24f)
                    fingeringPaint.color = when {
                        isActive -> palette.noteExpected.toArgb()
                        isCompleted -> palette.noteCompleted.toArgb()
                        else -> palette.label.toArgb()
                    }
                    val trebleLabelTopNoteY = trebleLabelNotes.firstOrNull()?.let { yForDiatonic(it.spelled.diatonicIndex + trebleShift, StaffClef.TREBLE) } ?: trebleTopY
                    val trebleLabelBaseY = (minOf(
                        trebleTopY - staffSpacing * 0.75f,
                        trebleLabelTopNoteY - staffSpacing * 1.15f,
                    ) - trebleFingerings.size * (staffSpacing * 1.15f)).coerceAtLeast(staffSpacing * 1.1f)
                    trebleLabelNotes.forEachIndexed { lIdx, ln ->
                        val name = NotationMapper.formatNoteName(
                            ln.event.pitch,
                            mKeySig.sharpsFlats,
                            mKeySig.isMinor,
                            noteNamingOptions,
                        ).trimEnd { it.isDigit() || it == '-' }
                        drawContext.canvas.nativeCanvas.drawText(
                            name,
                            x,
                            (trebleLabelBaseY - lIdx * (staffSpacing * 1.1f)).coerceAtLeast(staffSpacing * 1.0f),
                            fingeringPaint,
                        )
                    }
                    val bassLabelBottomNoteY = bassLabelNotes.firstOrNull()?.let { yForDiatonic(it.spelled.diatonicIndex + bassShift, StaffClef.BASS) } ?: (bassTopY + staffHeight)
                    val bassLabelBaseY = maxOf(
                        bassTopY + staffHeight + staffSpacing * 1.55f,
                        bassLabelBottomNoteY + staffSpacing * 1.95f,
                    ) + bassFingerings.size * (staffSpacing * 1.15f)
                    val maxBassLabelY = size.height - staffSpacing * 0.35f
                    bassLabelNotes.forEachIndexed { lIdx, ln ->
                        val name = NotationMapper.formatNoteName(
                            ln.event.pitch,
                            mKeySig.sharpsFlats,
                            mKeySig.isMinor,
                            noteNamingOptions,
                        ).trimEnd { it.isDigit() || it == '-' }
                        drawContext.canvas.nativeCanvas.drawText(
                            name,
                            x,
                            (bassLabelBaseY + lIdx * (staffSpacing * 1.1f)).coerceAtMost(maxBassLabelY),
                            fingeringPaint,
                        )
                    }
                }

                // Wrong pressed keys as red ghost noteheads on the current step column
                if (isActive && activeWrongPitches.isNotEmpty()) {
                    for (wrongPitch in activeWrongPitches) {
                        val wrongClef = if (wrongPitch < 60) StaffClef.BASS else StaffClef.TREBLE
                        val shift = if (wrongClef == StaffClef.TREBLE) trebleShift else bassShift
                        val spelled = NotationMapper.spellPitch(wrongPitch, mKeySig.sharpsFlats)
                        val drawDiatonic = spelled.diatonicIndex + shift
                        val wy = yForDiatonic(drawDiatonic, wrongClef)
                        for (lPos in NotationMapper.ledgerLinePositions(drawDiatonic, wrongClef)) {
                            val ly = yForDiatonic(lPos, wrongClef)
                            drawLine(palette.noteWrong.copy(alpha = 0.85f), Offset(x - noteRx * 1.55f, ly), Offset(x + noteRx * 1.55f, ly), strokeWidth = 1.9f)
                        }
                        if (spelled.showAccidental) {
                            accidentalPaint.textSize = if (hasBravura) staffSpacing * 3.7f else staffSpacing * 1.7f
                            accidentalPaint.color = palette.noteWrong.toArgb()
                            val sym = when {
                                spelled.accidental > 0 -> sharpGlyph
                                spelled.accidental < 0 -> flatGlyph
                                else -> naturalGlyph
                            }
                            val ayOff = if (hasBravura) 0f else staffSpacing * 0.5f
                            drawContext.canvas.nativeCanvas.drawText(sym, x - noteRx * 1.95f, wy + ayOff, accidentalPaint)
                        }
                        drawNotehead(Offset(x, wy), noteRx, noteRy, palette.noteWrong, palette.background, hollow = false, tilted = true)
                    }
                }
            }

            drawBeamGroups(beamAnchors, stemHeight, staffSpacing, activeIdx, isScoreComplete, palette, labelPaint)
        }

        drawTiesAndSlurs(systemCurves, systemNotes, noteRx, noteRy, staffSpacing, palette)

        // Instant touch-down measure highlight (frame-1 feedback before finger-up)
        val pressedBar = pressedMeasure
        if (pressedBar != null) {
            val rect = measureHitBoxes.firstOrNull { it.first == pressedBar }?.second
            if (rect != null) {
                drawRect(
                    color = palette.noteExpected.copy(alpha = 0.09f),
                    topLeft = rect.topLeft,
                    size = rect.size,
                )
            }
        }

        // Subtle mouse-hover highlight ring around hovered notehead
        val hovered = hoveredNote
        if (hovered != null) {
            val target = noteHitTargets.firstOrNull {
                it.noteEvent.pitch == hovered.pitch && it.noteEvent.startTick == hovered.startTick
            }
            if (target != null) {
                val ringRadius = noteRx * 1.75f
                drawCircle(
                    color = palette.noteExpected.copy(alpha = 0.22f),
                    radius = ringRadius,
                    center = target.center,
                )
                drawCircle(
                    color = palette.noteExpected.copy(alpha = 0.8f),
                    radius = ringRadius,
                    center = target.center,
                    style = Stroke(width = 2.2f),
                )
            }
        }
        }
    }
}

/**
 * Greedily packs measures into systems bounded by both [maxMeasuresPerSystem] and a visual density
 * budget (steps + accidental-bearing steps), so dense chromatic/cadenza bars automatically break
 * onto 2-bar or 1-bar systems with room for every accidental.
 */
internal fun packMeasuresIntoSystems(
    measureNumbers: List<Int>,
    stepsByMeasure: Map<Int, List<PracticeStep>>,
    maxMeasuresPerSystem: Int,
): List<List<Int>> {
    if (measureNumbers.isEmpty()) return emptyList()
    val maxCost = maxMeasuresPerSystem * 13
    val result = mutableListOf<List<Int>>()
    var current = mutableListOf<Int>()
    var currentCost = 0

    for (mNum in measureNumbers) {
        val steps = stepsByMeasure[mNum].orEmpty()
        val accSteps = steps.count { s -> s.notes.any { it.spelled.showAccidental } }
        val cost = maxOf(4, steps.size + accSteps)
        if (current.isNotEmpty() && (current.size >= maxMeasuresPerSystem || currentCost + cost > maxCost)) {
            result.add(current)
            current = mutableListOf()
            currentCost = 0
        }
        current.add(mNum)
        currentCost += cost
    }
    if (current.isNotEmpty()) result.add(current)
    return result
}

/**
 * Computes horizontal X positions for steps inside a measure using Gourlay-style nonlinear
 * "optical" duration spacing (`duration^0.62`), while reserving extra left clearance before
 * steps carrying accidentals so sharp/flat/natural signs never collide with the previous notehead.
 */
internal fun computeMeasureStepXs(
    measureSteps: List<PracticeStep>,
    mStartTick: Long,
    mLengthTicks: Long,
    noteAreaStart: Float,
    leftPad: Float,
    usableW: Float,
    staffSpacing: Float,
): FloatArray {
    val n = measureSteps.size
    if (n == 0) return FloatArray(0)
    if (n == 1) {
        val frac = ((measureSteps[0].startTick - mStartTick).toDouble() / mLengthTicks.coerceAtLeast(1L).toDouble())
            .toFloat().coerceIn(0f, 1f)
        return floatArrayOf(noteAreaStart + leftPad + frac * usableW)
    }

    // Nonlinear optical spacing weights (duration^0.62) give fast notes breathing room
    // without stretching whole/half notes across the entire measure.
    val safeLen = mLengthTicks.coerceAtLeast(1L).toDouble()
    val leadWeight = ((measureSteps[0].startTick - mStartTick).coerceAtLeast(0L).toDouble() / safeLen)
        .coerceAtLeast(0.0)
        .pow(0.62)
    val gapWeights = DoubleArray(n - 1) { i ->
        val dt = (measureSteps[i + 1].startTick - measureSteps[i].startTick).coerceAtLeast(1L).toDouble()
        (dt / safeLen).pow(0.62)
    }
    val tailDt = (mStartTick + mLengthTicks - measureSteps.last().startTick).coerceAtLeast(1L).toDouble()
    val tailWeight = (tailDt / safeLen).pow(0.62)
    val totalWeight = (leadWeight + gapWeights.sum() + tailWeight).coerceAtLeast(1e-6)

    val xs = FloatArray(n)
    var accW = leadWeight
    for (i in 0 until n) {
        xs[i] = noteAreaStart + leftPad + (accW / totalWeight).toFloat() * usableW
        if (i < n - 1) accW += gapWeights[i]
    }

    val baseMinGap = minOf(staffSpacing * 2.0f, usableW / n.toFloat())
    val accColStep = staffSpacing * 0.92f
    for (i in 1 until n) {
        val accCols = estimateStepAccidentalColumns(measureSteps[i])
        val neededGap = baseMinGap + accCols * accColStep
        if (xs[i] - xs[i - 1] < neededGap) {
            xs[i] = xs[i - 1] + neededGap
        }
    }
    val maxAllowed = noteAreaStart + leftPad + usableW
    if (xs.last() > maxAllowed) {
        // Compress proportionally into [leftEdge, maxAllowed] instead of hard-clamping at leftEdge,
        // preserving relative accidental clearance across the entire measure.
        val leftEdge = noteAreaStart + leftPad
        val span = (xs.last() - xs.first()).coerceAtLeast(1f)
        val scale = (usableW / span).coerceAtMost(1f)
        val origin = xs.first()
        for (i in xs.indices) {
            xs[i] = leftEdge + (xs[i] - origin) * scale
        }
    }
    return xs
}

/**
 * Packs accidentals into right-to-left staggered columns using asymmetric vertical glyph bounds
 * (flats extend mainly upward; sharps/naturals extend both up and down).
 * Returns a map from diatonicIndex to 0-based column index (0 = closest to the notehead).
 */
internal fun computeAccidentalColumns(accNotesDescending: List<Pair<Int, Int>>): Map<Int, Int> {
    if (accNotesDescending.isEmpty()) return emptyMap()
    val placed = mutableListOf<Triple<Int, Int, Int>>() // (bottomExtent, topExtent, col)
    val result = HashMap<Int, Int>(accNotesDescending.size)
    for ((d, acc) in accNotesDescending) {
        val (down, up) = when {
            acc < 0 -> 1 to 3 // Flat extends further upward than downward
            else -> 2 to 2    // Sharp / natural symmetric
        }
        val dBot = d - down
        val dTop = d + up
        var col = 0
        while (placed.any { (pBot, pTop, pc) -> pc == col && dBot <= pTop && dTop >= pBot }) {
            col++
        }
        placed.add(Triple(dBot, dTop, col))
        result[d] = col
    }
    return result
}

internal fun estimateStepAccidentalColumns(step: PracticeStep): Int {
    var maxCols = 0
    for (clef in listOf(StaffClef.TREBLE, StaffClef.BASS)) {
        val accNotes = step.notes
            .filter { it.clef == clef && it.spelled.showAccidental }
            .map { it.spelled.diatonicIndex to it.spelled.accidental }
            .distinctBy { it.first }
            .sortedByDescending { it.first }
        if (accNotes.isNotEmpty()) {
            val cols = (computeAccidentalColumns(accNotes).values.maxOrNull() ?: 0) + 1
            if (cols > maxCols) maxCols = cols
        }
    }
    return maxCols
}

/**
 * Places an augmentation dot centered in its staff space. When the notehead sits directly on a
 * staff/ledger line, nudges the dot into the adjacent upper space (or lower space for voice 2).
 */
internal fun augmentationDotY(
    noteY: Float,
    drawDiatonic: Int,
    clef: StaffClef,
    voice: Int,
    staffSpacing: Float,
): Float {
    val refLine = if (clef == StaffClef.TREBLE) 30 else 18 // E4 (treble bottom) / G2 (bass bottom)
    val isOnLine = ((drawDiatonic - refLine) % 2) == 0
    if (!isOnLine) return noteY
    return if (voice == 2) {
        noteY + staffSpacing * 0.5f
    } else {
        noteY - staffSpacing * 0.5f
    }
}

/**
 * Distributes horizontal width across measures in a system proportionally to note & accidental
 * density (`sqrt(cost)`), clamped so sparse bars stay readable while dense runs get room.
 */
internal fun computeProportionalMeasureLayout(
    sysMeasures: List<Int>,
    stepsByMeasure: Map<Int, List<PracticeStep>>,
    measuresPerSystem: Int,
    isLastSystem: Boolean = false,
    headerX: Float,
    contentWidth: Float,
): Pair<FloatArray, FloatArray> {
    val count = sysMeasures.size
    if (count == 0) return FloatArray(0) to FloatArray(0)

    val rawWeights = FloatArray(count) { i ->
        val steps = stepsByMeasure[sysMeasures[i]].orEmpty()
        val accSteps = steps.count { s -> s.notes.any { it.spelled.showAccidental } }
        kotlin.math.sqrt(maxOf(4, steps.size + accSteps).toDouble()).toFloat()
    }
    val avgWeight = (rawWeights.sum() / count.toFloat()).coerceAtLeast(1f)
    val clamped = FloatArray(count) { i ->
        rawWeights[i].coerceIn(avgWeight * 0.62f, avgWeight * 1.95f)
    }
    val totalWeight = clamped.sum().coerceAtLeast(1f)
    // Only shrink a partial FINAL system; dense mid-piece 1–2 bar systems intentionally use 100% width!
    val targetSpan = if (isLastSystem && count < measuresPerSystem) {
        contentWidth * (count.toFloat() / measuresPerSystem.coerceAtLeast(1).toFloat())
    } else {
        contentWidth
    }
    val widths = FloatArray(count) { i -> targetSpan * (clamped[i] / totalWeight) }
    val starts = FloatArray(count)
    var x = headerX
    for (i in 0 until count) {
        starts[i] = x
        x += widths[i]
    }
    return starts to widths
}
