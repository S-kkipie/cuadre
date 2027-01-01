package pe.aido.cuadre.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pe.aido.cuadre.core.FixGuide
import pe.aido.cuadre.ui.components.PrimaryButton
import pe.aido.cuadre.ui.components.TextLink
import pe.aido.cuadre.ui.theme.Cuadre

/** What the guide walks through. */
sealed interface FixTarget {
    data object Listener : FixTarget
    data class Battery(val packageName: String, val label: String) : FixTarget
}

/**
 * Shown before sending the person to the phone's settings: the steps, a drawn settings list with
 * the row to tap highlighted and a finger tapping it, then "Abrir ajustes". When they come back and
 * [done] turns true, the sheet says so; otherwise it tells them what's still missing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FixGuideSheet(target: FixTarget, done: Boolean, onOpenSettings: () -> Unit, onClose: () -> Unit) {
    val c = Cuadre.colors
    val t = Cuadre.type
    val brand = remember { FixGuide.brandOf(android.os.Build.MANUFACTURER ?: "") }
    var opened by remember { mutableStateOf(false) }
    val (title, steps, rows, highlight, button) = when (target) {
        FixTarget.Listener -> GuideCopy(
            "Deja que Cuadre lea tus avisos",
            FixGuide.listenerSteps,
            listOf("Google", "Cuadre", "WhatsApp", "Yape"),
            "Cuadre",
            "Abrir acceso a notificaciones",
        )
        is FixTarget.Battery -> GuideCopy(
            "Que ${target.label} no se duerma",
            FixGuide.batterySteps(brand, target.label),
            listOf("Notificaciones", FixGuide.batteryRow(brand), "Almacenamiento", "Permisos"),
            FixGuide.batteryRow(brand),
            "Abrir ajustes de ${target.label}",
        )
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text(title, style = t.section, color = c.ink)
            Spacer(Modifier.height(16.dp))
            if (done) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(c.paid), contentAlignment = Alignment.Center) {
                        Text("✓", color = c.onFlood, style = t.body.copy(fontWeight = FontWeight.Bold))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Listo. Ya no vas a perder estos avisos.", style = t.body, color = c.ink)
                }
                Spacer(Modifier.height(24.dp))
                PrimaryButton("Seguir", onClose)
                return@Column
            }
            steps.forEachIndexed { i, step ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(if (i == 1) c.primary else c.hairline),
                        contentAlignment = Alignment.Center,
                    ) { Text("${i + 1}", style = t.secondary.copy(fontWeight = FontWeight.SemiBold), color = if (i == 1) c.onPrimary else c.ink) }
                    Spacer(Modifier.width(12.dp))
                    Text(step, style = t.body, color = c.ink)
                }
            }
            Spacer(Modifier.height(16.dp))
            DrawnSettings(rows, highlight)
            if (opened) {
                Spacer(Modifier.height(12.dp))
                Text("Todavía falta: ${steps.last().substringBefore(" y vuelve")}.", style = t.body, color = c.stale)
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(if (opened) "Abrir otra vez" else button, { opened = true; onOpenSettings() })
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextLink("Ahora no", onClose, muted = true) }
        }
    }
}

private data class GuideCopy(val title: String, val steps: List<String>, val rows: List<String>, val highlight: String, val button: String)

/** A small drawing of the settings list with the row to tap outlined and a finger tapping it. */
@Composable
private fun DrawnSettings(rows: List<String>, highlight: String) {
    val c = Cuadre.colors
    val t = Cuadre.type
    val context = LocalContext.current
    val animationsOff = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val target = rows.indexOf(highlight).coerceAtLeast(0)
    val rowH = 44.dp
    val gap = 6.dp
    val travel = rememberInfiniteTransition(label = "finger")
    // 0 → finger rises from below to the row; dips (tap) around 0.5; rests; repeats.
    val y by travel.animateFloat(
        0f, 1f,
        infiniteRepeatable(keyframes { durationMillis = 2400; 0f at 0; 1f at 900 using FastOutSlowInEasing; 1f at 2400 }, RepeatMode.Restart),
        label = "y",
    )
    val press by travel.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes { durationMillis = 2400; 1f at 0; 1f at 950; 0.72f at 1100; 1f at 1300; 1f at 2400 }, RepeatMode.Restart),
        label = "press",
    )
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.paper).padding(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEach { r ->
                val on = r == highlight
                Row(
                    Modifier.fillMaxWidth().height(rowH).clip(RoundedCornerShape(10.dp)).background(c.surface)
                        .then(if (on) Modifier.border(2.dp, c.primary, RoundedCornerShape(10.dp)) else Modifier)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(r, style = t.secondary, color = c.ink, modifier = Modifier.weight(1f))
                    Text("›", style = t.secondary, color = c.inkMuted)
                }
            }
        }
        val rowTop = (rowH + gap) * target + rowH / 2 - 16.dp
        val start = (rowH + gap) * rows.size
        val fy = if (animationsOff) rowTop else start + (rowTop - start) * y
        Box(
            Modifier
                .offset(x = maxWidth * 0.62f, y = fy)
                .size(32.dp)
                .scale(if (animationsOff) 1f else press)
                .clip(CircleShape)
                .background(c.primary.copy(alpha = 0.35f))
                .border(3.dp, c.primary, CircleShape),
        )
    }
}
