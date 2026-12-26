package dev.daz.pianotrainer.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Instrument family grouping for the built-in voice picker modal.
 */
enum class InstrumentFamily(val displayName: String) {
    PIANO("Acoustic Piano"),
    ELECTRIC_PIANO("Electric Piano"),
    ORGAN("Organ"),
}

/**
 * Selectable synthesis voice for the built-in offline playback engine.
 */
enum class PianoVoice(
    val displayName: String,
    val subtitle: String,
    val family: InstrumentFamily,
) {
    PF_SALAMANDER("Salamander", "pfsynth 64-partial physical model", InstrumentFamily.PIANO),
    MDA_PIANO("MDA Piano", "15-keygroup acoustic samples", InstrumentFamily.PIANO),
    RHODES_EP("Rhodes EP", "mda EPiano 3-layer samples + autopan", InstrumentFamily.ELECTRIC_PIANO),
    FM_EPIANO("DX7 FM EP", "4-op 80s FM bell electric piano", InstrumentFamily.ELECTRIC_PIANO),
    ORGAN_PIPE("Pipe Organ", "Cathedral Principal chorus + chiff", InstrumentFamily.ORGAN),
    ORGAN_TONEWHEEL("Tonewheel B3", "9-drawbar Hammond + rotary", InstrumentFamily.ORGAN),
    ;

    fun next(): PianoVoice {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Android stereo [AudioTrack] host wrapping a swappable [PianoSynthEngine] and [StereoAudioEffect].
 * Call [start] before triggering notes and [release] when the owning screen/sheet disposes.
 */
class SimplePianoSynth(
    private val context: Context? = null,
    sampleRate: Int = 44100,
    initialVoice: PianoVoice = PianoVoice.PF_SALAMANDER,
    initialEngine: PianoSynthEngine? = null,
    initialEffect: StereoAudioEffect = FreeverbEffect(sampleRate = sampleRate),
) {
    private val sr = sampleRate

    @Volatile
    private var currentVoice: PianoVoice = initialVoice

    @Volatile
    private var engine: PianoSynthEngine = initialEngine ?: buildEngineForVoice(initialVoice)

    @Volatile
    private var effect: StereoAudioEffect = initialEffect

    @Volatile
    private var reverbOn: Boolean = initialEffect !is BypassEffect

    var voice: PianoVoice
        get() = currentVoice
        set(value) {
            if (value == currentVoice && engine.id == expectedEngineId(value)) return
            currentVoice = value
            setEngine(buildEngineForVoice(value))
        }

    var reverbEnabled: Boolean
        get() = reverbOn
        set(value) {
            if (value == reverbOn) return
            reverbOn = value
            setEffect(if (value) FreeverbEffect(sampleRate = sr) else BypassEffect())
        }

    private fun expectedEngineId(v: PianoVoice): String = when (v) {
        PianoVoice.PF_SALAMANDER -> "pf_salamander"
        PianoVoice.MDA_PIANO -> "mda_concert"
        PianoVoice.RHODES_EP -> "mda_epiano"
        PianoVoice.FM_EPIANO -> "fm_epiano"
        PianoVoice.ORGAN_PIPE -> "organ_pipe"
        PianoVoice.ORGAN_TONEWHEEL -> "organ_tonewheel"
    }

    private fun buildEngineForVoice(v: PianoVoice): PianoSynthEngine = when (v) {
        PianoVoice.PF_SALAMANDER -> {
            val patch = loadPfSalamanderPatch(context)
            if (patch != null) PfPartialEngine(patch = patch, sampleRate = sr)
            else FmEPianoEngine(sampleRate = sr)
        }
        PianoVoice.MDA_PIANO -> {
            val waves = loadMdaWaves(context)
            if (waves != null) MdaPianoEngine(waves = waves, sampleRate = sr)
            else FmEPianoEngine(sampleRate = sr)
        }
        PianoVoice.RHODES_EP -> {
            val waves = loadMdaEPianoWaves(context)
            if (waves != null) MdaEPianoEngine(rawWaves = waves, sampleRate = sr)
            else FmEPianoEngine(sampleRate = sr)
        }
        PianoVoice.FM_EPIANO -> FmEPianoEngine(sampleRate = sr)
        PianoVoice.ORGAN_PIPE -> OrganEngine(sampleRate = sr, mode = OrganEngine.Mode.PIPE)
        PianoVoice.ORGAN_TONEWHEEL -> OrganEngine(sampleRate = sr, mode = OrganEngine.Mode.TONEWHEEL)
    }

    fun setEngine(next: PianoSynthEngine) {
        engine.clear()
        effect.reset()
        engine = next
    }

    fun setEffect(next: StereoAudioEffect) {
        effect.reset()
        effect = next
    }

    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val minBuf = AudioTrack.getMinBufferSize(
            sr,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()

        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
            track?.release()
            running.set(false)
            return
        }

        audioTrack = track
        track.play()
        val frames = 512
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val interleaved = ShortArray(frames * 2)
        var tailBlocks = 0

        worker = Thread({
            try {
                while (running.get()) {
                    val active = engine.renderStereo(left, right)
                    if (active) {
                        tailBlocks = (sr * 1.4f / frames).toInt().coerceAtLeast(16)
                    }
                    if (active || tailBlocks > 0) {
                        if (!active) tailBlocks--
                        effect.process(left, right, frames)
                        for (i in 0 until frames) {
                            val l = tanh(left[i].toDouble() * 0.94)
                            val r = tanh(right[i].toDouble() * 0.94)
                            interleaved[i * 2] = (l * Short.MAX_VALUE).toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort()
                            interleaved[i * 2 + 1] = (r * Short.MAX_VALUE).toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort()
                        }
                        track.write(interleaved, 0, interleaved.size)
                    } else {
                        Thread.sleep(10L)
                    }
                }
            } catch (_: InterruptedException) {
                // Clean shutdown
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                    track.release()
                }
            }
        }, "SimplePianoSynth").apply {
            isDaemon = true
            start()
        }
    }

    fun noteOn(pitch: Int, velocity: Int = 88) {
        if (!running.get()) start()
        engine.noteOn(pitch, velocity)
    }

    fun noteOff(pitch: Int) {
        engine.noteOff(pitch)
    }

    fun setSustainPedal(down: Boolean) {
        engine.setSustainPedal(down)
    }

    fun allNotesOff() {
        engine.allNotesOff()
    }

    /**
     * Immediately stops all sounding notes and clears the reverb tail (e.g. when app backgrounds).
     */
    fun silenceImmediately() {
        engine.clear()
        effect.reset()
        runCatching { audioTrack?.flush() }
    }

    /**
     * Plays a brief C-major arpeggiated chord on the currently active voice so the user
     * can audition voices directly from the voice picker modal.
     */
    fun playAuditionChord() {
        if (!running.get()) start()
        Thread({
            val notes = intArrayOf(48, 60, 64, 67, 72)
            engine.allNotesOff()
            for (n in notes) {
                engine.noteOn(n, 94)
                runCatching { Thread.sleep(55L) }
            }
            runCatching { Thread.sleep(650L) }
            for (n in notes) {
                engine.noteOff(n)
            }
        }, "VoiceAudition").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Plays a short crisp woodblock metronome click (~18ms) on a background AudioTrack write.
     */
    fun playClick(accent: Boolean = false) {
        Thread({
            val clickSr = 44100
            val len = (clickSr * 0.022).toInt()
            val freq = if (accent) 1280.0 else 920.0
            val pcm = ShortArray(len) { i ->
                val env = exp(-i / (clickSr * 0.005))
                val sample = sin(2.0 * PI * freq * i / clickSr) * env * if (accent) 0.52 else 0.34
                (sample * Short.MAX_VALUE).toInt().toShort()
            }
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(clickSr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            }.getOrNull() ?: return@Thread
            runCatching {
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(32L)
                track.stop()
            }
            runCatching { track.release() }
        }, "MetronomeClick").apply {
            isDaemon = true
            start()
        }
    }

    fun release() {
        if (!running.compareAndSet(true, false)) {
            engine.clear()
            effect.reset()
            return
        }
        engine.clear()
        effect.reset()
        worker?.interrupt()
        worker = null
        audioTrack = null
    }

    companion object {
        @Volatile
        private var cachedMdaWaves: ShortArray? = null

        @Volatile
        private var cachedMdaEPianoWaves: ShortArray? = null

        @Volatile
        private var cachedPfPatch: PfPartialEngine.Patch? = null

        /**
         * Pre-loads bundled synth assets into memory off the main thread so the first Play tap
         * and Voice Picker auditions start with zero asset-decode delay.
         */
        fun prewarm(context: Context) {
            loadPfSalamanderPatch(context)
            loadMdaWaves(context)
            loadMdaEPianoWaves(context)
        }

        private fun loadMdaWaves(context: Context?): ShortArray? {
            cachedMdaWaves?.let { return it }
            val appCtx = context?.applicationContext ?: return null
            return synchronized(this) {
                cachedMdaWaves ?: runCatching {
                    appCtx.assets.open(MdaPianoEngine.ASSET_PATH).use { it.readBytes() }
                }.mapCatching { MdaPianoEngine.decodePcmBytes(it) }.getOrNull()?.also {
                    cachedMdaWaves = it
                }
            }
        }

        private fun loadMdaEPianoWaves(context: Context?): ShortArray? {
            cachedMdaEPianoWaves?.let { return it }
            val appCtx = context?.applicationContext ?: return null
            return synchronized(this) {
                cachedMdaEPianoWaves ?: runCatching {
                    appCtx.assets.open(MdaEPianoEngine.ASSET_PATH).use { it.readBytes() }
                }.mapCatching { MdaEPianoEngine.decodePcmBytes(it) }.getOrNull()?.also {
                    cachedMdaEPianoWaves = it
                }
            }
        }

        private fun loadPfSalamanderPatch(context: Context?): PfPartialEngine.Patch? {
            cachedPfPatch?.let { return it }
            val appCtx = context?.applicationContext ?: return null
            return synchronized(this) {
                cachedPfPatch ?: runCatching {
                    appCtx.assets.open(PfPartialEngine.ASSET_PATH).use { it.readBytes() }
                }.mapCatching { PfPartialEngine.decodePatchBytes(it) }.getOrNull()?.also {
                    cachedPfPatch = it
                }
            }
        }
    }
}
