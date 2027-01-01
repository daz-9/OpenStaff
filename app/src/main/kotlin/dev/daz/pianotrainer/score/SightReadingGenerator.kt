package dev.daz.pianotrainer.score

import kotlin.random.Random

enum class SightReadingLevel(
    val shortLabel: String,
    val subtitle: String,
    val maxSharpsFlats: Int,
    val maxDegreeStep: Int,
    val allowEighths: Boolean,
    val allowDotted: Boolean,
    val defaultBpm: Int,
) {
    LEVEL_1("Lv 1", "C major · whole/half/quarter · steps", maxSharpsFlats = 0, maxDegreeStep = 1, allowEighths = false, allowDotted = false, defaultBpm = 68),
    LEVEL_2("Lv 2", "Up to 1 #/b · half/quarter · thirds", maxSharpsFlats = 1, maxDegreeStep = 2, allowEighths = false, allowDotted = false, defaultBpm = 72),
    LEVEL_3("Lv 3", "Up to 2 #/b · paired 8ths · fourths", maxSharpsFlats = 2, maxDegreeStep = 3, allowEighths = true, allowDotted = false, defaultBpm = 76),
    LEVEL_4("Lv 4", "Up to 4 #/b · 8ths & dotted · sixths", maxSharpsFlats = 4, maxDegreeStep = 5, allowEighths = true, allowDotted = true, defaultBpm = 80),
    ;

    fun subtitleFor(options: NoteNamingOptions): String {
        if (this == LEVEL_1 && options.scheme == NoteNamingScheme.FIXED_DO) {
            return "Do major · whole/half/quarter · steps"
        }
        return subtitle
    }
}

data class SightReadingConfig(
    val level: SightReadingLevel = SightReadingLevel.LEVEL_1,
    val hands: DrillHands = DrillHands.RIGHT,
    val bars: Int = 8,
    val bpm: Int = level.defaultBpm,
    val keySharpsFlats: Int? = null,
    val seed: Long = System.currentTimeMillis(),
)

/**
 * Pure-Kotlin level-scaled sight-reading generator for calm, non-gamified reading & solfège practice.
 * Outputs a standard [Score] so it reuses PracticeScreen, SheetMusicView, and NoteNamingOptions directly.
 */
object SightReadingGenerator {
    private const val TPQ = 480
    private const val BAR_TICKS = TPQ * 4L // 4/4
    private val MAJOR_SCALE_OFFSETS = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val SF_TO_TONIC_PC = mapOf(
        -4 to 8,  // Ab
        -3 to 3,  // Eb
        -2 to 10, // Bb
        -1 to 5,  // F
        0 to 0,   // C
        1 to 7,   // G
        2 to 2,   // D
        3 to 9,   // A
        4 to 4,   // E
    )

    fun build(
        config: SightReadingConfig,
        noteNamingOptions: NoteNamingOptions = NoteNamingOptions(),
    ): Score {
        val rng = Random(config.seed)
        val bars = config.bars.coerceIn(4, 32)
        val maxSf = config.level.maxSharpsFlats
        val keySf = config.keySharpsFlats?.coerceIn(-maxSf, maxSf)
            ?: if (maxSf == 0) 0 else rng.nextInt(-maxSf, maxSf + 1)
        val tonicPc = SF_TO_TONIC_PC[keySf] ?: 0
        val bpm = config.bpm.coerceIn(40, 140)
        val usPerQuarter = (60_000_000.0 / bpm).toInt()
        val tempoChanges = TempoMap.build(listOf(0L to usPerQuarter), TPQ)

        val parts = mutableListOf<ScorePart>()
        if (config.hands == DrillHands.RIGHT || config.hands == DrillHands.BOTH) {
            val rhBase = adjustTonicNear(tonicPc, target = 60) // Near C4
            val rhNotes = generateVoice(
                trackIndex = 0,
                bars = bars,
                tonicPitch = rhBase,
                minDegree = 0,
                maxDegree = 10,
                level = config.level,
                tempoChanges = tempoChanges,
                rng = rng,
                isAccompaniment = false,
            )
            parts.add(
                ScorePart(
                    trackIndex = 0,
                    name = "Right Hand",
                    channels = setOf(0),
                    isPercussion = false,
                    notes = rhNotes,
                    defaultHand = HandAssignment.RIGHT,
                ),
            )
        }
        if (config.hands == DrillHands.LEFT || config.hands == DrillHands.BOTH) {
            val lhBase = adjustTonicNear(tonicPc, target = 48) // Near C3
            val lhTrack = if (config.hands == DrillHands.BOTH) 1 else 0
            val lhNotes = generateVoice(
                trackIndex = lhTrack,
                bars = bars,
                tonicPitch = lhBase,
                minDegree = -3,
                maxDegree = 7,
                level = config.level,
                tempoChanges = tempoChanges,
                rng = rng,
                isAccompaniment = config.hands == DrillHands.BOTH,
            )
            parts.add(
                ScorePart(
                    trackIndex = lhTrack,
                    name = "Left Hand",
                    channels = setOf(lhTrack),
                    isPercussion = false,
                    notes = lhNotes,
                    defaultHand = HandAssignment.LEFT,
                ),
            )
        }

        val keyLabel = formatKeyLabel(tonicPc, keySf, noteNamingOptions)
        val totalTicks = bars * BAR_TICKS
        return Score(
            title = "Sight Reading · $keyLabel Major · ${config.level.shortLabel}",
            smfFormat = 1,
            ticksPerQuarter = TPQ,
            parts = parts,
            tempoChanges = tempoChanges,
            timeSignatures = listOf(TimeSigChange(0L, 4, 4)),
            keySignatures = listOf(KeySigChange(0L, keySf, false)),
            totalTicks = totalTicks,
            durationMs = TempoMap.tickToMs(totalTicks, tempoChanges, TPQ),
        )
    }

    private fun adjustTonicNear(tonicPc: Int, target: Int): Int {
        var pitch = target - (target % 12) + tonicPc
        if (pitch - target > 6) pitch -= 12
        if (target - pitch > 6) pitch += 12
        return pitch
    }

    private fun degreeToMidi(tonicPitch: Int, degree: Int): Int {
        val oct = Math.floorDiv(degree, 7)
        val step = Math.floorMod(degree, 7)
        return (tonicPitch + oct * 12 + MAJOR_SCALE_OFFSETS[step]).coerceIn(21, 108)
    }

    private fun generateVoice(
        trackIndex: Int,
        bars: Int,
        tonicPitch: Int,
        minDegree: Int,
        maxDegree: Int,
        level: SightReadingLevel,
        tempoChanges: List<TempoChange>,
        rng: Random,
        isAccompaniment: Boolean,
    ): List<NoteEvent> {
        val notes = mutableListOf<NoteEvent>()
        var currentDegree = 0 // Start on tonic

        for (bar in 0 until bars) {
            val barStart = bar * BAR_TICKS
            val isFinalBar = bar == bars - 1
            val durations = if (isFinalBar) {
                listOf(BAR_TICKS) // Resolve cleanly on a whole note
            } else if (isAccompaniment) {
                if (rng.nextBoolean()) listOf(BAR_TICKS) else listOf(TPQ * 2L, TPQ * 2L)
            } else {
                generateBarRhythm(level, rng)
            }

            var tickInBar = 0L
            for ((idx, dur) in durations.withIndex()) {
                val isFirstNote = bar == 0 && idx == 0
                val isLastNote = isFinalBar && idx == durations.lastIndex
                currentDegree = when {
                    isFirstNote || isLastNote -> 0 // Anchor start/end on tonic (Do)
                    isAccompaniment -> listOf(0, 2, 4, 3, -3).random(rng) // Calm tonic/subdominant/dominant bass
                    else -> {
                        val delta = rng.nextInt(-level.maxDegreeStep, level.maxDegreeStep + 1)
                        val candidate = currentDegree + delta
                        if (candidate in minDegree..maxDegree) candidate else currentDegree - delta
                    }
                }.coerceIn(minDegree, maxDegree)

                val tick = barStart + tickInBar
                val pitch = degreeToMidi(tonicPitch, currentDegree)
                val startMs = TempoMap.tickToMs(tick, tempoChanges, TPQ)
                val endMs = TempoMap.tickToMs(tick + dur, tempoChanges, TPQ)
                notes.add(
                    NoteEvent(
                        pitch = pitch,
                        velocity = if (isAccompaniment) 72 else 84,
                        startTick = tick,
                        durationTicks = dur,
                        startMs = startMs,
                        durationMs = (endMs - startMs).coerceAtLeast(1.0),
                        channel = trackIndex,
                        trackIndex = trackIndex,
                    ),
                )
                tickInBar += dur
            }
        }
        return notes
    }

    private fun generateBarRhythm(level: SightReadingLevel, rng: Random): List<Long> {
        val result = mutableListOf<Long>()
        var remaining = 4 * TPQ // 4 quarters in 4/4
        while (remaining > 0) {
            val roll = rng.nextInt(100)
            when {
                level == SightReadingLevel.LEVEL_1 && remaining == 4 * TPQ && roll < 20 -> {
                    result.add(4L * TPQ); remaining = 0
                }
                level.allowDotted && remaining >= 2 * TPQ && roll < 25 -> {
                    // Dotted quarter + eighth
                    result.add((TPQ * 3L) / 2L)
                    result.add(TPQ / 2L)
                    remaining -= 2 * TPQ
                }
                level.allowEighths && remaining >= TPQ && roll < 50 -> {
                    // Paired eighth notes
                    result.add(TPQ / 2L)
                    result.add(TPQ / 2L)
                    remaining -= TPQ
                }
                remaining >= 2 * TPQ && roll < 72 -> {
                    // Half note
                    result.add(2L * TPQ)
                    remaining -= 2 * TPQ
                }
                else -> {
                    // Quarter note
                    result.add(TPQ.toLong())
                    remaining -= TPQ
                }
            }
        }
        return result
    }

    private fun formatKeyLabel(tonicPc: Int, keySf: Int, options: NoteNamingOptions): String {
        if (options.scheme == NoteNamingScheme.FIXED_DO) {
            return NotationMapper.formatNoteName(
                midiPitch = 60 + tonicPc,
                sharpsFlats = keySf,
                isMinor = false,
                options = options,
            ).trimEnd { it.isDigit() || it == '-' }
        }
        return when (keySf) {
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
}
