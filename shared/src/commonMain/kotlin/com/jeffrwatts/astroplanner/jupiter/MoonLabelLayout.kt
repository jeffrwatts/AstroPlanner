package com.jeffrwatts.astroplanner.jupiter

import com.jeffrwatts.astroplanner.astro.JupiterMoon

/**
 * Placement of the moon labels on the Jupiter view, as a pure function so Android and iOS draw the
 * same layout (ADR 0022). The platform UI measures the text and the view, calls [place], then only
 * draws the rectangles it gets back. All values are in pixels, origin at the top left of the view.
 */
object MoonLabelLayout {

    /**
     * Places a label for each moon in [moons].
     *
     * A moon whose dot lies inside the view gets a label next to the dot: to the right, else left,
     * above, then below, whichever is first free of other labels, of every dot and shadow, and
     * inside the view. If any moon has no free place, the labels of all on-screen moons are stacked
     * in a column beside the group, each with a leader line to its dot. A moon outside the view gets an arrow marker
     * at the edge it lies beyond, on the line from [centreX], [centreY] (Jupiter) towards it.
     *
     * @param shadows shadow dots that labels must not cover.
     * @param gap space kept between a label and what it avoids.
     */
    fun place(
        moons: List<MoonLabelInput>,
        shadows: List<Dot>,
        viewWidth: Float,
        viewHeight: Float,
        centreX: Float,
        centreY: Float,
        gap: Float,
    ): MoonLabelResult {
        val view = Box(0f, 0f, viewWidth, viewHeight)
        val onScreen = moons.filter { view.contains(it.x, it.y) }
        val offScreen = moons.filterNot { view.contains(it.x, it.y) }

        val dots = shadows + onScreen.filter { it.hasDot }.map { Dot(it.x, it.y, it.dotRadius) }
        val placed = mutableListOf<PlacedLabel>()
        val unplaced = mutableListOf<MoonLabelInput>()
        for (moon in onScreen) {
            val box = candidates(moon, gap).firstOrNull { box ->
                view.encloses(box) &&
                    placed.none { it.box.overlaps(box, gap) } &&
                    dots.none { box.overlaps(it, gap) }
            }
            if (box != null) placed += PlacedLabel(moon.moon, box, leader = null) else unplaced += moon
        }
        // One column for the whole group, so the labels of a crowd never cross each other.
        val labels = if (unplaced.isEmpty()) placed else stack(onScreen, dots, view, gap)

        return MoonLabelResult(
            labels = labels,
            markers = edgeMarkers(offScreen, view, centreX, centreY, gap),
        )
    }

    private fun candidates(moon: MoonLabelInput, gap: Float): List<Box> {
        val reach = (if (moon.hasDot) moon.dotRadius else 0f) + gap
        val w = moon.labelWidth
        val h = moon.labelHeight
        return listOf(
            Box(moon.x + reach, moon.y - h / 2, w, h), // right
            Box(moon.x - reach - w, moon.y - h / 2, w, h), // left
            Box(moon.x - w / 2, moon.y - reach - h, w, h), // above
            Box(moon.x - w / 2, moon.y + reach, w, h), // below
        )
    }

    /** A column of labels beside the group of [moons], ordered top to bottom like their dots. */
    private fun stack(moons: List<MoonLabelInput>, dots: List<Dot>, view: Box, gap: Float): List<PlacedLabel> {
        val ordered = moons.sortedBy { it.y }
        val width = ordered.maxOf { it.labelWidth }
        val total = ordered.sumOf { it.labelHeight.toDouble() }.toFloat() + gap * (ordered.size - 1)
        val top = (ordered.sumOf { it.y.toDouble() }.toFloat() / ordered.size - total / 2)
            .coerceIn(0f, maxOf(0f, view.height - total))
        val reach = ordered.maxOf { if (it.hasDot) it.dotRadius else 0f } + 2 * gap
        val right = ordered.maxOf { it.x } + reach
        val left = ordered.minOf { it.x } - reach - width

        fun column(x: Float): List<Box> {
            var y = top
            return ordered.map { m -> Box(x, y, m.labelWidth, m.labelHeight).also { y += m.labelHeight + gap } }
        }
        fun fits(column: List<Box>) = column.all { b ->
            view.encloses(b) && dots.none { b.overlaps(it, gap) }
        }
        val rightColumn = column(right)
        val leftColumn = column(left)
        val boxes = when {
            fits(rightColumn) -> rightColumn
            fits(leftColumn) -> leftColumn
            // Neither side is clear: keep the column inside the view on the side with more room.
            view.width - right >= left + width -> column(right.coerceIn(0f, maxOf(0f, view.width - width)))
            else -> column(left.coerceIn(0f, maxOf(0f, view.width - width)))
        }
        return ordered.mapIndexed { i, m ->
            val box = boxes[i]
            val edgeX = if (box.left >= m.x) box.left else box.right
            PlacedLabel(m.moon, box, Leader(m.x, m.y, edgeX, box.top + box.height / 2))
        }
    }

    private fun edgeMarkers(moons: List<MoonLabelInput>, view: Box, cx: Float, cy: Float, gap: Float): List<EdgeMarker> {
        val result = mutableListOf<EdgeMarker>()
        val byEdge = moons.map { edgeOf(it, view, cx, cy) }.groupBy { it.edge }
        // Left and right first: top and bottom then keep clear of them, so corners never collide.
        for (edge in listOf(Edge.LEFT, Edge.RIGHT, Edge.TOP, Edge.BOTTOM)) {
            val entries = byEdge[edge] ?: continue
            val vertical = edge == Edge.LEFT || edge == Edge.RIGHT
            val ordered = entries.sortedBy { if (vertical) it.hitY else it.hitX }
            val sizes = ordered.map { e -> e.moon.markerSize(edge).let { if (vertical) it.height else it.width } }
            // The stretch of the edge that is free of markers already placed on other edges.
            var low = 0f
            var high = if (vertical) view.height else view.width
            if (!vertical) {
                val band = ordered.maxOf { it.moon.markerSize(edge).height }
                val strip = Box(0f, if (edge == Edge.TOP) 0f else view.height - band, view.width, band)
                for (other in result) {
                    if (!other.box.overlaps(strip, gap)) continue
                    // Move away from the corner the other marker sits in.
                    if (other.box.left + other.box.width / 2 < view.width / 2) {
                        low = maxOf(low, other.box.right + gap)
                    } else {
                        high = minOf(high, other.box.left - gap)
                    }
                }
                high = maxOf(high, low)
            }
            // Wanted start of each marker along the edge, centred where the line meets the edge.
            val starts = ordered.mapIndexed { i, e -> (if (vertical) e.hitY else e.hitX) - sizes[i] / 2 }.toMutableList()
            for (i in starts.indices) {
                starts[i] = starts[i].coerceAtLeast(if (i == 0) low else starts[i - 1] + sizes[i - 1] + gap)
            }
            // Pull back from the far end if the last ones ran off it, keeping order and spacing.
            for (i in starts.indices.reversed()) {
                val end = if (i == starts.lastIndex) high else starts[i + 1] - gap
                starts[i] = minOf(starts[i], end - sizes[i])
            }
            for (i in starts.indices) {
                val m = ordered[i].moon
                val size = m.markerSize(edge)
                val start = starts[i].coerceAtLeast(low)
                val box = when (edge) {
                    Edge.LEFT -> Box(0f, start, size.width, size.height)
                    Edge.RIGHT -> Box(view.width - size.width, start, size.width, size.height)
                    Edge.TOP -> Box(start, 0f, size.width, size.height)
                    Edge.BOTTOM -> Box(start, view.height - size.height, size.width, size.height)
                }
                result += EdgeMarker(m.moon, edge, box)
            }
        }
        return result
    }

    private class Hit(val moon: MoonLabelInput, val edge: Edge, val hitX: Float, val hitY: Float)

    private fun edgeOf(moon: MoonLabelInput, view: Box, cx: Float, cy: Float): Hit {
        val dx = moon.x - cx
        val dy = moon.y - cy
        val tx = when {
            dx > 0f -> (view.width - cx) / dx
            dx < 0f -> -cx / dx
            else -> Float.POSITIVE_INFINITY
        }
        val ty = when {
            dy > 0f -> (view.height - cy) / dy
            dy < 0f -> -cy / dy
            else -> Float.POSITIVE_INFINITY
        }
        val t = minOf(tx, ty)
        val edge = if (tx <= ty) (if (dx > 0f) Edge.RIGHT else Edge.LEFT) else (if (dy > 0f) Edge.BOTTOM else Edge.TOP)
        return Hit(moon, edge, cx + dx * t, cy + dy * t)
    }
}

/** A moon to label: its dot centre, dot size, and the measured sizes of its label and edge marker. */
data class MoonLabelInput(
    val moon: JupiterMoon,
    val x: Float,
    val y: Float,
    /** False for a moon behind Jupiter or in its shadow: its label is drawn but it has no dot. */
    val hasDot: Boolean,
    val dotRadius: Float,
    val labelWidth: Float,
    val labelHeight: Float,
    /** Size of the marker on each edge: the arrow differs per edge, so the width can too. */
    val markerSizes: Map<Edge, MarkerSize>,
) {
    fun markerSize(edge: Edge): MarkerSize = markerSizes.getValue(edge)
}

data class MarkerSize(val width: Float, val height: Float)

data class Dot(val x: Float, val y: Float, val radius: Float)

/** A rectangle with its top left corner at [left], [top]. */
data class Box(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height

    fun contains(px: Float, py: Float) = px >= left && px <= right && py >= top && py <= bottom
    fun encloses(other: Box) = other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom

    /** Whether the two boxes come closer than [gap]. */
    fun overlaps(other: Box, gap: Float = 0f) =
        left < other.right + gap && other.left < right + gap && top < other.bottom + gap && other.top < bottom + gap

    /** Whether the dot, grown by [gap], touches this box. */
    fun overlaps(dot: Dot, gap: Float = 0f): Boolean {
        val dx = dot.x - dot.x.coerceIn(left, right)
        val dy = dot.y - dot.y.coerceIn(top, bottom)
        val reach = dot.radius + gap
        return dx * dx + dy * dy < reach * reach
    }
}

/** A label plate. [leader] is set when the label is stacked away from its dot. */
data class PlacedLabel(val moon: JupiterMoon, val box: Box, val leader: Leader?)

/** A thin line from a moon's dot to its label. */
data class Leader(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float)

enum class Edge { LEFT, RIGHT, TOP, BOTTOM }

/** The marker for a moon beyond [edge]; the arrow points towards the moon. */
data class EdgeMarker(val moon: JupiterMoon, val edge: Edge, val box: Box) {
    val arrow: String get() = edge.arrow
}

/** The arrow character that points towards a moon beyond this edge. */
val Edge.arrow: String
    get() = when (this) {
        Edge.LEFT -> "◀"
        Edge.RIGHT -> "▶"
        Edge.TOP -> "▲"
        Edge.BOTTOM -> "▼"
    }

data class MoonLabelResult(val labels: List<PlacedLabel>, val markers: List<EdgeMarker>)
