package dev.daz.pianotrainer.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.daz.pianotrainer.score.NotationMapper
import dev.daz.pianotrainer.score.PracticeEngine
import dev.daz.pianotrainer.score.PracticeHandFilter
import dev.daz.pianotrainer.score.SampleScoreFactory
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PracticeTopBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleSnapshot() =
        PracticeEngine(NotationMapper.prepare(SampleScoreFactory.buildOdeToJoy())).snapshot()

    @Test
    fun normalMode_triggersTransportAndResetCallbacks() {
        var prevTapped = false
        var nextTapped = false
        var repeatTapped = false
        var resetBarTapped = false
        var playTapped = false
        var recTapped = false
        var toolsTapped = false

        composeRule.setContent {
            PianoTrainerTheme(themeMode = ThemeMode.DARK, themePalette = ThemePalette.SLATE) {
                PracticeTopBar(
                    scoreTitle = "Ode to Joy",
                    handFilter = PracticeHandFilter.BOTH,
                    snapshot = sampleSnapshot(),
                    isSelectingLoop = false,
                    pendingLoopRange = null,
                    activeLoopRange = null,
                    isTempoPlaying = false,
                    isRecording = false,
                    recordingElapsedSec = 0,
                    connectedDeviceLabel = null,
                    onBackToLibrary = {},
                    onOpenRename = {},
                    onConfirmLoop = {},
                    onCancelLoop = {},
                    onPreviousMeasure = { prevTapped = true },
                    onStartLoopSelection = { repeatTapped = true },
                    onClearLoop = {},
                    onNextMeasure = { nextTapped = true },
                    onResetBar = { resetBarTapped = true },
                    onResetAll = {},
                    onTogglePlay = { playTapped = true },
                    onToggleRecord = { recTapped = true },
                    onOpenTools = { toolsTapped = true },
                    onOpenGlobalSettings = {},
                    onOpenMidiSheet = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("Previous bar").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Repeat").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Next bar").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription(
            "Reset to start of bar. Double tap to reset to beginning of piece.",
        ).assertIsDisplayed().performClick()
        // combinedClickable waits for the double-tap timeout before invoking onClick (onResetBar).
        composeRule.waitUntil(timeoutMillis = 1500L) { resetBarTapped }
        composeRule.onNodeWithText("Play").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Rec").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Tools").assertIsDisplayed().performClick()

        assertTrue(prevTapped)
        assertTrue(repeatTapped)
        assertTrue(nextTapped)
        assertTrue(resetBarTapped)
        assertTrue(playTapped)
        assertTrue(recTapped)
        assertTrue(toolsTapped)
    }

    @Test
    fun loopSelectionMode_displaysPendingRangeAndConfirmCancel() {
        var confirmed = false
        var cancelled = false

        composeRule.setContent {
            PianoTrainerTheme(themeMode = ThemeMode.DARK, themePalette = ThemePalette.SLATE) {
                PracticeTopBar(
                    scoreTitle = "Ode to Joy",
                    handFilter = PracticeHandFilter.BOTH,
                    snapshot = sampleSnapshot(),
                    isSelectingLoop = true,
                    pendingLoopRange = 2..4,
                    activeLoopRange = null,
                    isTempoPlaying = false,
                    isRecording = false,
                    recordingElapsedSec = 0,
                    connectedDeviceLabel = null,
                    onBackToLibrary = {},
                    onOpenRename = {},
                    onConfirmLoop = { confirmed = true },
                    onCancelLoop = { cancelled = true },
                    onPreviousMeasure = {},
                    onStartLoopSelection = {},
                    onClearLoop = {},
                    onNextMeasure = {},
                    onResetBar = {},
                    onResetAll = {},
                    onTogglePlay = {},
                    onToggleRecord = {},
                    onOpenTools = {},
                    onOpenGlobalSettings = {},
                    onOpenMidiSheet = {},
                )
            }
        }

        composeRule.onNodeWithText("Bars 2–4").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed().performClick()

        assertTrue(confirmed)
        assertTrue(cancelled)
    }
}
