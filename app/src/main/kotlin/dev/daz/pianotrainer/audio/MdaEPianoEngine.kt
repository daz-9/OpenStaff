package dev.daz.pianotrainer.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Pure-Kotlin port of mda EPiano (MIT License: Copyright (c) 2008 Paul Kellett;
 * JUCE port Copyright (c) 2021-2025 M.I. Hollemans).
 *
 * Uses 33 keygroups (11 pitch zones x 3 velocity layers at 32 kHz, `assets/synth/mda_epiano.pcm`),
 * loop crossfading, asymmetric overdrive, treble shelf filter, sustain pedal deferral, and
 * classic suitcase stereo autopan/tremolo LFO.
 */
class MdaEPianoEngine(
    rawWaves: ShortArray,
    override val sampleRate: Int = 44100,
    preset: Preset = Preset.AUTOPAN,
) : PianoSynthEngine {

    data class Preset(
        val id: String,
        val displayName: String,
        val decay: Float,
        val release: Float,
        val hardness: Float,
        val treble: Float,
        val modulation: Float,
        val lfoRate: Float,
        val velCurve: Float,
        val stereoWidth: Float,
        val polyphony: Int,
        val fineTune: Float,
        val randomDetune: Float,
        val overdrive: Float,
    ) {
        companion object {
            val DEFAULT = Preset(
                id = "mda_epiano_default",
                displayName = "Rhodes EP",
                decay = 0.500f, release = 0.500f, hardness = 0.500f, treble = 0.550f,
                modulation = 0.500f, lfoRate = 0.650f, velCurve = 0.250f, stereoWidth = 0.500f,
                polyphony = 28, fineTune = 0.500f, randomDetune = 0.146f, overdrive = 0.120f,
            )
            val AUTOPAN = Preset(
                id = "mda_epiano",
                displayName = "Rhodes EP",
                decay = 0.550f, release = 0.500f, hardness = 0.550f, treble = 0.580f,
                modulation = 0.340f, lfoRate = 0.600f, velCurve = 0.280f, stereoWidth = 0.550f,
                polyphony = 28, fineTune = 0.500f, randomDetune = 0.160f, overdrive = 0.140f,
            )
        }
    }

    override val id: String = preset.id
    override val displayName: String = preset.displayName

    private data class Keygroup(val root: Int, val high: Int, val pos: Int, val end: Int, val loop: Int)

    private class Voice {
        var note: Int = 0
        var delta: Int = 0
        var frac: Int = 0
        var pos: Int = 0
        var end: Int = 0
        var loop: Int = 0
        var env: Float = 0f
        var decay: Float = 0.99f
        var outl: Float = 0f
        var outr: Float = 0f
    }

    private val waves: ShortArray = rawWaves.copyOf().also { buf ->
        // Cross-fade the end and start of each loop for click-free sustain.
        for (k in 0 until 28) {
            var p0 = KEYGROUPS[k].end
            var p1 = KEYGROUPS[k].end - KEYGROUPS[k].loop
            if (p0 >= buf.size || p1 < 0) continue
            var xf = 1.0f
            while (xf > 0.0f && p0 >= 0 && p1 >= 0) {
                buf[p0] = ((1.0f - xf) * buf[p0].toFloat() + xf * buf[p1].toFloat()).toInt().toShort()
                p0--
                p1--
                xf -= 0.02f
            }
        }
    }

    private val lock = Any()
    private val invSr = 1.0f / sampleRate.toFloat()
    private val voices = Array(MAX_VOICES) { Voice() }
    private var numActiveVoices = 0
    private var sustainDown = false
    private val volume = 0.24f

    private val polyphony = preset.polyphony.coerceIn(8, MAX_VOICES)
    private val envDecay = preset.decay
    private val envRelease = preset.release
    private val hardnessOffset = (12.0f * preset.hardness - 6.0f).toInt()
    private val trebleGain = 4.0f * preset.treble * preset.treble - 1.0f
    private val filtCoef = 1.0f - exp(-invSr * (if (preset.treble > 0.5f) 14000.0f else 5000.0f))
    private val modulation = preset.modulation
    private val lmod = modulation + modulation - 1.0f
    private val rmod = if (modulation < 0.5f) -lmod else lmod
    private val lfoRate = 6.283f * invSr * exp(6.22f * preset.lfoRate - 2.61f)
    private val velocitySensitivity: Float = run {
        var v = 1.0f + preset.velCurve + preset.velCurve
        if (preset.velCurve < 0.25f) v -= 0.75f - 3.0f * preset.velCurve
        v
    }
    private val width = 0.03f * preset.stereoWidth
    private val fine = preset.fineTune - 0.5f
    private val randomDetune = 0.077f * (preset.randomDetune * 50.0f) * (preset.randomDetune * 50.0f) * 0.0004f
    private val overdrive = 1.8f * preset.overdrive

    private var filtL = 0f
    private var filtR = 0f
    private var lfo0 = 0f
    private var lfo1 = 1f

    fun activeVoiceCount(): Int = synchronized(lock) { numActiveVoices }

    override fun noteOn(pitch: Int, velocity: Int) {
        val clampedVel = velocity.coerceIn(1, 127)
        val clampedNote = pitch.coerceIn(12, 108)

        synchronized(lock) {
            if (numActiveVoices == 0 && modulation > 0.5f) {
                lfo0 = -0.7071f
                lfo1 = 0.7071f
            }

            val vl: Int = if (numActiveVoices < polyphony) {
                numActiveVoices++
            } else {
                var quietest = 0
                var minEnv = 99.0f
                for (v in 0 until polyphony) {
                    if (voices[v].env < minEnv) {
                        minEnv = voices[v].env
                        quietest = v
                    }
                }
                quietest
            }

            val k = (clampedNote - 60) * (clampedNote - 60)
            val r = randomDetune * ((k % 13).toFloat() - 6.5f)
            var semitones = fine + r

            var kg = 0
            while (kg + 3 < KEYGROUPS.size && clampedNote > (KEYGROUPS[kg].high + hardnessOffset)) {
                kg += 3
            }
            semitones += (clampedNote - KEYGROUPS[kg].root).toFloat()
            val step = 32000.0f * invSr * exp(0.05776226505f * semitones)

            // 3 velocity layers per pitch zone
            if (clampedVel > 48 && kg + 1 < KEYGROUPS.size) kg++
            if (clampedVel > 80 && kg + 1 < KEYGROUPS.size) kg++
            val group = KEYGROUPS[kg]

            val voice = voices[vl]
            voice.delta = (65536.0f * step).toInt().coerceAtLeast(1)
            voice.frac = 0
            voice.pos = group.pos.coerceIn(0, (waves.size - 2).coerceAtLeast(0))
            voice.end = (group.end - 1).coerceIn(voice.pos, (waves.size - 2).coerceAtLeast(0))
            voice.loop = group.loop.coerceAtLeast(1)
            voice.note = clampedNote

            val w = width * (clampedNote - 60).toFloat()
            voice.outr = volume * (1.0f + w)
            voice.outl = volume * (1.0f - w)

            var startEnv = (3.0f + 2.0f * velocitySensitivity) * (0.0078f * clampedVel).pow(velocitySensitivity)
            if (clampedNote > 60) startEnv *= exp(0.01f * (60 - clampedNote).toFloat())
            voice.env = startEnv

            val decayNote = clampedNote.coerceAtLeast(44)
            voice.decay = exp(-invSr * exp(-1.0f + 0.03f * decayNote.toFloat() - 2.0f * envDecay))
        }
    }

    override fun noteOff(pitch: Int) {
        synchronized(lock) {
            releaseNoteLocked(pitch)
        }
    }

    override fun setSustainPedal(down: Boolean) {
        synchronized(lock) {
            sustainDown = down
            if (!down) {
                releaseNoteLocked(SUSTAIN_NOTE)
            }
        }
    }

    override fun allNotesOff() {
        synchronized(lock) {
            sustainDown = false
            for (v in 0 until numActiveVoices) {
                voices[v].decay = 0.99f
            }
        }
    }

    override fun clear() {
        synchronized(lock) {
            numActiveVoices = 0
            sustainDown = false
            filtL = 0f
            filtR = 0f
            lfo0 = 0f
            lfo1 = 1f
        }
    }

    private fun releaseNoteLocked(note: Int) {
        for (v in 0 until numActiveVoices) {
            val voice = voices[v]
            if (voice.note == note) {
                if (!sustainDown) {
                    val effectiveNote = if (note == SUSTAIN_NOTE) 60 else note
                    voice.decay = exp(-invSr * exp(2.0f + 0.017f * effectiveNote.toFloat() - 2.0f * envRelease))
                } else {
                    voice.note = SUSTAIN_NOTE
                }
            }
        }
    }

    override fun renderStereo(left: FloatArray, right: FloatArray): Boolean {
        val frames = minOf(left.size, right.size)
        if (waves.size < 2) {
            left.fill(0f, 0, frames)
            right.fill(0f, 0, frames)
            return false
        }

        synchronized(lock) {
            if (numActiveVoices == 0) {
                left.fill(0f, 0, frames)
                right.fill(0f, 0, frames)
                return false
            }

            var anyAudible = false
            for (i in 0 until frames) {
                var l = 0f
                var r = 0f
                for (v in 0 until numActiveVoices) {
                    val voice = voices[v]
                    voice.frac += voice.delta
                    voice.pos += voice.frac ushr 16
                    voice.frac = voice.frac and 0xFFFF
                    if (voice.pos > voice.end) voice.pos -= voice.loop
                    if (voice.pos < 0 || voice.pos + 1 >= waves.size) continue

                    val s0 = waves[voice.pos].toInt()
                    val s1 = waves[voice.pos + 1].toInt()
                    val interp = s0 + ((voice.frac * (s1 - s0)) shr 16)
                    var x = voice.env * (interp / 32768.0f)
                    voice.env *= voice.decay

                    if (x > 0.0f) {
                        x -= overdrive * x * x
                        if (x < -voice.env) x = -voice.env
                    }
                    l += voice.outl * x
                    r += voice.outr * x
                }
                if (l < -2.0f || l > 2.0f) l = 0f
                if (r < -2.0f || r > 2.0f) r = 0f

                filtL += filtCoef * (l - filtL)
                filtR += filtCoef * (r - filtR)
                l += trebleGain * (l - filtL)
                r += trebleGain * (r - filtR)

                lfo0 += lfoRate * lfo1
                lfo1 -= lfoRate * lfo0
                l += l * lmod * lfo1
                r += r * rmod * lfo1

                left[i] = l
                right[i] = r
                if (l != 0f || r != 0f) anyAudible = true
            }

            if (abs(filtL) < 1e-10f) filtL = 0f
            if (abs(filtR) < 1e-10f) filtR = 0f

            var v = 0
            while (v < numActiveVoices) {
                if (voices[v].env < SILENCE) {
                    numActiveVoices--
                    if (v < numActiveVoices) {
                        val tmp = voices[v]
                        voices[v] = voices[numActiveVoices]
                        voices[numActiveVoices] = tmp
                    }
                } else {
                    v++
                }
            }
            return anyAudible
        }
    }

    companion object {
        const val ASSET_PATH = "synth/mda_epiano.pcm"
        private const val MAX_VOICES = 32
        private const val SUSTAIN_NOTE = 128
        private const val SILENCE = 0.0001f

        private val KEYGROUPS = arrayOf(
            Keygroup(36, 39, 0, 8476, 4400),
            Keygroup(36, 39, 8477, 16248, 4903),
            Keygroup(36, 39, 16249, 34565, 6398),
            Keygroup(43, 45, 34566, 41384, 3938),
            Keygroup(43, 45, 41385, 45760, 1633),
            Keygroup(43, 45, 45761, 65211, 5245),
            Keygroup(48, 51, 65212, 72897, 2937),
            Keygroup(48, 51, 72898, 78626, 2203),
            Keygroup(48, 51, 78627, 100387, 6368),
            Keygroup(55, 57, 100388, 116297, 10452),
            Keygroup(55, 57, 116298, 127661, 5217),
            Keygroup(55, 57, 127662, 144113, 3099),
            Keygroup(60, 63, 144114, 152863, 4284),
            Keygroup(60, 63, 152864, 173107, 3916),
            Keygroup(60, 63, 173108, 192734, 2937),
            Keygroup(67, 69, 192735, 204598, 4732),
            Keygroup(67, 69, 204599, 218995, 4733),
            Keygroup(67, 69, 218996, 233801, 2285),
            Keygroup(72, 75, 233802, 248011, 4098),
            Keygroup(72, 75, 248012, 265287, 4099),
            Keygroup(72, 75, 265288, 282255, 3609),
            Keygroup(79, 81, 282256, 293776, 2446),
            Keygroup(79, 81, 293777, 312566, 6278),
            Keygroup(79, 81, 312567, 330200, 2283),
            Keygroup(84, 87, 330201, 348889, 2689),
            Keygroup(84, 87, 348890, 365675, 4370),
            Keygroup(84, 87, 365676, 383661, 5225),
            Keygroup(91, 93, 383662, 393372, 2811),
            Keygroup(91, 93, 383662, 393372, 2811),
            Keygroup(91, 93, 393373, 406045, 4522),
            Keygroup(96, 999, 406046, 414486, 2306),
            Keygroup(96, 999, 406046, 414486, 2306),
            Keygroup(96, 999, 414487, 422408, 2169),
        )

        fun decodePcmBytes(bytes: ByteArray): ShortArray {
            val count = bytes.size / 2
            val out = ShortArray(count)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out)
            return out
        }
    }
}
