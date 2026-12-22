package pe.aido.cuadre.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import pe.aido.cuadre.account.ProStatus
import pe.aido.cuadre.ui.components.BackLink
import pe.aido.cuadre.ui.components.Notice
import pe.aido.cuadre.ui.components.PrimaryButton
import pe.aido.cuadre.ui.components.SidePadding
import pe.aido.cuadre.ui.theme.Cuadre

/**
 * Cuadre Pro: what it gives, the plan today, the 7-day trial when it's still available, and the
 * subscription buttons. [plans] holds those buttons (filled from Play Billing's prices); null
 * while there are no offers yet.
 */
@Composable
fun ProScreen(
    entitlement: Entitlement,
    now: Long,
    trialBusy: Boolean,
    /** Result of the last trial attempt, if any. */
    message: String?,
    plans: (@Composable () -> Unit)?,
    onTrial: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Cuadre.colors
    val t = Cuadre.type
    val isPro = entitlement.isPro(now)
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
            Notice(it, color = if (it.startsWith("Listo")) c.paid else c.stale)
        }

        if (entitlement.trialAvailable && !isPro) {
            Spacer(Modifier.height(28.dp))
            PrimaryButton(if (trialBusy) "Activando…" else "Probar 7 días gratis", onTrial, enabled = !trialBusy)
        }

        if (!isPro) {
            Spacer(Modifier.height(24.dp))
            if (plans != null) plans()
            else Text("Pronto podrás suscribirte aquí", style = t.secondary, color = c.inkMuted)
        }
        Spacer(Modifier.height(32.dp))
    }
}
