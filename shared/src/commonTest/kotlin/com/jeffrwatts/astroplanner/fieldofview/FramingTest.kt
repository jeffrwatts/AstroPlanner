package com.jeffrwatts.astroplanner.fieldofview

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.SkyOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FramingTest {

    // A 5° image, 2° across a 1000-pixel-wide view: 500 pixels per degree.
    private val framing = Framing(imageSizeDegrees = 5.0, viewWidthDegrees = 2.0)
    private val width = 1000f

    private fun assertOffset(east: Double, north: Double, actual: Framing) {
        assertEquals(east, actual.frameOffset.eastDegrees, 1e-9, "east")
        assertEquals(north, actual.frameOffset.northDegrees, 1e-9, "north")
    }

    private fun assertVector(x: Double, y: Double, actual: Pair<Double, Double>) {
        assertEquals(x, actual.first, 1e-9, "x")
        assertEquals(y, actual.second, 1e-9, "y")
    }

    @Test
    fun draggingTheImageRightPutsTheFrameFurtherEast() {
        // North up, east left: the image moves right, so the fixed frame is over its eastern side.
        assertOffset(east = 0.2, north = 0.0, actual = framing.panBy(100f, 0f, width))
        assertOffset(east = 0.0, north = 0.2, actual = framing.panBy(0f, 100f, width))
    }

    @Test
    fun dragsFollowTheImageWhenTurnedOrFlipped() {
        // Turned 90° clockwise, north points right: dragging right moves the frame south.
        assertOffset(east = 0.0, north = -0.2, actual = framing.copy(rotationDegrees = 90.0).panBy(100f, 0f, width))
        // Flipped left-right, east is on the right: dragging right moves the frame west.
        assertOffset(east = -0.2, north = 0.0, actual = framing.copy(flipHorizontal = true).panBy(100f, 0f, width))
    }

    @Test
    fun theFrameStaysOnTheImage() {
        assertOffset(east = 2.5, north = -2.5, actual = framing.panBy(10_000f, -10_000f, width))
    }

    @Test
    fun imageCentreOnScreenUndoesTheDrag() {
        val dragged = framing.copy(rotationDegrees = 37.0, flipVertical = true).panBy(120f, -45f, width)

        val (x, y) = dragged.imageCenterOnScreen(width)

        assertEquals(120.0, x, 1e-6)
        assertEquals(-45.0, y, 1e-6)
    }

    @Test
    fun zoomStaysBetweenTheMinimumAndTheWholeImage() {
        assertEquals(1.0, framing.zoomBy(2f).viewWidthDegrees, 1e-9)
        assertEquals(Framing.MIN_VIEW_DEGREES, framing.zoomBy(100f).viewWidthDegrees, 1e-9)
        assertEquals(5.0, framing.zoomBy(0.01f).viewWidthDegrees, 1e-9)
    }

    @Test
    fun northAndEastMarkersTurnAndMirrorWithTheImage() {
        assertVector(0.0, -1.0, framing.northOnScreen)
        assertVector(-1.0, 0.0, framing.eastOnScreen)

        val turned = framing.copy(rotationDegrees = 90.0)
        assertVector(1.0, 0.0, turned.northOnScreen)
        assertVector(0.0, -1.0, turned.eastOnScreen)

        assertVector(1.0, 0.0, framing.copy(flipHorizontal = true).eastOnScreen)
        assertVector(0.0, 1.0, framing.copy(flipVertical = true).northOnScreen)
    }

    @Test
    fun cameraAngleIsTheFrameTopsDirectionFromNorthThroughEast() {
        assertEquals(0.0, framing.cameraAngleDegrees, 1e-9)
        // Turned 90° clockwise, east is up: the frame's top points east.
        assertEquals(90.0, framing.copy(rotationDegrees = 90.0).cameraAngleDegrees, 1e-9)
        assertEquals(270.0, framing.copy(rotationDegrees = 90.0, flipHorizontal = true).cameraAngleDegrees, 1e-9)
        assertEquals(90.0, framing.copy(rotationDegrees = 90.0, flipVertical = true).cameraAngleDegrees, 1e-9)
        assertEquals(270.0, framing.copy(rotationDegrees = 90.0, flipHorizontal = true, flipVertical = true).cameraAngleDegrees, 1e-9)
        assertEquals(350.0, framing.rotateBy(-10f).cameraAngleDegrees, 1e-6)
    }

    @Test
    fun frameCentreIsTheSkyPositionUnderTheFrame() {
        val center = EquatorialPosition(13.4979, 47.1952)

        assertEquals(center, framing.frameCenter(center))
        val north = framing.copy(frameOffset = SkyOffset(0.0, 1.0)).frameCenter(center)
        assertEquals(48.1952, north.declinationDegrees, 1e-3)
    }

    @Test
    fun fittingShowsALittleMoreThanTheFrame() {
        assertEquals(0.86 * 1.4, Framing.fitting(0.86, 5.0).viewWidthDegrees, 1e-9)
        assertTrue(Framing.fitting(4.48, 5.0).viewWidthDegrees <= 5.0, "never wider than the image")
    }

    @Test
    fun markersSitWhereTheImageDrawsTheirSky() {
        // 1000 px across 2°: 500 px per degree.
        val framing = Framing(imageSizeDegrees = 5.0, viewWidthDegrees = 2.0)
        assertVector(0.0, 0.0, framing.screenPositionOf(SkyOffset(0.0, 0.0), 1000f))
        // North up, east left.
        assertVector(-500.0, 0.0, framing.screenPositionOf(SkyOffset(1.0, 0.0), 1000f))
        assertVector(0.0, -250.0, framing.screenPositionOf(SkyOffset(0.0, 0.5), 1000f))
        // The frame moved 1° east: a star there is at the centre, and the image centre is to the right.
        val panned = framing.copy(frameOffset = SkyOffset(1.0, 0.0))
        assertVector(0.0, 0.0, panned.screenPositionOf(SkyOffset(1.0, 0.0), 1000f))
        val center = panned.imageCenterOnScreen(1000f)
        assertVector(center.first, center.second, panned.screenPositionOf(SkyOffset(0.0, 0.0), 1000f))
        // Turned 90° clockwise, north points right; flipped left–right, east points right.
        assertVector(500.0, 0.0, framing.copy(rotationDegrees = 90.0).screenPositionOf(SkyOffset(0.0, 1.0), 1000f))
        assertVector(500.0, 0.0, framing.copy(flipHorizontal = true).screenPositionOf(SkyOffset(1.0, 0.0), 1000f))
    }
}
