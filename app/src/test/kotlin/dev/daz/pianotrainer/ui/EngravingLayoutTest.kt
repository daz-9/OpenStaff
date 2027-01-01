package dev.daz.pianotrainer.ui

import dev.daz.pianotrainer.score.HandAssignment
import dev.daz.pianotrainer.score.NoteEvent
import dev.daz.pianotrainer.score.PracticeStep
import dev.daz.pianotrainer.score.SpelledPitch
import dev.daz.pianotrainer.score.StaffClef
import dev.daz.pianotrainer.score.StaffNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngravingLayoutTest {

    private fun dummyStep(index: Int, tick: Long, showAcc: Boolean = false): PracticeStep =
        PracticeStep(
            index = index,
            startTick = tick,
            measureNumber = 1,
            beatInMeasure = 1.0,
            notes = listOf(
                StaffNote(
                    event = NoteEvent(60, 80, tick, 240L, 0.0, 250.0, 0, 0),
                    hand = HandAssignment.RIGHT,
                    clef = StaffClef.TREBLE,
                    spelled = SpelledPitch(diatonicIndex = 28, accidental = 0, showAccidental = showAcc),
                ),
            ),
        )

    @Test
    fun opticalSpacingGivesShortNotesMoreRelativeRoomThanLinear() {
        // Half note (960 ticks) followed by two quarters (480 each) in a 4/4 bar (1920 ticks).
        val steps = listOf(
            dummyStep(0, 0L),
            dummyStep(1, 960L),
            dummyStep(2, 1440L),
        )
        val xs = computeMeasureStepXs(
            measureSteps = steps,
            mStartTick = 0L,
            mLengthTicks = 1920L,
            noteAreaStart = 0f,
            leftPad = 0f,
            usableW = 400f,
            staffSpacing = 12f,
        )
        val halfGap = xs[1] - xs[0]
        val quarterGap = xs[2] - xs[1]
        // Under linear spacing, halfGap / quarterGap == 2.0.
        // Under optical duration^0.62 spacing, the ratio should be clearly compressed (< 1.75) while staying > 1.0.
        val ratio = halfGap / quarterGap
        assertTrue("Expected compressed optical ratio in (1.0, 1.75), got $ratio", ratio > 1.0f && ratio < 1.75f)
    }

    @Test
    fun beamSlopeFlattensConcaveAndEqualEndpointContours() {
        val xs = floatArrayOf(0f, 30f, 60f)
        // Oscillating C-G-C contour should flatten to slope 0.
        val (_, oscillatingSlope) = computeBeamSlopeAndBaseY(
            xs = xs,
            noteYs = floatArrayOf(100f, 60f, 100f),
            groupUp = true,
            stemHeight = 42f,
            staffSpacing = 12f,
        )
        assertEquals(0f, oscillatingSlope, 0.0001f)
    }

    @Test
    fun beamSlopeClampsSteepRiseAndMaintainsMinimumStemHeights() {
        val xs = floatArrayOf(0f, 30f, 60f)
        val noteYs = floatArrayOf(120f, 95f, 40f) // steep upward run
        val stemHeight = 42f
        val staffSpacing = 12f
        val (baseY, slope) = computeBeamSlopeAndBaseY(
            xs = xs,
            noteYs = noteYs,
            groupUp = true,
            stemHeight = stemHeight,
            staffSpacing = staffSpacing,
        )
        assertTrue("Expected negative slope <= 0.20 magnitude, got $slope", slope < 0f && slope >= -0.20f)
        val totalRise = kotlin.math.abs(slope * (xs.last() - xs.first()))
        assertTrue("Expected total rise <= 1 staffSpace ($staffSpacing), got $totalRise", totalRise <= staffSpacing + 0.01f)
        val minStem = stemHeight * 0.78f
        for (i in xs.indices) {
            val beamY = baseY + (xs[i] - xs[0]) * slope
            val stemLen = noteYs[i] - beamY
            assertTrue("Stem $i too short: $stemLen < $minStem", stemLen >= minStem - 0.01f)
        }
    }

    @Test
    fun augmentationDotNudgesOffStaffLinesOnly() {
        val staffSpacing = 12f
        // E4 (diatonic 30) sits on treble bottom line -> nudges up half space for voice 1, down for voice 2.
        assertEquals(100f - 6f, augmentationDotY(100f, 30, StaffClef.TREBLE, voice = 1, staffSpacing), 0.01f)
        assertEquals(100f + 6f, augmentationDotY(100f, 30, StaffClef.TREBLE, voice = 2, staffSpacing), 0.01f)
        // F4 (diatonic 31) sits in treble bottom space -> centered at noteY.
        assertEquals(100f, augmentationDotY(100f, 31, StaffClef.TREBLE, voice = 1, staffSpacing), 0.01f)
    }
}
