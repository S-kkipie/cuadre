# Cuadre: layout y UX de las 3 pantallas, meta diaria, filtros y guía "Arreglar"

Fecha: 2026-12-31. Mockups aprobados: `.superpowers/brainstorm/46667-1798768278/content/screens-v2.html`.

## Intención

Cuadre debe servir a **cualquier persona que cobra con Yape o Plin** (bodega, taxista, delivery,
profesional independiente), no solo a taxistas. Se mejora el **orden y el uso** de Hoy, Historial y
Ajustes; los colores y la letra (crema, terracota, Geist) **no cambian**. Se agregan dos funciones
pedidas por el dueño: **meta diaria** y **filtros del historial**. Los botones "Arreglar" de "Para no
perder pagos" hoy solo abren Configuración y la persona no sabe qué tocar: pasan a mostrar una **guía
animada** antes y a **comprobar solos** al volver.

## Objetivos

1. Hoy: último cobro grande arriba (tarjeta oscura), meta del día con barra, la opción de pantalla
   grande explicada, lista de cobros con etiqueta Yape/Plin discreta. El aviso de ajustes
   pendientes queda como una línea.
2. Meta diaria: la persona elige un monto en Ajustes (opcional; sin meta no se muestra nada).
   Hoy muestra "S/ X de Y" + barra + "Te faltan S/ Z" o "¡Meta cumplida!".
3. Historial: filtros de rango (Hoy, Esta semana, Este mes, Elegir fechas) y de app (Todos, Yape,
   Plin). Total del rango dividido por app; cada día dice si se cumplió la meta (si hay meta).
   Se mantienen Nuevo RUS y "Exportar a Excel" del mes.
4. Ajustes: primero una tarjeta de **cuenta y plan** (correo + "Cuadre Pro hasta …" / "Gratis: 10
   avisos al día" / "Entrar a tu cuenta"); al tocarla abre el detalle (plan, cerrar sesión, borrar).
   Luego "Para no perder pagos" con contador "N de M listos" y solo el "Arreglar" que falta. Luego
   meta diaria, voz, privacidad.
5. Guía "Arreglar": hoja inferior con pasos numerados (es una secuencia real) y una animación de
   un dedo que toca el ítem correcto en un ajuste dibujado; textos por marca (Samsung, Xiaomi,
   genérico). Botón "Abrir ajustes de X". Al volver a Cuadre se revisa el estado y la hoja dice
   "Listo" o qué faltó.

## No objetivos / anti-objetivos

- No cambiar paleta ni tipografía.
- Nada de copy orientado a taxistas ("manejando", "pasajero"); "Modo manejo" se renombra.
- No añadir tarjetas idénticas por todas partes ni animaciones de entrada en cada sección: una sola
  animación con propósito (la guía) y las que ya existen.
- La meta no es un requisito ni bloquea nada.

## Decisiones

- **"Modo manejo" → "Pantalla de cobro"**, secundario "La pantalla no se apaga y cada cobro sale
  en grande". Misma función (tillMode).
- Meta diaria guardada en `Prefs` (Long en céntimos, 0 = sin meta). Editor: diálogo con campo numérico
  y atajos (S/ 100, 200, 300); "Quitar meta".
- Filtros: estado local de la pantalla (no se persiste). "Elegir fechas" usa el DateRangePicker de
  Material 3. El día de negocio sigue usando `BusinessDay`/zona del sistema como hoy.
- Rango "Esta semana" = lunes a hoy; "Este mes" = día 1 a hoy.
- Guía: instrucciones por fabricante según `Build.MANUFACTURER` (samsung, xiaomi/redmi/poco, otro).
  Pasos de batería: Samsung "Batería → Sin restricciones"; Xiaomi "Ahorro de batería → Sin
  restricciones"; genérico "Batería → Sin restricciones / No optimizar". Acceso a notificaciones:
  "Busca Cuadre → actívalo → Permitir". Avisos: el diálogo del sistema (sin guía extra).
- Comprobación al volver: `refreshSetup()` ya corre en onResume; la hoja observa `SetupState` y
  cambia a "Listo" cuando el punto que guió queda ok.
- Animación: Compose `rememberInfiniteTransition`; respeta "quitar animaciones" del sistema
  (ANIMATOR_DURATION_SCALE = 0 → dedo fijo).

## Qué queda al constructor

Espaciados exactos, componentes Compose concretos, nombres internos, y tests de la lógica pura
(meta, filtros por rango/app, resumen por app, texto de guía por marca).
