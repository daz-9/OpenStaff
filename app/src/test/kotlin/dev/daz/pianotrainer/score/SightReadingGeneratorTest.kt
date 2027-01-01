package dev.daz.pianotrainer.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SightReadingGeneratorTest {

    @Test
    fun deterministicSeedProducesIdenticalScore() {
        val cfg = SightReadingConfig(
            level = SightReadingLevel.LEVEL_3,
            hands = DrillHands.BOTH,
            bars = 8,
            seed = 42L,
        )
        val a = SightReadingGenerator.build(cfg)
        val b = SightReadingGenerator.build(cfg)
        assertEquals(a.title, b.title)
        assertEquals(a.parts.map { it.notes }, b.parts.map { it.notes })
    }

    @Test
    fun level1StaysInCMajorWithWholeHalfQuarterOnly() {
        val score = SightReadingGenerator.build(
            SightReadingConfig(
                level = SightReadingLevel.LEVEL_1,
                hands = DrillHands.RIGHT,
                bars = 8,
                seed = 7L,
            ),
        )
        assertEquals(0, score.keySignatures.first().sharpsFlats)
        assertEquals(8 * 4 * 480L, score.totalTicks)
        val notes = score.parts.first().notes
        assertTrue(notes.all { it.durationTicks in setOf(480L, 960L, 1920L) })
        // All notes must be natural (white keys) in C major
        val whitePcs = setOf(0, 2, 4, 5, 7, 9, 11)
        assertTrue(notes.all { (it.pitch % 12) in whitePcs })
        // Starts and ends on tonic C
        assertEquals(0, notes.first().pitch % 12)
        assertEquals(0, notes.last().pitch % 12)
    }

    @Test
    fun bothHandsCreatesRightAndLeftPartsWithFixedDoTitle() {
        val score = SightReadingGenerator.build(
            SightReadingConfig(
                level = SightReadingLevel.LEVEL_2,
                hands = DrillHands.BOTH,
                bars = 4,
                keySharpsFlats = 1, // G major
                seed = 99L,
            ),
            noteNamingOptions = NoteNamingOptions(scheme = NoteNamingScheme.FIXED_DO),
        )
        assertEquals(2, score.parts.size)
        assertEquals(HandAssignment.RIGHT, score.parts[0].defaultHand)
        assertEquals(HandAssignment.LEFT, score.parts[1].defaultHand)
        assertTrue("Expected Fixed Do 'Sol' in title: ${score.title}", score.title.contains("Sol"))
        assertEquals(4 * 4 * 480L, score.totalTicks)
    }

    @Test
    fun generatedNotesAreStrictlyDiatonicInChosenKey() {
        val gMajorPcs = setOf(7, 9, 11, 0, 2, 4, 6) // G A B C D E F#
        val score = SightReadingGenerator.build(
            SightReadingConfig(
                level = SightReadingLevel.LEVEL_4,
                hands = DrillHands.BOTH,
                bars = 16,
                keySharpsFlats = 1,
                seed = 1234L,
            ),
        )
        for (part in score.parts) {
            assertTrue(part.notes.all { (it.pitch % 12) in gMajorPcs })
        }
    }
}
