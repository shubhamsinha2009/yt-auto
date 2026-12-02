package com.shubhamsinha2009.cartube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Spec title-with-strips, AC 5: the car's strips are up when the visible area shrinks into the stable one and the page
// still fills the surface. Areas as the DHU 800x400 reports them.
class TitleWithStripsTest {
    private val stable = listOf(12, 88, 712, 388)

    @Test
    fun `TWS-05 a visible area inside the stable one means the car strips are up`() {
        assertTrue(stripsShown(800, 400, listOf(12, 88, 712, 388), stable))
        assertTrue(stripsShown(800, 400, listOf(20, 90, 700, 380), stable)) // inside, not equal
        assertTrue(stripsShown(800, 400, listOf(0, 0, 800, 400), listOf(0, 0, 800, 400))) // a host with fixed strips
    }

    @Test
    fun `TWS-05 an area past the stable one, no area or a split view mean no strips`() {
        assertFalse(stripsShown(800, 400, listOf(12, 12, 788, 388), stable)) // strips hidden: only the host's margin
        assertFalse(stripsShown(800, 400, listOf(12, 88, 788, 388), stable)) // one strip gone
        assertFalse(stripsShown(800, 400, listOf(0, 88, 712, 388), stable)) // past the left edge (rail on the left)
        assertFalse(stripsShown(800, 400, listOf(12, 88, 712, 400), stable)) // past the bottom edge
        assertFalse(stripsShown(800, 400, listOf(12, 88, 712, 388), null))
        assertFalse(stripsShown(800, 400, null, stable))
        assertFalse(stripsShown(800, 400, listOf(336, 88, 712, 388), listOf(336, 88, 712, 388))) // media card beside the app
    }

    @Test
    fun `TWS-05 the page hears the strips state`() {
        assertTrue(stripsJs(true).contains("toggle('yta-strips',true)"))
        assertTrue(stripsJs(false).contains("toggle('yta-strips',false)"))
        // The page shows the title only under that class, over YouTube's own hiding of its controls.
        assertTrue(PAGE_JS.contains("html.yta-watch.yta-strips .yta-title{visibility:visible}"))
    }
}
