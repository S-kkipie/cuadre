# Cuadre para taxistas — Plan 1: bugs, sin tiendas, "No es un cobro", Hoy nuevo

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dejar la app estable y orientada a taxistas: arreglar los 3 bugs del anuncio, subir a targetSdk 36, esconder tiendas, añadir "No es un cobro" y rehacer la pantalla Hoy alrededor del último cobro.

**Architecture:** Cambios solo en la app Android. La lógica de confianza sigue en `core/` (Kotlin puro, tests JVM); la UI en Compose. Plan 2 (Pro, cuenta, Play Billing, backend) va aparte y depende de este.

**Tech Stack:** Kotlin 2.0, Jetpack Compose, Room, JUnit4 + kotlinx-coroutines-test. Emulador `cuadre35` + app de prueba "Yape falsa" (`/tmp/claude-1000/s/269189372161/scratchpad/fakeyape`, helpers `yape.sh`, `ui.sh` en el scratchpad).

**Spec:** `docs/superpowers/specs/2026-12-21-taxistas-pro-design.md`

## Global Constraints

- compileSdk = 36, targetSdk = 36; minSdk 26 sin cambios.
- Nada se borra: tiendas/organizaciones se ocultan (código y datos se quedan).
- Un pago real nunca deja de **anotarse**; solo cambia cómo se anuncia.
- Textos de UI en español peruano simple; sin "caja", "tienda", "dueño", "trabajador" en pantallas visibles.
- Tests JVM: `./gradlew testDebugUnitTest` (desde la raíz del repo, con `JAVA_HOME=~/.jdk17`; `gradlew` se invoca con `bash ./gradlew`).

## Review Focus

1. Dos carreras reales iguales (S/ 5, sin código, mismo pagador, >60 s de diferencia) → deben quedar **dos** pagos. (Task 2)
2. Mismo Yape re-publicado horas después con el mismo código → **uno** solo. (Task 2)
3. Pago "No es un cobro" que cae en el borde de medianoche / historial de otro día → sigue fuera del total de su día. (Task 5)
4. Con Modo manejo apagado y la app abierta, un pago debe sonar (notificación) aunque no haya pantalla verde. (Task 3)
5. Instalación existente en modo OWNER/WORKER: al actualizar no se queda en una pantalla de login/vincular. (Task 4)

---

### Task 1: Parser solo acepta frases de cobro

**Files:**
- Modify: `app/src/main/java/pe/aido/cuadre/core/PaymentParser.kt:22-27`
- Test: `app/src/test/java/pe/aido/cuadre/PaymentParserTest.kt`

**Interfaces:** sin cambios de firma (`PaymentParser.parse(...)`).

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun cashbackIsNotIncome() =
    assertNull(PaymentParser.parse(YAPE, "Yape", "¡Recibiste S/ 3 de cashback por tu compra con Yape!", 1L))
@Test fun genericAbonoIsNotIncome() =
    assertNull(PaymentParser.parse(YAPE, "Yape", "Abono de S/ 100.00 en tu cuenta", 1L))
@Test fun refundIsNotIncome() =
    assertNull(PaymentParser.parse(YAPE, "Yape", "Te devolvieron S/ 15.00 de tu compra en Tambo", 1L))
@Test fun realYapeStillParses() =
    assertEquals(20.0, PaymentParser.parse(YAPE, "Confirmación de Pago",
        "Yape! ANA LOPEZ te envió un pago por S/ 20. El cód. de seguridad es: 555", 1L)!!.amount, 0.001)
```
(`YAPE = "com.bcp.innovacxion.yapeapp"`.)

- [ ] **Step 2:** `bash ./gradlew testDebugUnitTest --tests '*PaymentParserTest*'` → los 3 primeros FAIL.
- [ ] **Step 3:** Quitar de `incomingCues`: `"recibiste"`, `"pago recibido"`, `"recibió"`, `"recibio"`, `"abono"`, y el genérico `"te envió"`/`"te envio"` reemplazarlo por `"te envió un pago"`, `"te envio un pago"`. Mantener las frases de yapeo/plineo/"te hizo un pago"/"te llegó un plin".
- [ ] **Step 4:** `bash ./gradlew testDebugUnitTest` → todo PASS (incluye `ThirdPartyFixturesTest`; si un fixture real deja de pasar, añadir su frase exacta como cue, no una genérica).
- [ ] **Step 5:** Commit `Parser: only person-to-person payment phrases count as income`.

### Task 2: Mismo código de seguridad = mismo pago

**Files:**
- Modify: `app/src/main/java/pe/aido/cuadre/core/VerificationEngine.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/data/PaymentRepository.kt:22-29`
- Test: `app/src/test/java/pe/aido/cuadre/VerificationEngineTest.kt`, `PaymentRepositoryTest.kt`

**Interfaces:**
- Produces: `VerificationEngine.CODE_DEDUPE_WINDOW_MILLIS = 12 * 60 * 60_000L`; `isSamePayment(a, b)` con la regla nueva.

Regla: si ambos tienen `securityCode` → mismo pago ⇔ misma billetera, mismo monto, mismo código y `|Δt| ≤ CODE_DEDUPE_WINDOW_MILLIS`. Si alguno no tiene código → regla actual (billetera + monto + nombre, `|Δt| ≤ 60 s`).

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun sameCodeHoursLaterIsDuplicate()      // 20.0, code "555", t=0 vs t=3h → confirm(...) == null
@Test fun differentCodeSameAmountIsNew()       // 20.0 "555" vs 20.0 "556", t=+10s → not null
@Test fun noCodeTwoFaresSameAmountAreTwo()     // 5.0, who "Rosa", no code, t=0 vs t=+90s → not null
// PaymentRepositoryTest:
@Test fun repostedYapeHoursLaterStoredOnce()   // onEvent twice (code "555", t=0 y t=3h) → dao.rows.size == 1
```
- [ ] **Step 2:** correr → `sameCodeHoursLaterIsDuplicate` y `repostedYapeHoursLaterStoredOnce` FAIL.
- [ ] **Step 3:** Implementar regla en `isSamePayment`; en `onEvent` usar ventana `if (event.securityCode != null) CODE_DEDUPE_WINDOW_MILLIS else DEDUPE_WINDOW_MILLIS` para cargar `nearby`.
- [ ] **Step 4:** `bash ./gradlew testDebugUnitTest` → PASS.
- [ ] **Step 5:** Commit `Dedupe: a Yape with the same security code is the same payment`.

### Task 3: Pantalla grande solo en Modo manejo; se cierra sola

**Files:**
- Create: `app/src/main/java/pe/aido/cuadre/alerts/AlertRoute.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/alerts/PaymentAlerts.kt:55-62`
- Modify: `app/src/main/java/pe/aido/cuadre/ui/screens/ConfirmationScreen.kt`
- Test: `app/src/test/java/pe/aido/cuadre/AlertRouteTest.kt`

**Interfaces:**
- Produces: `enum class AlertRoute { FULL_SCREEN, NOTIFICATION }`, `fun AlertRoute.Companion.of(uiVisible: Boolean, drivingMode: Boolean): AlertRoute` (FULL_SCREEN solo si ambos true). Plan 2 añadirá aquí el límite diario.

- [ ] **Step 1:** `AlertRouteTest`: 4 casos de la tabla (`true,true → FULL_SCREEN`; los otros 3 → `NOTIFICATION`).
- [ ] **Step 2:** correr → FAIL (no existe).
- [ ] **Step 3:** Implementar `AlertRoute`; `announce()` usa `AlertRoute.of(uiVisible, prefs.tillMode.value)`. En `ConfirmationScreen`: `LaunchedEffect(payment.id, queued) { if (queued == 0) { delay(10_000); onDismiss() } }`.
- [ ] **Step 4:** tests PASS; en emulador: Modo apagado + app abierta + `yape.sh 11 "Yape! ANA LOPEZ te envió un pago por S/ 9. El cód. de seguridad es: 777" "Confirmación de Pago"` → sin pantalla verde y `dumpsys notification` muestra "Pago recibido: S/ 9.00"; Modo encendido → pantalla verde que desaparece a los ~10 s.
- [ ] **Step 5:** Commit `Big confirmation only in driving mode, auto-closes after 10 s`.

### Task 4: targetSdk 36 y esconder tiendas

**Files:**
- Modify: `app/build.gradle.kts` (compileSdk/targetSdk 36, versionCode 3, versionName "1.1.0")
- Modify: `app/src/main/java/pe/aido/cuadre/CuadreApp.kt` (onCreate, `receiveFromStore`, `shareWithStore`)
- Modify: `app/src/main/java/pe/aido/cuadre/MainActivity.kt:128-148, 236-400` (routing, update check)
- Modify: `app/src/main/java/pe/aido/cuadre/ui/screens/SettingsScreen.kt`, `TodayScreen.kt` (quitar secciones de tienda, efectivo, cerrar caja, aviso de actualización web)
- Modify: `app/src/main/java/pe/aido/cuadre/ui/screens/OnboardingScreens.kt` (Welcome: un solo botón "Empezar", sin fotos de bodega)
- Test: `app/src/test/java/pe/aido/cuadre/UseModeMigrationTest.kt`

**Interfaces:**
- Produces: `fun UseMode?.effective(): UseMode = UseMode.LOCAL` en `data/Prefs.kt` (todo modo guardado se trata como LOCAL; el valor guardado no se borra). `CuadreApp.storesEnabled = false` (const) que gatea `PushRegisterWorker.enqueue`, `SyncWorker.enqueue` y `receiveFromStore`.

- [ ] **Step 1:** `UseModeMigrationTest`: `OWNER.effective()`, `WORKER.effective()`, `null.effective()` → `LOCAL`.
- [ ] **Step 2:** correr → FAIL.
- [ ] **Step 3:** Implementar; en `MainActivity` el routing usa `mode.effective()` y `onboarded` (sin `WelcomeScreen` de roles, sin `LoginScreen`/`WorkerJoinScreen`/`OwnerStoreScreen` en el flujo); borrar la llamada a `checkForUpdate()` y el banner; "Modo caja" → "Modo manejo" con secundario "Pantalla encendida y aviso en grande".
- [ ] **Step 4:** `bash ./gradlew testDebugUnitTest assembleDebug` PASS; emulador: instalar sobre una instalación con `use_mode=OWNER` (`adb shell run-as pe.aido.cuadre` editar `shared_prefs/cuadre.xml`, o instalar build vieja y elegir dueño) → abre en Hoy sin pedir login.
- [ ] **Step 5:** Commit `Taxi focus: hide stores and cash, target SDK 36`.

### Task 5: "No es un cobro"

**Files:**
- Create: `app/src/main/java/pe/aido/cuadre/core/Exclusion.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/data/Payment.kt` (columnas, DAO, DB v6, `MIGRATION_5_6`)
- Modify: `app/src/main/java/pe/aido/cuadre/data/PaymentRepository.kt`, `core/VerificationEngine.kt` (`ConfirmedPayment`, `total`, `dailyClose`), `core/IncomeCsv.kt`, `core/DailyHistory.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/ui/components/Components.kt` (`PaymentRow` tachado), `ui/screens/HistoryScreen.kt`, `TodayScreen.kt`; Create: `ui/screens/ExcludeDialog.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/CuadreApp.kt` (registrar `MIGRATION_5_6`)
- Test: `app/src/test/java/pe/aido/cuadre/ExclusionTest.kt`, `PaymentRepositoryTest.kt` (FakePaymentDao implementa los métodos nuevos)

**Interfaces:**
- Produces:
  - `enum class ExclusionReason(val label: String) { REFUND("Me devolvieron plata"), FAMILY("Familia o amigo"), LOAN("Préstamo"), OTHER("Otro") }`
  - `data class Exclusion(val reason: ExclusionReason, val note: String?, val atMillis: Long)`
  - `ConfirmedPayment.excluded: Exclusion? = null`
  - `PaymentDao.setExcluded(id: String, reason: String?, note: String?, at: Long?)`
  - `PaymentRepository.exclude(id: String, reason: ExclusionReason, note: String?, atMillis: Long)`, `PaymentRepository.restore(id: String)`
  - `VerificationEngine.total` / `dailyClose` ignoran pagos con `excluded != null`.
- Schema v6: `excludedReason TEXT`, `excludedNote TEXT`, `excludedAt INTEGER` (nullable).

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun excludedPaymentNotInTotal()        // [20.0, 50.0 excluded FAMILY] → total == 20.0
@Test fun excludedPaymentNotInDailyClose()   // dailyClose[YAPE] == 20.0
@Test fun excludedNotInIncomeCsv()           // IncomeCsv.build(...) no contiene "50.00"
@Test fun excludeThenRestore() = runTest {   // repo.exclude(id, LOAN, null, 5L); fila.excludedReason=="LOAN"; repo.restore(id) → null
}
@Test fun excludedStaysInItsDay()            // pago 23:59 excluido: DailyHistory.byDay lo lista en su día, total del día no lo suma
@Test fun blankNoteStoredAsNull()            // exclude(id, OTHER, "  ", 1L) → excludedNote == null
```
- [ ] **Step 2:** correr → FAIL.
- [ ] **Step 3:** Implementar modelo, migración y repositorio. UI: tocar un pago en Hoy/Historial abre `ExcludeDialog(payment, onConfirm: (ExclusionReason, String?) -> Unit, onDismiss)`; motivo obligatorio (botón deshabilitado hasta elegir), nota opcional. Pago excluido: monto y nombre tachados + línea "No es cobro: <label> · Deshacer". Quitar el `DeleteCashDialog` del flujo (efectivo ya oculto en Task 4).
- [ ] **Step 4:** `bash ./gradlew testDebugUnitTest assembleDebug` PASS; emulador: actualizar sobre DB v5 con pagos → la app abre (migración ok), excluir uno baja el total, Deshacer lo restaura.
- [ ] **Step 5:** Commit `"No es un cobro": exclude a payment with a reason, keep it in history`.

### Task 6: Hoy centrado en el último cobro

**Files:**
- Modify: `app/src/main/java/pe/aido/cuadre/ui/screens/TodayScreen.kt`
- Test: `app/src/test/java/pe/aido/cuadre/LatestPaymentTest.kt`

**Interfaces:**
- Produces: `fun latestCounted(payments: List<ConfirmedPayment>): ConfirmedPayment?` en `core/VerificationEngine.kt` (el más reciente no excluido).

Layout (de arriba abajo):
```
 Cuadre                         sáb 21 dic
 ● Escuchando pagos
 Último cobro
 S/ 20.00                      (amountHero)
 Ana López · Yape · 14:32 · cód. 555
 ─────────────────────────────────────
 Hoy  S/ 63.50 · 4 cobros
 Modo manejo                         [ ]
 Cobros de hoy  (lista)        Ver historial
```
Sin pagos: "Esperando tu primer cobro de hoy".

- [ ] **Step 1:** `LatestPaymentTest`: lista vacía → null; [10 @t1, 20 @t2 excluido] → el de 10.
- [ ] **Step 2:** correr → FAIL.
- [ ] **Step 3:** Implementar función y el layout.
- [ ] **Step 4:** tests PASS; captura en emulador (`ui.sh shot hoy`) revisada a ojo, con 0 y con 3 pagos.
- [ ] **Step 5:** Commit `Today: the latest payment front and center`.

### Task 7: Caza de bugs en emulador

**Files:** según hallazgos; cada arreglo con su test.

Escenarios (con `yape.sh`, app de prueba y `adb`), anotar esperado vs. real:
1. Ráfaga: 5 Yapes distintos en 2 s → 5 pagos, 5 anuncios, sin crash.
2. Plin BBVA (instalar la app falsa con `applicationId com.bbva.nxt_peru` o `--es pkg` en `DebugPaymentReceiver`) con "ADRIAN ISSAC MAMANI te plineó S/1 ." → 1 pago.
3. Reinicio del listener: `adb shell cmd notification disallow_listener` / `allow_listener` → aviso "dejó de escuchar" y luego vuelve a capturar.
4. Medianoche: cambiar hora del emulador a 23:59:50, pago, esperar a 00:00:10, pago → Hoy muestra solo el segundo; historial ambos en su día.
5. Rotación y modo oscuro en Hoy, ExcludeDialog y ConfirmationScreen → sin cortes ni texto ilegible.
6. Permiso de notificaciones revocado (`pm revoke ... POST_NOTIFICATIONS`) → pago se anota, Hoy muestra el aviso de permiso.
7. Proceso muerto (`am kill`) y pago entrante → se anota al reconectar el listener.

- [ ] **Step 1:** Correr los 7 escenarios y escribir resultados en `docs/superpowers/plans/2026-12-21-bug-hunt-results.md`.
- [ ] **Step 2:** Por cada fallo: test que lo reproduzca (JVM si es lógica), arreglo, `bash ./gradlew testDebugUnitTest` PASS, commit `Fix: <qué>`.
- [ ] **Step 3:** Commit del informe.
