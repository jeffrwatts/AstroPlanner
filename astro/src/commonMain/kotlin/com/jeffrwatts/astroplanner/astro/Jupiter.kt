package com.jeffrwatts.astroplanner.astro

import io.github.cosinekitty.astronomy.Aberration
import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.StateVector
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.geoVector
import io.github.cosinekitty.astronomy.helioVector
import io.github.cosinekitty.astronomy.jupiterMoons
import io.github.cosinekitty.astronomy.rotationAxis
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The four Galilean moons, innermost first. */
enum class JupiterMoon { IO, EUROPA, GANYMEDE, CALLISTO }

/** A point on the sky plane around Jupiter, in Jupiter equatorial radii (east and north positive). */
data class JupiterOffset(val eastRadii: Double, val northRadii: Double)

/**
 * One moon as seen from Earth, offset from the centre of Jupiter's disk on the sky plane, in
 * Jupiter equatorial radii: [eastRadii] is positive towards celestial east, [northRadii] towards
 * celestial north.
 *
 * The flags are independent: a moon can be both behind Jupiter and in its shadow.
 */
data class JupiterMoonState(
    val moon: JupiterMoon,
    val eastRadii: Double,
    val northRadii: Double,
    /** In front of Jupiter and inside the outline of its disk. */
    val isTransiting: Boolean,
    /** Behind Jupiter and hidden by its disk. */
    val isOcculted: Boolean,
    /** Inside Jupiter's shadow, so not lit by the Sun. */
    val isEclipsed: Boolean,
    /** Where this moon's shadow falls on the side of Jupiter facing Earth, or null if it does not. */
    val shadow: JupiterOffset?,
)

/**
 * Jupiter and its moons at one moment, as seen from the centre of the Earth.
 *
 * [northPoleAngleDegrees] is the position angle of Jupiter's north pole on the sky: from
 * celestial north, towards east. [earthLatitudeDegrees] is the planetocentric latitude of the
 * point facing Earth (positive when the north pole is tilted towards us).
 * [centralMeridianSystemII] is the System II longitude (0 to 360) facing Earth, the system the
 * Great Red Spot's longitude is given in.
 */
data class JupiterView(
    val northPoleAngleDegrees: Double,
    val earthLatitudeDegrees: Double,
    val centralMeridianSystemII: Double,
    val moons: List<JupiterMoonState>,
) {
    fun moon(moon: JupiterMoon): JupiterMoonState = moons.first { it.moon == moon }
}

enum class JupiterEventKind {
    /** The Great Red Spot crosses the central meridian. */
    RED_SPOT_TRANSIT,
    MOON_TRANSIT_START, MOON_TRANSIT_END,
    SHADOW_TRANSIT_START, SHADOW_TRANSIT_END,
    OCCULTATION_START, OCCULTATION_END,
    ECLIPSE_START, ECLIPSE_END,
}

/** [moon] is null for [JupiterEventKind.RED_SPOT_TRANSIT]. */
data class JupiterEvent(val kind: JupiterEventKind, val moon: JupiterMoon?, val time: Instant)

/**
 * Jupiter, its moons and their shadows (ADR 0022). Moon positions come from Astronomy Engine's
 * `jupiterMoons` with light time applied, projected onto the sky plane. Stateless and safe to
 * call from any thread.
 */
object Jupiter {

    /** Apparent polar diameter over equatorial diameter, for drawing and for the disk outline. */
    const val POLAR_TO_EQUATORIAL_RATIO = 0.93513

    /** How Jupiter and its moons look at [at]. */
    fun view(at: Instant): JupiterView {
        val time = at.toTime()
        val toJupiter = geoVector(Body.Jupiter, time, Aberration.None)
        val distanceAu = toJupiter.length()
        val u = Vec(toJupiter.x / distanceAu, toJupiter.y / distanceAu, toJupiter.z / distanceAu)

        // Axes of the sky plane in the J2000 equatorial frame: east, north, and the line of sight u.
        val east = Vec(0.0, 0.0, 1.0).cross(u).unit()
        val north = u.cross(east)

        // Light left Jupiter and its moons one light time ago; the Sun's direction is from then too.
        val emitted = time.addDays(-distanceAu / LIGHT_TIME_AU_PER_DAY)
        val pole = rotationAxis(Body.Jupiter, emitted).north.let { Vec(it.x, it.y, it.z) }
        val poleAngle = toDegrees(atan2(pole.dot(east), pole.dot(north)))
        val earthLatitude = toDegrees(asin((-pole.dot(u)).coerceIn(-1.0, 1.0)))

        val sun = helioVector(Body.Jupiter, emitted).let { Vec(it.x, it.y, it.z) }
        val sunDistanceAu = sun.length()
        val towardSun = Vec(-sun.x / sunDistanceAu, -sun.y / sunDistanceAu, -sun.z / sunDistanceAu)

        val info = jupiterMoons(emitted)
        val moons = listOf(
            JupiterMoon.IO to info.io, JupiterMoon.EUROPA to info.europa,
            JupiterMoon.GANYMEDE to info.ganymede, JupiterMoon.CALLISTO to info.callisto,
        ).map { (moon, vector) ->
            moonState(moon, vector, Frame(east, north, u, towardSun, sunDistanceAu, poleAngle))
        }
        return JupiterView(poleAngle, earthLatitude, centralMeridianSystemII(at), moons)
    }

    /**
     * System II longitude of the central meridian at [at], 0 to 360, from Meeus,
     * *Astronomical Algorithms*, ch. 43 (low-accuracy formulas, good to about a degree).
     */
    fun centralMeridianSystemII(at: Instant): Double {
        val d = at.toTime().tt
        val v = 172.74 + 0.00111588 * d
        val m = 357.529 + 0.9856003 * d
        val n = 20.020 + 0.0830853 * d + 0.329 * sinDeg(v)
        val j = 66.115 + 0.9025179 * d - 0.329 * sinDeg(v)
        val a = 1.915 * sinDeg(m) + 0.020 * sinDeg(2 * m)
        val b = 5.555 * sinDeg(n) + 0.168 * sinDeg(2 * n)
        val k = j + a - b
        val r = 1.00014 - 0.01671 * cosDeg(m) - 0.00014 * cosDeg(2 * m)
        val bigR = 5.20872 - 0.25208 * cosDeg(n) - 0.00611 * cosDeg(2 * n)
        val delta = sqrt(bigR * bigR + r * r - 2 * bigR * r * cosDeg(k))
        val psi = toDegrees(asin(r / delta * sinDeg(k)))
        return normalizeDegrees(SYSTEM_II_EPOCH_LONGITUDE + SYSTEM_II_DEGREES_PER_DAY * (d - delta / 173.0) + psi - b)
    }

    /**
     * Every event during [start]..[end], in time order: the Great Red Spot crossing the central
     * meridian and, for each moon, the start and end of its transit, its shadow's transit, its
     * occultation and its eclipse. [redSpotLongitude] gives the spot's System II longitude at a
     * time. An interval already under way at [start] has no start event, and one still under way
     * at [end] has no end event.
     *
     * Each event is found by root-finding: the geometry is sampled every [SAMPLE_STEP], and each
     * change is bisected to within a second.
     */
    fun events(start: Instant, end: Instant, redSpotLongitude: (Instant) -> Double): List<JupiterEvent> {
        if (end <= start) return emptyList()
        val events = mutableListOf<JupiterEvent>()
        var time = start
        var view = view(time)
        var spotOffset = spotOffset(view, time, redSpotLongitude)
        while (time < end) {
            val nextTime = minOf(time + SAMPLE_STEP, end)
            val nextView = view(nextTime)
            val nextSpotOffset = spotOffset(nextView, nextTime, redSpotLongitude)

            if (spotOffset < 0 && nextSpotOffset >= 0 && nextSpotOffset - spotOffset < 90) {
                val found = bisect(time, nextTime) { spotOffset(view(it), it, redSpotLongitude) >= 0 }
                events += JupiterEvent(JupiterEventKind.RED_SPOT_TRANSIT, null, found)
            }
            for (moon in JupiterMoon.entries) {
                val from = view.moon(moon)
                val to = nextView.moon(moon)
                for (condition in CONDITIONS) {
                    val before = condition.test(from)
                    if (before == condition.test(to)) continue
                    val found = bisect(time, nextTime) { condition.test(view(it).moon(moon)) == !before }
                    events += JupiterEvent(if (before) condition.end else condition.start, moon, found)
                }
            }
            time = nextTime
            view = nextView
            spotOffset = nextSpotOffset
        }
        return events.sortedBy { it.time }
    }

    /** How far the central meridian has turned past the spot, -180 to 180: negative until the spot crosses it. */
    private fun spotOffset(view: JupiterView, at: Instant, redSpotLongitude: (Instant) -> Double): Double =
        normalizeDegrees(view.centralMeridianSystemII - redSpotLongitude(at) + 180.0) - 180.0

    /** The first time in ([lo], [hi]] at which [reached] holds, given it holds at [hi] and not at [lo]. */
    private fun bisect(lo: Instant, hi: Instant, reached: (Instant) -> Boolean): Instant {
        var low = lo
        var high = hi
        while (high - low > TOLERANCE) {
            val middle = low + (high - low) / 2
            if (reached(middle)) high = middle else low = middle
        }
        return high
    }

    private class Condition(
        val start: JupiterEventKind,
        val end: JupiterEventKind,
        val test: (JupiterMoonState) -> Boolean,
    )

    private val CONDITIONS = listOf(
        Condition(JupiterEventKind.MOON_TRANSIT_START, JupiterEventKind.MOON_TRANSIT_END) { it.isTransiting },
        Condition(JupiterEventKind.SHADOW_TRANSIT_START, JupiterEventKind.SHADOW_TRANSIT_END) { it.shadow != null },
        Condition(JupiterEventKind.OCCULTATION_START, JupiterEventKind.OCCULTATION_END) { it.isOcculted },
        Condition(JupiterEventKind.ECLIPSE_START, JupiterEventKind.ECLIPSE_END) { it.isEclipsed },
    )

    private class Frame(
        val east: Vec,
        val north: Vec,
        /** Unit vector from Earth to Jupiter. */
        val u: Vec,
        /** Unit vector from Jupiter to the Sun. */
        val towardSun: Vec,
        val sunDistanceAu: Double,
        val poleAngleDegrees: Double,
    )

    private fun moonState(moon: JupiterMoon, vector: StateVector, f: Frame): JupiterMoonState {
        val m = Vec(vector.x / JUPITER_RADIUS_AU, vector.y / JUPITER_RADIUS_AU, vector.z / JUPITER_RADIUS_AU)
        val x = m.dot(f.east)
        val y = m.dot(f.north)
        val depth = m.dot(f.u) // positive: farther from Earth than Jupiter's centre
        val onDisk = insideDisk(x, y, f.poleAngleDegrees)

        // Jupiter's shadow is a cone: its radius, in Jupiter radii, shrinks with distance from the planet.
        val along = m.dot(f.towardSun)
        val eclipsed = along < 0 && run {
            val offAxis = (m - f.towardSun * along).length()
            offAxis < 1.0 + along * (SUN_RADIUS_AU - JUPITER_RADIUS_AU) / f.sunDistanceAu
        }

        // The shadow lands where the ray from the moon, away from the Sun, first meets the planet.
        val away = f.towardSun * -1.0
        val b = m.dot(away)
        val discriminant = b * b - (m.dot(m) - 1.0)
        val shadow = if (discriminant < 0 || along < 0) null else {
            val hit = m + away * (-b - sqrt(discriminant))
            if (hit.dot(f.u) < 0) JupiterOffset(hit.dot(f.east), hit.dot(f.north)) else null
        }

        return JupiterMoonState(
            moon = moon,
            eastRadii = x,
            northRadii = y,
            isTransiting = depth < 0 && onDisk,
            isOcculted = depth > 0 && onDisk,
            isEclipsed = eclipsed,
            shadow = shadow,
        )
    }

    /** Whether a point is inside Jupiter's flattened disk, whose pole points at [poleAngleDegrees]. */
    private fun insideDisk(east: Double, north: Double, poleAngleDegrees: Double): Boolean {
        val angle = poleAngleDegrees * PI / 180.0
        val alongPole = east * sin(angle) + north * cos(angle)
        val acrossPole = east * cos(angle) - north * sin(angle)
        val scaled = alongPole / POLAR_TO_EQUATORIAL_RATIO
        return acrossPole * acrossPole + scaled * scaled < 1.0
    }

    private class Vec(val x: Double, val y: Double, val z: Double) {
        fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
        fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
        fun length() = sqrt(dot(this))
        fun unit() = length().let { Vec(x / it, y / it, z / it) }
        operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
        operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
        operator fun times(s: Double) = Vec(x * s, y * s, z * s)
    }

    private fun toDegrees(radians: Double) = radians * 180.0 / PI

    private fun sinDeg(degrees: Double) = sin(degrees * PI / 180.0)
    private fun cosDeg(degrees: Double) = cos(degrees * PI / 180.0)
    private fun normalizeDegrees(degrees: Double) = degrees - 360.0 * floor(degrees / 360.0)

    private fun Instant.toTime(): Time = Time.fromMillisecondsSince1970(toEpochMilliseconds())

    private const val AU_KM = 149_597_870.7
    private const val JUPITER_RADIUS_AU = 71_492.0 / AU_KM
    private const val SUN_RADIUS_AU = 695_700.0 / AU_KM
    private const val LIGHT_TIME_AU_PER_DAY = 173.1446327

    /** Meeus ch. 43, System II: longitude at J2000 and the rate of turning. */
    private const val SYSTEM_II_EPOCH_LONGITUDE = 187.23
    private const val SYSTEM_II_DEGREES_PER_DAY = 870.1869088

    private val SAMPLE_STEP: Duration = 5.minutes
    private val TOLERANCE: Duration = 1.seconds
}
