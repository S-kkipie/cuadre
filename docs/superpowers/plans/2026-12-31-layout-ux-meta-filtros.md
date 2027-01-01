# Layout/UX, meta diaria, filtros y guía "Arreglar" Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reordenar Hoy/Historial/Ajustes, agregar meta diaria, filtros del historial y una guía animada para "Arreglar".

**Architecture:** Lógica pura nueva en `core/` (DailyGoal, HistoryFilter, FixGuide) con tests JVM; la UI Compose solo llama esas funciones. La meta se guarda en `Prefs`. La guía es una hoja inferior que observa `SetupState`.

**Tech Stack:** Kotlin 2.0, Jetpack Compose (BOM 2025.04.01, Material 3), JUnit4.

**Spec:** docs/superpowers/specs/2026-12-31-layout-ux-meta-filtros-design.md

## Global Constraints

- Colores y tipografía de `ui/theme/Theme.kt` sin cambios.
- Copy en español peruano simple, para cualquier persona (nada de taxistas/manejo).
- "Modo manejo" → título "Pantalla de cobro", secundario "La pantalla no se apaga y cada cobro sale en grande".
- Montos en `Double` soles como hoy (`VerificationEngine.total`); la meta se guarda en céntimos `Long` (0 = sin meta).
- Pagos con `excluded != null` nunca suman (ni total, ni meta, ni filtros).
- Animación de la guía respeta animaciones desactivadas del sistema.

## Review Focus

- Meta 0 o sin meta: no se muestra tarjeta de meta ni "meta cumplida" en historial.
- Total mayor que la meta: barra llena, texto "¡Meta cumplida!", nunca "Te faltan -S/ 10".
- Rango "Esta semana" un lunes: solo hoy; "Este mes" el día 1: solo hoy.
- Filtro Yape vs Plin: todos los `PLIN_*` cuentan como Plin.
- Guía abierta y el usuario vuelve sin arreglar: la hoja dice qué falta y sigue ofreciendo el botón.

---

### Task 1: Lógica pura (meta, filtros, guía) + Prefs

**Files:**
- Create: `app/src/main/java/pe/aido/cuadre/core/DailyGoal.kt`, `core/HistoryFilter.kt`, `core/FixGuide.kt`
- Modify: `app/src/main/java/pe/aido/cuadre/data/Prefs.kt`
- Test: `app/src/test/java/pe/aido/cuadre/DailyGoalTest.kt`, `HistoryFilterTest.kt`, `FixGuideTest.kt`

**Interfaces (Produces):**
- `object DailyGoal { data class Progress(val total: Double, val goal: Double, val fraction: Float, val remaining: Double, val reached: Boolean); fun progress(total: Double, goalCents: Long): Progress? }` — null si goalCents <= 0; fraction en [0,1]; remaining >= 0.
- `enum class AppFilter { ALL, YAPE, PLIN }`; `sealed interface DateRange { Today, ThisWeek, ThisMonth, data class Custom(val from: LocalDate, val to: LocalDate) }`
- `object HistoryFilter { fun bounds(range: DateRange, today: LocalDate): ClosedRange<LocalDate>; fun apply(payments, range, app, today, zone): List<ConfirmedPayment>; data class Split(val yape: Double, val plin: Double); fun split(payments): Split }`
- `object FixGuide { enum class Brand { SAMSUNG, XIAOMI, OTHER }; fun brandOf(manufacturer: String): Brand; fun batterySteps(brand, appLabel): List<String>; val listenerSteps: List<String> }`
- `Prefs.dailyGoalCents: StateFlow<Long>`, `Prefs.setDailyGoalCents(Long)`

- [ ] Tests: `progress(180.0, 25000)` → fraction 0.72, remaining 70.0, reached false; `progress(300.0,25000)` → fraction 1f, remaining 0.0, reached true; `progress(10.0,0)` → null. `bounds(ThisWeek, 2026-12-28 lunes)` = 28..28; `bounds(ThisMonth, 2026-12-01)` = 01..01; `apply(..., PLIN)` incluye PLIN_BBVA y PLIN_INTERBANK, excluye YAPE; excluidos no cuentan en `split`. `brandOf("samsung")`=SAMSUNG, `brandOf("Redmi")`=XIAOMI, `brandOf("motorola")`=OTHER; batterySteps(SAMSUNG,"Yape").size == 3 y contiene "Sin restricciones".
- [ ] Implementar; `./gradlew testDebugUnitTest` verde; commit.

### Task 2: Hoy

**Files:** Modify `ui/screens/TodayScreen.kt`, `MainActivity.kt` (pasar `goalCents`, `onOpenGoal`).

- [ ] Reorden: cabecera (Cuadre + Escuchando + fecha) → línea de ajustes pendientes (si hay) → tarjeta oscura del último cobro (`c.ink` de fondo, texto `c.onFlood`) con monto `amountHero`, pagador y etiqueta app → tarjeta de meta (si `DailyGoal.progress` no es null: "Meta de hoy", "S/ X de Y", barra animada `c.primary`, "Te faltan S/ Z · N cobros" o "¡Meta cumplida!") o, sin meta, una línea "Ponte una meta diaria" que abre el editor → fila "Pantalla de cobro" → "Cobros de hoy" + Ver historial → lista.
- [ ] Build y verificación visual en emulador; commit.

### Task 3: Historial con filtros

**Files:** Modify `ui/screens/HistoryScreen.kt`, `MainActivity.kt` (goalCents).

- [ ] Chips de rango (Hoy, Esta semana, Este mes, Elegir fechas → `DateRangePicker` en diálogo) y de app (Todos, Yape, Plin). Resumen del rango: total, "N cobros", si hay meta "meta cumplida X de Y días", y split Yape/Plin (solo si app = Todos). Lista de días del rango; secundario con "Meta cumplida"/"Faltaron S/ Z" si hay meta. Nuevo RUS + Exportar quedan debajo del resumen solo cuando el rango es "Este mes". Detalle del día sin cambios.
- [ ] Build, verificación visual; commit.

### Task 4: Ajustes + editor de meta

**Files:** Modify `ui/screens/SettingsScreen.kt`, `MainActivity.kt`; Create `ui/screens/GoalDialog.kt`.

- [ ] Tarjeta de cuenta arriba (inicial en círculo `c.primary`, correo o "Entrar a tu cuenta", estado del plan en `c.paid` si Pro) → abre detalle existente (Pro/cuenta). Debajo "Para no perder pagos" con "N de M listos" y filas; "Arreglar"/"Permitir" abre la guía (Task 5). Luego "Meta diaria" (valor o "Sin meta") abre `GoalDialog` (campo numérico, atajos S/ 100/200/300, Guardar, Quitar meta). Luego voz/probar, privacidad. Cerrar sesión/eliminar pasan a la pantalla de la cuenta (ProScreen/cuenta) o quedan al final bajo la tarjeta.
- [ ] Build, verificación visual; commit.

### Task 5: Guía animada "Arreglar"

**Files:** Create `ui/screens/FixGuideSheet.kt`; Modify `SettingsScreen.kt`, `SetupScreen.kt`, `TodayScreen` banner (abre Ajustes).

- [ ] `ModalBottomSheet` con título ("Que Yape no se duerma" / "Deja que Cuadre lea tus avisos"), barra de pasos, paso actual, mini-ajuste dibujado con el ítem objetivo resaltado y un círculo "dedo" animado (`rememberInfiniteTransition`, fijo si animaciones off), botón "Abrir ajustes de X" que llama la acción existente. Cuando el `SetupState` indica que el punto quedó ok, la hoja muestra "Listo ✓" y un botón "Seguir"; si vuelve sin arreglar, muestra "Todavía falta: …".
- [ ] Build, prueba en emulador (batería de una app); commit.

### Task 6: Cierre

- [ ] Tests completos, bundle 1.3.0 (versionCode 8), revisión final en emulador de las 3 pantallas, push.
