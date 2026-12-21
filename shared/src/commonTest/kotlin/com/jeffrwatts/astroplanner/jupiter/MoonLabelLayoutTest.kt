package com.jeffrwatts.astroplanner.jupiter

import com.jeffrwatts.astroplanner.astro.JupiterMoon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoonLabelLayoutTest {

    private fun moon(which: JupiterMoon, x: Float, y: Float, hasDot: Boolean = true) = MoonLabelInput(
        moon = which, x = x, y = y, hasDot = hasDot, dotRadius = 6f,
        labelWidth = 80f, labelHeight = 24f, markerSizes = Edge.values().associateWith { MarkerSize(100f, 24f) },
    )

    private fun place(vararg moons: MoonLabelInput, shadows: List<Dot> = emptyList()) =
        MoonLabelLayout.place(moons.toList(), shadows, 400f, 400f, 200f, 200f, gap = 4f)

    private fun assertNoPlateCoversADot(result: MoonLabelResult, dots: List<Dot>) {
        for (label in result.labels) for (dot in dots) {
            assertFalse(label.box.overlaps(dot), "${label.moon} plate covers a dot at ${dot.x},${dot.y}")
        }
    }

    @Test
    fun twoCloseMoonsGetLabelsThatDoNotOverlapOrCoverEitherDot() {
        // Closer together than one label is wide.
        val io = moon(JupiterMoon.IO, 190f, 200f)
        val europa = moon(JupiterMoon.EUROPA, 230f, 200f)
        val result = place(io, europa)

        assertEquals(2, result.labels.size)
        val (a, b) = result.labels
        assertFalse(a.box.overlaps(b.box))
        assertNoPlateCoversADot(result, listOf(Dot(190f, 200f, 6f), Dot(230f, 200f, 6f)))
    }

    @Test
    fun aLabelIsNextToItsOwnDotWhenThereIsRoom() {
        val result = place(moon(JupiterMoon.IO, 100f, 100f))
        val label = result.labels.single()
        assertNull(label.leader)
        assertTrue(label.box.left > 100f, "right of the dot first")
    }

    @Test
    fun aDotNearTheRightEdgeGetsItsLabelOnTheLeft() {
        val result = place(moon(JupiterMoon.GANYMEDE, 380f, 100f))
        val label = result.labels.single()
        assertTrue(label.box.right < 380f)
        assertTrue(label.box.right <= 400f && label.box.left >= 0f)
    }

    @Test
    fun aLabelDoesNotCoverAShadowDot() {
        val shadow = Dot(120f, 100f, 6f)
        val result = place(moon(JupiterMoon.IO, 100f, 100f), shadows = listOf(shadow))
        assertNoPlateCoversADot(result, listOf(shadow, Dot(100f, 100f, 6f)))
    }

    @Test
    fun nearlyTouchingMoonsAreStackedInAColumnWithLeaderLines() {
        // A tight group in the top left corner: no room to the left or above, and the neighbours
        // block the right and below.
        val moons = listOf(
            moon(JupiterMoon.IO, 10f, 30f).copy(labelHeight = 60f),
            moon(JupiterMoon.EUROPA, 20f, 40f).copy(labelHeight = 60f),
            moon(JupiterMoon.GANYMEDE, 30f, 35f).copy(labelHeight = 60f),
        )
        val result = MoonLabelLayout.place(moons, emptyList(), 400f, 400f, 200f, 200f, gap = 4f)

        assertEquals(3, result.labels.size)
        val boxes = result.labels.map { it.box }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) assertFalse(boxes[i].overlaps(boxes[j]))
        assertNoPlateCoversADot(result, moons.map { Dot(it.x, it.y, 6f) })
        val stacked = result.labels.filter { it.leader != null }
        assertEquals(3, stacked.size)
        stacked.forEach { assertNotNull(it.leader) }
    }

    @Test
    fun twoOffScreenMoonsOnTheSameSideGetMarkersThatDoNotOverlap() {
        // Both beyond the left edge, almost on the same line from the centre.
        val callisto = moon(JupiterMoon.CALLISTO, -300f, 210f)
        val ganymede = moon(JupiterMoon.GANYMEDE, -200f, 205f)
        val result = place(callisto, ganymede)

        assertTrue(result.labels.isEmpty())
        assertEquals(2, result.markers.size)
        assertTrue(result.markers.all { it.edge == Edge.LEFT })
        val (a, b) = result.markers
        assertFalse(a.box.overlaps(b.box))
        result.markers.forEach { assertTrue(Box(0f, 0f, 400f, 400f).encloses(it.box)) }
    }

    @Test
    fun markersKeepTheOrderAlongTheEdge() {
        val above = moon(JupiterMoon.IO, -300f, 100f)
        val below = moon(JupiterMoon.EUROPA, -300f, 110f)
        val result = place(below, above)
        val io = result.markers.first { it.moon == JupiterMoon.IO }
        val europa = result.markers.first { it.moon == JupiterMoon.EUROPA }
        assertTrue(io.box.top < europa.box.top)
    }

    @Test
    fun aMarkerPointsTowardsTheMoonAndSitsAtTheEdgeItLiesBeyond() {
        val result = place(moon(JupiterMoon.IO, 200f, 900f), moon(JupiterMoon.EUROPA, 900f, 200f))
        val bottom = result.markers.first { it.moon == JupiterMoon.IO }
        val right = result.markers.first { it.moon == JupiterMoon.EUROPA }
        assertEquals(Edge.BOTTOM, bottom.edge)
        assertEquals("▼", bottom.arrow)
        assertEquals(400f, bottom.box.bottom)
        assertEquals(Edge.RIGHT, right.edge)
        assertEquals("▶", right.arrow)
        assertEquals(400f, right.box.right)
    }

    private fun assertMarkersDoNotOverlap(result: MoonLabelResult) {
        val view = Box(0f, 0f, 400f, 400f)
        for (m in result.markers) assertTrue(view.encloses(m.box), "${m.moon} outside the view")
        for (i in result.markers.indices) for (j in i + 1 until result.markers.size) {
            assertFalse(result.markers[i].box.overlaps(result.markers[j].box), "${result.markers[i].moon} overlaps ${result.markers[j].moon}")
        }
    }

    @Test
    fun markersOnTwoEdgesNearTheBottomLeftCornerDoNotOverlap() {
        val result = place(moon(JupiterMoon.IO, -300f, 395f), moon(JupiterMoon.EUROPA, 5f, 800f))
        assertEquals(setOf(Edge.LEFT, Edge.BOTTOM), result.markers.map { it.edge }.toSet())
        assertMarkersDoNotOverlap(result)
    }

    @Test
    fun markersOnTwoEdgesNearTheTopRightCornerDoNotOverlap() {
        val result = place(moon(JupiterMoon.IO, 800f, 5f), moon(JupiterMoon.EUROPA, 395f, -300f))
        assertEquals(setOf(Edge.RIGHT, Edge.TOP), result.markers.map { it.edge }.toSet())
        assertMarkersDoNotOverlap(result)
    }

    @Test
    fun aMarkerIsSizedForItsOwnArrow() {
        val sizes = mapOf(
            Edge.LEFT to MarkerSize(90f, 24f), Edge.RIGHT to MarkerSize(95f, 24f),
            Edge.TOP to MarkerSize(100f, 24f), Edge.BOTTOM to MarkerSize(110f, 24f),
        )
        val result = place(
            moon(JupiterMoon.IO, -300f, 200f).copy(markerSizes = sizes),
            moon(JupiterMoon.EUROPA, 200f, 900f).copy(markerSizes = sizes),
        )
        assertEquals(90f, result.markers.first { it.edge == Edge.LEFT }.box.width)
        assertEquals(110f, result.markers.first { it.edge == Edge.BOTTOM }.box.width)
    }

    @Test
    fun allMoonsOffScreenGiveOnlyMarkers() {
        val result = place(
            moon(JupiterMoon.IO, -500f, 200f),
            moon(JupiterMoon.EUROPA, 900f, 190f),
            moon(JupiterMoon.GANYMEDE, 210f, -700f),
            moon(JupiterMoon.CALLISTO, 190f, 1200f),
        )
        assertTrue(result.labels.isEmpty())
        assertEquals(4, result.markers.size)
        assertEquals(setOf(Edge.LEFT, Edge.RIGHT, Edge.TOP, Edge.BOTTOM), result.markers.map { it.edge }.toSet())
    }
}
