# Cuadre Pro — Plan 2: cuenta, límite diario, prueba, Play Billing y pago Yape web

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Cobrar Cuadre Pro: gratis anuncia 10 cobros al día; Pro (cuenta obligatoria) anuncia todos. Pro se obtiene con prueba de 7 días, Play Billing en la app, o Yape en la web con activación manual.

**Architecture:** El backend (`cuadre-backend`, Next 16 + Elysia + Better Auth + Drizzle) es la única fuente de verdad de Pro: tabla `entitlements` con `pro_until`. La app cachea el último estado conocido y decide el límite localmente. Play Billing compra en la app y el backend verifica el token con la Play Developer API; el pago Yape lo activa el dueño con un script.

**Tech Stack:** Backend: TypeScript, Elysia, Drizzle/Postgres, Vitest, `googleapis` (androidpublisher v3). App: Kotlin, Compose, Credential Manager, Play Billing Library 7 (`com.android.billingclient:billing-ktx`).

**Spec:** `docs/superpowers/specs/2026-12-21-taxistas-pro-design.md`

**Repos:**
- App: `/home/skkippie/work/AI-DO/cuadre` (rama nueva `taxistas-plan2`, worktree `/home/skkippie/work/AI-DO/cuadre-plan2`).
- Backend: `/home/skkippie/work/AI-DO/cuadre-backend` (rama nueva `pro-entitlements`). Seguir `AGENTS.md`/`README.md` del backend: dominios en `src/core/<domain>/{domain,server/repository,server/services,server/api}`, respuestas `CommonResponse`, errores `err(AppErrors.x)`, rutas autenticadas con `.use(authed)` + `authed: true`, router activo solo si se `.use()` en `src/server/router.ts`. Tests: `pnpm test` (vitest, repositorios mockeados con `vi.mock` como en `src/core/store/server/services/__tests__/store-services.test.ts`). Migraciones: `pnpm db:generate` (no aplicar `db:migrate` contra producción).

## Global Constraints

- Precio: **S/ 7/mes**, **S/ 60/año**. Prueba: **7 días**, una vez por cuenta. Límite gratis: **10 anuncios por día** (día calendario local).
- Gratis no exige cuenta; Pro sí (Google o correo+contraseña).
- Dentro de la app: **ninguna mención, botón o link a pagar con Yape o en la web**. Solo Play Billing.
- La cuenta no sube cobros: los pagos y "No es un cobro" se quedan en el celular. `CuadreApp.storesEnabled` sigue en `false`.
- Un pago real siempre se **anota**; el límite solo afecta el anuncio (voz, pantalla grande, notificación con sonido).
- Cuenta para el límite: todo pago fresco anunciado por voz, pantalla grande o notificación con sonido. Pagos atrasados (silenciosos) no cuentan.
- Sumar tiempo: toda activación suma días a `pro_until` si sigue vigente; si no, cuenta desde ahora.
- IDs de Play: producto `cuadre_pro`, base plans `mensual` y `anual`.
- Copy en español peruano simple, sin "caja/tienda/dueño/trabajador".
- Commits: asunto en inglés imperativo + línea `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Sin señal al abrir la app con Pro vigente en caché → sigue anunciando todo (usa `until` cacheado). (Task A2)
2. Pro vence mientras la app está abierta → desde ese momento vuelve el límite, sin crash. (Task A1/A2)
3. Cambio de día con 10 anuncios usados → el contador vuelve a 0 al pasar medianoche. (Task A1)
4. Compra de Play cuyo backend falla → la compra no se reconoce (acknowledge) hasta verificar, y se reintenta al abrir la app; Play la reembolsa sola a los 3 días si nunca se reconoce. (Task A5)
5. Usuario cierra sesión con Pro → vuelve a gratis y el límite aplica; volver a entrar recupera Pro. (Task A3)

---

### Task B1: Entitlements en el backend (dominio + servicio)

**Files (backend):**
- Create: `src/server/drizzle/schemas/billing-schema.ts` (export en `schemas/index.ts`)
- Create: `src/core/billing/domain/{schemas.ts,types.ts}`, `src/core/billing/server/repository/entitlements.ts`, `src/core/billing/server/services/entitlement-service.ts`
- Test: `src/core/billing/server/services/__tests__/entitlement-service.test.ts`
- Migration: generada con `pnpm db:generate` en `drizzle/`

**Interfaces:**
- Tabla `entitlements`: `user_id` (PK, FK user.id, on delete cascade), `pro_until` timestamptz null, `source` text (`trial|play|yape|founder`), `trial_used` boolean default false, `play_purchase_token` text null, `updated_at`.
- `type Entitlement = { pro: boolean; until: number | null /* epoch ms */; source: Source | null; trialAvailable: boolean }`
- `getEntitlement(userId: string, now: Date): AsyncAppResult<Entitlement>`
- `startTrial(userId: string, now: Date): AsyncAppResult<Entitlement>` — error `AppErrors.conflict` (o el equivalente existente) si `trial_used`.
- `grantDays(userId: string, days: number, source: "yape"|"founder", now: Date): AsyncAppResult<Entitlement>`
- `setPlayExpiry(userId: string, token: string, expiry: Date, now: Date): AsyncAppResult<Entitlement>` — `pro_until = max(pro_until, expiry)`, `source = "play"`.
- `TRIAL_DAYS = 7`.

- [ ] **Step 1: Tests que fallan**
  - `newUserHasNoProAndTrialAvailable` → `{pro:false, until:null, trialAvailable:true}`
  - `trialGivesSevenDaysOnce` → until = now+7d, `trialAvailable:false`; segundo `startTrial` → error
  - `grantStacksOnActivePro` → con until = now+3d, `grantDays(30)` → now+33d
  - `grantStartsFromNowWhenExpired` → until = now−1d, `grantDays(30)` → now+30d
  - `playExpiryNeverShortensPro` → until = now+100d (founder), `setPlayExpiry(now+30d)` → sigue now+100d
  - `proFalseOnceUntilPassed` → until = now−1ms → `pro:false`
- [ ] **Step 2:** `pnpm test` → FAIL.
- [ ] **Step 3:** Implementar schema, repositorio (upsert por `user_id`) y servicio; `pnpm db:generate`.
- [ ] **Step 4:** `pnpm test && pnpm typecheck && pnpm check` → PASS.
- [ ] **Step 5:** Commit `Billing: entitlements with trial, stacking grants and Play expiry`.

### Task B2: Rutas `/me/entitlement`, `/me/trial` y script `grant`

**Files (backend):**
- Create: `src/core/billing/server/api/routers.ts` (prefijo `/me`), wire en `src/server/router.ts`
- Create: `scripts/grant.ts`; Modify: `package.json` (`"grant": "tsx --env-file=.env scripts/grant.ts"`)
- Test: `src/core/billing/server/api/__tests__/routes.test.ts` (o extender el test de servicio si el patrón del repo no testea rutas; anotar cuál)

**Interfaces:**
- `GET /api/v1/me/entitlement` (authed, Bearer de Better Auth) → `CommonResponse<Entitlement>`; si `source=="play"` y `until < now` y hay token, re-verifica con Task B3 antes de responder (si B3 no está configurado, responde lo guardado).
- `POST /api/v1/me/trial` (authed) → `Entitlement` | 409.
- `pnpm grant --email <correo> --days <n> --source yape|founder` → imprime `until` resultante; error claro si el correo no existe.

- [ ] **Step 1:** Tests: sin sesión → 401; con sesión → entitlement; trial dos veces → 409.
- [ ] **Step 2:** FAIL. **Step 3:** Implementar. **Step 4:** `pnpm test && pnpm typecheck && pnpm check` PASS; probar `pnpm grant` contra una DB local si hay `DATABASE_URL` local, si no, anotar que no se pudo.
- [ ] **Step 5:** Commit `Billing: entitlement and trial routes, grant script`.

### Task B3: Verificación de compras de Play

**Files (backend):**
- Create: `src/core/billing/server/services/play-verify.ts`, ruta `POST /billing/play/verify` en `src/core/billing/server/api/routers.ts`
- Modify: `src/config/env.ts` (opcionales `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`, `PLAY_PACKAGE_NAME` default `pe.aido.cuadre`), `.env.example`
- Test: `src/core/billing/server/services/__tests__/play-verify.test.ts` (cliente de Google mockeado)

**Interfaces:**
- Body `{ purchaseToken: string, productId: "cuadre_pro" }` → llama `androidpublisher.purchases.subscriptionsv2.get({packageName, token})`.
- Acepta si `subscriptionState` ∈ {`SUBSCRIPTION_STATE_ACTIVE`, `SUBSCRIPTION_STATE_IN_GRACE_PERIOD`} y algún `lineItems[].productId == "cuadre_pro"`; usa el mayor `lineItems[].expiryTime` → `setPlayExpiry`.
- Sin env configurado → 503 con código `billing_unconfigured`.
- Un mismo `purchaseToken` ya asociado a otro usuario → 409 (evita compartir compras).

- [ ] **Step 1:** Tests: activa → until = expiry; expirada → 402/400 sin cambio; otro producto → 400; token de otro usuario → 409; sin config → 503.
- [ ] **Step 2–4:** FAIL → implementar → `pnpm test && pnpm typecheck && pnpm check` PASS.
- [ ] **Step 5:** Commit `Billing: verify Play subscription purchases`.

### Task B4: Página web `/pro`, `/descargar` a Play y `assetlinks.json`

**Files (backend):**
- Create: `src/app/(legal)/pro/page.tsx` (seguir el estilo de `(legal)/cuenta/eliminar`)
- Modify: `src/app/(legal)/descargar/*` → botón a `https://play.google.com/store/apps/details?id=pe.aido.cuadre`, sin APK
- Create: `src/app/.well-known/assetlinks.json/route.ts` (handle `delegate_permission/common.get_login_creds` + `common.handle_all_urls`, `package_name` y `sha256_cert_fingerprints` desde env `ANDROID_CERT_SHA256` separados por coma)
- Modify: `src/config/env.ts`, `.env.example` (`PRO_YAPE_NUMBER`, `PRO_WHATSAPP`, `ANDROID_CERT_SHA256`)
- Modify: `src/core/app/release.ts` / router `/app/latest`: dejarlo respondiendo (apps viejas) pero con `url` a la ficha de Play

**Contenido `/pro`:** si no hay sesión → login (componentes Better Auth UI existentes). Con sesión: estado ("Pro hasta 21 ene 2027" o "Sin Pro"), planes S/ 7 al mes y S/ 60 al año, "Yapea a <PRO_YAPE_NUMBER> y mándanos la captura por WhatsApp con tu correo <email>" con link `https://wa.me/<PRO_WHATSAPP>?text=...` prellenado, y "Te activamos en el día".

- [ ] **Step 1:** Test de la ruta assetlinks (JSON con el paquete y huellas del env).
- [ ] **Step 2–4:** FAIL → implementar → `pnpm test && pnpm typecheck && pnpm check && pnpm build` PASS. Captura de `/pro` con `pnpm dev` si hay DB local; si no, anotarlo.
- [ ] **Step 5:** Commit `Pro page with Yape instructions, Play-only downloads, asset links`.

### Task A1: Límite diario de anuncios

**Files (app):**
- Create: `app/src/main/java/pe/aido/cuadre/core/AnnounceQuota.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/data/Prefs.kt` (contador `announced_day` ISO + `announced_count`)
- Modify: `app/src/main/java/pe/aido/cuadre/alerts/AlertRoute.kt`, `alerts/PaymentAlerts.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/ui/screens/TodayScreen.kt` (aviso discreto)
- Test: `app/src/test/java/pe/aido/cuadre/AnnounceQuotaTest.kt`, `AlertRouteTest.kt`

**Interfaces:**
- `object AnnounceQuota { const val FREE_DAILY = 10; fun mayAnnounce(isPro: Boolean, announcedToday: Int): Boolean }`
- `AlertRoute.of(uiVisible, drivingMode, fresh, overQuota: Boolean)`: `!fresh || overQuota → SILENT_NOTIFICATION`.
- `Prefs.announcedToday(today: LocalDate): Int`, `Prefs.countAnnouncement(today: LocalDate)` (resetea si cambió el día).
- `PaymentAlerts` recibe `isPro: () -> Boolean` (Task A2 lo provee; hasta entonces `{ false }`). Voz solo si fresco y dentro del cupo.
- Today: si `!isPro && announcedToday >= 10` → fila discreta "Anunciamos tus primeros 10 cobros de hoy. Anuncia todos con Pro" que abre la pantalla Pro (Task A4; hasta entonces sin acción).

- [ ] **Step 1:** Tests: `mayAnnounce(false, 9)` true, `(false, 10)` false, `(true, 500)` true; contador se reinicia con otra fecha; `AlertRoute` con `overQuota=true` → SILENT.
- [ ] **Step 2–4:** FAIL → implementar → `bash ./gradlew testDebugUnitTest` PASS; emulador: 11 Yapes frescos con `yape.sh` (ids/códigos distintos) → los 10 primeros con sonido, el 11.º silencioso, y aparece el aviso en Hoy; los 11 quedan anotados.
- [ ] **Step 5:** Commit `Free plan announces the first 10 payments of the day`.

### Task A2: Estado Pro en la app

**Files (app):**
- Create: `app/src/main/java/pe/aido/cuadre/account/Entitlement.kt` (modelo + caché en SharedPreferences `entitlement`)
- Modify: `sync/CuadreApi.kt` (`entitlement(token)`, `startTrial(token)`, `verifyPlay(token, purchaseToken)`), `sync/SyncCodec.kt` (parse)
- Modify: `CuadreApp.kt` (expone `entitlement: StateFlow<Entitlement>`, `isPro(now)`, `refreshEntitlement()`), `MainActivity.kt` (refresca al iniciar si hay sesión)
- Test: `app/src/test/java/pe/aido/cuadre/EntitlementTest.kt`, `SyncCodecTest.kt`

**Interfaces:**
- `data class Entitlement(val untilMillis: Long?, val source: String?, val trialAvailable: Boolean) { fun isPro(now: Long): Boolean = (untilMillis ?: 0) > now; companion object { val FREE = Entitlement(null, null, true) } }`
- Sin sesión → `FREE`. Al cerrar sesión → `FREE` y se borra la caché. Error de red → se conserva la caché.
- `PaymentAlerts` usa `{ cuadre.isPro(System.currentTimeMillis()) }`.

- [ ] **Step 1:** Tests: parse del JSON del backend (`{pro,until,source,trialAvailable}`); `isPro` con until futuro/pasado/null; caché se conserva ante error.
- [ ] **Step 2–4:** FAIL → implementar → tests PASS.
- [ ] **Step 5:** Commit `Pro status from the backend, cached for offline use`.

### Task A3: Cuenta con gestor de contraseñas

**Files (app):**
- Modify: `app/build.gradle.kts` (Compose BOM ≥ `2025.04.00` para `ContentType`; `androidx.credentials` 1.5.x)
- Modify: `ui/screens/LoginScreen.kt`, `account/GoogleSignIn.kt` (o nuevo `account/Credentials.kt`)
- Modify: `ui/screens/SettingsScreen.kt` (sección "Cuenta": entrar / correo / cerrar sesión / eliminar cuenta, reusando el código oculto en Plan 1)
- Modify: `MainActivity.kt` (LoginScreen accesible desde Ajustes y desde Pro; tras login refresca entitlement)
- Test: `app/src/test/java/pe/aido/cuadre/AccountCodecTest.kt` (lo que sea JVM); el resto con evidencia de emulador

**Interfaces / comportamiento:**
- Campos con `Modifier.semantics { contentType = ContentType.EmailAddress + ContentType.Username }`, `ContentType.Password`, y `ContentType.NewPassword` al registrarse.
- Al abrir Login: `CredentialManager.getCredential` con `GetPasswordOption` + `GetGoogleIdOption` (una sola hoja del sistema); si el usuario elige una contraseña guardada, entra directo.
- Tras login/registro con correo exitoso: `CredentialManager.createCredential(CreatePasswordRequest(email, password))` (ignorar cancelación).
- Eliminar cuenta: requisito de Play mientras se puedan crear cuentas; confirmación fuerte como antes.

- [ ] **Step 1–4:** Tests JVM donde aplique; emulador: crear cuenta con correo → aparece el diálogo "¿Guardar contraseña?" de Google; cerrar sesión; volver a Login → la hoja ofrece la cuenta guardada. Capturas.
- [ ] **Step 5:** Commit `Account for Pro: Google or email, with password manager support`.

### Task A4: Pantalla Pro y prueba de 7 días

**Files (app):**
- Create: `ui/screens/ProScreen.kt`
- Modify: `MainActivity.kt` (navegación), `ui/screens/SettingsScreen.kt` (fila "Cuadre Pro"), `TodayScreen.kt` (el aviso de A1 abre Pro)

**Contenido:** Título "Cuadre Pro". "Anuncia en voz alta todos tus cobros, sin límite." Estado: "Tienes Pro hasta <fecha>" o "Plan gratis: 10 anuncios al día". Si `trialAvailable` → botón "Probar 7 días gratis" (pide cuenta si no hay sesión; llama `startTrial`). Botones de plan con el precio que devuelve Play Billing (Task A5), no texto fijo. **Nada sobre Yape ni web.**

- [ ] **Step 1–4:** Test JVM de la lógica de estado (`proStatusLabel(entitlement, now)`); emulador con backend local o mock: trial activa Pro y el 11.º anuncio suena.
- [ ] **Step 5:** Commit `Pro screen with the 7-day trial`.

### Task A5: Play Billing

**Files (app):**
- Modify: `app/build.gradle.kts` (`com.android.billingclient:billing-ktx:7.1.1`)
- Create: `billing/PlayBilling.kt`
- Modify: `ui/screens/ProScreen.kt`, `CuadreApp.kt`

**Interfaces / comportamiento:**
- `PlayBilling.offers(): List<Offer>` con `basePlanId` `mensual`/`anual` y `formattedPrice` de `ProductDetails` (`cuadre_pro`, tipo SUBS).
- `launch(activity, offer, obfuscatedAccountId = userId)` → en `onPurchasesUpdated` con `PURCHASED`: `CuadreApi.verifyPlay` → si OK: `acknowledgePurchase` y `refreshEntitlement()`.
- Al iniciar la app con sesión: `queryPurchasesAsync(SUBS)` y verifica/reconoce las no reconocidas.
- Backend 503 (`billing_unconfigured`) o sin productos (cuenta Play sin configurar) → la pantalla muestra solo la prueba y "Pronto podrás suscribirte aquí".

- [ ] **Step 1–4:** Tests JVM de la decisión `shouldAcknowledge(verifyResult)` y del mapeo de ofertas; en emulador sin productos configurados → mensaje "Pronto…", sin crash. (La compra real se prueba en Prueba interna de Play cuando el dueño cree el producto.)
- [ ] **Step 5:** Commit `Subscribe with Google Play Billing`.

### Task A6: Lista para Play

**Files:**
- Modify: `app/build.gradle.kts` (versionCode 4, versionName "1.2.0")
- Create: `docs/PLAY-RELEASE.md` (checklist: producto `cuadre_pro` con base plans `mensual` S/ 7 y `anual` S/ 60 sin prueba de Play; cuenta de servicio con permiso "Ver información financiera / Administrar pedidos" y JSON en `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`; huella SHA-256 de la clave de firma de Play en `ANDROID_CERT_SHA256` y en Firebase/Google Cloud OAuth; cuenta demo para revisores (`pnpm grant --source founder`); Data safety: correo y nombre (cuenta, opcional), compras; URL de eliminación `https://cuadre.aido.lat/cuenta/eliminar`; pasos de prueba interna → cerrada 12×14 → producción)
- Modify: backend `src/core/app/release.ts` si conviene

- [ ] **Step 1:** `bash ./gradlew testDebugUnitTest bundleRelease` (release sin firmar si no hay upload key en esta máquina; anotarlo).
- [ ] **Step 2:** Caza corta en emulador: escenarios de Review Focus 1, 2, 3, 5; resultados en `docs/superpowers/plans/2026-12-22-pro-check-results.md`.
- [ ] **Step 3:** Commit `Release 1.2.0 checklist and Pro checks`.

## Orden

B1 → B2 → B3 → B4 → A1 → A2 → A3 → A4 → A5 → A6. B* y A* viven en repos distintos; cada uno en su rama.
