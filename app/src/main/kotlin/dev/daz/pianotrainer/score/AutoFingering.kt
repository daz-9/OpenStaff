package dev.daz.pianotrainer.score

import dev.daz.pianotrainer.midi.MidiConstants
import kotlin.math.abs

/**
 * Pure-Kotlin cost-based piano fingering heuristic (dynamic programming) used as a fallback
 * when a score (e.g. a .mid file) does not include engraved MusicXML <fingering> tags.
 *
 * Improvements over naive sequential DP:
 * - Groups simultaneous chord notes and assigns strictly distinct, ergonomically spaced fingers.
 * - Differentiates thumb (1) vs pinky (5) black-key penalties and discourages awkward thumb-on-black crossings.
 * - Uses anatomical finger-pair comfort spans (e.g., 1–2 reaches wider than 3–4 or 4–5).
 * - Encourages alternating fingers on fast repeated notes.
 * - Relaxes transition costs across rests/phrase gaps so hand position resets naturally.
 *
 * Never overwrites explicit fingerings already present on a NoteEvent.
 */
object AutoFingering {

    fun applyIfMissing(score: Score, splitPoint: Int = 60): Score {
        val updatedParts = score.parts.map { part ->
            if (part.isPercussion || part.notes.isEmpty()) return@map part
            val filled = if (part.defaultHand == HandAssignment.BOTH) {
                val (lh, rh) = part.notes.partition { it.pitch < splitPoint }
                (assignForNotes(lh, isLeftHand = true) + assignForNotes(rh, isLeftHand = false))
                    .sortedWith(compareBy<NoteEvent> { it.startTick }.thenBy { it.pitch })
            } else {
                assignForNotes(part.notes, isLeftHand = part.defaultHand == HandAssignment.LEFT)
            }
            part.copy(notes = filled)
        }
        return score.copy(parts = updatedParts)
    }

    /**
     * Computes a purely visual fingering lookup keyed by (trackIndex, startTick, pitch)
     * so toggling auto-fingering never has to rebuild NotationMapper or PracticeEngine.
     */
    fun overlayFor(score: Score, splitPoint: Int = 60): Map<Triple<Int, Long, Int>, Int> {
        val map = HashMap<Triple<Int, Long, Int>, Int>()
        for (part in score.parts) {
            if (part.isPercussion || part.notes.isEmpty()) continue
            val filled = if (part.defaultHand == HandAssignment.BOTH) {
                val (lh, rh) = part.notes.partition { it.pitch < splitPoint }
                assignForNotes(lh, isLeftHand = true) + assignForNotes(rh, isLeftHand = false)
            } else {
                assignForNotes(part.notes, isLeftHand = part.defaultHand == HandAssignment.LEFT)
            }
            for (note in filled) {
                val f = note.fingering ?: continue
                map[Triple(note.trackIndex, note.startTick, note.pitch)] = f
            }
        }
        return map
    }

    fun assignForNotes(
        notes: List<NoteEvent>,
        isLeftHand: Boolean,
    ): List<NoteEvent> {
        if (notes.isEmpty()) return notes
        // Fast path: if every note already has explicit fingering, leave untouched.
        if (notes.all { it.fingering != null }) return notes

        // Group notes by startTick while preserving original indices so output order is unchanged.
        val indexed = notes.mapIndexed { idx, note -> idx to note }
            .sortedWith(compareBy<Pair<Int, NoteEvent>> { it.second.startTick }.thenBy { it.second.pitch })

        val groups = ArrayList<List<Pair<Int, NoteEvent>>>()
        var start = 0
        while (start < indexed.size) {
            val tick = indexed[start].second.startTick
            var end = start + 1
            while (end < indexed.size && indexed[end].second.startTick == tick) {
                end++
            }
            groups.add(indexed.subList(start, end))
            start = end
        }

        // Precompute candidate fingerings per group:
        // - Single note: up to 5 candidates (1..5), or locked to explicit fingering.
        // - Chord (2+ notes): best ergonomic strictly-ordered assignment(s), avoiding duplicate fingers.
        val groupCandidates = ArrayList<List<IntArray>>(groups.size)
        for (group in groups) {
            if (group.size == 1) {
                val fixed = group[0].second.fingering
                val cands = if (fixed != null && fixed in 1..5) {
                    listOf(intArrayOf(fixed))
                } else {
                    (1..5).map { intArrayOf(it) }
                }
                groupCandidates.add(cands)
            } else {
                groupCandidates.add(listOf(assignChordFingerings(group.map { it.second }, isLeftHand)))
            }
        }

        val gCount = groups.size
        val dp = Array(gCount) { i -> DoubleArray(groupCandidates[i].size) { Double.POSITIVE_INFINITY } }
        val prev = Array(gCount) { i -> IntArray(groupCandidates[i].size) { -1 } }

        // Initialize first group.
        for (c in groupCandidates[0].indices) {
            dp[0][c] = groupSingleCost(groups[0].map { it.second }, groupCandidates[0][c])
        }

        // Fill DP table across time groups.
        for (i in 1 until gCount) {
            val prevNotes = groups[i - 1].map { it.second }
            val curNotes = groups[i].map { it.second }
            val gapMs = (curNotes.first().startMs - (prevNotes.first().startMs + prevNotes.maxOf { it.durationMs }))
                .coerceAtLeast(0.0)
            val onsetDeltaMs = (curNotes.first().startMs - prevNotes.first().startMs).coerceAtLeast(0.0)

            for (cCur in groupCandidates[i].indices) {
                val curFingers = groupCandidates[i][cCur]
                val baseCost = groupSingleCost(curNotes, curFingers)
                var best = Double.POSITIVE_INFINITY
                var bestPrev = -1

                for (cPrev in groupCandidates[i - 1].indices) {
                    if (dp[i - 1][cPrev].isInfinite()) continue
                    val prevFingers = groupCandidates[i - 1][cPrev]
                    val trans = groupTransitionCost(
                        prevNotes = prevNotes,
                        prevFingers = prevFingers,
                        curNotes = curNotes,
                        curFingers = curFingers,
                        isLeftHand = isLeftHand,
                        gapMs = gapMs,
                        onsetDeltaMs = onsetDeltaMs,
                    )
                    val total = dp[i - 1][cPrev] + trans + baseCost
                    if (total < best) {
                        best = total
                        bestPrev = cPrev
                    }
                }
                dp[i][cCur] = best
                prev[i][cCur] = bestPrev
            }
        }

        // Backtrack best path.
        var bestLast = 0
        var bestScore = Double.POSITIVE_INFINITY
        for (c in groupCandidates[gCount - 1].indices) {
            if (dp[gCount - 1][c] < bestScore) {
                bestScore = dp[gCount - 1][c]
                bestLast = c
            }
        }

        val chosenByIndex = IntArray(notes.size)
        var curCand = bestLast
        for (i in gCount - 1 downTo 0) {
            val fingers = groupCandidates[i][curCand]
            val group = groups[i]
            for (k in group.indices) {
                chosenByIndex[group[k].first] = fingers[k]
            }
            curCand = prev[i][curCand].takeIf { it >= 0 } ?: 0
        }

        return notes.mapIndexed { idx, note ->
            if (note.fingering != null) note else note.copy(fingering = chosenByIndex[idx])
        }
    }

    /**
     * Picks strictly ordered, distinct fingers for a simultaneous chord (notes sorted ascending by pitch).
     * For chords with >5 notes, gracefully clamps repeated outer fingers.
     */
    private fun assignChordFingerings(chordNotes: List<NoteEvent>, isLeftHand: Boolean): IntArray {
        val m = chordNotes.size
        if (m > 5) {
            return IntArray(m) { idx ->
                val scaled = ((idx.toDouble() / (m - 1)) * 4.0).toInt().coerceIn(0, 4)
                val base = scaled + 1
                chordNotes[idx].fingering?.takeIf { it in 1..5 } ?: if (isLeftHand) 6 - base else base
            }
        }

        // Enumerate strictly increasing (RH) or strictly decreasing (LH) finger assignments.
        val bestFingers = IntArray(m)
        var bestCost = Double.POSITIVE_INFINITY
        val working = IntArray(m)

        fun search(idx: Int, prevFinger: Int) {
            if (idx == m) {
                var cost = groupSingleCost(chordNotes, working)
                for (k in 1 until m) {
                    val fLow = working[k - 1]
                    val fHigh = working[k]
                    val semitones = chordNotes[k].pitch - chordNotes[k - 1].pitch
                    cost += pairSpanPenalty(fLow, fHigh, semitones)
                }
                // Mild preference for using thumb and pinky cleanly on outer chord edges when span is wide.
                val totalSpan = chordNotes.last().pitch - chordNotes.first().pitch
                if (totalSpan >= 7) {
                    val outerSpan = abs(working.last() - working.first())
                    cost += (4 - outerSpan) * 1.1
                }
                if (cost < bestCost) {
                    bestCost = cost
                    System.arraycopy(working, 0, bestFingers, 0, m)
                }
                return
            }

            val fixed = chordNotes[idx].fingering?.takeIf { it in 1..5 }
            val candidates = if (fixed != null) {
                listOf(fixed)
            } else {
                if (isLeftHand) {
                    val maxF = if (idx == 0) 5 else prevFinger - 1
                    (maxF downTo 1).toList()
                } else {
                    val minF = if (idx == 0) 1 else prevFinger + 1
                    (minF..5).toList()
                }
            }

            for (f in candidates) {
                if (fixed == null && idx > 0) {
                    val validOrder = if (isLeftHand) f < prevFinger else f > prevFinger
                    if (!validOrder) continue
                }
                working[idx] = f
                search(idx + 1, f)
            }
        }

        search(0, if (isLeftHand) 6 else 0)
        if (bestCost.isInfinite()) {
            // Fallback if explicit engraved fingerings violate strict ordering.
            return IntArray(m) { idx ->
                chordNotes[idx].fingering?.takeIf { it in 1..5 } ?: run {
                    val scaled = ((idx.toDouble() / (m - 1).coerceAtLeast(1)) * 4.0).toInt().coerceIn(0, 4)
                    if (isLeftHand) 5 - scaled else scaled + 1
                }
            }
        }
        return bestFingers
    }

    private fun groupSingleCost(notes: List<NoteEvent>, fingers: IntArray): Double {
        var cost = 0.0
        for (i in notes.indices) {
            cost += singleNoteCost(notes[i].pitch, fingers[i])
        }
        return cost
    }

    private fun singleNoteCost(pitch: Int, finger: Int): Double {
        var cost = 0.0
        if (MidiConstants.isBlackKey(pitch)) {
            cost += when (finger) {
                1 -> 2.4 // Thumb on black key is notably more awkward than other fingers.
                5 -> 1.4 // Pinky on black key is mildly awkward.
                else -> 0.0
            }
        }
        // Subtle tie-breaker favoring stable inner fingers (2, 3, 4) over isolated pinky starts.
        if (finger == 5) cost += 0.12
        return cost
    }

    private fun groupTransitionCost(
        prevNotes: List<NoteEvent>,
        prevFingers: IntArray,
        curNotes: List<NoteEvent>,
        curFingers: IntArray,
        isLeftHand: Boolean,
        gapMs: Double,
        onsetDeltaMs: Double,
    ): Double {
        // Phrase/rest reset: after a meaningful silence, hand position can reset naturally.
        val phraseScale = when {
            gapMs >= 650.0 -> 0.12
            gapMs >= 300.0 -> 0.45
            else -> 1.0
        }

        // Single-note to single-note: full melodic biomechanical model.
        if (prevNotes.size == 1 && curNotes.size == 1) {
            return phraseScale * transitionCost(
                prevPitch = prevNotes[0].pitch,
                prevFinger = prevFingers[0],
                curPitch = curNotes[0].pitch,
                curFinger = curFingers[0],
                isLeftHand = isLeftHand,
                onsetDeltaMs = onsetDeltaMs,
            )
        }

        // Chord transition: compare outer edge anchors (low & high notes).
        val lowTrans = transitionCost(
            prevPitch = prevNotes.first().pitch,
            prevFinger = prevFingers.first(),
            curPitch = curNotes.first().pitch,
            curFinger = curFingers.first(),
            isLeftHand = isLeftHand,
            onsetDeltaMs = onsetDeltaMs,
        )
        val highTrans = transitionCost(
            prevPitch = prevNotes.last().pitch,
            prevFinger = prevFingers.last(),
            curPitch = curNotes.last().pitch,
            curFinger = curFingers.last(),
            isLeftHand = isLeftHand,
            onsetDeltaMs = onsetDeltaMs,
        )
        return phraseScale * (lowTrans + highTrans) * 0.5
    }

    private fun transitionCost(
        prevPitch: Int,
        prevFinger: Int,
        curPitch: Int,
        curFinger: Int,
        isLeftHand: Boolean,
        onsetDeltaMs: Double,
    ): Double {
        val pitchDelta = curPitch - prevPitch
        if (pitchDelta == 0) {
            // Fast repeated notes benefit from alternating fingers (e.g., 3-2 or 2-1).
            val isFastRepeat = onsetDeltaMs < 260.0
            return if (isFastRepeat) {
                if (prevFinger == curFinger) 1.8 else 0.35
            } else {
                if (prevFinger == curFinger) 0.4 else 0.85
            }
        }

        // For right hand, ascending pitch prefers increasing finger number (1 -> 5).
        // For left hand, ascending pitch prefers decreasing finger number (5 -> 1).
        val fingerDelta = if (isLeftHand) prevFinger - curFinger else curFinger - prevFinger
        val absPitch = abs(pitchDelta)
        val sameDirection = (pitchDelta > 0 && fingerDelta > 0) || (pitchDelta < 0 && fingerDelta < 0)
        val prevBlack = MidiConstants.isBlackKey(prevPitch)
        val curBlack = MidiConstants.isBlackKey(curPitch)

        return when {
            fingerDelta == 0 -> absPitch * 1.4 + 3.0 // Sliding same finger to new note is awkward.
            !sameDirection -> {
                val usesThumb = prevFinger == 1 || curFinger == 1
                val otherFinger = if (prevFinger == 1) curFinger else prevFinger
                if (usesThumb && absPitch <= 4) {
                    var cost = when (otherFinger) {
                        3 -> 1.15 // Classic smooth scale tuck/cross (1-2-3-1)
                        4 -> 1.35 // Classic 4-finger scale tuck/cross (1-2-3-4-1)
                        2 -> 1.95 // Tighter tuck (1-2-1)
                        else -> 3.6 // Thumb crossing over/under pinky is awkward
                    }
                    // Discourage thumb tucking onto or off a black key across a white key.
                    val thumbOnBlack = (prevFinger == 1 && prevBlack && !curBlack) ||
                        (curFinger == 1 && curBlack && !prevBlack)
                    if (thumbOnBlack) cost += 2.2
                    cost
                } else {
                    6.5 + absPitch * 0.85
                }
            }
            else -> pairSpanPenalty(prevFinger, curFinger, absPitch)
        }
    }

    /**
     * Anatomical comfort/max semitone span penalty between any two fingers.
     * Thumb pairs (1–2, 1–3, ...) stretch comfortably much wider than outer pairs (3–4, 4–5).
     */
    private fun pairSpanPenalty(f1: Int, f2: Int, semitones: Int): Double {
        val lo = minOf(f1, f2)
        val hi = maxOf(f1, f2)
        if (lo == hi) return semitones * 1.4 + 3.0

        val comfortSpan = when (lo to hi) {
            1 to 2 -> 3.0
            1 to 3 -> 5.0
            1 to 4 -> 7.0
            1 to 5 -> 9.0
            2 to 3 -> 2.0
            2 to 4 -> 4.0
            2 to 5 -> 6.0
            3 to 4 -> 2.0
            3 to 5 -> 4.0
            4 to 5 -> 2.0
            else -> abs(hi - lo) * 2.0
        }
        val maxEasySpan = when (lo to hi) {
            1 to 2 -> 6
            1 to 3 -> 9
            1 to 4 -> 11
            1 to 5 -> 13
            2 to 3 -> 4
            2 to 4 -> 6
            2 to 5 -> 8
            3 to 4 -> 3
            3 to 5 -> 6
            4 to 5 -> 4
            else -> abs(hi - lo) * 2 + 2
        }

        val diff = abs(semitones - comfortSpan)
        val overStretch = (semitones - maxEasySpan).coerceAtLeast(0)
        return diff * 0.65 + overStretch * 2.2
    }
}
