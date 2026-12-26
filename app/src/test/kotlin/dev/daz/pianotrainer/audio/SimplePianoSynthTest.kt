package dev.daz.pianotrainer.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class SimplePianoSynthTest {

    @Test
    fun pfPartialEngineDecodesSalamanderAssetAndRendersStereoAudioWithSustain() {
        val assetFile = findSynthAsset("pf_salamander.bin")
        val patch = PfPartialEngine.decodePatchBytes(assetFile.readBytes())
        val engine = PfPartialEngine(patch = patch, sampleRate = 44100)
        val left = FloatArray(1024)
        val right = FloatArray(1024)
        assertFalse(engine.renderStereo(left, right))

        engine.setSustainPedal(true)
        listOf(48, 60, 64, 67).forEach { engine.noteOn(it, 96) }
        assertTrue(engine.renderStereo(left, right))
        assertTrue(left.all { it.isFinite() } && right.all { it.isFinite() })
        assertTrue("Expected audible Salamander output", left.any { abs(it) > 0.005f })

        engine.noteOff(60)
        assertEquals(4, engine.activeVoiceCount())
        engine.setSustainPedal(false)
        engine.allNotesOff()
        repeat(30) { engine.renderStereo(left, right) }
        assertEquals(0, engine.activeVoiceCount())
    }

    @Test
    fun mdaPianoEngineDecodesAssetAndRendersStereoChordWithSustain() {
        val assetFile = findSynthAsset("mda_piano.pcm")
        val waves = MdaPianoEngine.decodePcmBytes(assetFile.readBytes())
        assertEquals(586349, waves.size)

        val engine = MdaPianoEngine(waves = waves, sampleRate = 44100)
        val left = FloatArray(1024)
        val right = FloatArray(1024)
        assertFalse(engine.renderStereo(left, right))

        engine.setSustainPedal(true)
        listOf(48, 60, 64, 67).forEach { engine.noteOn(it, 100) }
        assertTrue(engine.renderStereo(left, right))
        assertTrue(left.all { it.isFinite() } && right.all { it.isFinite() })
        assertTrue("Expected audible MDA Piano output", left.any { abs(it) > 0.01f })

        engine.noteOff(60)
        assertEquals(4, engine.activeVoiceCount())
        engine.setSustainPedal(false)
        engine.allNotesOff()
        repeat(60) { engine.renderStereo(left, right) }
        assertEquals(0, engine.activeVoiceCount())
    }

    @Test
    fun mdaEPianoAndFmEPianoRenderStereoAudioWithSustain() {
        val assetFile = findSynthAsset("mda_epiano.pcm")
        val waves = MdaEPianoEngine.decodePcmBytes(assetFile.readBytes())
        assertEquals(422418, waves.size)

        val rhodes = MdaEPianoEngine(rawWaves = waves, sampleRate = 44100)
        val dx7 = FmEPianoEngine(sampleRate = 44100)
        val rL = FloatArray(1024); val rR = FloatArray(1024)
        val fL = FloatArray(1024); val fR = FloatArray(1024)

        rhodes.setSustainPedal(true)
        dx7.setSustainPedal(true)
        listOf(48, 60, 64, 67, 71).forEach {
            rhodes.noteOn(it, 100)
            dx7.noteOn(it, 100)
        }
        assertTrue(rhodes.renderStereo(rL, rR))
        assertTrue(dx7.renderStereo(fL, fR))
        assertTrue(rL.all { it.isFinite() } && rR.all { it.isFinite() })
        assertTrue(fL.all { it.isFinite() } && fR.all { it.isFinite() })
        assertTrue("Expected audible Rhodes EP output", rL.any { abs(it) > 0.01f })
        assertTrue("Expected audible DX7 FM EP output", fL.any { abs(it) > 0.01f })

        dx7.noteOff(60)
        assertEquals(5, dx7.activeVoiceCount())
        rhodes.setSustainPedal(false); rhodes.allNotesOff()
        dx7.setSustainPedal(false); dx7.allNotesOff()
        repeat(60) {
            rhodes.renderStereo(rL, rR)
            dx7.renderStereo(fL, fR)
        }
        assertEquals(0, rhodes.activeVoiceCount())
        assertEquals(0, dx7.activeVoiceCount())
    }

    @Test
    fun organEnginesRenderDistinctPipeAndTonewheelAudioWithSustain() {
        val pipe = OrganEngine(sampleRate = 44100, mode = OrganEngine.Mode.PIPE)
        val b3 = OrganEngine(sampleRate = 44100, mode = OrganEngine.Mode.TONEWHEEL)
        val pL = FloatArray(2048); val pR = FloatArray(2048)
        val bL = FloatArray(2048); val bR = FloatArray(2048)

        pipe.setSustainPedal(true)
        listOf(48, 60, 64, 67).forEach {
            pipe.noteOn(it, 100)
            b3.noteOn(it, 100)
        }
        assertTrue(pipe.renderStereo(pL, pR))
        assertTrue(b3.renderStereo(bL, bR))
        assertTrue(pL.all { it.isFinite() } && pR.all { it.isFinite() })
        assertTrue(bL.all { it.isFinite() } && bR.all { it.isFinite() })
        assertTrue(pL.any { abs(it) > 0.01f } && bL.any { abs(it) > 0.01f })
        assertFalse("Pipe and Tonewheel should differ", pL.contentEquals(bL))

        pipe.noteOff(60)
        assertEquals(4, pipe.activeVoiceCount())
        pipe.setSustainPedal(false)
        pipe.allNotesOff()
        repeat(20) { pipe.renderStereo(pL, pR) }
        assertEquals(0, pipe.activeVoiceCount())
    }

    @Test
    fun freeverbProducesReverbTailAndResetsCleanly() {
        val fx = FreeverbEffect(sampleRate = 44100)
        val left = FloatArray(2048)
        val right = FloatArray(2048)
        left[0] = 1f
        right[0] = 1f
        fx.process(left, right, left.size)

        val silenceL = FloatArray(4096)
        val silenceR = FloatArray(4096)
        fx.process(silenceL, silenceR, silenceL.size)
        assertTrue("Expected non-zero reverb tail", silenceL.any { abs(it) > 1e-5f })

        fx.reset()
        val afterL = FloatArray(1024)
        val afterR = FloatArray(1024)
        fx.process(afterL, afterR, afterL.size)
        assertTrue(afterL.all { it == 0f } && afterR.all { it == 0f })
    }

    @Test
    fun registryCreatesDropInEnginesAndEffects() {
        assertTrue(SynthRegistry.engines.isNotEmpty())
        assertTrue(SynthRegistry.effects.isNotEmpty())

        val engine = SynthRegistry.createEngine("fm_epiano", 44100)
        val fx = SynthRegistry.createEffect("freeverb_room", 44100)
        val left = FloatArray(512)
        val right = FloatArray(512)
        engine.noteOn(60, 95)
        assertTrue(engine.renderStereo(left, right))
        fx.process(left, right, left.size)
        assertTrue(left.all { it.isFinite() } && right.all { it.isFinite() })
    }

    @Test
    fun pianoVoiceDefaultsToSalamanderAndCyclesAllSixEngines() {
        assertEquals(6, PianoVoice.entries.size)
        var v = PianoVoice.PF_SALAMANDER
        val visited = mutableListOf(v)
        repeat(PianoVoice.entries.size - 1) {
            v = v.next()
            visited += v
        }
        assertEquals(PianoVoice.entries.size, visited.toSet().size)
        assertEquals(PianoVoice.PF_SALAMANDER, v.next())
    }

    private fun findSynthAsset(name: String): File {
        val candidates = listOf(
            File("src/main/assets/synth/$name"),
            File("app/src/main/assets/synth/$name"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Synth asset not found: $name (cwd=${File(".").absolutePath})")
    }
}
