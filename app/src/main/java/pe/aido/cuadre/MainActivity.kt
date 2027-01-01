package pe.aido.cuadre

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import pe.aido.cuadre.core.AnnounceQuota
import pe.aido.cuadre.core.BusinessDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.aido.cuadre.data.UseMode
import pe.aido.cuadre.data.effective
import pe.aido.cuadre.sync.CuadreApi
import pe.aido.cuadre.core.ConfirmationPolicy
import pe.aido.cuadre.core.IncomeCsv
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.debug.DebugPayments
import pe.aido.cuadre.sync.PushRegisterWorker
import pe.aido.cuadre.sync.SyncWorker
import pe.aido.cuadre.sync.SyncCodec
import pe.aido.cuadre.account.AuthMessages
import pe.aido.cuadre.account.Credentials
import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.account.GoogleSignIn
import pe.aido.cuadre.account.ProMessage
import pe.aido.cuadre.account.ProStatus
import pe.aido.cuadre.billing.BillingRules
import pe.aido.cuadre.billing.Offer
import pe.aido.cuadre.ui.screens.GoalDialog
import pe.aido.cuadre.ui.screens.ProScreen
import pe.aido.cuadre.ui.screens.LoginScreen
import androidx.activity.compose.BackHandler
import pe.aido.cuadre.ui.screens.LinkOutcome
import pe.aido.cuadre.ui.screens.WelcomeScreen
import pe.aido.cuadre.ui.screens.SettingsScreen
import pe.aido.cuadre.setup.BatteryCheck
import pe.aido.cuadre.ui.components.BottomNav
import pe.aido.cuadre.ui.components.Tab
import pe.aido.cuadre.ui.components.TextLink
import pe.aido.cuadre.ui.screens.ConfirmationScreen
import pe.aido.cuadre.ui.screens.ExcludeDialog
import pe.aido.cuadre.ui.screens.HistoryScreen
import pe.aido.cuadre.ui.screens.SetupScreen
import pe.aido.cuadre.ui.screens.SetupState
import pe.aido.cuadre.ui.screens.TodayScreen
import pe.aido.cuadre.ui.theme.Cuadre
import pe.aido.cuadre.ui.theme.CuadreTheme
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private val setup = mutableStateOf(SetupState(false, true, emptyList()))
    private val dayStart = mutableLongStateOf(startOfToday())

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshSetup() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
        )
        super.onCreate(savedInstanceState)
        val prefs = cuadre.prefs
        // Each time the app comes back: a purchase made elsewhere (web, another phone) shows up.
        // Also catches up on Play purchases not yet verified and acknowledged (never lose a paid one).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                cuadre.refreshEntitlement()
                cuadre.billing.start()
            }
        }
        lifecycleScope.launch { prefs.tillMode.collect(::applyTillMode) }
        // In Modo manejo the app stays on screen past midnight: roll "Hoy" over to the new day.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    dayStart.longValue = startOfToday()
                    delay(BusinessDay.millisUntilNextCheck(System.currentTimeMillis(), ZoneId.systemDefault()))
                }
            }
        }
        setContent {
            CuadreTheme {
                App(
                    setup = setup.value,
                    dayStart = dayStart.longValue,
                    actions = Actions(
                        openListenerSettings = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        requestNotifications = ::askNotifications,
                        fixBattery = { BatteryCheck.openAppSettings(this, it) },
                        share = ::shareText,
                        exportMonth = ::exportMonth,
                        openUrl = { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(it))) },
                    ),
                )
            }
        }
    }

    // While visible, new payments go to the full-screen confirmation instead of a notification.
    override fun onStart() {
        super.onStart()
        cuadre.alerts.onScreenStarted()
        // Catch up with the store's other phones every time the app comes up.
        if (CuadreApp.storesEnabled && cuadre.storeLink.link.value != null) SyncWorker.enqueue(this)
    }

    private fun installedOutsidePlayStore(): Boolean {
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= 30) packageManager.getInstallSourceInfo(packageName).installingPackageName
            else @Suppress("DEPRECATION") packageManager.getInstallerPackageName(packageName)
        }.getOrNull()
        return installer != "com.android.vending"
    }

    override fun onStop() {
        cuadre.alerts.onScreenStopped()
        super.onStop()
    }

    // Re-check on every resume: permissions are granted in system Settings, and the app may be
    // reopened on a new business day.
    override fun onResume() {
        super.onResume()
        refreshSetup()
        dayStart.longValue = startOfToday()
    }

    private fun refreshSetup() {
        setup.value = SetupState(
            listenerEnabled = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName),
            notificationsEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled(),
            battery = BatteryCheck.statuses(this),
            restrictedSettings = installedOutsidePlay(),
        )
    }

    /** Android 13+ restricts notification access for apps that didn't come from a store. */
    private fun installedOutsidePlay(): Boolean = Build.VERSION.SDK_INT >= 33 && installedOutsidePlayStore()

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            )
        }
    }

    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Compartir cuadre"))
    }

    /** Writes the month's income as CSV to cache/exports and opens the share sheet. */
    private fun exportMonth(month: YearMonth) {
        lifecycleScope.launch {
            val zone = ZoneId.systemDefault()
            val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
            val csv = IncomeCsv.build(cuadre.repository.paymentsBetween(from, to), zone)
            val dir = File(cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "cuadre-ingresos-$month.csv")
            // BOM so Excel opens accents (Huamán) correctly.
            file.writeText("﻿" + csv)
            val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Ingresos $month · Cuadre")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, "Exportar ingresos"))
        }
    }

    /** Till mode: screen stays on and the app shows over the lock screen, like a POS. */
    private fun applyTillMode(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(on)
    }

    private fun startOfToday(): Long = BusinessDay.startOf(System.currentTimeMillis(), ZoneId.systemDefault())
}

private class Actions(
    val openListenerSettings: () -> Unit,
    val requestNotifications: () -> Unit,
    val fixBattery: (String) -> Unit,
    val share: (String) -> Unit,
    val exportMonth: (YearMonth) -> Unit,
    val openUrl: (String) -> Unit,
)

@Composable
private fun App(setup: SetupState, dayStart: Long, actions: Actions) {
    val context = LocalContext.current
    val app = context.cuadre
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(Tab.Hoy) }
    var privacyOpen by remember { mutableStateOf(false) }
    var welcomed by rememberSaveable { mutableStateOf(false) }
    var excluding by remember { mutableStateOf<ConfirmedPayment?>(null) }
    var loginOpen by rememberSaveable { mutableStateOf(false) }
    var proOpen by rememberSaveable { mutableStateOf(false) }
    var goalOpen by rememberSaveable { mutableStateOf(false) }
    val goalCents by app.prefs.dailyGoalCents.collectAsState()
    // The driver tapped "Probar 7 días gratis" without an account: start it once they're in.
    var trialPending by rememberSaveable { mutableStateOf(false) }
    // Same for a plan they tapped: its base plan id, bought once they're in.
    var planPending by rememberSaveable { mutableStateOf<String?>(null) }

    val onboarded by app.prefs.onboarded.collectAsState()
    // Stores are hidden: every saved mode (OWNER, WORKER) runs as LOCAL; the saved value stays.
    val mode by app.prefs.mode.collectAsState()
    val runMode = mode.effective()
    val tillMode by app.prefs.tillMode.collectAsState()
    val voice by app.prefs.voice.collectAsState()
    val listenerConnected by app.prefs.listenerConnected.collectAsState()
    val dayEnd = dayStart + 24 * 60 * 60 * 1000 - 1
    val today by remember(dayStart) { app.repository.observeBetween(dayStart, dayEnd) }.collectAsState(initial = emptyList())
    val all by remember { app.repository.observeAll() }.collectAsState(initial = emptyList())
    val pending by app.alerts.pending.collectAsState()
    val announced by app.prefs.announced.collectAsState()
    val entitlement by app.entitlement.collectAsState()
    val session by app.account.session.collectAsState()
    val isPro = session != null && entitlement.isPro(System.currentTimeMillis())
    val quotaHint = !isPro && announced.on(Instant.ofEpochMilli(dayStart).atZone(ZoneId.systemDefault()).toLocalDate()) >= AnnounceQuota.FREE_DAILY


    Box(Modifier.fillMaxSize().background(Cuadre.colors.paper)) {
        val setupScreen = @Composable {
            SetupScreen(
                state = setup,
                onOpenListenerSettings = actions.openListenerSettings,
                onRequestNotifications = actions.requestNotifications,
                onFixBattery = actions.fixBattery,
                onOpenPrivacy = { privacyOpen = true },
                onOpenAppInfo = { actions.fixBattery(app.packageName) },
                onStart = { app.prefs.setOnboarded(true) },
            )
        }
        val settingsScreen = @Composable {
            SettingsScreen(
                state = setup,
                voiceOn = voice,
                onVoiceChange = app.prefs::setVoice,
                onTestVoice = app.alerts::testVoice,
                onOpenListenerSettings = actions.openListenerSettings,
                onRequestNotifications = actions.requestNotifications,
                onFixBattery = actions.fixBattery,
                onOpenPrivacy = { privacyOpen = true },
                accountEmail = session?.email,
                proStatus = ProStatus.label(entitlement, System.currentTimeMillis()),
                isPro = entitlement.isPro(System.currentTimeMillis()),
                goalCents = goalCents,
                onOpenGoal = { goalOpen = true },
                onOpenPro = { proOpen = true },
                onSignIn = { loginOpen = true },
                onSignOut = {
                    val token = session?.token
                    app.account.clear()
                    if (token != null) scope.launch(Dispatchers.IO) { CuadreApi().signOut(token) }
                },
                onDeleteAccount = {
                    val token = session?.token
                    if (token == null) null
                    else AuthMessages.ofDelete(withContext(Dispatchers.IO) { CuadreApi().deleteAccount(token) }).also {
                        if (it == null) app.account.clear()
                    }
                },
            )
        }

        // Only the single-phone flow exists for now: no sign-in or store code screens.
        when {
            !onboarded && !welcomed -> WelcomeScreen(onStart = { welcomed = true })
            !onboarded -> Box(Modifier.statusBarsPadding()) { setupScreen() }
            loginOpen -> {
                val leave = { loginOpen = false; trialPending = false; planPending = null }
                BackHandler(onBack = leave)
                LoginRoute(onDone = { loginOpen = false }, onBack = leave)
            }
            proOpen -> {
                BackHandler { proOpen = false; app.billing.clearMessage() }
                ProRoute(
                    trialPending = trialPending,
                    planPending = planPending,
                    onNeedLogin = { trialPending = true; loginOpen = true },
                    onPlanNeedsLogin = { planPending = it; loginOpen = true },
                    onPlanStarted = { planPending = null },
                    onTrialStarted = { trialPending = false },
                    onBack = { proOpen = false; app.billing.clearMessage() },
                )
            }
            else -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        Tab.Hoy -> TodayScreen(
                            payments = today,
                            dayStart = dayStart,
                            listening = setup.listenerEnabled && listenerConnected,
                            setupIssues = setup.issues,
                            tillMode = tillMode,
                            quotaHint = quotaHint,
                            onTillModeChange = app.prefs::setTillMode,
                            onOpenHistory = { tab = Tab.Historial },
                            onOpenSettings = { tab = Tab.Ajustes },
                            onOpenPro = { proOpen = true },
                            goalCents = goalCents,
                            onOpenGoal = { goalOpen = true },
                            onPaymentTap = { excluding = it },
                            onRestore = { p -> scope.launch { app.repository.restore(p.id) } },
                            debugAction = if (BuildConfig.DEBUG) {
                                { TextLink("Simular yapeo (debug)", { scope.launch { DebugPayments.simulate(context) } }, muted = true) }
                            } else null,
                        )
                        Tab.Historial -> HistoryScreen(
                            all,
                            closes = emptyList(),
                            onExportMonth = actions.exportMonth,
                            onPaymentTap = { excluding = it },
                            onRestore = { p -> scope.launch { app.repository.restore(p.id) } },
                            goalCents = goalCents,
                        )
                        Tab.Ajustes -> settingsScreen()
                    }
                }
                BottomNav(tab, { tab = it })
            }
        }

        excluding?.let { p ->
            ExcludeDialog(
                p,
                onConfirm = { reason, note ->
                    scope.launch { app.repository.exclude(p.id, reason, note, System.currentTimeMillis()) }
                    excluding = null
                },
                onDismiss = { excluding = null },
            )
        }

        // Full-screen confirmation sits on top of everything until the cashier taps "Listo".
        ConfirmationPolicy.next(pending)?.let { head ->
            ConfirmationScreen(head, queued = pending.size - 1, onDismiss = { app.alerts.dismiss(head.id) })
        }


        if (privacyOpen) PrivacyDialog(null) { privacyOpen = false }

        if (goalOpen) GoalDialog(goalCents, onSave = { app.prefs.setDailyGoalCents(it); goalOpen = false }, onDismiss = { goalOpen = false })
    }
}

/** Privacy in four short answers instead of one paragraph: what, what not, where it goes, how to stop. */
@Composable
private fun PrivacyDialog(linkedStore: String?, onClose: () -> Unit) {
    val c = Cuadre.colors
    val t = Cuadre.type
    val points = listOf(
        "Qué lee" to "Solo los avisos de pagos recibidos en Yape y Plin: monto, quién pagó, hora y código.",
        "Qué no hace" to "No lee otras notificaciones, no entra a tus cuentas y no mueve dinero.",
        "A dónde va" to if (linkedStore == null) {
            "A ningún lado. Todo se guarda solo en este celular."
        } else {
            "Cada pago confirmado se comparte con $linkedStore: el servidor de Cuadre y los celulares de la tienda."
        },
        "Cómo pararlo" to if (linkedStore == null) {
            "Quita el acceso a notificaciones en los ajustes del teléfono."
        } else {
            "Ajustes → Tu cuenta para dejar de compartir. O quita el acceso a notificaciones del teléfono."
        },
    )
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Entendido", color = c.primary, fontWeight = FontWeight.SemiBold) } },
        // The full policy (also the URL in the Play listing).
        dismissButton = if (BuildConfig.CUADRE_API_URL.isNotBlank()) {
            {
                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                TextButton(onClick = { uri.openUri(BuildConfig.CUADRE_API_URL.trimEnd('/') + "/privacidad") }) {
                    Text("Ver política completa", color = c.inkMuted)
                }
            }
        } else null,
        title = { Text("Qué hace Cuadre con tus datos", style = t.section, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                points.forEach { (head, body) ->
                    Column {
                        Text(head, style = t.secondary.copy(fontWeight = FontWeight.SemiBold), color = c.ink)
                        Spacer(Modifier.height(2.dp))
                        Text(body, style = t.body, color = c.ink)
                    }
                }
            }
        },
        containerColor = c.paper,
    )
}

/**
 * Sign-in / sign-up for Pro, saved logins first. Signing in only saves the session: the session
 * collector in [CuadreApp] refreshes the plan; no store is linked and no payment is uploaded.
 * [onDone] runs once signed in.
 */
@Composable
internal fun LoginRoute(onDone: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.cuadre
    val activity = context as Activity
    val api = remember { CuadreApi() }
    LoginScreen(
        googleAvailable = GoogleSignIn.available,
        onSaved = {
            when (val saved = Credentials.pick(activity)) {
                is Credentials.Saved.Password ->
                    signIn(app, withContext(Dispatchers.IO) { api.signInEmail(saved.email, saved.password) })
                is Credentials.Saved.Google -> signIn(app, withContext(Dispatchers.IO) { api.signInGoogle(saved.idToken) })
                Credentials.Saved.None -> null
            }.also { if (it == null && app.account.session.value != null) onDone() }
        },
        onGoogle = {
            when (val g = GoogleSignIn.idToken(activity)) {
                is GoogleSignIn.Result.Token -> signIn(app, withContext(Dispatchers.IO) { api.signInGoogle(g.idToken) })
                GoogleSignIn.Result.Cancelled -> null
                is GoogleSignIn.Result.Error -> g.message
            }.also { if (it == null && app.account.session.value != null) onDone() }
        },
        onEmail = { signUp, name, email, password ->
            val r = withContext(Dispatchers.IO) {
                if (signUp) api.signUpEmail(name, email, password) else api.signInEmail(email, password)
            }
            signIn(app, r).also {
                if (it == null) {
                    Credentials.offerToSave(activity, email, password)
                    onDone()
                }
            }
        },
        onForgot = { email ->
            when (val r = withContext(Dispatchers.IO) { api.requestPasswordReset(email) }) {
                is CuadreApi.Result.Ok -> null
                else -> AuthMessages.of(r) ?: "No se pudo enviar el correo. Inténtalo otra vez."
            }
        },
        onBack = onBack,
    )
}

/**
 * The Pro screen with its trial and Play plans: without a session it asks for sign-in
 * ([onNeedLogin] / [onPlanNeedsLogin]) and, back from it, continues by itself. A 401 on the
 * trial sends the driver to sign in again.
 */
@Composable
private fun ProRoute(
    trialPending: Boolean,
    planPending: String?,
    onNeedLogin: () -> Unit,
    onPlanNeedsLogin: (String) -> Unit,
    onPlanStarted: () -> Unit,
    onTrialStarted: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.cuadre
    val entitlement by app.entitlement.collectAsState()
    val session by app.account.session.collectAsState()
    val offers by app.billing.offers.collectAsState()
    val billingMessage by app.billing.message.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var trialMessage by remember { mutableStateOf<ProMessage?>(null) }
    val scope = rememberCoroutineScope()
    val startTrial: suspend () -> Unit = start@{
        val owner = app.account.session.value ?: return@start
        val token = owner.token
        busy = true
        trialMessage = null
        try {
            val r = withContext(Dispatchers.IO) { CuadreApi().startTrial(token) }
            app.applyEntitlement(r, owner)
            // A 409 means our cached "trial available" was stale.
            if (r is CuadreApi.Result.Rejected && r.status == 409) app.refreshEntitlement()
            trialMessage = ProStatus.trialMessage(r)
            if (ProStatus.needsLogin(r)) onNeedLogin()
        } finally {
            busy = false
        }
    }
    val buy = { offer: Offer ->
        trialMessage = null
        (context as? Activity)?.let { app.billing.launch(it, offer) } ?: false
    }
    LaunchedEffect(trialPending, session != null) {
        if (trialPending && session != null) {
            onTrialStarted()
            // Own scope: clearing trialPending restarts this effect, which must not cancel the request.
            scope.launch { startTrial() }
        }
    }
    // The session whose entitlement was refreshed here after sign-in; a plan waits for it.
    var refreshedFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(planPending != null, session?.token) {
        val token = session?.token
        if (planPending != null && token != null && refreshedFor != token) {
            app.refreshEntitlement()
            refreshedFor = token
        }
    }
    LaunchedEffect(planPending, refreshedFor, session, offers, entitlement) {
        val now = System.currentTimeMillis()
        val refreshed = session != null && refreshedFor == session?.token
        when (val next = BillingRules.pendingPlan(planPending, refreshed, entitlement, now, session != null, offers)) {
            BillingRules.PendingPlan.Wait -> Unit
            BillingRules.PendingPlan.Clear -> onPlanStarted()
            // Cleared only once Play's sheet opened.
            is BillingRules.PendingPlan.Launch -> if (buy(next.offer)) onPlanStarted()
        }
    }
    val shown = if (session == null) Entitlement.FREE else entitlement
    ProScreen(
        entitlement = shown,
        signedIn = session != null,
        now = System.currentTimeMillis(),
        trialBusy = busy,
        message = trialMessage ?: billingMessage,
        offers = offers,
        onPlan = { if (session == null) onPlanNeedsLogin(it.basePlanId) else buy(it) },
        onTrial = {
            if (session == null) onNeedLogin() else if (!busy) scope.launch { startTrial() }
        },
        onBack = onBack,
    )
}

/** Saves the session from a sign-in / sign-up answer. Error text, or null when signed in. */
private fun signIn(app: CuadreApp, r: CuadreApi.Result<SyncCodec.Session>): String? {
    AuthMessages.of(r)?.let { return it }
    app.account.save((r as CuadreApi.Result.Ok).value)
    return null
}

/** Links this phone to the signed-in owner's store, no code. */
@Suppress("unused") // Store flow is hidden until accounts return.
private suspend fun linkOwnPhone(app: CuadreApp, name: String, storeName: String?): LinkOutcome {
    val session = app.account.session.value ?: return LinkOutcome.Error("Vuelve a entrar a tu cuenta.")
    return when (val r = withContext(Dispatchers.IO) { CuadreApi().linkOwnDevice(session.token, name, storeName) }) {
        is CuadreApi.Result.Ok -> {
            app.storeLink.save(r.value, linkedAt = System.currentTimeMillis())
            PushRegisterWorker.enqueue(app)
            SyncWorker.enqueue(app)
            LinkOutcome.Done
        }
        is CuadreApi.Result.Rejected -> when (r.status) {
            404 -> LinkOutcome.NeedStoreName
            401 -> {
                app.account.clear()
                LinkOutcome.Error("Tu sesión venció. Vuelve a entrar.")
            }
            else -> LinkOutcome.Error("No se pudo conectar. Inténtalo de nuevo.")
        }
        is CuadreApi.Result.Failed -> LinkOutcome.Error("Sin conexión. Revisa tu internet e inténtalo de nuevo.")
    }
}

/** Trades the owner's 6-digit code for this phone's store membership. Error text, or null. */
@Suppress("unused") // Store flow is hidden until accounts return.
private suspend fun pairPhone(app: CuadreApp, code: String, name: String): String? =
    when (val r = withContext(Dispatchers.IO) { CuadreApi().pair(code, name) }) {
        is CuadreApi.Result.Ok -> {
            app.storeLink.save(r.value, linkedAt = System.currentTimeMillis())
            PushRegisterWorker.enqueue(app)
            SyncWorker.enqueue(app)
            null
        }
        is CuadreApi.Result.Rejected ->
            if (r.status == 429) "Demasiados códigos equivocados. Espera 15 minutos e inténtalo otra vez."
            else "Código incorrecto o vencido. Pídele al dueño uno nuevo."
        is CuadreApi.Result.Failed -> "Sin conexión. Revisa tu internet e inténtalo de nuevo."
    }
