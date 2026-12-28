package dev.daz.pianotrainer.score

/**
 * Generates a small built-in two-hand exercise so the user can test sheet-music rendering
 * and live right/wrong feedback on the Roland FP-10 before importing a .mid file.
 */
object SampleScoreFactory {
    fun buildOdeToJoy(): Score {
        val tpq = 480
        val tempo = TempoMap.build(listOf(0L to 500_000), tpq) // 120 BPM

        // Right hand melody: E E F G | G F E D | C C D E | E D D (in beats)
        val rhPitches = listOf(
            64, 64, 65, 67,
            67, 65, 64, 62,
            60, 60, 62, 64,
            64, 62, 62,
        )
        val rhDurationsBeats = listOf(
            1, 1, 1, 1,
            1, 1, 1, 1,
            1, 1, 1, 1,
            1, 1, 2,
        )
        // Standard beginner C-position right-hand fingerings for Ode to Joy
        val rhFingerings = listOf(
            3, 3, 4, 5,
            5, 4, 3, 2,
            1, 1, 2, 3,
            3, 2, 2,
        )
        var tick = 0L
        val rhNotes = rhPitches.indices.map { i ->
            val durTicks = rhDurationsBeats[i].toLong() * tpq
            val startMs = TempoMap.tickToMs(tick, tempo, tpq)
            val endMs = TempoMap.tickToMs(tick + durTicks, tempo, tpq)
            NoteEvent(
                pitch = rhPitches[i],
                velocity = 84,
                startTick = tick,
                durationTicks = durTicks,
                startMs = startMs,
                durationMs = endMs - startMs,
                channel = 0,
                trackIndex = 0,
                fingering = rhFingerings[i],
            ).also { tick += durTicks }
        }

        // Left hand simple chord/bass accompaniment (measure-by-measure)
        val lhPitches = listOf(48, 55, 48, 55, 48, 55, 48, 55) // C3, G3
        val lhFingerings = listOf(5, 1, 5, 1, 5, 1, 5, 1)
        var lhTick = 0L
        val lhNotes = lhPitches.mapIndexed { idx, pitch ->
            val durTicks = tpq.toLong() * 2L
            val startMs = TempoMap.tickToMs(lhTick, tempo, tpq)
            val endMs = TempoMap.tickToMs(lhTick + durTicks, tempo, tpq)
            NoteEvent(
                pitch = pitch,
                velocity = 70,
                startTick = lhTick,
                durationTicks = durTicks,
                startMs = startMs,
                durationMs = endMs - startMs,
                channel = 1,
                trackIndex = 1,
                fingering = lhFingerings[idx],
            ).also { lhTick += durTicks }
        }

        val totalTicks = maxOf(tick, lhTick)
        return Score(
            title = "Ode to Joy (Built-in Sample)",
            smfFormat = 1,
            ticksPerQuarter = tpq,
            parts = listOf(
                ScorePart(0, "Right Hand", setOf(0), false, rhNotes, HandAssignment.RIGHT),
                ScorePart(1, "Left Hand", setOf(1), false, lhNotes, HandAssignment.LEFT),
            ),
            tempoChanges = tempo,
            timeSignatures = listOf(TimeSigChange(0L, 4, 4)),
            keySignatures = listOf(KeySigChange(0L, 0, false)),
            totalTicks = totalTicks,
            durationMs = TempoMap.tickToMs(totalTicks, tempo, tpq),
        )
    }

    /**
     * Christian Petzold (attr. J.S. Bach), Minuet in G Major, BWV Anh. 114 (opening 8 bars).
     * Public domain.
     */
    fun buildMinuetInG(): Score {
        val tpq = 480
        val tempo = TempoMap.build(listOf(0L to 517_241), tpq) // ~116 BPM
        val rhEvents = listOf(
            // Bar 1
            Triple(74, 480L, 5), Triple(67, 240L, 1), Triple(69, 240L, 2), Triple(71, 240L, 3), Triple(72, 240L, 4),
            // Bar 2
            Triple(74, 480L, 5), Triple(67, 480L, 1), Triple(67, 480L, 1),
            // Bar 3
            Triple(76, 480L, 4), Triple(72, 240L, 1), Triple(74, 240L, 2), Triple(76, 240L, 3), Triple(78, 240L, 4),
            // Bar 4
            Triple(79, 480L, 5), Triple(67, 480L, 1), Triple(67, 480L, 1),
            // Bar 5
            Triple(72, 480L, 4), Triple(74, 240L, 5), Triple(72, 240L, 4), Triple(71, 240L, 3), Triple(69, 240L, 2),
            // Bar 6
            Triple(71, 480L, 3), Triple(72, 240L, 4), Triple(71, 240L, 3), Triple(69, 240L, 2), Triple(67, 240L, 1),
            // Bar 7
            Triple(66, 480L, 2), Triple(67, 240L, 1), Triple(69, 240L, 2), Triple(71, 240L, 3), Triple(67, 240L, 1),
            // Bar 8
            Triple(69, 1440L, 2),
        )
        val lhEvents = listOf(
            // Bars 1–8
            Triple(55, 960L, 5), Triple(57, 480L, 4),
            Triple(59, 1440L, 3),
            Triple(60, 1440L, 2),
            Triple(59, 1440L, 3),
            Triple(57, 1440L, 4),
            Triple(55, 1440L, 5),
            Triple(50, 1440L, 5),
            Triple(50, 480L, 5), Triple(50, 480L, 5), Triple(48, 480L, 5),
        )
        val rhNotes = buildSequentialNotes(rhEvents, tempo, tpq, channel = 0, trackIndex = 0, velocity = 82)
        val lhNotes = buildSequentialNotes(lhEvents, tempo, tpq, channel = 1, trackIndex = 1, velocity = 68)
        val totalTicks = 8L * 3L * tpq
        return Score(
            title = "Minuet in G (BWV Anh. 114)",
            smfFormat = 1,
            ticksPerQuarter = tpq,
            parts = listOf(
                ScorePart(0, "Right Hand", setOf(0), false, rhNotes, HandAssignment.RIGHT),
                ScorePart(1, "Left Hand", setOf(1), false, lhNotes, HandAssignment.LEFT),
            ),
            tempoChanges = tempo,
            timeSignatures = listOf(TimeSigChange(0L, 3, 4)),
            keySignatures = listOf(KeySigChange(0L, 1, false)), // G major
            totalTicks = totalTicks,
            durationMs = TempoMap.tickToMs(totalTicks, tempo, tpq),
        )
    }

    /**
     * J.S. Bach, Prelude in C Major, BWV 846 (opening 8 bars).
     * Public domain.
     */
    fun buildPreludeInC(): Score {
        val tpq = 480
        val sixteenth = 120L
        val tempo = TempoMap.build(listOf(0L to 833_333), tpq) // ~72 BPM
        val bars = listOf(
            listOf(60, 64, 67, 72, 76, 67, 72, 76), // C
            listOf(60, 62, 69, 74, 77, 69, 74, 77), // Dm7/C
            listOf(59, 62, 67, 74, 77, 67, 74, 77), // G7/B
            listOf(60, 64, 67, 72, 76, 67, 72, 76), // C
            listOf(60, 64, 69, 76, 81, 69, 76, 81), // Am/C
            listOf(60, 62, 66, 69, 74, 66, 69, 74), // D7/C
            listOf(59, 62, 67, 74, 79, 67, 74, 79), // G/B
            listOf(59, 60, 64, 67, 72, 64, 67, 72), // Cmaj7/B
        )
        val rhNotes = mutableListOf<NoteEvent>()
        val lhNotes = mutableListOf<NoteEvent>()
        bars.forEachIndexed { barIdx, pattern ->
            val barStart = barIdx.toLong() * 1920L
            for (half in 0..1) {
                val halfStart = barStart + half * 960L
                pattern.forEachIndexed { stepIdx, pitch ->
                    val startTick = halfStart + stepIdx * sixteenth
                    val startMs = TempoMap.tickToMs(startTick, tempo, tpq)
                    val endMs = TempoMap.tickToMs(startTick + sixteenth, tempo, tpq)
                    if (stepIdx < 2) {
                        val durTicks = if (stepIdx == 0) 960L else 840L
                        val holdEndMs = TempoMap.tickToMs(startTick + durTicks, tempo, tpq)
                        lhNotes.add(
                            NoteEvent(
                                pitch = pitch,
                                velocity = if (stepIdx == 0) 74 else 68,
                                startTick = startTick,
                                durationTicks = durTicks,
                                startMs = startMs,
                                durationMs = holdEndMs - startMs,
                                channel = 1,
                                trackIndex = 1,
                                fingering = if (stepIdx == 0) 5 else 3,
                            ),
                        )
                    } else {
                        val rhFinger = when (stepIdx) {
                            2, 5 -> 1
                            3, 6 -> 3
                            else -> 5
                        }
                        rhNotes.add(
                            NoteEvent(
                                pitch = pitch,
                                velocity = if (stepIdx == 4 || stepIdx == 7) 78 else 70,
                                startTick = startTick,
                                durationTicks = sixteenth,
                                startMs = startMs,
                                durationMs = endMs - startMs,
                                channel = 0,
                                trackIndex = 0,
                                fingering = rhFinger,
                            ),
                        )
                    }
                }
            }
        }
        val totalTicks = bars.size * 1920L
        return Score(
            title = "Prelude in C (BWV 846)",
            smfFormat = 1,
            ticksPerQuarter = tpq,
            parts = listOf(
                ScorePart(0, "Right Hand", setOf(0), false, rhNotes, HandAssignment.RIGHT),
                ScorePart(1, "Left Hand", setOf(1), false, lhNotes, HandAssignment.LEFT),
            ),
            tempoChanges = tempo,
            timeSignatures = listOf(TimeSigChange(0L, 4, 4)),
            keySignatures = listOf(KeySigChange(0L, 0, false)), // C major
            totalTicks = totalTicks,
            durationMs = TempoMap.tickToMs(totalTicks, tempo, tpq),
        )
    }

    /**
     * Ludwig van Beethoven, Für Elise (WoO 59), opening theme with pickup.
     * Public domain.
     */
    fun buildFurElise(): Score {
        val tpq = 480
        val s = 120L // sixteenth
        val e = 240L // eighth
        val tempo = TempoMap.build(listOf(0L to 909_091), tpq) // quarter=66 (eighth=132)
        val rhEvents = listOf(
            // Pickup (240 ticks)
            Triple(76, s, 5), Triple(75, s, 4),
            // Bar 1 (720 ticks: E5 B4 D5 C5 ... E5 D#5 wait—opening bar has E5 D#5 E5 B4 D5 C5)
            Triple(76, s, 5), Triple(75, s, 4), Triple(76, s, 5), Triple(71, s, 2), Triple(74, s, 4), Triple(72, s, 3),
            // Bar 2 (720 ticks: A4 eighth + sixteenth rest + C4 E4 A4)
            Triple(69, e, 1), Triple(-1, s, 0), Triple(60, s, 1), Triple(64, s, 2), Triple(69, s, 4),
            // Bar 3 (720 ticks: B4 eighth + sixteenth rest + E4 G#4 B4)
            Triple(71, e, 5), Triple(-1, s, 0), Triple(64, s, 1), Triple(68, s, 2), Triple(71, s, 4),
            // Bar 4 (720 ticks: C5 eighth + sixteenth rest + E4 E5 D#5)
            Triple(72, e, 5), Triple(-1, s, 0), Triple(64, s, 1), Triple(76, s, 5), Triple(75, s, 4),
            // Bar 5 (720 ticks: E5 D#5 E5 B4 D5 C5)
            Triple(76, s, 5), Triple(75, s, 4), Triple(76, s, 5), Triple(71, s, 2), Triple(74, s, 4), Triple(72, s, 3),
            // Bar 6 (720 ticks: A4 eighth + sixteenth rest + C4 E4 A4)
            Triple(69, e, 1), Triple(-1, s, 0), Triple(60, s, 1), Triple(64, s, 2), Triple(69, s, 4),
            // Bar 7 (720 ticks: B4 eighth + sixteenth rest + E4 C5 B4)
            Triple(71, e, 5), Triple(-1, s, 0), Triple(64, s, 1), Triple(72, s, 5), Triple(71, s, 4),
            // Bar 8 (720 ticks: resolved A4 dotted quarter)
            Triple(69, 720L, 3),
        )
        val rhNotes = buildSequentialNotes(rhEvents, tempo, tpq, channel = 0, trackIndex = 0, velocity = 80)

        // LH accompaniment starts on bar 2 (tick 960L)
        val lhBars = listOf(
            960L to listOf(45, 52, 57),  // Am: A2 E3 A3
            1680L to listOf(40, 52, 56), // E:  E2 E3 G#3
            2400L to listOf(45, 52, 57), // Am: A2 E3 A3
            3840L to listOf(45, 52, 57), // Am: A2 E3 A3
            4560L to listOf(40, 52, 56), // E:  E2 E3 G#3
            5280L to listOf(45, 52, 57), // Am: A2 E3 A3
        )
        val lhNotes = lhBars.flatMap { (barTick, pitches) ->
            pitches.mapIndexed { idx, pitch ->
                val startTick = barTick + idx * s
                val startMs = TempoMap.tickToMs(startTick, tempo, tpq)
                val endMs = TempoMap.tickToMs(startTick + s, tempo, tpq)
                NoteEvent(
                    pitch = pitch,
                    velocity = 66,
                    startTick = startTick,
                    durationTicks = s,
                    startMs = startMs,
                    durationMs = endMs - startMs,
                    channel = 1,
                    trackIndex = 1,
                    fingering = when (idx) {
                        0 -> 5
                        1 -> 2
                        else -> 1
                    },
                )
            }
        }
        val boundaries = buildList {
            add(MeasureBoundary(1, 0L, 240L)) // pickup
            for (m in 2..9) {
                add(MeasureBoundary(m, 240L + (m - 2) * 720L, 720L))
            }
        }
        val totalTicks = 240L + 8L * 720L
        return Score(
            title = "Für Elise (WoO 59)",
            smfFormat = 1,
            ticksPerQuarter = tpq,
            parts = listOf(
                ScorePart(0, "Right Hand", setOf(0), false, rhNotes, HandAssignment.RIGHT),
                ScorePart(1, "Left Hand", setOf(1), false, lhNotes, HandAssignment.LEFT),
            ),
            tempoChanges = tempo,
            timeSignatures = listOf(TimeSigChange(0L, 3, 8)),
            keySignatures = listOf(KeySigChange(0L, 0, true)), // A minor
            measureBoundaries = boundaries,
            totalTicks = totalTicks,
            durationMs = TempoMap.tickToMs(totalTicks, tempo, tpq),
        )
    }

    private fun buildSequentialNotes(
        events: List<Triple<Int, Long, Int>>,
        tempo: List<TempoChange>,
        tpq: Int,
        channel: Int,
        trackIndex: Int,
        velocity: Int,
    ): List<NoteEvent> {
        var tick = 0L
        val out = mutableListOf<NoteEvent>()
        for ((pitch, durTicks, finger) in events) {
            if (pitch >= 0) {
                val startMs = TempoMap.tickToMs(tick, tempo, tpq)
                val endMs = TempoMap.tickToMs(tick + durTicks, tempo, tpq)
                out.add(
                    NoteEvent(
                        pitch = pitch,
                        velocity = velocity,
                        startTick = tick,
                        durationTicks = durTicks,
                        startMs = startMs,
                        durationMs = endMs - startMs,
                        channel = channel,
                        trackIndex = trackIndex,
                        fingering = finger.takeIf { it in 1..5 },
                    ),
                )
            }
            tick += durTicks
        }
        return out
    }
}
