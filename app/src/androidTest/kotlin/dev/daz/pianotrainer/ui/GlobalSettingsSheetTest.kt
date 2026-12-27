package dev.daz.pianotrainer.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlobalSettingsSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsGearButton_invokesCallback() {
        var clicked = false
        composeRule.setContent {
            PianoTrainerTheme(themeMode = ThemeMode.DARK, themePalette = ThemePalette.SLATE) {
                SettingsGearButton(onClick = { clicked = true })
            }
        }

        composeRule.onNodeWithContentDescription("Global settings")
            .assertIsDisplayed()
            .performClick()

        assertTrue(clicked)
    }

    @Test
    fun globalSettingsSheet_displaysCoreSectionsAndHandlesToggles() {
        var durationTracking = true
        var pedalInSimpleMode = false
        var selectedMode = ThemeMode.DARK
        var darkSheet = false

        composeRule.setContent {
            PianoTrainerTheme(themeMode = selectedMode, themePalette = ThemePalette.SLATE) {
                GlobalSettingsSheet(
                    minHitVelocity = 1,
                    durationTrackingEnabled = durationTracking,
                    showPedalInSimpleMode = pedalInSimpleMode,
                    themeMode = selectedMode,
                    themePalette = ThemePalette.SLATE,
                    darkSheetMusic = darkSheet,
                    onMinHitVelocityChange = {},
                    onDurationTrackingChange = { durationTracking = it },
                    onShowPedalInSimpleModeChange = { pedalInSimpleMode = it },
                    onThemeModeChange = { selectedMode = it },
                    onThemePaletteChange = {},
                    onDarkSheetMusicChange = { darkSheet = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("1 (Off)").assertIsDisplayed()
        composeRule.onNodeWithText("Chord Timing Window").assertIsDisplayed()
        composeRule.onNodeWithText("250 ms").assertIsDisplayed()

        composeRule.onNodeWithText("Note Duration Tracking")
            .performScrollTo()
            .performClick()
        assertFalse(durationTracking)

        composeRule.onNodeWithText("Pedal Indicator in Simple Mode")
            .performScrollTo()
            .performClick()
        assertTrue(pedalInSimpleMode)

        composeRule.onNodeWithText(ThemeMode.LIGHT.label)
            .performScrollTo()
            .performClick()
        assertEquals(ThemeMode.LIGHT, selectedMode)

        composeRule.onNodeWithText("Dark Paper")
            .performScrollTo()
            .performClick()
        assertTrue(darkSheet)
    }
}
