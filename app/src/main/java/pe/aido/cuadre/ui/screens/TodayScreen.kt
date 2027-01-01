package pe.aido.cuadre.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pe.aido.cuadre.core.AnnounceQuota
import pe.aido.cuadre.core.VerificationEngine
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.domain.Wallet
import pe.aido.cuadre.ui.components.CuadreSwitch
import pe.aido.cuadre.ui.components.Hairline
import pe.aido.cuadre.ui.components.ListRow
import pe.aido.cuadre.ui.components.PaymentRow
import pe.aido.cuadre.ui.components.SidePadding
import pe.aido.cuadre.ui.components.Amount
import pe.aido.cuadre.ui.components.EaseOutStrong
import pe.aido.cuadre.ui.components.LiveDot
import pe.aido.cuadre.core.shortName
import pe.aido.cuadre.core.displayName
import pe.aido.cuadre.core.latestCounted
import pe.aido.cuadre.ui.hhmm
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import pe.aido.cuadre.ui.components.TextLink
import pe.aido.cuadre.ui.components.FieldShape
import pe.aido.cuadre.ui.components.pressable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import pe.aido.cuadre.ui.shortDay
import pe.aido.cuadre.ui.theme.Cuadre

/** "Plin (BBVA)" → "Plin · BBVA". */
fun Wallet.label(): String = displayName.replace(" (", " · ").removeSuffix(")")

@Composable
fun TodayScreen(
    payments: List<ConfirmedPayment>,
    dayStart: Long,
    listening: Boolean,
    setupIssues: Int,
    tillMode: Boolean,
    quotaHint: Boolean,
    onTillModeChange: (Boolean) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPro: () -> Unit = {},
    /** Daily goal in cents (0 = none) and the editor that sets it. */
    goalCents: Long = 0,
    onOpenGoal: () -> Unit = {},
    onPaymentTap: (ConfirmedPayment) -> Unit,
    onRestore: (ConfirmedPayment) -> Unit,
    debugAction: (@Composable () -> Unit)? = null,
) {
    val c = Cuadre.colors
    val t = Cuadre.type
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SidePadding, end = SidePadding, top = 24.dp, bottom = 24.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("Cuadre", style = t.wordmark, color = c.primary)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveDot(if (listening) c.paid else c.stale, live = listening)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (listening) "Escuchando pagos" else "No está escuchando",
                            style = t.secondary,
                            color = if (listening) c.inkMuted else c.stale,
                        )
                    }
                }
                Text(dayStart.shortDay(), style = t.secondary, color = c.inkMuted)
            }
        }

        // One quiet line instead of banners: anything that silently breaks capture.
        if (setupIssues > 0) item {
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable(onClick = onOpenSettings)
                    .clip(FieldShape)
                    .background(c.stale.copy(alpha = 0.08f))
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (setupIssues == 1) "Falta 1 ajuste para recibir todos los pagos" else "Faltan $setupIssues ajustes para recibir todos los pagos",
                    style = t.body,
                    color = c.stale,
                    modifier = Modifier.weight(1f),
                )
                Text("Arreglar", style = t.body.copy(fontWeight = FontWeight.SemiBold), color = c.stale)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.stale)
            }
        }

        // Free plan, quota used up: a quiet line, not a banner.
        if (quotaHint) item {
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth().pressable(onClick = onOpenPro).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Anunciamos tus primeros ${AnnounceQuota.FREE_DAILY} cobros de hoy. Anuncia todos con Pro",
                    style = t.secondary,
                    color = c.inkMuted,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkMuted)
            }
        }

        item {
            Spacer(Modifier.height(24.dp))
            val latest = latestCounted(payments)
            // The last payment is the thing people check: big, on a dark card, readable from afar.
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .background(c.ink)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                if (latest == null) {
                    Text("Último cobro", style = t.secondary, color = c.onFloodMuted)
                    Spacer(Modifier.height(8.dp))
                    Text("Esperando tu primer cobro de hoy", style = t.section, color = c.onFlood)
                } else {
                    val e = latest.event
                    Text("Último cobro · ${e.postedAtMillis.hhmm()}", style = t.secondary, color = c.onFloodMuted)
                    Spacer(Modifier.height(4.dp))
                    // A new payment rolls in: old value exits up, new one rises in.
                    AnimatedContent(
                        targetState = latest,
                        // Keyed on the payment, so two equal amounts in a row still roll in.
                        contentKey = { it.id },
                        transitionSpec = {
                            (slideInVertically(tween(320, easing = EaseOutStrong)) { it / 2 } + fadeIn(tween(220)))
                                .togetherWith(slideOutVertically(tween(200, easing = EaseOutStrong)) { -it / 2 } + fadeOut(tween(150)))
                                .using(SizeTransform(clip = true))
                        },
                        label = "latest",
                    ) { p -> Amount(p.event.amount, t.amountHero, c.onFlood) }
                    Spacer(Modifier.height(6.dp))
                    val payer = e.counterparty?.let { displayName(it) } ?: "Pagador no visible"
                    Text(payer, style = t.rowTitle, color = c.onFlood)
                    Text(
                        listOfNotNull(e.wallet.shortName, e.securityCode?.let { "cód. $it" }).joinToString(" · "),
                        style = t.secondary,
                        color = c.onFloodMuted,
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            val total = VerificationEngine.total(payments)
            val counted = payments.count { it.excluded == null }
            val cobros = if (counted == 1) "1 cobro" else "$counted cobros"
            val progress = pe.aido.cuadre.core.DailyGoal.progress(total, goalCents)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .border(1.dp, c.hairline, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .pressable(onClick = onOpenGoal)
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(if (progress == null) "Hoy" else "Meta de hoy", style = t.secondary, color = c.inkMuted, modifier = Modifier.weight(1f))
                    Amount(total, t.section.copy(fontSize = 24.sp, lineHeight = 28.sp), c.ink)
                    if (progress != null) Text("  de ${pe.aido.cuadre.ui.plainAmount(progress.goal)}", style = t.secondary, color = c.inkMuted)
                }
                if (progress != null) {
                    Spacer(Modifier.height(12.dp))
                    val shown by androidx.compose.animation.core.animateFloatAsState(progress.fraction, tween(600, easing = EaseOutStrong), label = "goal")
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.hairline)) {
                        Box(Modifier.fillMaxWidth(shown).height(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (progress.reached) c.paid else c.primary))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (progress.reached) "¡Meta cumplida! · $cobros" else "Te faltan ${pe.aido.cuadre.ui.soles(progress.remaining)} · $cobros",
                        style = t.secondary,
                        color = if (progress.reached) c.paid else c.inkMuted,
                    )
                } else {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$cobros · Ponte una meta diaria", style = t.secondary, color = c.inkMuted, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkMuted)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            ListRow("Pantalla de cobro", secondary = "La pantalla no se apaga y cada cobro sale en grande") {
                CuadreSwitch(tillMode, onTillModeChange)
            }
            Hairline()
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cobros de hoy", style = t.section, color = c.ink)
                }
                TextLink("Ver historial", onOpenHistory)
            }
        }

        items(payments, key = { it.id }) { p ->
            // New payments slide into place instead of popping in.
            Column(Modifier.animateItem(fadeInSpec = tween(260), placementSpec = tween(320, easing = EaseOutStrong))) {
                // Tap: "No es un cobro"; an excluded row taps back to counting ("Deshacer").
                PaymentRow(
                    p,
                    Modifier.clickable { if (p.excluded == null) onPaymentTap(p) else onRestore(p) },
                    onRestore = { onRestore(p) },
                )
                Hairline()
            }
        }

        if (debugAction != null) item {
            Spacer(Modifier.height(24.dp))
            debugAction()
        }
    }
}
