package run.moritz.howmany

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import run.moritz.howmany.counting.Box
import run.moritz.howmany.counting.Point

class ControlsTest {
    private val marking = CountState(crop = Box(0f, 0f, 1000f, 1000f))
    private val ready = marking.copy(exemplar = Box(10f, 10f, 50f, 50f))
    private val counted = ready.copy(points = listOf(Point(100f, 100f)))

    @Test
    fun `hints at what to do next`() {
        assertEquals(R.string.empty_text, hint(CountState()))
        assertEquals(R.string.mark_exemplar, hint(marking))
        assertEquals(R.string.adjust_crop, hint(ready))
        assertEquals(R.string.counting, hint(ready.copy(counting = true)))
        assertEquals(R.string.correct, hint(counted))
    }

    @Test
    fun `tells what went wrong instead`() {
        assertEquals(
            R.string.error_count_failed,
            hint(ready.copy(error = CountError.CountFailed)),
        )
        assertEquals(
            R.string.error_photo_unreadable,
            hint(CountState(error = CountError.PhotoUnreadable)),
        )
        assertEquals(R.string.error_no_camera, hint(CountState(error = CountError.NoCamera)))
        assertEquals(
            R.string.error_export_failed,
            hint(counted.copy(error = CountError.ExportFailed)),
        )
    }

    @Test
    fun `keeps the buttons at full size where there is room`() {
        val sizes = ControlSizes.forWidth(411.dp)
        assertEquals(56.dp, sizes.button)
        assertEquals(8.dp, sizes.gap)
        assertEquals(16.dp, sizes.edge)
    }

    @Test
    fun `shrinks the buttons on narrow screens to leave the count room`() {
        for (width in listOf(360.dp, 320.dp, 283.dp)) {
            val sizes = ControlSizes.forWidth(width)
            assertTrue("$width: ${sizes.button}", sizes.button < 56.dp)
            assertTrue("$width: ${sizes.middle(width)}", sizes.middle(width).value >= 96f - 0.01f)
            assertEquals(
                width.value,
                (sizes.edge * 2 + sizes.button * 4 + sizes.gap * 4 + sizes.middle(width)).value,
                0.01f,
            )
        }
    }
}
