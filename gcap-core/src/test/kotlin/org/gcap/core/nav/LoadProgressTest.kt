package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LoadProgressTest {

    private fun text(u: LoadProgress.Update) = (u as LoadProgress.Update.Show).text

    @Test fun countsUpAndFinishesWhenEveryLayerIsDone() {
        val p = LoadProgress()
        p.begin(7, 3)
        assertEquals("Loading… 1/3", text(p.layerFinished(7)))
        assertEquals("Loading… 2/3", text(p.layerFinished(7)))
        assertTrue(p.layerFinished(7) is LoadProgress.Update.Finished)
        assertFalse(p.active)
    }

    @Test fun aLayerThatFailedOrWasSkippedStillCountsSoTheLabelNeverSticks() {
        val p = LoadProgress()
        p.begin(1, 4)
        // two draw, one is skipped, one fails: each reports in, whatever happened to it
        repeat(3) { p.layerFinished(1) }
        assertTrue(p.layerFinished(1) is LoadProgress.Update.Finished)
    }

    @Test fun aLateAnswerFromAReplacedLoadIsIgnored() {
        val p = LoadProgress()
        p.begin(1, 2)
        p.begin(2, 2)
        assertTrue(p.layerFinished(1) is LoadProgress.Update.Ignore)
        assertEquals("Loading… 1/2", text(p.layerFinished(2)))
    }

    @Test fun aNewLoadSupersedesAnUnfinishedOneAndAbandonClearsIt() {
        val p = LoadProgress()
        p.begin(1, 5)
        p.layerFinished(1)
        assertTrue(p.supersededBy(2))
        assertFalse(p.supersededBy(1))
        p.abandon()
        assertFalse(p.active)
        assertFalse(p.supersededBy(2))
        assertTrue(p.layerFinished(1) is LoadProgress.Update.Ignore)
    }

    @Test fun nothingActiveMeansNothingToShow() {
        val p = LoadProgress()
        assertTrue(p.layerFinished(1) is LoadProgress.Update.Ignore)
    }

    @Test fun aFinishedLoadDoesNotRestartFromALateStraggler() {
        val p = LoadProgress()
        p.begin(1, 1)
        assertTrue(p.layerFinished(1) is LoadProgress.Update.Finished)
        assertTrue(p.layerFinished(1) is LoadProgress.Update.Ignore)
    }
}
