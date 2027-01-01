package pe.aido.cuadre.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import pe.aido.cuadre.ui.components.EaseOutStrong
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pe.aido.cuadre.core.CashClose
import pe.aido.cuadre.core.AppFilter
import pe.aido.cuadre.core.DailyGoal
import pe.aido.cuadre.core.DateRange
import pe.aido.cuadre.core.HistoryFilter
import pe.aido.cuadre.ui.shortDay
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import pe.aido.cuadre.core.DailyHistory
import pe.aido.cuadre.core.NuevoRus
import pe.aido.cuadre.core.VerificationEngine
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.data.DayCloseEntity
import pe.aido.cuadre.ui.components.Amount
import pe.aido.cuadre.ui.components.Hairline
import pe.aido.cuadre.ui.components.ListRow
import pe.aido.cuadre.ui.components.PaymentRow
import pe.aido.cuadre.ui.components.SidePadding
import pe.aido.cuadre.ui.components.BackLink
import pe.aido.cuadre.ui.components.SecondaryButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import pe.aido.cuadre.ui.longDay
import pe.aido.cuadre.ui.plainAmount
import pe.aido.cuadre.ui.soles
import pe.aido.cuadre.ui.theme.Cuadre
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthName = DateTimeFormatter.ofPattern("MMMM", Locale.forLanguageTag("es-PE"))

/** Month income vs. Nuevo RUS, export, then past days; tap a day to see its payments. */
@Composable
fun HistoryScreen(
    payments: List<ConfirmedPayment>,
    closes: List<DayCloseEntity>,
    onExportMonth: (YearMonth) -> Unit,
    onPaymentTap: (ConfirmedPayment) -> Unit,
    onRestore: (ConfirmedPayment) -> Unit,
    /** Daily goal in cents (0 = none): each day says whether it was reached. */
    goalCents: Long = 0,
) {
    val c = Cuadre.colors
    val t = Cuadre.type
    val zone = ZoneId.systemDefault()
    var openDay by remember { mutableStateOf<LocalDate?>(null) }
    var range by remember { mutableStateOf<DateRange>(DateRange.ThisWeek) }
    var app by remember { mutableStateOf(AppFilter.ALL) }
    var picking by remember { mutableStateOf(false) }
    val today = LocalDate.now(zone)
    val filtered = HistoryFilter.apply(payments, range, app, today, zone)
    val days = DailyHistory.byDay(filtered, zone)
    val closeByDay = closes.associateBy { LocalDate.parse(it.date) }
    BackHandler(enabled = openDay != null) { openDay = null }

    fun dateOf(p: ConfirmedPayment) = Instant.ofEpochMilli(p.event.postedAtMillis).atZone(zone).toLocalDate()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SidePadding, end = SidePadding, top = if (openDay == null) 32.dp else 8.dp, bottom = 24.dp),
    ) {
        val day = openDay
        if (day == null) {
            val now = YearMonth.now()
            val allDays = DailyHistory.byDay(payments, zone)
            val month = allDays.filter { YearMonth.from(it.date) == now }.sumOf { it.total }
            val year = allDays.filter { it.date.year == now.year }.sumOf { it.total }
            val rus = NuevoRus.status(month, year)
            val total = VerificationEngine.total(filtered)
            val counted = filtered.count { it.excluded == null }
            val goalDays = if (goalCents > 0) days.count { DailyGoal.progress(it.total, goalCents)?.reached == true } else 0

            item {
                Text("Historial", style = t.title, color = c.ink)
                Spacer(Modifier.height(16.dp))
                ChipRow(
                    listOf("Hoy", "Esta semana", "Este mes", (range as? DateRange.Custom)?.let { "${it.from.shortDay()} – ${it.to.shortDay()}" } ?: "Elegir fechas"),
                    selected = when (range) { DateRange.Today -> 0; DateRange.ThisWeek -> 1; DateRange.ThisMonth -> 2; is DateRange.Custom -> 3 },
                ) { i ->
                    when (i) { 0 -> range = DateRange.Today; 1 -> range = DateRange.ThisWeek; 2 -> range = DateRange.ThisMonth; else -> picking = true }
                }
                Spacer(Modifier.height(8.dp))
                ChipRow(listOf("Todos", "Yape", "Plin"), selected = app.ordinal) { app = AppFilter.entries[it] }
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(16.dp))
                        .background(c.surface)
                        .padding(16.dp),
                ) {
                    Amount(total, t.amountTotal.copy(fontSize = 40.sp, lineHeight = 44.sp), c.ink)
                    Spacer(Modifier.height(4.dp))
                    val cobros = if (counted == 1) "1 cobro" else "$counted cobros"
                    val meta = if (goalCents > 0 && days.isNotEmpty()) " · meta cumplida $goalDays de ${days.size} " + (if (days.size == 1) "día" else "días") else ""
                    Text(cobros + meta, style = t.secondary, color = c.inkMuted)
                    if (app == AppFilter.ALL && counted > 0) {
                        val split = HistoryFilter.split(filtered)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            SplitCell("Yape", split.yape, Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            SplitCell("Plin", split.plin, Modifier.weight(1f))
                        }
                    }
                }
                if (range == DateRange.ThisMonth) {
                    Spacer(Modifier.height(20.dp))
                    // How much of the category's monthly ceiling is used. Mustard once it gets close.
                    val ceiling = if (rus.category == 1) NuevoRus.CATEGORY_1_MONTHLY else NuevoRus.CATEGORY_2_MONTHLY
                    val used by animateFloatAsState(
                        (month / ceiling).toFloat().coerceIn(0f, 1f),
                        tween(600, easing = EaseOutStrong),
                        label = "rus",
                    )
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.hairline)) {
                        Box(
                            Modifier.fillMaxWidth(used).height(6.dp).clip(CircleShape)
                                .background(if (rus.nearLimit || rus.overMonthly) c.stale else c.ink),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(rusLine(rus), style = t.body, color = if (rus.nearLimit || rus.overMonthly) c.stale else c.inkMuted)
                    Text(
                        "En el año: ${soles(year)} de ${soles(NuevoRus.ANNUAL_LIMIT)}",
                        style = t.body,
                        color = if (rus.nearAnnual || rus.overAnnual) c.stale else c.inkMuted,
                    )
                    Text(
                        "Referencial. Confirma tu régimen con tu contador.",
                        style = t.secondary,
                        color = c.inkMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    SecondaryButton("Exportar ${now.format(monthName)} a Excel", { onExportMonth(now) })
                }
                Spacer(Modifier.height(24.dp))
                Text("Días", style = t.section, color = c.ink)
                Spacer(Modifier.height(8.dp))
                Hairline()
            }
            if (days.isEmpty()) item {
                Text(
                    if (payments.isEmpty()) "Todavía no hay pagos guardados. Cada día con pagos aparece aquí." else "No hay pagos con estos filtros.",
                    style = t.body, color = c.inkMuted, modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            items(days, key = { it.date.toString() }) { d ->
                val close = closeByDay[d.date]
                val goal = DailyGoal.progress(d.total, goalCents)
                val count = (if (d.count == 1) "1 pago" else "${d.count} pagos") +
                    (goal?.let { if (it.reached) " · meta cumplida" else " · faltaron ${soles(it.remaining)}" } ?: "")
                ListRow(
                    d.date.longDay(),
                    secondary = close?.let { "$count · ${CashClose.differenceLabel(it.countedCash - it.expectedCash)}" } ?: count,
                    onClick = { openDay = d.date },
                ) {
                    Text(plainAmount(d.total), style = t.rowAmount, color = c.ink)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkMuted)
                }
                Hairline()
            }
        } else {
            val dayPayments = payments.filter { dateOf(it) == day }
            val close = closeByDay[day]
            item {
                BackLink("Historial") { openDay = null }
                Spacer(Modifier.height(16.dp))
                Text(day.longDay(), style = t.title, color = c.ink)
                Spacer(Modifier.height(8.dp))
                Amount(VerificationEngine.total(dayPayments), t.amountTotal, c.ink)
                if (close != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Caja: contaste ${soles(close.countedCash)} · ${CashClose.differenceLabel(close.countedCash - close.expectedCash)}",
                        style = t.body,
                        color = c.inkMuted,
                    )
                }
                Spacer(Modifier.height(24.dp))
                Hairline()
            }
            items(dayPayments, key = { it.id }) { p ->
                PaymentRow(
                    p,
                    Modifier.clickable { if (p.excluded == null) onPaymentTap(p) else onRestore(p) },
                    onRestore = { onRestore(p) },
                )
                Hairline()
            }
        }
    }
    if (picking) RangePickerDialog(
        onPick = { from, to -> range = DateRange.Custom(from, to); picking = false },
        onDismiss = { picking = false },
    )

}

private fun rusLine(s: NuevoRus.Status): String = when {
    s.overMonthly -> "Pasaste el límite del Nuevo RUS (${soles(NuevoRus.CATEGORY_2_MONTHLY)} al mes)"
    s.category == 1 -> "Nuevo RUS categoría 1: hasta ${soles(NuevoRus.CATEGORY_1_MONTHLY)} al mes" +
        if (s.nearLimit) " · te acercas al límite" else ""
    else -> "Nuevo RUS categoría 2: hasta ${soles(NuevoRus.CATEGORY_2_MONTHLY)} al mes" +
        if (s.nearLimit) " · te acercas al límite" else ""
}

/** A row of single-choice chips that wraps onto more lines when it doesn't fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = Cuadre.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .border(1.dp, if (on) c.ink else c.hairline, CircleShape)
                    .background(if (on) c.ink else c.surface)
                    .clickable(role = Role.Tab, onClick = { onSelect(i) })
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text(label, style = Cuadre.type.secondary, color = if (on) c.onFlood else c.ink)
            }
        }
    }
}

@Composable
private fun SplitCell(label: String, amount: Double, modifier: Modifier) {
    val c = Cuadre.colors
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(c.paper).padding(10.dp)) {
        Text(label, style = Cuadre.type.secondary, color = c.inkMuted)
        Text(soles(amount), style = Cuadre.type.rowAmount, color = c.ink)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangePickerDialog(onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val c = Cuadre.colors
    val state = rememberDateRangePickerState()
    fun day(ms: Long?) = ms?.let { Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate() }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val from = day(state.selectedStartDateMillis)
            val to = day(state.selectedEndDateMillis) ?: from
            TextButton(enabled = from != null, onClick = { if (from != null && to != null) onPick(from, to) }) {
                Text("Listo", color = c.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = c.inkMuted) } },
    ) {
        DateRangePicker(state, title = { Text("Elige las fechas", modifier = Modifier.padding(16.dp)) }, showModeToggle = false, modifier = Modifier.height(480.dp))
    }
}
