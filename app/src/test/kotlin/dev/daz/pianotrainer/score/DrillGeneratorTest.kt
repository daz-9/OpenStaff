package dev.daz.pianotrainer.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrillGeneratorTest {

    @Test
    fun generatesOneOctaveMajorScaleForBothHands() {
        val score = DrillGenerator.build(
            DrillConfig(
                rootPitchClass = 0, // C
                mode = DrillMode.MAJOR,
                pattern = DrillPattern.SCALE,
                octaves = 1,
                hands = DrillHands.BOTH,
            ),
        )
        assertEquals(2, score.parts.size)
        // C major 1 octave up (8) + down (7) = 15 notes per hand
        assertEquals(15, score.parts[0].noteCount)
        assertEquals(15, score.parts[1].noteCount)
        assertEquals(60, score.parts[0].notes.first().pitch)
        assertEquals(48, score.parts[1].notes.first().pitch)
    }

    @Test
    fun generatesTwoOctaveScalesAcrossModes() {
        val naturalMinor = DrillGenerator.build(
            DrillConfig(rootPitchClass = 9, mode = DrillMode.NATURAL_MINOR, pattern = DrillPattern.SCALE, octaves = 2, hands = DrillHands.LEFT),
        )
        assertEquals(1, naturalMinor.parts.size)
        assertEquals(HandAssignment.LEFT, naturalMinor.parts[0].defaultHand)
        // 2 octaves up (15) + down (14) = 29 notes
        assertEquals(29, naturalMinor.parts[0].noteCount)
        assertEquals(57, naturalMinor.parts[0].notes.first().pitch) // A3

        val harmonicMinor = DrillGenerator.build(
            DrillConfig(rootPitchClass = 9, mode = DrillMode.HARMONIC_MINOR, pattern = DrillPattern.SCALE, octaves = 1, hands = DrillHands.RIGHT),
        )
        // Raised 7th in A harmonic minor (A4=69) is G#5 (80)
        assertTrue(harmonicMinor.parts[0].notes.any { it.pitch == 80 })

        val dorian = DrillGenerator.build(
            DrillConfig(rootPitchClass = 2, mode = DrillMode.DORIAN, pattern = DrillPattern.SCALE, octaves = 1, hands = DrillHands.RIGHT),
        )
        assertEquals(15, dorian.parts[0].noteCount)
        assertEquals(62, dorian.parts[0].notes.first().pitch) // D4
        assertEquals(0, dorian.initialKeySignature.sharpsFlats) // D Dorian shares C major key signature

        val mixolydian = DrillGenerator.build(
            DrillConfig(rootPitchClass = 7, mode = DrillMode.MIXOLYDIAN, pattern = DrillPattern.SCALE, octaves = 1, hands = DrillHands.RIGHT),
        )
        assertEquals(0, mixolydian.initialKeySignature.sharpsFlats) // G Mixolydian shares C major key signature

        val eDorian = DrillGenerator.build(
            DrillConfig(rootPitchClass = 4, mode = DrillMode.DORIAN, pattern = DrillPattern.SCALE, octaves = 1, hands = DrillHands.RIGHT),
        )
        assertEquals(2, eDorian.initialKeySignature.sharpsFlats) // E Dorian shares D major key signature (2#)

        val fMixolydian = DrillGenerator.build(
            DrillConfig(rootPitchClass = 5, mode = DrillMode.MIXOLYDIAN, pattern = DrillPattern.SCALE, octaves = 1, hands = DrillHands.RIGHT),
        )
        assertEquals(-2, fMixolydian.initialKeySignature.sharpsFlats) // F Mixolydian shares Bb major key signature (2b)
    }

    @Test
    fun generatesArpeggiosAndDiatonicTriads() {
        val arp = DrillGenerator.build(
            DrillConfig(rootPitchClass = 7, mode = DrillMode.MAJOR, pattern = DrillPattern.ARPEGGIO, octaves = 2, hands = DrillHands.RIGHT),
        )
        assertEquals(1, arp.parts.size)
        assertEquals(13, arp.parts[0].noteCount) // (3*2 + 1) up + 6 down = 13

        val triads = DrillGenerator.build(
            DrillConfig(rootPitchClass = 0, mode = DrillMode.MAJOR, pattern = DrillPattern.TRIADS, hands = DrillHands.BOTH),
        )
        assertEquals(2, triads.parts.size)
        assertEquals(24, triads.parts[0].noteCount) // 8 diatonic triads * 3 notes
        assertEquals(24, triads.parts[1].noteCount)

        // Pentatonic arpeggio uses major triad (C-E-G), Blues arpeggio uses minor triad (C-Eb-G).
        val pentArp = DrillGenerator.build(
            DrillConfig(rootPitchClass = 0, mode = DrillMode.PENTATONIC, pattern = DrillPattern.ARPEGGIO, octaves = 1, hands = DrillHands.RIGHT),
        )
        assertEquals(listOf(60, 64, 67, 72, 67, 64, 60), pentArp.parts[0].notes.map { it.pitch })

        val bluesArp = DrillGenerator.build(
            DrillConfig(rootPitchClass = 0, mode = DrillMode.BLUES, pattern = DrillPattern.ARPEGGIO, octaves = 1, hands = DrillHands.RIGHT),
        )
        assertEquals(listOf(60, 63, 67, 72, 67, 63, 60), bluesArp.parts[0].notes.map { it.pitch })

        // Sharp key signatures use sharp root names so title matches key signature (e.g. D# not Eb for 6#).
        val ebMinor = DrillGenerator.build(
            DrillConfig(rootPitchClass = 3, mode = DrillMode.NATURAL_MINOR, pattern = DrillPattern.SCALE, octaves = 1, hands = DrillHands.RIGHT),
        )
        assertEquals(6, ebMinor.initialKeySignature.sharpsFlats)
        assertTrue(ebMinor.title.startsWith("D# "))

        // Fixed Do formats the generated drill title with solfege root names.
        val fixedDoDrill = DrillGenerator.build(
            config = DrillConfig(rootPitchClass = 7, mode = DrillMode.MAJOR, pattern = DrillPattern.SCALE, octaves = 1, hands = DrillHands.RIGHT),
            noteNamingOptions = NoteNamingOptions(scheme = NoteNamingScheme.FIXED_DO),
        )
        assertEquals("Sol Major · Scale", fixedDoDrill.title)
    }
}
