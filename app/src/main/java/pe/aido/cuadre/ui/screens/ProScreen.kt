package pe.aido.cuadre.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.account.ProMessage
import pe.aido.cuadre.account.ProStatus
import pe.aido.cuadre.billing.BillingRules
import pe.aido.cuadre.billing.Offer
import pe.aido.cuadre.ui.components.OutlineButton
import pe.aido.cuadre.ui.components.BackLink
import pe.aido.cuadre.ui.components.Notice
import pe.aido.cuadre.ui.components.PrimaryButton
import pe.aido.cuadre.ui.components.SidePadding
import pe.aido.cuadre.ui.theme.Cuadre

/**
 * Cuadre Pro: what it gives, the plan today, the 7-day trial when it's still available, and the
 * subscription buttons with Play's prices. Without [offers] (no Play product, or the server
 * can't verify yet) only the trial and "Pronto podrás suscribirte aquí" show.
 */
@Composable
fun ProScreen(
    entitlement: Entitlement,
    signedIn: Boolean,
    now: Long,
    trialBusy: Boolean,
    /** Result of the last trial attempt, if any. */
    message: ProMessage?,
    offers: List<Offer>,
    onPlan: (Offer) -> Unit,
    onTrial: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Cuadre.colors
    val t = Cuadre.type
    val isPro = entitlement.isPro(now)
    val show = BillingRules.visibility(entitlement, now, signedIn = signedIn, hasOffers = offers.isNotEmpty())
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SidePadding),
    ) {
        Spacer(Modifier.height(8.dp))
        BackLink(onClick = onBack)
        Spacer(Modifier.height(16.dp))
        Text("Cuadre Pro", style = t.title, color = c.ink)
        Spacer(Modifier.height(8.dp))
        Text("Anuncia en voz alta todos tus cobros, sin límite.", style = t.body, color = c.inkMuted)
        Spacer(Modifier.height(24.dp))
        Text(ProStatus.label(entitlement, now), style = t.rowTitle, color = if (isPro) c.paid else c.ink)

        message?.let {
            Spacer(Modifier.height(16.dp))
            Notice(it.text, color = if (it.success) c.paid else c.stale)
        }

        if (show.trial) {
            Spacer(Modifier.height(28.dp))
            PrimaryButton(if (trialBusy) "Activando…" else "Probar 7 días gratis", onTrial, enabled = !trialBusy)
        }

        if (show.plans) {
            offers.forEach { offer ->
                Spacer(Modifier.height(12.dp))
                OutlineButton(offer.label, { onPlan(offer) }, Modifier.fillMaxWidth())
            }
        }
        if (show.placeholder) {
            Spacer(Modifier.height(24.dp))
            Text("Pronto podrás suscribirte aquí", style = t.secondary, color = c.inkMuted)
        }
        Spacer(Modifier.height(32.dp))
    }
}
