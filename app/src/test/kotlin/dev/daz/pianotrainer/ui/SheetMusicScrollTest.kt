package dev.daz.pianotrainer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SheetMusicScrollTest {

    private val systems = listOf(
        listOf(1, 2, 3, 4),
        listOf(5, 6, 7, 8),
        listOf(9, 10, 11, 12),
        listOf(13, 14, 15, 16),
        listOf(17, 18),
    )

    @Test
    fun `does not scroll while playing bars before the final visible bar`() {
        val visible = listOf(0, 1, 2)
        assertNull(computeSheetScrollTarget(systems, activeSystemIdx = 0, activeMeasure = 1, fullyVisibleSystemIndices = visible))
        assertNull(computeSheetScrollTarget(systems, activeSystemIdx = 1, activeMeasure = 7, fullyVisibleSystemIndices = visible))
        assertNull(computeSheetScrollTarget(systems, activeSystemIdx = 2, activeMeasure = 11, fullyVisibleSystemIndices = visible))
    }

    @Test
    fun `scrolls final visible system to top when its final bar is played`() {
        val visible = listOf(0, 1, 2)
        assertEquals(
            2,
            computeSheetScrollTarget(systems, activeSystemIdx = 2, activeMeasure = 12, fullyVisibleSystemIndices = visible),
        )
    }

    @Test
    fun `scrolls immediately when active system is off screen or only partially visible`() {
        val visible = listOf(0, 1)
        assertEquals(
            2,
            computeSheetScrollTarget(systems, activeSystemIdx = 2, activeMeasure = 9, fullyVisibleSystemIndices = visible),
        )
        assertEquals(
            4,
            computeSheetScrollTarget(systems, activeSystemIdx = 4, activeMeasure = 17, fullyVisibleSystemIndices = visible),
        )
    }

    @Test
    fun `does not scroll at final bar when last system of score is already visible`() {
        val visible = listOf(2, 3, 4)
        assertNull(
            computeSheetScrollTarget(systems, activeSystemIdx = 4, activeMeasure = 18, fullyVisibleSystemIndices = visible),
        )
    }

    @Test
    fun `does not scroll when only one system fits in viewport`() {
        val visible = listOf(1)
        assertNull(
            computeSheetScrollTarget(systems, activeSystemIdx = 1, activeMeasure = 8, fullyVisibleSystemIndices = visible),
        )
    }

    @Test
    fun `handles empty systems safely`() {
        assertNull(
            computeSheetScrollTarget(emptyList(), activeSystemIdx = 0, activeMeasure = 1, fullyVisibleSystemIndices = emptyList()),
        )
    }
}
