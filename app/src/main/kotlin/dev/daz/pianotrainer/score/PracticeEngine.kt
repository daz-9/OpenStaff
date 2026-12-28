package dev.daz.pianotrainer.score

/**
 * Pure-Kotlin wait-for-note practice state machine.
 * Honest, non-gamified feedback: tracks expected, correctly held, and wrong pressed notes.
 */
enum class PracticeHandFilter {
    BOTH,
    RIGHT,
    LEFT,
}

data class PracticeSnapshot(
    val stepIndex: Int,
    val totalSteps: Int,
    val currentMeasure: Int,
    val expectedPitches: Set<Int>,
    val matchedPitches: Set<Int>,
    val wrongPitches: Set<Int>,
    val isComplete: Boolean,
    val loopStartMeasure: Int?,
    val loopEndMeasure: Int?,
)

class PracticeEngine(
    private val prepared: PreparedScore,
    handFilter: PracticeHandFilter = PracticeHandFilter.BOTH,
    /**
     * Maximum allowed onset spread (in ms) between notes in a simultaneous chord/dyad step.
     * Prevents bypassing multi-note steps by holding one key and pressing the rest much later.
     * Set to `0L` to disable the guard.
     */
    var chordWindowMs: Long = DEFAULT_CHORD_WINDOW_MS,
) {
    companion object {
        const val DEFAULT_CHORD_WINDOW_MS = 250L
    }

    var handFilter: PracticeHandFilter = handFilter
        private set

    var loopStartMeasure: Int? = null
        private set
    var loopEndMeasure: Int? = null
        private set

    private var activeSteps: List<PracticeStep> = filterSteps()
    private var currentStepIndex: Int = 0
    private val pressedPitches = LinkedHashSet<Int>()
    private val pressedAtMs = HashMap<Int, Long>()
    // Pitches held over from the step we just completed — never flagged as "wrong" until released.
    private val carryoverPitches = LinkedHashSet<Int>()
    private var isComplete: Boolean = activeSteps.isEmpty()

    // Written repeat barline & volta (1st/2nd ending) playback plan.
    private val completedRepeats = HashSet<Int>()
    private val repeatTargetByEndMeasure: Map<Int, Int>
    private val firstEndingEndByMeasure: Map<Int, Int>

    init {
        val sortedRepeats = prepared.score.repeatInfos.sortedBy { it.measureNumber }
        val targets = HashMap<Int, Int>()
        val firstEndings = HashMap<Int, Int>()
        val firstMeasure = prepared.measures.firstOrNull()?.number
            ?: prepared.steps.firstOrNull()?.measureNumber
            ?: 1
        var lastRepeatStart = firstMeasure
        val pendingFirstEndingBars = mutableListOf<Int>()

        for (info in sortedRepeats) {
            if (info.repeatStart) {
                lastRepeatStart = info.measureNumber
            }
            if (info.voltaLabel != null && info.voltaLabel.trimStart().startsWith("1")) {
                pendingFirstEndingBars.add(info.measureNumber)
            }
            if (info.repeatEnd) {
                targets[info.measureNumber] = lastRepeatStart
                for (bar in pendingFirstEndingBars) {
                    firstEndings[bar] = info.measureNumber
                }
                pendingFirstEndingBars.clear()
                lastRepeatStart = info.measureNumber + 1
            }
        }
        repeatTargetByEndMeasure = targets
        firstEndingEndByMeasure = firstEndings
    }

    private fun filterSteps(): List<PracticeStep> {
        val handFiltered = prepared.steps.mapNotNull { step ->
            val notes = when (handFilter) {
                PracticeHandFilter.BOTH -> step.notes
                PracticeHandFilter.RIGHT -> step.notes.filter { it.hand == HandAssignment.RIGHT }
                PracticeHandFilter.LEFT -> step.notes.filter { it.hand == HandAssignment.LEFT }
            }.filterNot { it.event.isGrace }
            if (notes.isEmpty()) null else step.copy(notes = notes)
        }
        val startM = loopStartMeasure
        val endM = loopEndMeasure
        return if (startM != null && endM != null && startM <= endM) {
            handFiltered.filter { it.measureNumber in startM..endM }
        } else {
            handFiltered
        }
    }

    fun steps(): List<PracticeStep> = activeSteps

    /**
     * Returns all steps matching the current hand filter (ignoring any A–B measure loop),
     * so the stationary sheet-music page never collapses when looping a single bar.
     */
    fun allHandSteps(): List<PracticeStep> = prepared.steps.mapNotNull { step ->
        val notes = when (handFilter) {
            PracticeHandFilter.BOTH -> step.notes
            PracticeHandFilter.RIGHT -> step.notes.filter { it.hand == HandAssignment.RIGHT }
            PracticeHandFilter.LEFT -> step.notes.filter { it.hand == HandAssignment.LEFT }
        }.filterNot { it.event.isGrace }
        if (notes.isEmpty()) null else step.copy(notes = notes)
    }

    fun setHandFilter(filter: PracticeHandFilter) {
        if (handFilter == filter) return
        val currentTick = activeSteps.getOrNull(currentStepIndex)?.startTick
        handFilter = filter
        activeSteps = filterSteps()
        currentStepIndex = when {
            activeSteps.isEmpty() -> 0
            currentTick == null -> 0
            else -> activeSteps.indexOfFirst { it.startTick >= currentTick }.takeIf { it >= 0 } ?: activeSteps.lastIndex
        }
        completedRepeats.clear()
        isComplete = activeSteps.isEmpty()
    }

    fun setMeasureLoop(startMeasure: Int?, endMeasure: Int?) {
        if (startMeasure != null && endMeasure != null && startMeasure <= endMeasure) {
            loopStartMeasure = startMeasure
            loopEndMeasure = endMeasure
        } else {
            loopStartMeasure = null
            loopEndMeasure = null
        }
        activeSteps = filterSteps()
        currentStepIndex = 0
        completedRepeats.clear()
        isComplete = activeSteps.isEmpty()
    }

    fun reset() {
        currentStepIndex = 0
        isComplete = activeSteps.isEmpty()
        pressedPitches.clear()
        pressedAtMs.clear()
        carryoverPitches.clear()
        completedRepeats.clear()
    }

    fun jumpToStep(index: Int) {
        carryoverPitches.clear()
        if (activeSteps.isEmpty()) {
            currentStepIndex = 0
            isComplete = true
            return
        }
        currentStepIndex = index.coerceIn(0, activeSteps.lastIndex)
        isComplete = false
    }

    fun previousMeasure() {
        if (activeSteps.isEmpty()) return
        val curMeasure = activeSteps.getOrNull(currentStepIndex)?.measureNumber ?: return
        val targetIdx = activeSteps.indexOfLast { it.measureNumber < curMeasure }
        val prevMeasureNum = if (targetIdx >= 0) activeSteps[targetIdx].measureNumber else activeSteps.first().measureNumber
        val firstOfMeasure = activeSteps.indexOfFirst { it.measureNumber == prevMeasureNum }
        jumpToStep(firstOfMeasure.coerceAtLeast(0))
    }

    fun nextMeasure() {
        if (activeSteps.isEmpty()) return
        val curMeasure = activeSteps.getOrNull(currentStepIndex)?.measureNumber ?: return
        val nextIdx = activeSteps.indexOfFirst { it.measureNumber > curMeasure }
        if (nextIdx >= 0) jumpToStep(nextIdx)
    }

    fun onNoteOn(pitch: Int, timestampMs: Long? = null): PracticeSnapshot {
        // Re-pressing a key clears any carryover exemption from the previous step.
        carryoverPitches.remove(pitch)
        pressedPitches.add(pitch)
        if (timestampMs != null) {
            pressedAtMs[pitch] = timestampMs
        }
        if (!isComplete && activeSteps.isNotEmpty()) {
            val expected = activeSteps[currentStepIndex].pitches
            // Require the newly pressed pitch itself to be expected so a wrong key
            // can never accidentally advance a step whose expected note is still held.
            if (pitch in expected && pressedPitches.containsAll(expected) && isWithinChordWindow(expected, timestampMs)) {
                // Keep currently held expected notes exempt from "wrong" feedback on the next step,
                // while leaving any un-released wrong keys flagged.
                carryoverPitches.clear()
                carryoverPitches.addAll(expected)
                advanceStep()
            }
        }
        return snapshot()
    }

    private fun isWithinChordWindow(expected: Set<Int>, timestampMs: Long?): Boolean {
        if (expected.size <= 1 || chordWindowMs <= 0L || timestampMs == null) return true
        var minTs = Long.MAX_VALUE
        var maxTs = Long.MIN_VALUE
        for (p in expected) {
            val ts = pressedAtMs[p] ?: return false
            if (ts < minTs) minTs = ts
            if (ts > maxTs) maxTs = ts
        }
        return (maxTs - minTs) <= chordWindowMs
    }

    fun onNoteOff(pitch: Int): PracticeSnapshot {
        pressedPitches.remove(pitch)
        pressedAtMs.remove(pitch)
        carryoverPitches.remove(pitch)
        return snapshot()
    }

    /**
     * Advances the guided Tempo Guide playhead, honoring both manual A–B loops
     * and written repeat barlines / 1st–2nd volta endings.
     */
    fun advanceForPlayback(): PracticeSnapshot {
        if (!isComplete && activeSteps.isNotEmpty()) {
            carryoverPitches.clear()
            advanceStep()
        }
        return snapshot()
    }

    private fun advanceStep() {
        val curStep = activeSteps.getOrNull(currentStepIndex) ?: return
        val nextStep = activeSteps.getOrNull(currentStepIndex + 1)
        val hasManualLoop = loopStartMeasure != null && loopEndMeasure != null

        // Written repeat barline (:|) jump back to matching |: (or start) once, when no manual loop is active.
        // Scan any skipped rest/empty-hand bars between curStep and nextStep so repeatEnd isn't missed.
        if (!hasManualLoop && (nextStep == null || nextStep.measureNumber != curStep.measureNumber)) {
            val endBar = repeatTargetByEndMeasure.keys
                .filter { bar ->
                    bar >= curStep.measureNumber &&
                        (nextStep == null || bar < nextStep.measureNumber) &&
                        bar !in completedRepeats
                }
                .minOrNull()
            val targetBar = endBar?.let { repeatTargetByEndMeasure[it] }
            if (endBar != null && targetBar != null) {
                completedRepeats.add(endBar)
                val jumpIdx = activeSteps.indexOfFirst { it.measureNumber >= targetBar }
                if (jumpIdx >= 0) {
                    currentStepIndex = jumpIdx
                    return
                }
            }
        }

        if (currentStepIndex < activeSteps.lastIndex) {
            var nextIdx = currentStepIndex + 1
            // On the second pass, skip 1st-ending bars whose repeat has already been taken.
            if (!hasManualLoop) {
                while (nextIdx < activeSteps.size) {
                    val mNum = activeSteps[nextIdx].measureNumber
                    val closingRepeat = firstEndingEndByMeasure[mNum]
                    if (closingRepeat != null && closingRepeat in completedRepeats) {
                        nextIdx++
                    } else {
                        break
                    }
                }
            }
            if (nextIdx < activeSteps.size) {
                currentStepIndex = nextIdx
            } else {
                isComplete = true
            }
        } else if (hasManualLoop) {
            // Seamlessly wrap inside A-B loop.
            currentStepIndex = 0
        } else {
            isComplete = true
        }
    }

    fun snapshot(): PracticeSnapshot {
        val currentStep = activeSteps.getOrNull(currentStepIndex)
        val expected = if (isComplete) emptySet() else (currentStep?.pitches ?: emptySet())
        val matched = pressedPitches.intersect(expected)
        val wrong = if (isComplete) {
            emptySet()
        } else {
            pressedPitches.subtract(expected).subtract(carryoverPitches)
        }
        return PracticeSnapshot(
            stepIndex = currentStepIndex,
            totalSteps = activeSteps.size,
            currentMeasure = currentStep?.measureNumber ?: 1,
            expectedPitches = expected,
            matchedPitches = matched,
            wrongPitches = wrong,
            isComplete = isComplete,
            loopStartMeasure = loopStartMeasure,
            loopEndMeasure = loopEndMeasure,
        )
    }
}
