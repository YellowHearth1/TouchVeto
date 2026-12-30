package org.neocities.yellowhearth1.touchveto

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent

class MainActivity : PageActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cameraArea = cameraArea()
        val actions = MainActions(
            openAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            openAppInfo = {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
                )
            },
            openSpot = { startActivity(Intent(this, SpotActivity::class.java).putExtra(SpotActivity.EXTRA_INDEX, it)) },
            scan = { handsOff ->
                startActivity(Intent(this, ScanActivity::class.java).putExtra(ScanActivity.EXTRA_HANDS_OFF, handsOff))
            },
            openJournal = { startActivity(Intent(this, JournalActivity::class.java)) },
            protectCamera = { protect(listOf(cameraArea)) },
        )
        setContent {
            GuardTheme { MainScreen(guardStore, cameraArea, actions) }
        }
    }

    /**
     * The camera hole, wherever this phone has it, and a wide strip on both sides of it. Where
     * Android does not tell of a hole, the middle of the top edge.
     *
     * On a badly glued screen the false touches appear at the very edge beside the hole, so the
     * reserve is wide rather than tall. The shade still opens from the rest of the edge.
     */
    private fun cameraArea(): Zone {
        val screen = phoneScreen()
        val hole = if (androidVersion.tellsPlaces) builtInDisplay.cutout?.boundingRects?.firstOrNull() else null
        val upright = if (hole == null) {
            Zone(0.5f, 0f, 0.5f, 0f)
        } else {
            // The cutout is given for the current rotation; turning it back makes it upright.
            Zone(
                hole.left.toFloat() / screen.width,
                hole.top.toFloat() / screen.height,
                hole.right.toFloat() / screen.width,
                hole.bottom.toFloat() / screen.height,
            ).rotated((4 - screen.quarterTurns) % 4)
        }
        val density = resources.displayMetrics.density
        return upright.expanded(
            CAMERA_SIDE_DP * density / screen.uprightWidth,
            CAMERA_BELOW_DP * density / screen.uprightHeight,
        )
    }

    private companion object {
        const val CAMERA_SIDE_DP = 56
        const val CAMERA_BELOW_DP = 8
    }
}
