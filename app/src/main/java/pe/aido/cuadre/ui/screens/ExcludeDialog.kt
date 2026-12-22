package pe.aido.cuadre.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pe.aido.cuadre.core.ExclusionReason
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.ui.components.TextInput
import pe.aido.cuadre.ui.soles
import pe.aido.cuadre.ui.theme.Cuadre

/**
 * "No es un cobro": the driver says why this money isn't a fare. A reason is required; the
 * note is optional. The payment stays in history, it just stops counting.
 */
@Composable
fun ExcludeDialog(payment: ConfirmedPayment, onConfirm: (ExclusionReason, String?) -> Unit, onDismiss: () -> Unit) {
    val c = Cuadre.colors
    val t = Cuadre.type
    var reason by remember { mutableStateOf<ExclusionReason?>(null) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.paper,
        title = { Text("¿No es un cobro?", style = t.section, color = c.ink) },
        text = {
            // Scrolls so the note field stays reachable in landscape or with large text.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "${soles(payment.event.amount)} se quedan en tu historial, pero no suman en tus ingresos.",
                    style = t.body,
                    color = c.ink,
                )
                Spacer(Modifier.height(12.dp))
                Column(Modifier.selectableGroup()) {
                    ExclusionReason.entries.forEach { r ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(selected = reason == r, role = Role.RadioButton, onClick = { reason = r })
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = reason == r,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = c.primary, unselectedColor = c.inkMuted),
                            )
                            Text(r.label, style = t.body, color = c.ink, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextInput("Nota (opcional)", note, { note = it }, placeholder = "Ej.: mi hermano", last = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { reason?.let { onConfirm(it, note.ifBlank { null }) } }, enabled = reason != null) {
                Text("No es cobro", color = if (reason != null) c.primary else c.inkMuted, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = c.inkMuted) } },
    )
}
