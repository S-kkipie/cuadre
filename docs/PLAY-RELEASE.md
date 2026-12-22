# Cuadre 1.2.0 — Lista para Play

Pasos para publicar la versión 1.2.0 (versionCode 4). Hazlos en orden. No pongas llaves ni contraseñas en el repositorio.

## 1. Compilar el paquete

1. `export JAVA_HOME=~/.jdk17 PATH=~/.jdk17/bin:$PATH`
2. `bash ./gradlew testDebugUnitTest bundleRelease`
3. El `.aab` queda en `app/build/outputs/bundle/release/app-release.aab`.
4. Sin la llave de subida (`CUADRE_UPLOAD_STORE_FILE` y claves en `~/.gradle/gradle.properties`) el paquete sale **sin firmar**. Play no lo acepta así: compílalo en la máquina que tiene la llave de subida.

## 2. Backend en producción

1. Aplica primero las migraciones `0007_military_serpent_society`, `0008_overconfident_miek` y `0009_culqi_events` con `pnpm db:migrate`, apuntando `DATABASE_URL` a la base de producción. Solo tú lo haces.
2. Después despliega el backend con los cambios del plan 2 (el código nuevo necesita esas tablas).
3. Variables de entorno nuevas:
   - `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`: JSON de la cuenta de servicio.
   - `PLAY_PACKAGE_NAME`: `pe.aido.cuadre`.
   - `CULQI_PUBLIC_KEY`, `CULQI_SECRET_KEY`, `CULQI_PLAN_MENSUAL_ID`, `CULQI_PLAN_ANUAL_ID`.
   - `ANDROID_CERT_SHA256`: huella SHA-256 de la firma de la app en Play **y** la de la llave de subida, separadas por coma.
   - `PLAY_LISTING_LIVE`: déjala sin definir (o `false`) hasta que la ficha de Play sea pública. Mientras tanto `/descargar` sigue entregando el APK a los usuarios actuales. Ponla en `true` cuando la ficha esté pública.
4. Sin estas variables, la facturación responde 503 `billing_unconfigured` y la app no vende planes.

## 3. Google Play Console

1. Cuenta de servicio de Google Cloud, invitada en Play Console → Usuarios y permisos, con "Ver información financiera" y "Administrar pedidos y suscripciones". Descarga su JSON y ponlo en `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`.
2. Suscripción con id de producto `cuadre_pro` y dos planes base:
   - `mensual`: S/ 7 cada mes.
   - `anual`: S/ 60 cada año.
   - Sin periodo de prueba de Play (la prueba de 7 días la da el servidor).
3. Play Console → Integridad de la app: copia la huella SHA-256 de la clave de firma de la app y la de la clave de subida a `ANDROID_CERT_SHA256`.
4. Pon esas mismas huellas en Firebase / Google Cloud (cliente OAuth de Android) para que "Continuar con Google" funcione con la app instalada desde Play.

## 4. Culqi

1. Ya existen los planes de PRUEBA: mensual `pln_test_uHllwpVQzUnMmvhj` (S/ 7) y anual `pln_test_nwMnS1bTk9bHOLHB` (S/ 60). Sirven para probar en desarrollo.
2. Producción: cuando Culqi valide el comercio, crea los mismos dos planes en el panel LIVE (mensual S/ 7, anual S/ 60). Pon las llaves LIVE y los ids de esos planes en `CULQI_PUBLIC_KEY`, `CULQI_SECRET_KEY`, `CULQI_PLAN_MENSUAL_ID`, `CULQI_PLAN_ANUAL_ID`.
3. Registra el webhook `https://cuadre.aido.lat/api/v1/billing/culqi/webhook` en el panel de Culqi → Desarrollo. Hazlo solo cuando el backend con estos cambios ya esté desplegado.
4. Culqi Checkout v4 está anunciado como "pronto se retira". Planifica la migración a Checkout Custom.

## 5. Ficha de la app y revisión

1. Cuenta demo para los revisores de Play: crea una cuenta y dale Pro con `pnpm grant --email <correo del revisor> --days 365 --source founder`. Pon el correo y la contraseña en "Acceso a la app" de Play Console.
2. Pro de por vida para el fundador: `pnpm grant --email <correo del fundador> --days 36500 --source founder`.
3. Seguridad de los datos (Data safety):
   - Correo y nombre: cuenta, opcional.
   - Compras: historial de compras de la suscripción.
   - Los pagos de Yape/Plin no salen del celular.
4. URL para eliminar la cuenta y sus datos: `https://cuadre.aido.lat/cuenta/eliminar`. Al eliminar la cuenta, la suscripción con tarjeta de Culqi se cancela sola (si Culqi falla, la cuenta no se borra y se pide intentar otra vez). La suscripción de Google Play la cancela el usuario en Play Store.
5. Acceso a notificaciones: explica en la declaración que la app solo lee los avisos de Yape/Plin para anunciar el cobro.

## 6. Publicar por etapas

1. Prueba interna: sube el `.aab`, agrega tu correo y el de otros testers con licencia de prueba. Instala desde el enlace de Play.
2. Prueba cerrada: al menos 12 testers durante 14 días seguidos (requisito de cuentas nuevas).
3. Producción: solicita el acceso, publica y, cuando la ficha sea pública, pon `PLAY_LISTING_LIVE=true`.

## 7. Solo se puede verificar en teléfono real o en prueba interna

- Gestor de contraseñas (ofrece guardar y rellenar) y entrada con Google (necesita una cuenta de Google en el teléfono).
- Compra real en Play, reconocimiento (acknowledge) y renovación.
- Suscripción con tarjeta de Culqi con una tarjeta de prueba real, y que el webhook llegue.
- Android 15: ocultar el contenido de notificaciones sensibles con un Yape real.

Ya verificado en emulador: ver `docs/superpowers/plans/2026-12-22-pro-check-results.md`.
