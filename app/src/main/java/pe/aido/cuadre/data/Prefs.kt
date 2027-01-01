package pe.aido.cuadre.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import pe.aido.cuadre.core.AnnounceQuota.Counter
import java.time.LocalDate

/** How this phone uses Cuadre, picked on the first screen. */
enum class UseMode {
    /** Alone, no account: everything stays on the phone. */
    LOCAL,
    /** The store owner: signs in and links their phones to their store. */
    OWNER,
    /** An employee's phone: joins the store with the owner's 6-digit code, no account. */
    WORKER,
}

/**
 * The mode the app actually runs in. Stores are hidden while Cuadre focuses on drivers, so every
 * saved mode runs as a single phone; the saved value is kept for when accounts come back.
 */
@Suppress("UnusedReceiverParameter")
fun UseMode?.effective(): UseMode = UseMode.LOCAL

/** Small on-device settings. Exposed as flows so the UI and background services stay in sync. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("cuadre", Context.MODE_PRIVATE)

    private fun bool(key: String, default: Boolean) = MutableStateFlow(sp.getBoolean(key, default))

    private val _tillMode = bool(KEY_TILL_MODE, false)
    private val _onboarded = bool(KEY_ONBOARDED, false)
    private val _voice = bool(KEY_VOICE, true)
    private val _listenerConnected = bool(KEY_LISTENER_CONNECTED, true)

    private val _mode = MutableStateFlow(sp.getString(KEY_MODE, null)?.let { runCatching { UseMode.valueOf(it) }.getOrNull() })

    /** Null until the user picks one on the first screen. */
    val mode: StateFlow<UseMode?> = _mode

    fun setMode(mode: UseMode?) {
        sp.edit().putString(KEY_MODE, mode?.name).apply()
        _mode.value = mode
    }

    val tillMode: StateFlow<Boolean> = _tillMode
    val onboarded: StateFlow<Boolean> = _onboarded
    val voice: StateFlow<Boolean> = _voice

    /** Last known binding state of the notification listener (set by the service itself). */
    val listenerConnected: StateFlow<Boolean> = _listenerConnected

    fun setTillMode(on: Boolean) = put(KEY_TILL_MODE, on, _tillMode)
    fun setOnboarded(on: Boolean) = put(KEY_ONBOARDED, on, _onboarded)
    fun setVoice(on: Boolean) = put(KEY_VOICE, on, _voice)
    fun setListenerConnected(on: Boolean) = put(KEY_LISTENER_CONNECTED, on, _listenerConnected)

    private val _dailyGoal = MutableStateFlow(sp.getLong(KEY_DAILY_GOAL, 0L))

    /** Daily income goal in cents; 0 = no goal. */
    val dailyGoalCents: StateFlow<Long> = _dailyGoal

    fun setDailyGoalCents(cents: Long) {
        val v = cents.coerceAtLeast(0L)
        sp.edit().putLong(KEY_DAILY_GOAL, v).apply()
        _dailyGoal.value = v
    }

    private val _announced = MutableStateFlow(Counter(sp.getString(KEY_ANNOUNCED_DAY, null), sp.getInt(KEY_ANNOUNCED_COUNT, 0)))

    /** Announcements made so far, with the day they belong to. Observe it to refresh the quota hint. */
    val announced: StateFlow<Counter> = _announced

    fun announcedToday(today: LocalDate): Int = _announced.value.on(today)

    /** Counts one announcement on [today]; the count starts over when the day changed. */
    @Synchronized
    fun countAnnouncement(today: LocalDate) {
        val next = _announced.value.counted(today)
        sp.edit().putString(KEY_ANNOUNCED_DAY, next.day).putInt(KEY_ANNOUNCED_COUNT, next.count).apply()
        _announced.value = next
    }

    private fun put(key: String, value: Boolean, flow: MutableStateFlow<Boolean>) {
        sp.edit().putBoolean(key, value).apply()
        flow.value = value
    }

    private companion object {
        const val KEY_TILL_MODE = "till_mode"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_VOICE = "voice"
        const val KEY_LISTENER_CONNECTED = "listener_connected"
        const val KEY_MODE = "use_mode"
        const val KEY_ANNOUNCED_DAY = "announced_day"
        const val KEY_ANNOUNCED_COUNT = "announced_count"
        const val KEY_DAILY_GOAL = "daily_goal_cents"
    }
}
