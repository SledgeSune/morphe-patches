package app.sledgesune.extension.pixiv.history

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryRecorderTest {
    @Test
    fun onlyThePageThePagerRestsOnCounts() {
        // Three pages of a 1080 px pager, resting on the second.
        assertTrue(HistoryRecorder.isCurrentPage(1080, 1080, 1080))
        assertFalse(HistoryRecorder.isCurrentPage(0, 1080, 1080))
        assertFalse(HistoryRecorder.isCurrentPage(2160, 1080, 1080))
        // Dragged halfway to the third, then let go: neither is new.
        assertFalse(HistoryRecorder.isCurrentPage(2160, 1700, 1080))
        // Not laid out yet.
        assertFalse(HistoryRecorder.isCurrentPage(0, 0, 0))
    }
}
