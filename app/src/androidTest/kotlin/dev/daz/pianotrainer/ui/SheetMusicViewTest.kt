package dev.daz.pianotrainer.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.daz.pianotrainer.score.NotationMapper
import dev.daz.pianotrainer.score.PracticeEngine
import dev.daz.pianotrainer.score.SampleScoreFactory
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SheetMusicViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sampleScore_rendersAndSingleTapSelectsMeasure() {
        val score = SampleScoreFactory.buildOdeToJoy()
        val prepared = NotationMapper.prepare(score)
        val engine = PracticeEngine(prepared)
        val snapshot = engine.snapshot()

        var tappedMeasure: Int? = null
        composeRule.setContent {
            PianoTrainerTheme(themeMode = ThemeMode.DARK, themePalette = ThemePalette.SLATE) {
                SheetMusicView(
                    prepared = prepared,
                    steps = prepared.steps,
                    snapshot = snapshot,
                    modifier = Modifier.fillMaxSize(),
                    onMeasureTapped = { tappedMeasure = it },
                )
            }
        }

        val sheetNode = composeRule.onNodeWithContentDescription(
            "Sheet music for ${score.title}, measure ${snapshot.currentMeasure}",
        )
        sheetNode.assertIsDisplayed()

        // Tap inside the first grand-staff system row (left-of-center lands inside measure 1 or 2).
        sheetNode.performTouchInput {
            click(percentOffset(x = 0.25f, y = 0.15f))
        }

        assertNotNull("Expected tapping the first system to report a measure number", tappedMeasure)
    }
}
