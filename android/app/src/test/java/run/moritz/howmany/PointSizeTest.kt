package run.moritz.howmany

import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Test
import run.moritz.howmany.counting.Box

class PointSizeTest {
    private val density = Density(2f)

    @Test
    fun `points over large objects keep their full size`() {
        val large = Box(0f, 0f, 200f, 300f)

        assertEquals(20f, density.pointRadius(large, scale = 1f), 1e-4f)
    }

    @Test
    fun `points over small objects follow their shorter side on screen`() {
        val small = Box(0f, 0f, 30f, 50f)

        assertEquals(9f, density.pointRadius(small, scale = 1f), 1e-4f)
        assertEquals(18f, density.pointRadius(small, scale = 2f), 1e-4f)
    }

    @Test
    fun `points over tiny objects stay visible`() {
        val tiny = Box(0f, 0f, 2f, 2f)

        assertEquals(6f, density.pointRadius(tiny, scale = 1f), 1e-4f)
    }

    @Test
    fun `points without an exemplar keep their full size`() {
        assertEquals(20f, density.pointRadius(null, scale = 0.1f), 1e-4f)
    }

    @Test
    fun `numbers that fit their dot keep their size`() {
        assertEquals(1f, numberScale(numberWidth = 12f, numberHeight = 20f, radius = 10f), 1e-4f)
        assertEquals(1f, numberScale(numberWidth = 12f, numberHeight = 12f, radius = 10f), 1e-4f)
    }

    @Test
    fun `numbers too tall for their dot shrink to fit it`() {
        assertEquals(0.5f, numberScale(numberWidth = 8f, numberHeight = 20f, radius = 5f), 1e-4f)
    }

    @Test
    fun `numbers too wide for their dot shrink to fit it`() {
        assertEquals(0.4f, numberScale(numberWidth = 25f, numberHeight = 12f, radius = 5f), 1e-4f)
    }
}
