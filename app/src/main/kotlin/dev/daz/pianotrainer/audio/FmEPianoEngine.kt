package dev.daz.pianotrainer.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure-Kotlin 4-operator FM Electric Piano engine (zero sample assets) inspired by the
 * classic 1980s DX7 `E.PIANO 1` architecture:
 *  - Pair A (Body): 1:1 modulator -> carrier with warm velocity-sensitive FM index & long decay
 *  - Pair B (Tine Bell): 14:1 modulator -> detuned carrier with crisp fast-decaying bell chime
 *  - Stereo detuned pair spread + subtle key-scaled panning + sustain pedal (CC 64) deferral
 */
class FmEPianoEngine(
    override val sampleRate: Int = 44100,
    private val maxVoices: Int = 24,
) : PianoSynthEngine {
    override val id: String = "fm_epiano"
    override val displayName: String = "DX7 FM EP"

    private class Voice(
        val pitch: Int,
        val gain: Double,
        val panL: Double,
        val panR: Double,
        var c1Phase: Double = 0.0,
        val c1Inc: Double,
        var m1Phase: Double = 0.0,
        val m1Inc: Double,
        var c2Phase: Double = 0.0,
        val c2Inc: Double,
        var m2Phase: Double = 0.0,
        val m2Inc: Double,
        var c1Env: Double = 1.0,
        val c1Decay: Double,
        var m1Env: Double,
        val m1Decay: Double,
        var c2Env: Double = 1.0,
        val c2Decay: Double,
        var m2Env: Double,
        val m2Decay: Double,
        var ageSamples: Long = 0L,
        var keyHeld: Boolean = true,
        var releasing: Boolean = false,
        var releaseEnv: Double = 1.0,
    )

    private val lock = Any()
    private val voices = ArrayList<Voice>(maxVoices)
    private var sustainDown = false
    private val sr = sampleRate.toDouble()

    fun activeVoiceCount(): Int = synchronized(lock) { voices.size }

    override fun noteOn(pitch: Int, velocity: Int) {
        val clampedPitch = pitch.coerceIn(21, 108)
        val clampedVel = velocity.coerceIn(1, 127)
        val velRatio = clampedVel / 127.0
        val velGain = velRatio.pow(1.25)
        val freqHz = 440.0 * 2.0.pow((clampedPitch - 69) / 12.0)
        val pitchFrac = (clampedPitch - 21) / 87.0
        val twoPi = 2.0 * PI

        // Body pair (1:1 ratio, warm Rhodes-like fundamental)
        val bodyDecaySec = (4.8 * (0.58).pow((clampedPitch - 21) / 48.0)).coerceIn(0.8, 5.5)
        val c1Decay = exp(-4.6 / (bodyDecaySec * sr))
        val m1Index = (0.55 + 2.35 * velRatio.pow(1.4)) * (1.0 - 0.35 * pitchFrac)
        val m1Decay = exp(-4.6 / ((bodyDecaySec * 0.42).coerceIn(0.18, 2.2) * sr))

        // Tine bell pair (14:1 modulator -> slightly detuned +3.5 cents carrier)
        val detuneRatio = 2.0.pow(3.5 / 1200.0)
        val tineHz = freqHz * 14.0
        val tineIndex = if (tineHz < sr * 0.43) (0.25 + 1.45 * velRatio.pow(1.5)) * (1.0 - 0.55 * pitchFrac) else 0.0
        val c2Decay = exp(-4.6 / ((bodyDecaySec * 0.72).coerceIn(0.4, 3.6) * sr))
        val m2Decay = exp(-4.6 / (0.14 * sr))

        val panPos = ((pitchFrac - 0.5) * 0.65).coerceIn(-0.55, 0.55)
        val angle = (panPos + 1.0) * (PI / 4.0)

        val voice = Voice(
            pitch = clampedPitch,
            gain = velGain * 0.28,
            panL = cos(angle),
            panR = sin(angle),
            c1Inc = twoPi * freqHz / sr,
            m1Inc = twoPi * freqHz / sr,
            c2Inc = twoPi * (freqHz * detuneRatio) / sr,
            m2Inc = twoPi * tineHz.coerceAtMost(sr * 0.44) / sr,
            c1Decay = c1Decay,
            m1Env = m1Index,
            m1Decay = m1Decay,
            c2Decay = c2Decay,
            m2Env = tineIndex,
            m2Decay = m2Decay,
        )

        synchronized(lock) {
            voices.removeAll { it.pitch == clampedPitch }
            if (voices.size >= maxVoices) {
                val victimIdx = voices.indices.minWithOrNull(
                    compareBy<Int> { if (voices[it].releasing) 0 else 1 }
                        .thenByDescending { voices[it].ageSamples },
                ) ?: 0
                voices.removeAt(victimIdx)
            }
            voices.add(voice)
        }
    }

    override fun noteOff(pitch: Int) {
        synchronized(lock) {
            for (v in voices) {
                if (v.pitch == pitch) {
                    v.keyHeld = false
                    if (!sustainDown) v.releasing = true
                }
            }
        }
    }

    override fun setSustainPedal(down: Boolean) {
        synchronized(lock) {
            sustainDown = down
            if (!down) {
                for (v in voices) {
                    if (!v.keyHeld) v.releasing = true
                }
            }
        }
    }

    override fun allNotesOff() {
        synchronized(lock) {
            sustainDown = false
            for (v in voices) {
                v.keyHeld = false
                v.releasing = true
            }
        }
    }

    override fun clear() {
        synchronized(lock) {
            voices.clear()
            sustainDown = false
        }
    }

    override fun renderStereo(left: FloatArray, right: FloatArray): Boolean {
        val frames = minOf(left.size, right.size)
        val twoPi = 2.0 * PI
        val attackSamples = (sr * 0.0018).coerceAtLeast(1.0)
        val releaseMult = exp(-5.0 / (sr * 0.16).coerceAtLeast(1.0))
        var anyAudible = false

        synchronized(lock) {
            if (voices.isEmpty()) {
                left.fill(0f, 0, frames)
                right.fill(0f, 0, frames)
                return false
            }

            for (i in 0 until frames) {
                var sumL = 0.0
                var sumR = 0.0
                var idx = 0
                while (idx < voices.size) {
                    val v = voices[idx]
                    if (v.releasing) {
                        v.releaseEnv *= releaseMult
                    }
                    val totalAmp = (v.c1Env + v.c2Env * 0.45) * v.releaseEnv
                    if (totalAmp <= 0.0005 && (v.releasing || v.ageSamples > sr / 10)) {
                        voices.removeAt(idx)
                        continue
                    }

                    val body = sin(v.c1Phase + v.m1Env * sin(v.m1Phase)) * v.c1Env
                    val tine = sin(v.c2Phase + v.m2Env * sin(v.m2Phase)) * v.c2Env * 0.42

                    v.c1Phase += v.c1Inc; if (v.c1Phase >= twoPi) v.c1Phase -= twoPi
                    v.m1Phase += v.m1Inc; if (v.m1Phase >= twoPi) v.m1Phase -= twoPi
                    v.c2Phase += v.c2Inc; if (v.c2Phase >= twoPi) v.c2Phase -= twoPi
                    v.m2Phase += v.m2Inc; if (v.m2Phase >= twoPi) v.m2Phase -= twoPi

                    v.c1Env *= v.c1Decay
                    v.m1Env *= v.m1Decay
                    v.c2Env *= v.c2Decay
                    v.m2Env *= v.m2Decay

                    val atk = if (v.ageSamples < attackSamples) v.ageSamples / attackSamples else 1.0
                    val gate = atk * v.releaseEnv * v.gain
                    // Subtle stereo split between warm body (slightly left/pan) and detuned tine (slightly right/pan)
                    sumL += (body * v.panL + tine * (v.panL * 0.85 + 0.12)) * gate
                    sumR += (body * v.panR + tine * (v.panR * 0.85 + 0.12)) * gate

                    v.ageSamples++
                    idx++
                }

                val outL = sumL.toFloat()
                val outR = sumR.toFloat()
                left[i] = outL
                right[i] = outR
                if (outL != 0f || outR != 0f) anyAudible = true
            }
        }
        return anyAudible
    }
}
