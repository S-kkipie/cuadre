package pe.aido.cuadre.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.aido.cuadre.R
import pe.aido.cuadre.ui.components.BackLink
import pe.aido.cuadre.ui.components.FieldShape
import pe.aido.cuadre.ui.components.Notice
import pe.aido.cuadre.ui.components.TextInput
import pe.aido.cuadre.ui.components.Hairline
import pe.aido.cuadre.ui.components.PrimaryButton
import pe.aido.cuadre.ui.components.SidePadding
import pe.aido.cuadre.ui.components.pressable
import pe.aido.cuadre.ui.components.pressableText
import pe.aido.cuadre.ui.theme.Cuadre

/**
 * Account sign-in / sign-up (only needed for Pro). On open, [onSaved] offers the phone's saved
 * logins in one system sheet; nothing saved → the form. Google first, then email. The button is
 * always pressable: a press with bad input marks the exact field and says why, instead of a dead
 * grey button that never explains itself. Each action returns an error message, or null when in.
 */
@Composable
fun LoginScreen(
    googleAvailable: Boolean,
    /** Saved password or Google account from the password manager. Error text, or null (in, or nothing picked). */
    onSaved: suspend () -> String?,
    onGoogle: suspend () -> String?,
    onEmail: suspend (signUp: Boolean, name: String, email: String, password: String) -> String?,
    /** Emails a reset link. Error text, or null when sent. */
    onForgot: suspend (email: String) -> String?,
    onBack: () -> Unit,
) {
    val c = Cuadre.colors
    val t = Cuadre.type
    val focus = LocalFocusManager.current
    var signUp by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf<String?>(null) } // "google" | "email" | "forgot"
    // Bumped to run an action; the effect owns the coroutine so rotation doesn't double-submit.
    var googleRun by rememberSaveable { mutableIntStateOf(0) }
    var emailRun by rememberSaveable { mutableIntStateOf(0) }
    var forgotRun by rememberSaveable { mutableIntStateOf(0) }
    var sentTo by rememberSaveable { mutableStateOf<String?>(null) }
    var forgotTried by rememberSaveable { mutableStateOf(false) }
    var savedAsked by rememberSaveable { mutableStateOf(false) }
    // The sheet and the sign-in it triggers: the form must not submit a second sign-in meanwhile.
    var savedBusy by remember { mutableStateOf(false) }
    val locked = busy != null || savedBusy
    LaunchedEffect(Unit) {
        if (savedAsked) return@LaunchedEffect
        savedAsked = true
        savedBusy = true
        try {
            error = onSaved()
        } finally {
            savedBusy = false
        }
    }
    LaunchedEffect(forgotRun) {
        if (forgotRun == 0) return@LaunchedEffect
        busy = "forgot"
        val failure = onForgot(email)
        if (failure == null) sentTo = email else error = failure
        busy = null
    }

    LaunchedEffect(googleRun) {
        if (googleRun == 0) return@LaunchedEffect
        busy = "google"
        error = onGoogle()
        busy = null
    }
    LaunchedEffect(emailRun) {
        if (emailRun == 0) return@LaunchedEffect
        busy = "email"
        error = onEmail(signUp, name.trim(), email, password)
        busy = null
    }

    val nameError = if (tried && signUp && name.isBlank()) "Escribe tu nombre" else null
    val emailError = when {
        forgotTried && !Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email) -> "Escribe tu correo para enviarte el enlace"
        !tried -> null
        email.isBlank() -> "Escribe tu correo"
        !Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email) -> "Ese correo no parece completo"
        else -> null
    }
    val passwordError = when {
        !tried -> null
        password.isEmpty() -> "Escribe tu contraseña"
        signUp && password.length < 8 -> "Usa al menos 8 caracteres"
        else -> null
    }
    val submit = {
        tried = true
        error = null
        val ok = (!signUp || name.isNotBlank()) &&
            Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email) &&
            password.isNotEmpty() && (!signUp || password.length >= 8)
        if (ok && !locked) {
            focus.clearFocus()
            emailRun++
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SidePadding),
    ) {
        Spacer(Modifier.height(8.dp))
        BackLink(onClick = onBack)
        Spacer(Modifier.height(16.dp))
        Text(if (signUp) "Crea tu cuenta" else "Entra a tu cuenta", style = t.title, color = c.ink)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tu cuenta guarda tu plan Pro. Tus pagos se quedan en este celular.",
            style = t.body,
            color = c.inkMuted,
        )

        if (googleAvailable) {
            Spacer(Modifier.height(32.dp))
            GoogleButton(busy = busy == "google", enabled = !locked) { googleRun++ }
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { Hairline() }
                Text("o con tu correo", style = t.secondary, color = c.inkMuted)
                Box(Modifier.weight(1f)) { Hairline() }
            }
        }

        Spacer(Modifier.height(24.dp))
        if (signUp) {
            TextInput(
                label = "Tu nombre",
                value = name,
                onChange = { name = it; error = null },
                placeholder = "Cómo te llamas",
                keyboard = KeyboardType.Text,
                error = nameError,
                contentType = ContentType.PersonFullName,
                onNext = { focus.moveFocus(FocusDirection.Down) },
            )
            Spacer(Modifier.height(20.dp))
        }
        TextInput(
            label = "Correo",
            value = email,
            onChange = { email = it.trim(); error = null },
            placeholder = "tucorreo@gmail.com",
            keyboard = KeyboardType.Email,
            error = emailError,
            contentType = ContentType.EmailAddress + ContentType.Username,
            onNext = { focus.moveFocus(FocusDirection.Down) },
        )
        Spacer(Modifier.height(20.dp))
        TextInput(
            label = "Contraseña",
            value = password,
            onChange = { password = it; error = null },
            placeholder = if (signUp) "Mínimo 8 caracteres" else "Tu contraseña",
            keyboard = KeyboardType.Password,
            error = passwordError,
            contentType = if (signUp) ContentType.NewPassword else ContentType.Password,
            secret = true,
            last = true,
            onNext = submit,
        )

        if (!signUp) {
            Box(
                Modifier.heightIn(min = 48.dp).pressableText {
                    forgotTried = true
                    error = null
                    sentTo = null
                    if (Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email) && !locked) forgotRun++
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    if (busy == "forgot") "Enviando…" else "¿Olvidaste tu contraseña?",
                    style = t.secondary.copy(fontWeight = FontWeight.SemiBold),
                    color = c.primary,
                )
            }
        }
        sentTo?.let {
            Spacer(Modifier.height(8.dp))
            Notice(
                "Te enviamos un enlace a $it. Ábrelo, pon tu contraseña nueva y vuelve a entrar aquí. Si no llega, revisa spam.",
                color = c.paid,
            )
        }
        error?.let {
            Spacer(Modifier.height(20.dp))
            Notice(it)
        }

        Spacer(Modifier.height(28.dp))
        PrimaryButton(
            when {
                busy == "email" && signUp -> "Creando tu cuenta…"
                busy == "email" -> "Entrando…"
                signUp -> "Crear cuenta"
                else -> "Entrar"
            },
            submit,
            enabled = !locked,
        )

        // The switch reads as a question + answer, so it's clear it changes the form, not submits it.
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (signUp) "¿Ya tienes cuenta?" else "¿Primera vez?", style = t.body, color = c.inkMuted)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.heightIn(min = 48.dp).pressableText { signUp = !signUp; error = null; tried = false }, contentAlignment = Alignment.Center) {
                Text(
                    if (signUp) "Entra" else "Crea tu cuenta",
                    style = t.body.copy(fontWeight = FontWeight.SemiBold),
                    color = c.primary,
                )
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/**
 * "Continuar con Google" per Google's Sign-In branding: the unaltered G on white, a #747775 outline,
 * #1F1F1F text in the system sans (Roboto). Same 56dp height and radius as our own buttons.
 */
@Composable
private fun GoogleButton(busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .pressable(enabled = enabled, onClick = onClick)
            .clip(FieldShape)
            .background(Color.White)
            .border(1.dp, Color(0xFF747775), FieldShape)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            if (busy) "Abriendo Google…" else "Continuar con Google",
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            color = Color(0xFF1F1F1F),
        )
    }
}
