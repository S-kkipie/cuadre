# Cuadre para taxistas + Cuadre Pro — diseño

Fecha: 2026-12-21. Estado: borrador para aprobar.

## Intención y por qué

Cuadre deja de apuntar a bodegas/tiendas. Primer público: **taxistas** (empezó con el papá del dueño y sus colegas, que lo piden). Lo que valoran, en sus palabras: *"nadie lo quiere por el historial, solo por lo que dice los detalles del yapeo: monto, nombres"*. El producto es **el anuncio**: apenas llega un Yape/Plin real, la app dice y muestra monto + nombre (+ código), sin que el chofer suelte el timón.

Es un prototipo: se busca validar que pagan, no construir la plataforma final.

## Objetivos

1. Arreglar los bugs encontrados y cazar los demás posibles antes de subir a Play.
2. Esconder todo lo de tiendas/organizaciones (dueño, trabajador, vincular celulares). Se oculta, no se borra.
3. Reorientar UX a "anunciar el último cobro" para taxistas.
4. "No es un cobro": quitar un pago del total con motivo, sin borrarlo.
5. Cobrar suscripción Cuadre Pro por dos vías que terminan en la misma cuenta: Play Billing dentro de la app, y Yape en la web `cuadre.aido.lat` (con login; activación manual).

## No-objetivos

- Tiendas, multi-celular, panel del dueño (quedan apagados).
- Culqi u otra pasarela automática (Yape manual basta para validar).
- Reportes/historial como producto de pago (no es lo que valoran).
- iOS.

## Anti-objetivos (fracaso aunque "funcione")

- Que un pago falso o repetido suene como real (rompe la confianza, que es todo el producto).
- Que un pago real deje de **anotarse** por no pagar Pro. El límite gratis solo afecta el *anuncio*, nunca la captura.
- Que Play rechace la app por cobrar fuera de Play Billing dentro de la versión de Play.
- Obligar a crear cuenta para usar lo gratis.

## Restricciones

- **La app se distribuye solo por Google Play** (única fuente de instalación). Se elimina el APK web y su aviso de actualización.
- Política de pagos de Play: dentro de la app, ninguna mención, botón o link a pagar con Yape/web. La app solo vende con Play Billing, pero reconoce Pro comprado en la web (permitido). El pago por web se promociona fuera de la app (WhatsApp, redes).
- targetSdk 36 obligatorio para publicar (desde 31-ago-2026).
- Sin teléfono físico: pruebas en emulador + app "Yape falsa" (paquete `com.bcp.innovacxion.yapeapp`) que publica notificaciones reales.
- Backend existente: `S-kkipie/cuadre-backend` (Next 16 + Elysia `/api/v1` + Better Auth + Drizzle/Postgres), en `cuadre.aido.lat`.

## Modelo de negocio (decidido)

| | Gratis (sin cuenta) | Pro (requiere cuenta) |
|---|---|---|
| Captura y anota todos los pagos | ✅ | ✅ |
| Anuncio (voz, pantalla grande o aviso con sonido) | primeros **10 pagos del día** | ilimitado |
| Total del día, historial, "No es un cobro" | ✅ | ✅ |
| Precio | — | **S/ 7/mes** o **S/ 60/año** |

- **Prueba**: 7 días de Pro gratis, atada a la cuenta (una vez por cuenta). Para activarla hay que crear cuenta.
  - *Decisión mía, corregible*: la prueba se ofrece al llegar al 11.º pago del día o desde Ajustes, no se fuerza al instalar, para no exigir cuenta al empezar.
- Del 11.º pago en adelante sin Pro: se anota en silencio y aparece un aviso discreto "Anuncia todos tus cobros con Pro".
- Cuenta para el límite todo pago anunciado por voz, pantalla grande o aviso con sonido; del 11.º en adelante solo se anota (notificación silenciosa).
- "Del día" = día calendario local del teléfono. Pagos marcados "No es un cobro" igual cuentan para el límite (ya se anunciaron).
- **Fundadores**: el papá recibe Pro gratis, marcado a mano en el backend.

## Enfoque elegido (A): cuenta para Pro, el backend decide

Alternativas consideradas:
- **A (elegida)** — Pro exige cuenta; el backend guarda `pro_until` por cuenta para ambos canales. Reusa login y backend existentes; único camino donde el Yape manual funciona bien y la prueba no se renueva reinstalando.
- **B** — Sin cuenta, Pro local + códigos de activación por WhatsApp. Descartada: trial reiniciable, códigos compartibles, se pierde al cambiar de celular.
- **C** — Mixta con dos flujos. Descartada por mantenimiento; A ya cubre "gratis sin cuenta".

### Distribución y pago (decidido)

- Una sola app, un solo `applicationId` (`pe.aido.cuadre`), solo en Google Play. Sin flavors.
- Compra en la app: **Google Play Billing** (suscripción con planes mensual/anual).
- Compra en la web: página `cuadre.aido.lat/pro` con login (misma cuenta Better Auth) y **Culqi**: tarjeta con suscripción automática (S/ 7 al mes o S/ 60 al año) o Yape como pago único de S/ 7 por 30 días. El comando `grant` queda como respaldo manual.
- Los usuarios con el APK web actual (solo el papá) desinstalan e instalan desde Play; pierden el historial local (aceptado).

### Backend

- Tabla `entitlement` (por usuario): `pro_until`, `source` (`trial` | `play` | `yape` | `founder`), `trial_used`, referencias del pago.
- `GET /me/entitlement` → `{ pro: bool, until, source, trialAvailable }`.
- `POST /me/trial` → activa 7 días si no se usó.
- `POST /billing/play/verify` → recibe `purchaseToken`, lo valida con Google Play Developer API (cuenta de servicio), fija `pro_until` según la expiración.
- Notificaciones RTDN de Play (Pub/Sub → endpoint) para renovaciones/cancelaciones. *Si complica el prototipo*, aceptable re-verificar el token al abrir la app y diariamente.
- Sumar tiempo: toda activación (prueba, Play, Yape, fundador) suma días a `pro_until` si sigue vigente; si no, cuenta desde ahora. `source` guarda el último origen.
- Activación Yape: comando/CLI o ruta admin protegida `grant --email X --days 30|365 --source yape|founder`.

### App

- `Entitlement` local cacheado (con `until`) para funcionar sin señal; se refresca al abrir y tras comprar. Si expira y no hay señal, se respeta el último `until` conocido.
- `PaymentAlerts.announce()`: si no es Pro y ya se anunciaron 10 hoy → solo anotar (y mostrar aviso discreto en Hoy). Contador diario persistido.
- La cuenta **no** activa subida de cobros: los pagos (y "No es un cobro") se quedan en el celular. La sincronización de tiendas queda apagada.
- Login: Google (Credential Manager) y correo+contraseña con soporte completo de gestor de contraseñas: autofill hints (`username`/`email`, `password`, `newPassword` al registrarse), guardado vía Credential Manager (`CreatePasswordRequest`) tras login/registro, y recuperación vía Credential Manager al abrir el login. Digital Asset Links (`/.well-known/assetlinks.json` en `cuadre.aido.lat`) para que el gestor relacione app y web.

## Reorientación UX (taxistas)

- Primera pantalla: sin elección de roles. Un solo camino "Empezar" (sin cuenta); cuenta solo al pedir Pro o desde Ajustes.
- Usuarios existentes en modo OWNER/WORKER o con tienda vinculada: se tratan como LOCAL; la vinculación queda inactiva (no se borra) y sin UI; dejan de llegar pagos de otros celulares.
- Pantalla principal = **último cobro grande** (monto, nombre, hora/código) + "Hoy: S/ X · N cobros" debajo; lista del día más abajo.
- "Modo caja" → **"Modo manejo"**: pantalla encendida, sobre bloqueo, aviso en grande. Textos sin "caja/tienda"; "Cerrar caja" y efectivo se ocultan.
- Fotos de onboarding de bodega se reemplazan por imágenes genéricas/de taxista (o se quitan hasta tener nuevas).

## "No es un cobro"

- En cualquier pago (Yape/Plin/efectivo): acción "No es un cobro" → motivo rápido (*Me devolvieron plata*, *Familia o amigo*, *Préstamo*, *Otro*) + nota opcional. Elegir motivo es obligatorio; la nota no.
- El pago queda en el historial tachado con su motivo, con "Deshacer". No suma en total del día, resúmenes ni export de ingresos.
- Migración Room: columnas `excluded_reason`, `excluded_note`, `excluded_at`.

## Bugs a arreglar (encontrados en emulador)

1. **Pantalla verde ignora el Modo caja/manejo** (`PaymentAlerts.announce` no mira el interruptor). Arreglo: pantalla completa solo con Modo manejo activo; si no, notificación/aviso pequeño dentro de la app. La pantalla grande se cierra sola a los ~10 s si no hay más en cola.
2. **Parser acepta frases genéricas** ("recibiste", "recibió", "abono", "pago recibido"): un "¡Recibiste S/ 3 de cashback!" se anunció como cobro. Arreglo: exigir frases de cobro de persona a persona; lo dudoso no se anuncia.
3. **Mismo pago contado dos veces** si la notificación se vuelve a publicar después de 60 s. Arreglo: misma billetera + monto + código de seguridad = mismo pago sin importar la hora (mismo día); además dedupe por `sbn.key` + `notification.when`. **Sin código** (p. ej. Plin): se mantiene la regla actual (billetera + monto + nombre dentro de 60 s), para no fusionar dos carreras reales iguales.

Cada uno con un test que falle antes del arreglo. Después: pasada de caza de bugs (unit + emulador con "Yape falsa": ráfagas, notificaciones agrupadas, reinicio del listener, cambio de día a medianoche, sin red, permisos revocados, rotación, modo oscuro).

## Play Store

- Pendiente del dueño: perfil de pagos para vender suscripciones en PEN, cuenta de servicio de Google Cloud con acceso a la Play Developer API, y (opcional) tema Pub/Sub para RTDN. Mientras tanto se construye con verificación por consulta y se conecta después.

- targetSdk/compileSdk 36; actualizar dependencias necesarias.
- Producto de suscripción `cuadre_pro` con base plans `mensual` (S/ 7) y `anual` (S/ 60), y 0 días de prueba en Play (la prueba la da el backend, para que sea una por cuenta en ambos canales) — *decisión mía, corregible*.
- Cuenta demo para revisores; Data safety actualizada (cuenta opcional, compras).

## Orden de trabajo

1. Bugs 1–3 (+ targetSdk 36).
2. Esconder tiendas/organizaciones; un solo flujo de inicio.
3. "No es un cobro".
4. Rediseño de Hoy para taxistas + Modo manejo.
5. Backend de entitlement + límite de 10 anuncios + prueba.
6. Login con gestor de contraseñas.
7. Play Billing en la app; página `/pro` con pago Yape en la web (backend); quitar APK web y aviso de actualización.
8. Caza de bugs final en emulador.

## Queda al criterio del implementador

Nombres internos, estructura de clases, textos finales de UI (en español peruano, simples), diseño visual dentro del sistema existente (`DESIGN.md`/tema actual).
