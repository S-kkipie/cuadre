package pe.aido.cuadre.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pe.aido.cuadre.ui.components.AmountInput
import pe.aido.cuadre.ui.components.OutlineButton
import pe.aido.cuadre.ui.theme.Cuadre
import java.math.BigDecimal
import java.math.RoundingMode

/** Parses "250", "250.5" or "250,50" into cents; null when it isn't a positive amount. */
internal fun goalCentsOf(text: String): Long? =
    text.replace(',', '.').toBigDecimalOrNull()
        ?.takeIf { it > BigDecimal.ZERO }
        ?.setScale(2, RoundingMode.HALF_UP)
        ?.movePointRight(2)
        ?.toLong()

/** Sets or clears the daily goal. Shortcuts for common round amounts. */
@Composable
fun GoalDialog(currentCents: Long, onSave: (Long) -> Unit, onDismiss: () -> Unit) {
    val c = Cuadre.colors
    val t = Cuadre.type
    var text by remember { mutableStateOf(if (currentCents > 0) (currentCents / 100).toString() else "") }
    val cents = goalCentsOf(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Meta diaria", style = t.section, color = c.ink) },
        text = {
            Column {
                Text("Cuánto quieres cobrar cada día. La verás en Hoy y en tu historial.", style = t.body, color = c.inkMuted)
                Spacer(Modifier.height(16.dp))
                AmountInput(text, { text = it }, label = "Meta en soles")
                Spacer(Modifier.height(12.dp))
                Row {
                    listOf(100, 200, 300).forEachIndexed { i, v ->
                        if (i > 0) Spacer(Modifier.width(8.dp))
                        OutlineButton("$v", { text = v.toString() }, Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = cents != null, onClick = { cents?.let(onSave) }) {
                Text("Guardar", color = if (cents != null) c.primary else c.disabledInk)
            }
        },
        dismissButton = {
            if (currentCents > 0) {
                TextButton(onClick = { onSave(0) }) { Text("Quitar meta", color = c.inkMuted) }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancelar", color = c.inkMuted) }
            }
        },
    )
}
