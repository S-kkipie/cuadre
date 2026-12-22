# Pro: caza corta en emulador (Review Focus 1, 2, 3, 5)

Fecha: 2026-12-22. Emulador `cuadre35` (Android 15), app debug 1.2.0 con `-PcuadreApiUrl=http://10.0.2.2:3000`, backend local (`pnpm dev`, Postgres local `cuadre-pg`). Cuenta de prueba `a6check@example.com` con la prueba de 7 días. Pagos con `yape.sh`. El contador se leyó de `shared_prefs/cuadre.xml` (`announced_count`, `announced_day`) y el tipo de aviso de `dumpsys notification` (canal `pagos_recibidos`) y de la pantalla Hoy.

| # | Escenario | Esperado | Real | Resultado |
|---|-----------|----------|------|-----------|
| 1 | Pro en caché, sin señal (modo avión), app cerrada, con 10 usados; llega el pago 11 | Se anuncia (usa el `until` guardado) | Contador 10 → 11 con la red caída (`ping 10.0.2.2`: "Network is unreachable"); aviso con sonido en el canal `pagos_recibidos`. Antes, con la cuenta ya en 11, otro pago pasó a 12. | OK |
| 2 | Pro vence con la app abierta (`pro_until = now()+2 min` en la base, se abrió la app para refrescar) | Antes del vencimiento se anuncia; después vuelve el límite, sin caída | A las 01:09 (Pro vigente) el pago subió el contador 10 → 11. A las 01:11:36 (ya vencido) el pago nuevo se mostró en la lista pero el contador quedó en 11 y apareció la línea "Anunciamos tus primeros 10 cobros de hoy. Anuncia todos con Pro". Proceso vivo, sin entradas en `logcat -b crash`. | OK |
| 3 | Cambio de día con 10 usados (fecha del emulador a 23-dic 00:05 con root) | El contador vuelve a 0 y el pago se anuncia | Mismo día, 11.º pago: contador se queda en 10 (silencioso). Tras pasar la medianoche: `announced_day` 2026-12-23, `announced_count` 1, y la línea del límite desapareció. Fecha restaurada con `auto_time 1`. | OK |
| 5 | Cerrar sesión con Pro; volver a entrar | Al salir: gratis y el límite aplica. Al entrar: Pro otra vez | Con 10 usados y Pro: se cerró sesión (Ajustes muestra "Entrar o crear cuenta", `entitlement.xml` vacío). Un pago nuevo no subió el contador (siguió en 10, silencioso). Al volver a entrar, Ajustes mostró "Tienes Pro hasta el 29 de diciembre de 2026" y el siguiente pago subió el contador a 11. | OK |

Sin errores encontrados; no hubo que corregir código.

## Limpieza
Servidor de desarrollo detenido, modo avión apagado, hora automática restaurada.

## Solo se puede verificar en teléfono real o prueba interna de Play
Ver la lista en `docs/PLAY-RELEASE.md`, sección 7.
