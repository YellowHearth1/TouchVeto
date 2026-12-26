package org.neocities.yellowhearth1.touchveto

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GuardSettings(
    val enabled: Boolean = true,
    val landscapeOnly: Boolean = false,
    val closeShadeInLandscape: Boolean = true,
    val signWhenLocked: Boolean = true,
    val zones: List<Zone> = emptyList(),
)

/**
 * The saved settings and the live state that the screens and the service share in one process.
 *
 * @param always storage that can be read on the lock screen after a restart, before the first unlock.
 * @param unlocked the ordinary storage, which is encrypted until then.
 */
class GuardStore(always: Context, unlocked: Context) {
    private val preferences = always.getSharedPreferences("guard", Context.MODE_PRIVATE)
    private val mutableSettings = MutableStateFlow(load())

    /** The touches stopped in the protected spots, also on the lock screen. */
    val blocked = journal(always, "blocked")

    /**
     * The touches a scan has seen. They come from the whole screen, and somebody may type a real PIN
     * into it, so they stay encrypted until the phone is unlocked. Only for pages of this app: they
     * open after that, and the service must not ask for it before.
     */
    val found by lazy { journal(unlocked, "found") }

    val settings: StateFlow<GuardSettings> = mutableSettings.asStateFlow()

    /** True while the accessibility service is connected. */
    val serviceRunning = MutableStateFlow(false)

    /** True while a scan runs: the zones step aside so the scan can see the false touches. */
    val scanning = MutableStateFlow(false)

    /** How many pages of this app are open. One closes only after the next has opened. */
    val openPages = MutableStateFlow(0)

    /** Touches stopped since the service started. */
    val blockedTouches = MutableStateFlow(0)

    fun mark(record: TouchRecord, isFalse: Boolean) = (if (record.blocked) blocked else found).mark(record.id, isFalse)

    fun clearJournal() {
        blocked.clear()
        found.clear()
    }

    private fun journal(context: Context, name: String): TouchJournal {
        val file = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        return TouchJournal(
            saved = file.getString(RECORDS, null).orEmpty(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            save = { file.edit(commit = true) { putString(RECORDS, it) } },
        )
    }

    fun change(transform: (GuardSettings) -> GuardSettings) {
        mutableSettings.update { old ->
            val new = transform(old)
            // A slider may not cover so much that the phone cannot be used.
            if (new.zones.fits()) new else new.copy(zones = old.zones)
        }
        val current = mutableSettings.value
        preferences.edit {
            putBoolean(ENABLED, current.enabled)
            putBoolean(LANDSCAPE_ONLY, current.landscapeOnly)
            putBoolean(CLOSE_SHADE, current.closeShadeInLandscape)
            putBoolean(SIGN, current.signWhenLocked)
            putString(ZONES, current.zones.encode())
        }
    }

    /** Turns the protection on and adds [zones] to the protected spots; false if not all of them fit. */
    fun protect(zones: List<Zone>): Boolean {
        change { it.copy(enabled = true, zones = it.zones.withinLimit(zones)) }
        return zones.all { added -> settings.value.zones.any { it.covers(added) } }
    }

    private fun load(): GuardSettings {
        val defaults = GuardSettings()
        return GuardSettings(
            enabled = preferences.getBoolean(ENABLED, defaults.enabled),
            landscapeOnly = preferences.getBoolean(LANDSCAPE_ONLY, defaults.landscapeOnly),
            closeShadeInLandscape = preferences.getBoolean(CLOSE_SHADE, defaults.closeShadeInLandscape),
            signWhenLocked = preferences.getBoolean(SIGN, defaults.signWhenLocked),
            // Without the cut, change() would refuse to remove zones one by one while the rest is too big.
            zones = decodeZones(preferences.getString(ZONES, null).orEmpty()).cutToLimit(),
        )
    }

    private companion object {
        const val ENABLED = "enabled"
        const val LANDSCAPE_ONLY = "landscape_only"
        const val CLOSE_SHADE = "close_shade_in_landscape"
        const val SIGN = "sign_when_locked"
        const val ZONES = "zones"
        const val RECORDS = "records"
    }
}

class TouchVetoApp : Application() {
    val store by lazy { GuardStore(always = createDeviceProtectedStorageContext(), unlocked = this) }
}

val Context.guardStore get() = (applicationContext as TouchVetoApp).store
