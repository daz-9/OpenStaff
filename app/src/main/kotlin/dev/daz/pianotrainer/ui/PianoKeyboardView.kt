package dev.daz.pianotrainer.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.midi.MidiConstants

private val WhiteKeyDefault = Color(0xFFE6E8EC)
private val WhiteKeyBorder = Color(0xFF1A1D24)
private val BlackKeyDefault = Color(0xFF1B1E24)
private val ExpectedKey = Color(0xFF5BA4FC)
private val CorrectKey = Color(0xFF5BD187)
private val WrongKey = Color(0xFFE86C6C)
private val OctaveLabelMuted = Color(0xFF6B7485)

/**
 * Full 88-key piano visualizer (A0 = MIDI 21 to C8 = MIDI 108) with optional expected/wrong feedback
 * and subtle C1–C8 octave labels for instant keyboard orientation.
 */
@Composable
fun PianoKeyboardView(
    activeNotes: Map<Int, Int>,
    modifier: Modifier = Modifier,
    expectedNotes: Set<Int> = emptySet(),
    wrongNotes: Set<Int> = emptySet(),
    noteNamingOptions: dev.daz.pianotrainer.score.NoteNamingOptions = dev.daz.pianotrainer.score.NoteNamingOptions(),
) {
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(145.dp)
            .background(Color(0xFF0E1014)),
    ) {
        val whiteKeyCount = 52
        val whiteKeyWidth = size.width / whiteKeyCount
        val whiteKeyHeight = size.height
        val blackKeyWidth = whiteKeyWidth * 0.62f
        val blackKeyHeight = whiteKeyHeight * 0.61f
        labelPaint.textSize = (whiteKeyWidth * 0.44f).coerceIn(14f, 22f)

        val whiteKeyX = HashMap<Int, Float>(whiteKeyCount)
        var currentWhiteIndex = 0

        // Draw white keys first.
        for (note in MidiConstants.PIANO_MIN_NOTE..MidiConstants.PIANO_MAX_NOTE) {
            if (!MidiConstants.isBlackKey(note)) {
                val x = currentWhiteIndex * whiteKeyWidth
                whiteKeyX[note] = x
                val velocity = activeNotes[note]
                val fill = when {
                    note in wrongNotes -> WrongKey
                    velocity != null && note in expectedNotes -> CorrectKey
                    velocity != null -> {
                        val strength = (0.4f + (velocity / 127f) * 0.6f).coerceIn(0.4f, 1f)
                        ExpectedKey.copy(alpha = strength)
                    }
                    note in expectedNotes -> ExpectedKey.copy(alpha = 0.55f)
                    else -> WhiteKeyDefault
                }

                drawRoundRect(
                    color = fill,
                    topLeft = Offset(x + 0.5f, 0f),
                    size = Size(whiteKeyWidth - 1f, whiteKeyHeight - 2f),
                    cornerRadius = CornerRadius(3f, 3f),
                )
                drawRoundRect(
                    color = WhiteKeyBorder,
                    topLeft = Offset(x + 0.5f, 0f),
                    size = Size(whiteKeyWidth - 1f, whiteKeyHeight - 2f),
                    cornerRadius = CornerRadius(3f, 3f),
                    style = Stroke(width = 1f),
                )

                // Subtle C2–C7 octave labels (with C4 accented in blue) for quick orientation.
                if (note % 12 == 0 && note in 36..96) {
                    val octave = (note / 12) - 1
                    val highlighted = velocity != null || note in expectedNotes || note in wrongNotes
                    labelPaint.color = when {
                        highlighted -> Color.White.toArgb()
                        note == 60 -> ExpectedKey.toArgb()
                        else -> OctaveLabelMuted.toArgb()
                    }
                    val cLabel = if (noteNamingOptions.scheme == dev.daz.pianotrainer.score.NoteNamingScheme.FIXED_DO) {
                        "Do$octave"
                    } else {
                        "C$octave"
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        cLabel,
                        x + whiteKeyWidth / 2f,
                        whiteKeyHeight - 10f,
                        labelPaint,
                    )
                }
                currentWhiteIndex++
            }
        }

        // Draw black keys layered on top.
        for (note in MidiConstants.PIANO_MIN_NOTE..MidiConstants.PIANO_MAX_NOTE) {
            if (MidiConstants.isBlackKey(note)) {
                val leftWhiteX = whiteKeyX[note - 1] ?: continue
                val x = leftWhiteX + whiteKeyWidth - (blackKeyWidth / 2f)
                val velocity = activeNotes[note]
                val fill = when {
                    note in wrongNotes -> WrongKey
                    velocity != null && note in expectedNotes -> CorrectKey
                    velocity != null -> {
                        val strength = (0.5f + (velocity / 127f) * 0.5f).coerceIn(0.5f, 1f)
                        ExpectedKey.copy(alpha = strength)
                    }
                    note in expectedNotes -> ExpectedKey.copy(alpha = 0.7f)
                    else -> BlackKeyDefault
                }

                drawRoundRect(
                    color = fill,
                    topLeft = Offset(x, 0f),
                    size = Size(blackKeyWidth, blackKeyHeight),
                    cornerRadius = CornerRadius(2.5f, 2.5f),
                )
            }
        }
    }
}
