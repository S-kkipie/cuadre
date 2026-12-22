package pe.aido.cuadre.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pe.aido.cuadre.ui.components.CuadreSwitch
import pe.aido.cuadre.ui.components.Hairline
import pe.aido.cuadre.ui.components.ListRow
import pe.aido.cuadre.ui.components.OutlineButton
import pe.aido.cuadre.ui.components.SidePadding
import pe.aido.cuadre.ui.theme.Cuadre

/**
 * Ajustes, grouped by what the user came to do: how payments are announced, what keeps capture
 * working, and privacy. Every action is the same outlined button, named for its outcome; status
 * reads as text, never as a button.
 */
@Composable
fun SettingsScreen(
    state: SetupState,
    voiceOn: Boolean,
    onVoiceChange: (Boolean) -> Unit,
    onTestVoice: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onFixBattery: (String) -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val c = Cuadre.colors
    val t = Cuadre.type
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SidePadding),
    ) {
        Spacer(Modifier.height(32.dp))
        Text("Ajustes", style = t.title, color = c.ink)

        // --- How payments are announced -------------------------------------------------------
        Section("Avisos de pago")
        Hairline()
        ListRow("Anunciar con voz", secondary = "Dice el monto, quién pagó y el código") {
            CuadreSwitch(voiceOn, onVoiceChange)
        }
        Hairline()
        ListRow("Escuchar cómo suena") {
            OutlineButton("Probar", onTestVoice)
        }
        Hairline()

        // --- What keeps capture working -------------------------------------------------------
        Section("Para no perder pagos")
        Hairline()
        Requirement(
            "Acceso a notificaciones",
            ok = state.listenerEnabled,
            why = "Sin esto Cuadre no ve los pagos",
            action = "Permitir",
            onAction = onOpenListenerSettings,
        )
        Hairline()
        Requirement(
            "Avisos en pantalla",
            ok = state.notificationsEnabled,
            why = "Para avisarte con la app cerrada",
            action = "Permitir",
            onAction = onRequestNotifications,
        )
        Hairline()
        if (state.restricted.isEmpty()) {
            Requirement("Ahorro de batería", ok = true, why = "", action = "", onAction = {})
        } else {
            state.restricted.forEachIndexed { i, app ->
                if (i > 0) Hairline()
                Requirement(
                    "Batería de ${app.label}",
                    ok = false,
                    why = "Puede retrasar los avisos de pago",
                    action = "Arreglar",
                    onAction = { onFixBattery(app.packageName) },
                )
            }
        }
        Hairline()

        // --- Privacy ------------------------------------------------------------------------
        Section("Privacidad")
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onOpenPrivacy)
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Qué lee Cuadre", style = t.rowTitle, color = c.ink)
                Spacer(Modifier.height(4.dp))
                Text("Solo los avisos de pagos de Yape y Plin", style = t.secondary, color = c.inkMuted)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkMuted)
        }
        Hairline()
        Spacer(Modifier.height(32.dp))
    }
}

/** Section heading: more space above than below, so it binds to what follows. */
@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(36.dp))
    Text(title, style = Cuadre.type.section, color = Cuadre.colors.ink)
    Spacer(Modifier.height(12.dp))
}

/** A thing capture needs: "Listo" in green when fine; otherwise why it matters and one button. */
@Composable
private fun Requirement(title: String, ok: Boolean, why: String, action: String, onAction: () -> Unit) {
    val c = Cuadre.colors
    ListRow(title, secondary = if (ok) null else why, secondaryColor = c.stale) {
        if (ok) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDotSmall()
                Spacer(Modifier.width(8.dp))
                Text("Listo", style = Cuadre.type.body, color = c.paid)
            }
        } else {
            OutlineButton(action, onAction)
        }
    }
}

@Composable
private fun StatusDotSmall() {
    pe.aido.cuadre.ui.components.StatusDot(Cuadre.colors.paid, Modifier.size(8.dp))
}
