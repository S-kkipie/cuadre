package pe.aido.cuadre.core

import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.domain.Wallet
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class AppFilter { ALL, YAPE, PLIN }

sealed interface DateRange {
    data object Today : DateRange
    /** Monday to today. */
    data object ThisWeek : DateRange
    /** The 1st to today. */
    data object ThisMonth : DateRange
    data class Custom(val from: LocalDate, val to: LocalDate) : DateRange
}

/** The history screen's filters: a date range and which app the money came in through. */
object HistoryFilter {
    data class Split(val yape: Double, val plin: Double)

    fun bounds(range: DateRange, today: LocalDate): ClosedRange<LocalDate> = when (range) {
        DateRange.Today -> today..today
        DateRange.ThisWeek -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))..today
        DateRange.ThisMonth -> today.withDayOfMonth(1)..today
        is DateRange.Custom -> minOf(range.from, range.to)..maxOf(range.from, range.to)
    }

    fun matches(wallet: Wallet, app: AppFilter): Boolean = when (app) {
        AppFilter.ALL -> true
        AppFilter.YAPE -> wallet == Wallet.YAPE
        AppFilter.PLIN -> wallet != Wallet.YAPE
    }

    fun apply(
        payments: List<ConfirmedPayment>,
        range: DateRange,
        app: AppFilter,
        today: LocalDate,
        zone: ZoneId,
    ): List<ConfirmedPayment> {
        val b = bounds(range, today)
        return payments.filter {
            val d = Instant.ofEpochMilli(it.event.postedAtMillis).atZone(zone).toLocalDate()
            d in b && matches(it.event.wallet, app)
        }
    }

    /** Counted money by app; payments marked "No es un cobro" never count. */
    fun split(payments: List<ConfirmedPayment>): Split {
        val counted = payments.filter { it.excluded == null }
        return Split(
            yape = counted.filter { it.event.wallet == Wallet.YAPE }.sumOf { it.event.amount },
            plin = counted.filter { it.event.wallet != Wallet.YAPE }.sumOf { it.event.amount },
        )
    }
}
