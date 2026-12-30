package dev.daz.pianotrainer.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.daz.pianotrainer.score.ScoreFolder
import dev.daz.pianotrainer.score.StoredScoreEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScoreLibraryCardsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun folderCard_displaysCountsAndHandlesOpen() {
        var opened = false
        val folder = ScoreFolder(id = "f1", name = "Bach")

        composeRule.setContent {
            PianoTrainerTheme(themeMode = ThemeMode.DARK, themePalette = ThemePalette.SLATE) {
                FolderCard(
                    folder = folder,
                    subfolderCount = 1,
                    scoreCount = 2,
                    onOpen = { opened = true },
                    onRename = {},
                    onMove = {},
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithText("Bach").assertIsDisplayed()
        composeRule.onNodeWithText("2 scores · 1 folder").assertIsDisplayed()
        composeRule.onNodeWithText("Open folder").assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    @Test
    fun scoreCard_displaysMetadataAndOpensMoveMenu() {
        var opened = false
        var moveToFolderClicked = false
        val entry = StoredScoreEntry(
            id = "s1",
            title = "Minuet in G",
            fileName = "minuet.mid",
            bpm = 116,
            timeSig = "3/4",
            keySig = "G",
            partCount = 2,
            noteCount = 128,
            measureCount = 32,
            durationSec = 48,
            isSample = false,
        )

        composeRule.setContent {
            PianoTrainerTheme(themeMode = ThemeMode.DARK, themePalette = ThemePalette.SLATE) {
                ScoreCard(
                    entry = entry,
                    canMoveToParent = true,
                    onOpen = { opened = true },
                    onMoveToFolder = { moveToFolderClicked = true },
                    onMoveToParent = {},
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithText("Minuet in G").assertIsDisplayed().performClick()
        assertTrue(opened)

        composeRule.onNodeWithText("3/4").assertIsDisplayed()
        composeRule.onNodeWithText("G").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("More options for Minuet in G")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("Move to folder…").assertIsDisplayed().performClick()
        assertTrue(moveToFolderClicked)
    }

    @Test
    fun breadcrumbChip_onlyClickableWhenNotCurrent() {
        var rootClicked = false
        var currentClicked = false

        composeRule.setContent {
            PianoTrainerTheme(themeMode = ThemeMode.DARK, themePalette = ThemePalette.SLATE) {
                Row {
                    BreadcrumbChip(label = "Library", isCurrent = false, onClick = { rootClicked = true })
                    BreadcrumbChip(label = "Chopin", isCurrent = true, onClick = { currentClicked = true })
                }
            }
        }

        composeRule.onNodeWithText("Library").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Chopin").assertIsDisplayed().performClick()

        assertTrue(rootClicked)
        assertFalse(currentClicked)
    }
}
