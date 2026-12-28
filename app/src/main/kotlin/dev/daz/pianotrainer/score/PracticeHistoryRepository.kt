package dev.daz.pianotrainer.score

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists per-score PracticeInsightsTracker stats in context.filesDir/practice_history.json
 * so trouble spots and Practice Coach diagnoses survive leaving a score and app restarts.
 */
class PracticeHistoryRepository(context: Context) {
    private val historyFile = File(context.applicationContext.filesDir, "practice_history.json")

    companion object {
        // Shared across instances so concurrent saves from overlapping coroutines never race on temp/target files.
        private val fileLock = Any()
    }

    fun loadTracker(scoreId: String): PracticeInsightsTracker {
        val tracker = PracticeInsightsTracker()
        synchronized(fileLock) {
            if (!historyFile.exists()) return tracker
            runCatching {
                val root = JSONObject(historyFile.readText(Charsets.UTF_8))
                val obj = root.optJSONObject(scoreId) ?: return tracker
                tracker.importState(
                    totalSteps = obj.optInt("totalSteps", 0),
                    totalMisses = obj.optInt("totalMisses", 0),
                    trebleMisses = obj.optInt("trebleMisses", 0),
                    bassMisses = obj.optInt("bassMisses", 0),
                    substitutions = readSubs(obj.optJSONArray("subs")),
                    transitions = readTransitions(obj.optJSONArray("transitions")),
                    chordSpreadTotalMs = obj.optLong("chordSpreadTotalMs", 0L),
                    chordSpreadSamples = obj.optInt("chordSpreadSamples", 0),
                    handSyncTotalMs = obj.optLong("handSyncTotalMs", 0L),
                    handSyncSamples = obj.optInt("handSyncSamples", 0),
                    chords = readChords(obj.optJSONArray("chords")),
                )
            }
        }
        return tracker
    }

    fun saveTracker(scoreId: String, tracker: PracticeInsightsTracker) {
        saveSnapshot(scoreId, tracker.exportState())
    }

    fun saveSnapshot(scoreId: String, snap: PracticeInsightsTracker.PersistedInsights) {
        synchronized(fileLock) {
            val root = runCatching {
                if (historyFile.exists()) JSONObject(historyFile.readText(Charsets.UTF_8)) else JSONObject()
            }.getOrElse { JSONObject() }

            val obj = JSONObject()
                .put("totalSteps", snap.totalStepsCompleted)
                .put("totalMisses", snap.totalMisses)
                .put("trebleMisses", snap.trebleMisses)
                .put("bassMisses", snap.bassMisses)
                .put("chordSpreadTotalMs", snap.chordSpreadTotalMs)
                .put("chordSpreadSamples", snap.chordSpreadSamples)
                .put("handSyncTotalMs", snap.handSyncTotalMs)
                .put("handSyncSamples", snap.handSyncSamples)
                .put(
                    "subs",
                    JSONArray().apply {
                        for ((k, v) in snap.substitutions) {
                            put(JSONObject().put("exp", k.first).put("prs", k.second).put("cnt", v))
                        }
                    },
                )
                .put(
                    "transitions",
                    JSONArray().apply {
                        for ((k, v) in snap.transitions) {
                            put(
                                JSONObject()
                                    .put("from", k.first)
                                    .put("to", k.second)
                                    .put("misses", v.misses)
                                    .put("totalMs", v.totalMs)
                                    .put("samples", v.timedSamples),
                            )
                        }
                    },
                )
                .put(
                    "chords",
                    JSONArray().apply {
                        for (c in snap.chords) {
                            put(
                                JSONObject()
                                    .put("measure", c.measureNumber)
                                    .put("pitches", JSONArray(c.pitches))
                                    .put("misses", c.misses)
                                    .put("totalMs", c.totalMs)
                                    .put("samples", c.timedSamples),
                            )
                        }
                    },
                )
            root.put(scoreId, obj)

            val tmp = File.createTempFile("practice_history_", ".tmp", historyFile.parentFile)
            try {
                tmp.writeText(root.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(historyFile)) {
                    historyFile.writeText(root.toString(), Charsets.UTF_8)
                }
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        }
    }

    fun loadCrossPieceSummary(): CrossPieceSummary {
        if (!historyFile.exists()) return CrossPieceSummary()
        return runCatching {
            val root = JSONObject(historyFile.readText(Charsets.UTF_8))
            val states = mutableListOf<PracticeInsightsTracker.PersistedInsights>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                states.add(
                    PracticeInsightsTracker.PersistedInsights(
                        totalStepsCompleted = obj.optInt("totalSteps", 0),
                        totalMisses = obj.optInt("totalMisses", 0),
                        trebleMisses = obj.optInt("trebleMisses", 0),
                        bassMisses = obj.optInt("bassMisses", 0),
                        substitutions = readSubs(obj.optJSONArray("subs")),
                        transitions = readTransitions(obj.optJSONArray("transitions")),
                        chordSpreadTotalMs = obj.optLong("chordSpreadTotalMs", 0L),
                        chordSpreadSamples = obj.optInt("chordSpreadSamples", 0),
                        handSyncTotalMs = obj.optLong("handSyncTotalMs", 0L),
                        handSyncSamples = obj.optInt("handSyncSamples", 0),
                    ),
                )
            }
            PracticeInsightsTracker.aggregateCrossPiece(states)
        }.getOrDefault(CrossPieceSummary())
    }

    private fun readSubs(arr: JSONArray?): Map<Pair<Int, Int>, Int> {
        val out = HashMap<Pair<Int, Int>, Int>()
        if (arr == null) return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out[o.optInt("exp") to o.optInt("prs")] = o.optInt("cnt")
        }
        return out
    }

    private fun readTransitions(arr: JSONArray?): Map<Pair<Int, Int>, PracticeInsightsTracker.PersistedTransition> {
        val out = HashMap<Pair<Int, Int>, PracticeInsightsTracker.PersistedTransition>()
        if (arr == null) return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out[o.optInt("from") to o.optInt("to")] = PracticeInsightsTracker.PersistedTransition(
                misses = o.optInt("misses"),
                totalMs = o.optLong("totalMs"),
                timedSamples = o.optInt("samples"),
            )
        }
        return out
    }

    private fun readChords(arr: JSONArray?): List<PracticeInsightsTracker.PersistedChord> {
        val out = ArrayList<PracticeInsightsTracker.PersistedChord>()
        if (arr == null) return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pitchesArr = o.optJSONArray("pitches") ?: continue
            val pitches = ArrayList<Int>(pitchesArr.length())
            for (j in 0 until pitchesArr.length()) {
                pitches.add(pitchesArr.optInt(j))
            }
            out.add(
                PracticeInsightsTracker.PersistedChord(
                    measureNumber = o.optInt("measure"),
                    pitches = pitches,
                    misses = o.optInt("misses"),
                    totalMs = o.optLong("totalMs"),
                    timedSamples = o.optInt("samples"),
                ),
            )
        }
        return out
    }
}
