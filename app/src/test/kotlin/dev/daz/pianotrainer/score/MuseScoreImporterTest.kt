package dev.daz.pianotrainer.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MuseScoreImporterTest {

    private val sampleMscx = """
        <?xml version="1.0" encoding="UTF-8"?>
        <museScore version="4.20">
          <Score>
            <metaTag name="workTitle">MuseScore Test Piece</metaTag>
            <Staff id="1">
              <Measure len="1/4">
                <voice>
                  <KeySig><concertKey>1</concertKey></KeySig>
                  <TimeSig><sigN>3</sigN><sigD>4</sigD></TimeSig>
                  <Tempo><tempo>2.0</tempo></Tempo>
                  <Dynamic><subtype>mp</subtype></Dynamic>
                  <Spanner type="HairPin"><HairPin><subtype>0</subtype></HairPin><next><location><measures>1</measures></location></next></Spanner>
                  <Chord>
                    <durationType>eighth</durationType>
                    <Articulation><subtype>articStaccatoAbove</subtype></Articulation>
                    <Articulation><subtype>articAccentAbove</subtype></Articulation>
                    <Note><pitch>76</pitch><Fingering><text>5</text></Fingering></Note>
                  </Chord>
                  <Chord>
                    <durationType>eighth</durationType>
                    <Note><pitch>75</pitch><Fingering><text>4</text></Fingering></Note>
                  </Chord>
                </voice>
              </Measure>
              <Measure>
                <startRepeat/>
                <endRepeat>2</endRepeat>
                <voice>
                  <Spanner type="Volta"><Volta><endings>1</endings></Volta><next><location><measures>1</measures></location></next></Spanner>
                  <Spanner type="HairPin"><prev><location><measures>-1</measures></location></prev></Spanner>
                  <Chord>
                    <durationType>half</durationType>
                    <dots>1</dots>
                    <Note><pitch>69</pitch></Note>
                  </Chord>
                </voice>
              </Measure>
            </Staff>
            <Staff id="2">
              <Measure len="1/4">
                <voice>
                  <Rest><durationType>quarter</durationType></Rest>
                </voice>
              </Measure>
              <Measure>
                <voice>
                  <Spanner type="Pedal"><Pedal/><next><location><fractions>3/4</fractions></location></next></Spanner>
                  <Chord>
                    <durationType>half</durationType>
                    <Note><pitch>57</pitch></Note>
                  </Chord>
                  <Rest><durationType>quarter</durationType></Rest>
                  <Spanner type="Pedal"><prev><location><fractions>-3/4</fractions></location></prev></Spanner>
                </voice>
              </Measure>
            </Staff>
          </Score>
        </museScore>
    """.trimIndent()

    @Test
    fun parsesUncompressedMscxWithPickupHairpinPedalAndFingering() {
        val score = MuseScoreImporter.import(sampleMscx.toByteArray(), isCompressedMscz = false)
        assertEquals("MuseScore Test Piece", score.title)
        assertEquals(120.0, score.initialBpm, 0.5)
        assertEquals(3, score.initialTimeSignature.numerator)
        assertEquals(4, score.initialTimeSignature.denominator)
        assertEquals(1, score.initialKeySignature.sharpsFlats)
        assertEquals(2, score.parts.size)
        assertEquals(HandAssignment.RIGHT, score.parts[0].defaultHand)
        assertEquals(HandAssignment.LEFT, score.parts[1].defaultHand)

        // Pickup measure preserved as bar 0 (480 ticks) + bar 1 (1440 ticks)
        assertEquals(2, score.measureBoundaries.size)
        assertEquals(0, score.measureBoundaries[0].number)
        assertEquals(480L, score.measureBoundaries[0].lengthTicks)
        assertEquals(1, score.measureBoundaries[1].number)
        assertEquals(480L, score.measureBoundaries[1].startTick)
        assertEquals(1440L, score.measureBoundaries[1].lengthTicks)

        // Fingerings & dynamics & hairpins & pedals
        assertEquals(5, score.parts[0].notes[0].fingering)
        assertTrue(score.parts[0].notes[0].staccato)
        assertTrue(score.parts[0].notes[0].accent)
        assertEquals(4, score.parts[0].notes[1].fingering)
        assertEquals(1, score.dynamics.size)
        assertEquals("mp", score.dynamics[0].label)
        assertEquals(1, score.hairpins.size)
        assertTrue(score.hairpins[0].isCrescendo)
        assertEquals(2, score.pedalMarkings.size)
        assertTrue(score.pedalMarkings[0].isDown)
        assertFalse(score.pedalMarkings[1].isDown)
        assertEquals(1, score.repeatInfos.size)
        assertTrue(score.repeatInfos[0].repeatStart)
        assertTrue(score.repeatInfos[0].repeatEnd)
        assertEquals("1.", score.repeatInfos[0].voltaLabel)
    }

    @Test
    fun parsesCompressedMsczZipArchive() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("score.mscx"))
            zos.write(sampleMscx.toByteArray())
            zos.closeEntry()
        }
        val zipBytes = baos.toByteArray()
        assertTrue(MuseScoreImporter.zipContainsMscx(zipBytes))
        val score = MuseScoreImporter.import(zipBytes, isCompressedMscz = true)
        assertEquals("MuseScore Test Piece", score.title)
        assertEquals(3, score.parts[0].notes.size)
        assertEquals(1, score.parts[1].notes.size)
    }

    @Test
    fun parsesMuseScore2WithoutVoiceWrappers() {
        val ms2Mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="2.06">
              <Score>
                <Division>480</Division>
                <metaTag name="workTitle">MS2 Nocturne Test</metaTag>
                <Staff id="1">
                  <Measure number="1">
                    <KeySig><accidental>-3</accidental></KeySig>
                    <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                    <HairPin id="5"><subtype>0</subtype></HairPin>
                    <Tuplet id="1"><normalNotes>2</normalNotes><actualNotes>3</actualNotes></Tuplet>
                    <Chord><Tuplet>1</Tuplet><durationType>eighth</durationType><Slur type="start" id="2"/><Note><pitch>70</pitch></Note></Chord>
                    <Chord><Tuplet>1</Tuplet><durationType>eighth</durationType><Note><pitch>72</pitch></Note></Chord>
                    <Chord><Tuplet>1</Tuplet><durationType>eighth</durationType><Slur type="stop" id="2"/><Note><Tie id="3"/><pitch>75</pitch></Note></Chord>
                    <Chord><durationType>quarter</durationType><Note><endSpanner id="3"/><pitch>75</pitch></Note></Chord>
                    <endSpanner id="5"/>
                    <tick>0</tick>
                    <Chord><durationType>half</durationType><Note><pitch>63</pitch></Note></Chord>
                  </Measure>
                </Staff>
                <Staff id="2">
                  <Measure number="1">
                    <Pedal id="9"/>
                    <Chord><durationType>whole</durationType><Note><pitch>51</pitch></Note></Chord>
                    <endSpanner id="9"/>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val score = MuseScoreImporter.import(ms2Mscx.toByteArray(), isCompressedMscz = false)
        assertEquals("MS2 Nocturne Test", score.title)
        assertEquals(-3, score.initialKeySignature.sharpsFlats)
        assertEquals(2, score.parts.size)
        // Voice 1 has 3 triplet notes (4th note is tieStop -> filtered) + Voice 2 half note at tick 0 = 4 notes
        assertEquals(4, score.parts[0].notes.size)
        assertEquals(160L, score.parts[0].notes.first { it.pitch == 70 }.durationTicks)
        assertTrue(score.parts[0].notes.first { it.pitch == 70 }.slurStart)
        assertTrue(score.parts[0].notes.first { it.pitch == 75 }.slurEnd)
        assertTrue(score.parts[0].notes.first { it.pitch == 75 }.tieStart)
        assertEquals(2, score.parts[0].notes.first { it.pitch == 63 }.voice)
        assertEquals(0L, score.parts[0].notes.first { it.pitch == 63 }.startTick)
        assertEquals(1, score.parts[1].notes.size)
        assertEquals(1, score.hairpins.size)
        assertTrue(score.hairpins[0].isCrescendo)
        assertEquals(2, score.pedalMarkings.size)
    }

    @Test
    fun ms3VoltaClosingDoesNotLeakAndSlurPrevTargetsFollowingChord() {
        val mscx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <museScore version="3.62">
              <Score>
                <Staff id="1">
                  <Measure>
                    <voice>
                      <TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig>
                      <Spanner type="Volta"><Volta><endings>1</endings></Volta><next><location><measures>1</measures></location></next></Spanner>
                      <Spanner type="Slur"><Slur/><next><location><fractions>1/4</fractions></location></next></Spanner>
                      <Chord><durationType>quarter</durationType><Note><pitch>60</pitch></Note></Chord>
                      <Spanner type="Slur"><prev><location><fractions>-1/4</fractions></location></prev></Spanner>
                      <Chord><durationType>quarter</durationType><Note><pitch>64</pitch></Note></Chord>
                      <Rest><durationType>half</durationType></Rest>
                    </voice>
                  </Measure>
                  <Measure>
                    <voice>
                      <Spanner type="Volta"><prev><location><measures>-1</measures></location></prev></Spanner>
                      <Chord><durationType>whole</durationType><Note><pitch>67</pitch></Note></Chord>
                    </voice>
                  </Measure>
                </Staff>
              </Score>
            </museScore>
        """.trimIndent()

        val score = MuseScoreImporter.import(mscx.toByteArray(), isCompressedMscz = false)
        // Volta "1." belongs only to measure 1 (with voltaEnd = true), never leaked to measure 2.
        assertEquals(1, score.repeatInfos.size)
        assertEquals(1, score.repeatInfos[0].measureNumber)
        assertEquals("1.", score.repeatInfos[0].voltaLabel)
        assertTrue(score.repeatInfos[0].voltaStart)
        assertTrue(score.repeatInfos[0].voltaEnd)

        // Slur spans C4 (note 0) -> E4 (note 1), not C4 -> C4.
        val notes = score.parts[0].notes
        assertTrue(notes[0].slurStart)
        assertFalse(notes[0].slurEnd)
        assertFalse(notes[1].slurStart)
        assertTrue(notes[1].slurEnd)
    }
}
