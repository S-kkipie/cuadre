package pe.aido.cuadre.core

import java.time.LocalDate

/** Free plan: only the first [FREE_DAILY] fresh payments of each day are announced. Pro has no limit. */
object AnnounceQuota {
    const val FREE_DAILY = 10

    fun mayAnnounce(isPro: Boolean, announcedToday: Int): Boolean = isPro || announcedToday < FREE_DAILY

    /** Announcements made on [day] (ISO date); a stored count from another day no longer applies. */
    data class Counter(val day: String?, val count: Int) {
        fun on(today: LocalDate): Int = if (day == today.toString()) count else 0
        fun counted(today: LocalDate): Counter = Counter(today.toString(), on(today) + 1)
    }
}
