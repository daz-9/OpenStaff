package dev.daz.pianotrainer.score

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class StoredScoreEntry(
    val id: String,
    val title: String,
    val fileName: String,
    val bpm: Int,
    val timeSig: String,
    val keySig: String,
    val partCount: Int,
    val noteCount: Int,
    val measureCount: Int = 0,
    val durationSec: Int,
    val isSample: Boolean = false,
    val lastPracticedMs: Long = 0L,
)

/**
 * Simple local file repository storing imported .mid files in context.filesDir/scores/.
 */
class ScoreRepository(context: Context) {
    private val appContext = context.applicationContext
    private val scoresDir = File(appContext.filesDir, "scores").apply { mkdirs() }
    private val prefs = ScorePrefsRepository(appContext)
    private val scoreCache = ConcurrentHashMap<String, Score>()

    fun listScores(): List<StoredScoreEntry> {
        val samples = BUILTIN_SAMPLES.map { (sampleId, builder) ->
            val base = builder()
            val titled = base.copy(title = prefs.loadTitleOverride(sampleId) ?: base.title)
            scoreCache[sampleId] = titled
            titled.toEntry(
                id = sampleId,
                fileName = "built-in",
                isSample = true,
            )
        }
        val supportedExts = setOf("mid", "midi", "musicxml", "xml", "mxl", "mscz", "mscx")
        val imported = scoresDir.listFiles { f -> f.extension.lowercase() in supportedExts }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching {
                    val rawFallback = file.nameWithoutExtension.substringAfter('_', file.nameWithoutExtension)
                    val fallback = prettifyScoreTitle(rawFallback)
                    val score = scoreCache[file.name] ?: parseFile(file, fallback)
                    val displayTitle = prefs.loadTitleOverride(file.name) ?: prettifyScoreTitle(score.title)
                    val titled = score.copy(title = displayTitle)
                    scoreCache[file.name] = titled
                    titled.toEntry(
                        id = file.name,
                        fileName = file.name,
                        isSample = false,
                    )
                }.getOrNull()
            }
        return samples + imported
    }

    fun importFromUri(uri: Uri): Result<StoredScoreEntry> = runCatching {
        val displayName = resolveDisplayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "imported.mid"
        val rawExt = displayName.substringAfterLast('.', "").lowercase()
        val cleanBase = displayName
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .take(48)
            .ifBlank { "score" }

        val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Could not read selected file")
        val ext = detectExtension(bytes, rawExt)
        val score = parseBytes(bytes, ext, prettifyScoreTitle(cleanBase))

        val uniqueFile = File(scoresDir, "${UUID.randomUUID().toString().take(8)}_$cleanBase.$ext")
        uniqueFile.writeBytes(bytes)
        val titled = score.copy(title = prettifyScoreTitle(score.title))
        scoreCache[uniqueFile.name] = titled
        titled.toEntry(id = uniqueFile.name, fileName = uniqueFile.name, isSample = false)
    }

    private fun safeScoreFile(id: String): File {
        val cleanName = File(id).name
        require(cleanName == id && cleanName.isNotBlank() && !cleanName.contains("..")) {
            "Invalid score id"
        }
        return File(scoresDir, cleanName)
    }

    fun loadScore(id: String): Score {
        scoreCache[id]?.let { cached ->
            val override = prefs.loadTitleOverride(id)
            return if (override != null && cached.title != override) cached.copy(title = override) else cached
        }
        val builtInBuilder = BUILTIN_SAMPLES.firstOrNull { it.first == id }?.second
        val base = if (builtInBuilder != null) {
            builtInBuilder()
        } else {
            val file = safeScoreFile(id)
            val fallback = prettifyScoreTitle(file.nameWithoutExtension.substringAfter('_', file.nameWithoutExtension))
            parseFile(file, fallback)
        }
        val override = prefs.loadTitleOverride(id)
        val result = if (override != null) base.copy(title = override) else base.copy(title = prettifyScoreTitle(base.title))
        scoreCache[id] = result
        return result
    }

    fun renameScore(id: String, newTitle: String) {
        prefs.saveTitleOverride(id, newTitle)
        scoreCache[id]?.let { scoreCache[id] = it.copy(title = newTitle) }
    }

    private fun parseFile(file: File, fallbackTitle: String): Score =
        parseBytes(file.readBytes(), file.extension.lowercase(), fallbackTitle)

    private fun detectExtension(bytes: ByteArray, rawExt: String): String {
        val known = setOf("mid", "midi", "musicxml", "xml", "mxl", "mscz", "mscx")
        if (rawExt in known) return rawExt
        if (bytes.size >= 4 && bytes[0] == 'M'.code.toByte() && bytes[1] == 'T'.code.toByte() && bytes[2] == 'h'.code.toByte() && bytes[3] == 'd'.code.toByte()) {
            return "mid"
        }
        if (MuseScoreImporter.looksLikeZip(bytes)) {
            return if (MuseScoreImporter.zipContainsMscx(bytes)) "mscz" else "mxl"
        }
        val head = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
        if ("<museScore" in head) return "mscx"
        if ("<score-partwise" in head || "<?xml" in head) return "musicxml"
        return "mid"
    }

    private fun parseBytes(bytes: ByteArray, ext: String, fallbackTitle: String): Score = when (ext) {
        "mscz" -> MuseScoreImporter.import(bytes, isCompressedMscz = true, fallbackTitle = fallbackTitle)
        "mscx" -> MuseScoreImporter.import(bytes, isCompressedMscz = false, fallbackTitle = fallbackTitle)
        "mxl" -> MusicXmlImporter.import(bytes, isCompressedMxl = true, fallbackTitle = fallbackTitle)
        "musicxml", "xml" -> MusicXmlImporter.import(bytes, isCompressedMxl = false, fallbackTitle = fallbackTitle)
        else -> MidiFileImporter.import(bytes, fallbackTitle = fallbackTitle)
    }

    fun deleteScore(id: String) {
        if (BUILTIN_SAMPLES.any { it.first == id }) return
        scoreCache.remove(id)
        runCatching { safeScoreFile(id).delete() }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }

    private fun Score.toEntry(id: String, fileName: String, isSample: Boolean): StoredScoreEntry {
        val key = initialKeySignature
        val keyLabel = formatKeySignature(key.sharpsFlats, key.isMinor)
        return StoredScoreEntry(
            id = id,
            title = title,
            fileName = fileName,
            bpm = initialBpm.toInt(),
            timeSig = "${initialTimeSignature.numerator}/${initialTimeSignature.denominator}",
            keySig = keyLabel,
            partCount = parts.size,
            noteCount = parts.sumOf { it.noteCount },
            measureCount = measureCount,
            durationSec = (durationMs / 1000.0).toInt(),
            isSample = isSample,
            lastPracticedMs = prefs.loadLastOpenedAt(id),
        )
    }

    companion object {
        const val SAMPLE_ID = "__sample_ode_to_joy__"
        const val SAMPLE_MINUET_G_ID = "__sample_minuet_in_g__"
        const val SAMPLE_PRELUDE_C_ID = "__sample_prelude_in_c__"
        const val SAMPLE_FUR_ELISE_ID = "__sample_fur_elise__"

        private val BUILTIN_SAMPLES: List<Pair<String, () -> Score>> = listOf(
            SAMPLE_ID to SampleScoreFactory::buildOdeToJoy,
            SAMPLE_MINUET_G_ID to SampleScoreFactory::buildMinuetInG,
            SAMPLE_PRELUDE_C_ID to SampleScoreFactory::buildPreludeInC,
            SAMPLE_FUR_ELISE_ID to SampleScoreFactory::buildFurElise,
        )

        private val MAJOR_KEYS = arrayOf(
            "Cb", "Gb", "Db", "Ab", "Eb", "Bb", "F",
            "C",
            "G", "D", "A", "E", "B", "F#", "C#",
        )
        private val MINOR_KEYS = arrayOf(
            "Abm", "Ebm", "Bbm", "Fm", "Cm", "Gm", "Dm",
            "Am",
            "Em", "Bm", "F#m", "C#m", "G#m", "D#m", "A#m",
        )

        fun formatKeySignature(sharpsFlats: Int, isMinor: Boolean): String {
            val idx = (sharpsFlats + 7).coerceIn(0, 14)
            return if (isMinor) MINOR_KEYS[idx] else MAJOR_KEYS[idx]
        }

        private val EXT_SUFFIX_REGEX = Regex("\\.(mid|midi|mxl|musicxml|xml|mscz|mscx)$", RegexOption.IGNORE_CASE)
        private val SEPARATOR_REGEX = Regex("[_]+")
        private val MULTISPACE_REGEX = Regex("\\s+")

        /**
         * Cleans raw imported filenames (e.g. `Fur_Elise__Easy_Ver__`, `waltz-in-a-minor.mxl`)
         * into readable score titles without altering normal punctuated titles.
         */
        fun prettifyScoreTitle(raw: String): String {
            val noExt = raw.trim().replace(EXT_SUFFIX_REGEX, "")
            val hasRawSeparators = '_' in noExt || (' ' !in noExt && '-' in noExt)
            val cleaned = if (hasRawSeparators) {
                noExt.replace(SEPARATOR_REGEX, " ")
                    .let { if (' ' !in noExt) it.replace('-', ' ') else it }
            } else {
                noExt
            }
            return cleaned.replace(MULTISPACE_REGEX, " ").trim().ifBlank { raw.trim().ifBlank { "Untitled Score" } }
        }
    }
}
