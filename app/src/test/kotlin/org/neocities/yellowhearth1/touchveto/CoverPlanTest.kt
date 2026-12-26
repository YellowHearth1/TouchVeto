package org.neocities.yellowhearth1.touchveto

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPlanTest {
    private val camera = Zone(0.375f, 0f, 0.625f, 0.0625f)
    private val pinKey = Zone(0.375f, 0.5f, 0.625f, 0.625f)
    private val settings = GuardSettings(zones = listOf(camera, pinKey))
    private val statusBar = 145
    private val upright = state(turns = 0)

    private fun state(turns: Int, buttons: Boolean = true) = ScreenState(
        screen = phone(turns),
        edges = edges(turns, buttons),
        locked = false,
        editing = false,
        scanning = false,
    )

    private fun phone(turns: Int) = phoneScreen(turns, 1440, 3120, naturallyWide = false)

    /** The camera at the top of the glass; three buttons at its bottom, or a swipe at the bottom of the screen. */
    private fun edges(turns: Int, buttons: Boolean) = screenEdges(
        screen = phone(turns),
        statusBar = if (turns == 0) statusBar else 98,
        cutout = when (turns) {
            0 -> Sides(top = statusBar)
            1 -> Sides(left = statusBar)
            2 -> Sides(bottom = statusBar)
            else -> Sides(right = statusBar)
        },
        navigation = when {
            !buttons -> Sides(bottom = 112)
            turns == 1 -> Sides(right = 168)
            turns == 3 -> Sides(left = 168)
            else -> Sides(bottom = 168)
        },
    )

    private fun swallowed(settings: GuardSettings, state: ScreenState) =
        coversNow(settings, state, SHADE_EDGE).filter { it.swallowsTouches }.map { it.zone }

    @Test
    fun `an unlocked phone has every zone covered`() {
        assertEquals(listOf(camera, pinKey), swallowed(settings, upright))
    }

    @Test
    fun `on the lock screen only the status bar beside the camera stays covered`() {
        val bar = statusBar / 3120f
        assertEquals(listOf(camera.copy(bottom = bar)), swallowed(settings, upright.copy(locked = true)))
    }

    @Test
    fun `the sign lies right below the status bar of a locked upright phone and nowhere else`() {
        val locked = upright.copy(locked = true)
        assertEquals(statusBar / 3120f, signTop(settings, locked))
        assertNull(signTop(settings, upright))
        assertNull(signTop(settings.copy(signWhenLocked = false), locked))
        assertNull(signTop(settings.copy(enabled = false), locked))
        for (turns in 1..3) assertNull(signTop(settings, state(turns).copy(locked = true)))
    }

    @Test
    fun `in the app the zones are shown whole and block no buttons`() {
        val covers = coversNow(settings, upright.copy(editing = true), SHADE_EDGE)
        assertEquals(settings.zones, covers.filter { !it.swallowsTouches }.map { it.zone })
        assertEquals(listOf(camera.copy(bottom = statusBar / 3120f)), covers.filter { it.swallowsTouches }.map { it.zone })
    }

    @Test
    fun `a spot over the back button of this app does not block it`() {
        val overBack = GuardSettings(zones = listOf(Zone(0f, 0f, 0.2f, 0.1f)))
        val back = TouchPoint(0.1f, 0.08f)
        assertTrue(swallowed(overBack, upright.copy(editing = true)).none { it.contains(back) })
        assertTrue(swallowed(overBack, upright).any { it.contains(back) })
    }

    @Test
    fun `the emergency call of a locked phone held upside down stays free`() {
        assertTrue(swallowed(settings, state(turns = 2).copy(locked = true)).isEmpty())
        assertEquals(2, swallowed(settings, state(turns = 2)).size)
    }

    @Test
    fun `on its side the zones move and the top edge is covered`() {
        assertEquals(
            listOf(Zone(0f, 0f, 1f, SHADE_EDGE), camera.rotated(1), pinKey.rotated(1)),
            swallowed(settings, state(turns = 1)),
        )
        assertEquals(2, swallowed(settings.copy(closeShadeInLandscape = false), state(turns = 1)).size)
    }

    @Test
    fun `nothing is covered upright when only the side position is protected`() {
        val sideOnly = settings.copy(landscapeOnly = true)
        assertTrue(swallowed(sideOnly, upright).isEmpty())
        assertEquals(3, swallowed(sideOnly, state(turns = 3)).size)
    }

    @Test
    fun `a scan and the switch take every cover away`() {
        assertTrue(swallowed(settings, upright.copy(scanning = true)).isEmpty())
        assertTrue(swallowed(settings.copy(enabled = false), state(turns = 1)).isEmpty())
    }

    @Test
    fun `only covers near the top edge keep the shade closed`() {
        assertEquals(listOf(true, false), coversNow(settings, upright, SHADE_EDGE).map { it.reachesShade })
        // On its side, the camera is at the left edge and the healthy long edge is at the top.
        assertEquals(listOf(true, false, false), coversNow(settings, state(turns = 1), SHADE_EDGE).map { it.reachesShade })
    }

    @Test
    fun `a crack along the side leaves the swipe home when that side is at the bottom`() {
        val crack = Zone(0f, 0.1f, 0.12f, 1f)
        val side = state(turns = 1, buttons = false)
        val strip = side.edges.navigation.single()
        assertEquals(listOf(crack.rotated(1).copy(bottom = strip.top)), swallowed(sideOf(crack), side))
        // Upright, the same crack is beside the buttons and stays covered whole.
        assertEquals(listOf(crack), swallowed(sideOf(crack), upright))
    }

    private fun sideOf(zone: Zone) = GuardSettings(zones = listOf(zone), closeShadeInLandscape = false)

    @Test
    fun `no set of spots locks the person out, however the phone is turned`() {
        val random = Random(1)
        var checked = 0
        while (checked < 20_000) {
            val zones = randomZones(random).takeIf { it.fits() } ?: continue
            checked++
            for (turns in 0..3) for (buttons in listOf(true, false)) for (locked in listOf(true, false)) {
                val state = state(turns, buttons).copy(locked = locked)
                val covers = swallowed(GuardSettings(zones = zones), state)
                val what = "$zones, turned $turns, buttons $buttons, locked $locked"
                assertTrue("no button left: $what", state.edges.navigation.all { hasFreeButton(it, covers) })
                if (locked) {
                    val shadeStrip = Zone(0f, 0f, 1f, SHADE_EDGE)
                    assertTrue("lock screen covered: $what", covers.all { it == shadeStrip || state.edges.spare!!.covers(it) })
                }
            }
        }
    }

    /** One to four spots; half of them where the navigation is or may come to be. */
    private fun randomZones(random: Random) = List(random.nextInt(1, 5)) {
        val width = 0.02f + random.nextFloat() * random.nextFloat()
        val height = 0.01f + random.nextFloat() * random.nextFloat()
        val left = random.nextFloat() * (1 - width).coerceAtLeast(0f)
        val top = random.nextFloat() * (1 - height).coerceAtLeast(0f)
        when (random.nextInt(6)) {
            0 -> Zone(left, 1 - height.coerceAtMost(0.2f), (left + width / 3).coerceAtMost(1f), 1f)
            1 -> Zone(0f, top, width.coerceAtMost(0.2f), (top + height * 2).coerceAtMost(1f))
            2 -> Zone(1 - width.coerceAtMost(0.2f), top, 1f, (top + height * 2).coerceAtMost(1f))
            else -> Zone(left, top, (left + width).coerceAtMost(1f), (top + height).coerceAtMost(1f))
        }
    }

    /**
     * The middles of the buttons in SystemUI: config_navBarLayout gives three of them the weights .5W, 1W
     * and a spacer of 1, config_navBarLayoutQuickstep gives back 1.7W and leaves the other end empty.
     * Each is 70 dp wide. The order turns with the language; some makers let the person turn it, too.
     */
    private val navigationBars = listOf(listOf(0.25f, 0.5f, 0.75f), listOf(0.23f, 0.5f, 0.77f), listOf(0.193f, 0.5f), listOf(0.5f, 0.807f))

    /** Whatever buttons the bar has, at least a third of one has to take touches. */
    private fun hasFreeButton(strip: Zone, covers: List<Zone>) = navigationBars.all { bar ->
        bar.any { centre ->
            val button = if (strip.width > strip.height) {
                strip.copy(left = centre - 0.085f, right = centre + 0.085f)
            } else {
                strip.copy(top = centre - 0.085f, bottom = centre + 0.085f)
            }
            covers.sumOf { (it.intersection(button)?.area ?: 0f).toDouble() } <= button.area * 2 / 3
        }
    }

    /** Launcher3 puts the three buttons of a taskbar together at one end, 180 dp wide: one spot could take them all. */
    @Test
    fun `on a large screen the bar with the buttons is never covered`() {
        val random = Random(2)
        val overButtons = Zone(0.8f, 0.92f, 1f, 1f)
        assertTrue(listOf(overButtons).fits())
        for (turns in 0..3) for (buttons in listOf(true, false)) {
            val large = state(turns, buttons).copy(largeScreen = true)
            val sets = List(500) { randomZones(random) } + listOf(listOf(overButtons), listOf(overButtons.rotated(4 - turns)))
            for (zones in sets) {
                val covers = swallowed(GuardSettings(zones = zones), large)
                assertTrue("$zones, turned $turns", large.edges.navigation.all { bar -> covers.all { it.intersection(bar) == null } })
            }
        }
    }

    @Test
    fun `a touch on another app has no place, whatever corner Android gives for it`() {
        for (turns in 0..3) {
            val screen = phone(turns)
            val everywhere = listOf(Cover(Zone(0f, 0f, 1f, 1f), swallowsTouches = true))
            val corner = Zone(0f, 0f, 0f, 0f).rotated(turns)
            assertFalse(everywhere.hold(0f, 0f, screen))
            assertFalse(everywhere.hold(corner.left * screen.width, corner.top * screen.height, screen))
            assertTrue(everywhere.hold(300f, 5f, screen))
        }
    }

    @Test
    fun `a touch beside the covers or on the picture of a spot is not on a cover`() {
        val covers = coversNow(settings, upright.copy(editing = true), SHADE_EDGE)
        assertTrue(covers.hold(720f, 20f, upright.screen))
        assertFalse(covers.hold(720f, 1700f, upright.screen))
        assertFalse(covers.hold(100f, 20f, upright.screen))
    }

    private companion object {
        const val SHADE_EDGE = 0.02f
    }
}
