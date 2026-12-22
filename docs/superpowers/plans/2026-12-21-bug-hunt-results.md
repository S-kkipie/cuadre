# Caza de bugs en emulador — resultados (Plan 1, Tarea 7)

Emulador `emulator-5554`, Android 15 (API 35), app debug `pe.aido.cuadre` instalada desde HEAD de `taxistas-plan1`.
Pagos reales con `yape.sh` (notificación del paquete falso de Yape, pasa por el sistema), salvo el escenario 2.
Capturas en `.superpowers/tools/shots/` (no versionadas).

## Resumen

| # | Escenario | Resultado |
|---|-----------|-----------|
| 1 | Ráfaga de 5 Yapes | **Falló → arreglado** (pagos distintos con el mismo código se perdían) |
| 2 | Plin BBVA | OK |
| 3 | Reinicio del listener | **Falló → arreglado** (el pago llegado sin listener no se recuperaba) |
| 4 | Medianoche | **Falló → arreglado** (Hoy no cambiaba de día con la app abierta) |
| 5 | Rotación y modo oscuro | **Falló → arreglado** (horizontal: nota y "Listo" fuera de pantalla) |
| 6 | Permiso de notificaciones revocado | OK |
| 7 | Proceso muerto | OK (con el arreglo del escenario 3) |

## 1. Ráfaga: 5 Yapes distintos en 2 s

- **Esperado:** 5 pagos, 5 anuncios, sin crash.
- **Real (antes):** con 5 nombres y montos distintos: 5 pagos y 5 voces. Pero con el mismo monto (S/ 3.50) y el mismo código (888) para 5 pagadores distintos se guardó **1 solo pago**. Se perdieron 4 pagos reales. El dedupe por código solo miraba billetera + monto + código. El código de Yape tiene 3 dígitos, así que dos pasajeros que pagan la misma tarifa pueden tener el mismo código.
- **Arreglo:** `243a70b Fix: same 3-digit code from a different payer is a new payment`. Con el mismo código, si los dos nombres se conocen y son distintos, son pagos distintos. Si falta un nombre o el nombre coincide (sin importar mayúsculas), sigue siendo duplicado. Tests: `VerificationEngineTest.sameCodeSameAmountDifferentPayerIsNew` (estaba en RED antes del arreglo), `sameCodeSamePayerNameCaseIsDuplicate` y `sameCodeOneNameMissingIsDuplicate`.
- **Real (después):** 5 Yapes de S/ 4 con código 909 y 5 nombres → 5 pagos, 5 voces y 5 notificaciones "Pago recibido: S/ 4.00", sin crash. Con Modo manejo, la ráfaga de 3 muestra la pantalla verde con "2 pagos más" y "Listo" la va vaciando. La última se cierra sola a los 10 s.
- **Hallazgo aparte (sin arreglo posible en la app, ver Preguntas):** Android 15 tapa las notificaciones que su asistente considera "sensibles" (parecen OTP). Cuadre las recibe como `title=FakeYape text=Sensitive notification content hidden`, no puede leer el pago y **no lo anota**. En el emulador pasó con nombres que tienen dígitos ("Persona2 Quispe") y con códigos de 4 dígitos. Con códigos de 3 dígitos y nombres normales no pasó.

## 2. Plin BBVA "ADRIAN ISSAC MAMANI te plineó S/1 ."

- **Esperado:** 1 pago.
- **Real:** 1 pago, S/ 1.00, "Adrian Issac Mamani · Plin · 23:10", más la notificación "Pago recibido: S/ 1.00". OK.
- Nota: se usó `DebugPaymentReceiver --es pkg com.bbva.nxt_peru`, que no pasa por el sistema de notificaciones. El parser y el guardado quedan probados. La entrega real del sistema para el paquete de BBVA no se probó.

## 3. Reinicio del listener (`disallow_listener` / `allow_listener`)

- **Esperado:** aviso "dejó de escuchar" y luego vuelve a capturar.
- **Real (antes):** al hacer `disallow` sale la notificación "Cuadre dejó de escuchar pagos" y Hoy dice "No está escuchando". OK. Después de `allow`, el aviso se borra y los pagos nuevos se capturan. Pero el pago que llegó mientras no había listener (Dora Paz S/ 7, que seguía en la barra de notificaciones) **nunca se anotó**.
- **Arreglo:** `e6af86d Fix: pick up payments still in the shade when the listener reconnects`. En `onListenerConnected` se leen las `activeNotifications`. Como conservan su `postTime`, las que ya estaban guardadas se descartan como duplicadas. Es cableado del servicio de Android: no tiene test JVM. Lo que evita el doble conteo es el dedupe, que ya tiene tests.
- **Real (después):** al reconectar entró Dora Paz S/ 7. También entraron otros pagos que seguían en la barra y no se habían anotado: Hugo Vega S/ 3.50 (perdido por el bug 1) y dos de pruebas anteriores. Se revisaron ~30 notificaciones activas y en la base no quedó ningún pago repetido (`GROUP BY nombre, monto, código HAVING count > 1` → vacío).
- **Menor, sin arreglar:** si el acceso se quita y se devuelve con la app en primer plano, la línea "No está escuchando" no se actualiza hasta volver a la app (onResume). En la vida real ese acceso se cambia en Ajustes del sistema, así que siempre hay onResume.

## 4. Medianoche

- **Esperado:** pago a las 23:59:50, otro a las 00:00:10 → Hoy muestra solo el segundo, y el historial muestra cada uno en su día.
- **Real (antes):** con la app en pantalla (como en Modo manejo), después de las 00:00 Hoy seguía en "lun 21 dic". El pago de las 00:00:12 **no aparecía en Hoy** (sí estaba guardado). El día solo se recalculaba en `onResume`.
- **Arreglo:** `27cd08d Fix: Hoy rolls over to the new day at midnight while the app is on screen`. `BusinessDay` (nuevo, con test `BusinessDayTest`, en RED antes) y un bucle en `MainActivity` mientras está STARTED. Vuelve a revisar al llegar la medianoche o, como máximo, cada minuto, por si cambia la hora del sistema.
- **Real (después):** a las 00:00:11 Hoy cambió solo a "mar 22 dic" y mostró solo los pagos del 22 (S/ 34.00). El historial muestra "Martes 22 de diciembre · 2 pagos · 34.00" y "Lunes 21 de diciembre · 34 pagos · 2,870.70". OK.
- La hora se cambió con `su 0 date` y luego se restauró con `auto_time 1`.

## 5. Rotación y modo oscuro (Hoy, ExcludeDialog, ConfirmationScreen)

- **Esperado:** sin cortes ni texto ilegible.
- **Modo oscuro:** la app usa un solo tema claro (`Theme.Material.Light` y una sola paleta). Con `cmd uimode night yes` se sigue viendo clara y legible. No hay nada cortado (ver Preguntas).
- **Hoy en horizontal:** OK, la lista se desplaza.
- **ExcludeDialog en horizontal (antes):** "Nota (opcional)" salía cortado y el campo de nota no se podía alcanzar, porque el cuerpo no se desplazaba. **Arreglo:** `4881b6c` (`verticalScroll` en el cuerpo del diálogo). Ahora se desplaza y el campo se ve entero.
- **ConfirmationScreen en horizontal (antes):** "hace X s", "N pagos más" y el botón **"Listo" quedaban fuera de pantalla**. Con pagos en cola la pantalla no se cierra sola, así que el chofer se quedaba atrapado. **Arreglo:** `abad54c` (desplazable, con altura mínima igual a la pantalla). En vertical se ve igual que antes. En horizontal se llega a "Listo", y la cola sobrevive a la rotación.

## 6. Permiso de notificaciones revocado

- **Esperado:** el pago se anota y Hoy muestra el aviso de permiso.
- **Real:** con `pm revoke ... POST_NOTIFICATIONS` el pago de Hilda Mar S/ 12.30 se guardó y apareció como último cobro. Hoy muestra "Faltan 2 ajustes para recibir todos los pagos · Arreglar", y en Ajustes sale "Avisos en pantalla · Permitir". OK. (El otro ajuste pendiente es la batería, propio del emulador.)

## 7. Proceso muerto y pago entrante

- **Esperado:** el pago se anota al reconectar el listener.
- **Real:** `am kill pe.aido.cuadre` no mata nada, porque el listener enlazado mantiene vivo el proceso. Se usó `kill -9` como root (simula que el sistema lo mata por memoria) y luego un pago (Gabo Luna S/ 9.70) a los 0.3 s. El sistema reinició el servicio en ~1 s, el pago se anotó una vez y se notificó "Pago recibido: S/ 9.70". No se repitió ninguno de los ~30 pagos que siguen en la barra. OK. Para lo que llegue en ese hueco, depende del arreglo del escenario 3.

## Otros cambios de la tarea

- `ff261c4`: la animación del último cobro en Hoy usa el id del pago, no el monto. Dos tarifas iguales seguidas también animan.
- Imports sin usar en `TodayScreen.kt`: se revisó cada import contra el archivo y en HEAD todos se usan. No hubo nada que quitar.

## Preguntas

1. **Notificaciones tapadas por Android 15 ("Sensitive notification content hidden").** Si el asistente de notificaciones del teléfono toma un Yape por un OTP, Cuadre recibe el texto tapado y el pago se pierde sin aviso. La app no puede pedir el permiso que lo evita (`RECEIVE_SENSITIVE_NOTIFICATIONS` es solo para el sistema). ¿Mostramos un aviso ("Llegó un Yape que Android no nos deja leer, revísalo en Yape") cuando llegue una notificación tapada de un paquete de billetera? Hay que confirmar en un teléfono real con Yape real cuántas veces pasa.
2. **Cola en la pantalla verde:** con varios pagos seguidos en Modo manejo, solo el último se cierra solo. Los anteriores esperan "Listo". ¿Deberían pasar solos al siguiente mientras se maneja?
3. **Modo oscuro:** la app no tiene tema oscuro. Es legible, pero de noche la pantalla clara deslumbra al manejar. ¿Lo queremos para Modo manejo?
4. Los nombres se muestran con mayúscula en cada palabra ("Iris Montes De Oca"). Es menor; ¿se deja así?
