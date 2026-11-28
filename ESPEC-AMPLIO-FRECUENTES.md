# Especificación v1.10 — Detección amplia + pestaña Frecuentes

Proyecto: `finanzas/android` (Kotlin + Compose). Responder en español. Leer `C:/Users/<usuario>\Videos\proyectos perosnales\CLAUDE.md`.

## Ya hecho por el arquitecto (usar; no cambiar la lógica salvo bug real, y avisar)
- `capture/BroadParser.kt`: `BroadParser.Level {NORMAL, AMPLIO, TODO}`, `parse(text, sourceLabel, bankHint, level): Parsed?`, `amount()`, `SKIP_APPS`. Pruebas `BroadParserTest` (8, pasan).
- `capture/Habits.kt`: `Habits.suggest(history, now): List<Habit>` (ordenado por probabilidad ahora; `pendingToday`, `weekdays`, `minuteOfDay`...), `weekdaysLabel()`. Pruebas `HabitsTest` (4, pasan).

## A. Detección amplia ("todo lo que hable de plata va a Por revisar")
El usuario quiere que NADA se escape: prefiere revisar y omitir. Lo amplio NUNCA se registra solo.

1. **Ajuste** en `AlertSettings` (Customization.kt, JSON en Prefs, con default compatible): `detectLevel: String = "AMPLIO"` (NORMAL | AMPLIO | TODO). UI en Personalizar alertas: "Qué detectar" con 3 opciones y textos:
   - Solo bancos — "Como antes: solo avisos de tus bancos."
   - Amplio (recomendado) — "También Uber, DiDi, Rappi, tiendas, recargas y facturas. Filtra la publicidad."
   - Todo — "Cualquier aviso con un valor, incluso publicidad. Tú omites lo que sobre."
2. **Repository.capture**: si el lector estricto (`Parser.parse`, reglas del usuario) no reconoce el mensaje y `detectLevel != NORMAL`, probar `BroadParser.parse(text, sourceLabel, bankHint, level)`. Si da resultado:
   - Crear el movimiento SIEMPRE en `PENDING` (ignorar modos de auto-registro), categoría por `categorizer.suggest`/predictor como siempre.
   - Bitácora: resultado `"POSSIBLE"` (etiqueta en Diagnóstico: "Posible movimiento").
   - **Duplicados amplios**: además de las reglas actuales, es duplicado si ya existe CUALQUIER movimiento (cualquier banco) con el mismo monto en ±30 min (p. ej. el cobro de Uber llega por notificación de Nequi y por correo de Uber).
   - Aviso: canal discreto (`movimientos_discretos`) con título "¿Esto fue un gasto?"; respeta `wantsAlert`. Botones Registrar/Elegir/Omitir como los demás.
3. **Notificaciones** (`NotificationCaptureService`): hoy solo deja pasar bancos. Con nivel != NORMAL dejar pasar también cualquier app que no esté en `BroadParser.SKIP_APPS` ni sea la propia app ni de sistema (`ApplicationInfo.FLAG_SYSTEM` sin ser banco). `sourceLabel` = nombre visible de la app (`packageManager.getApplicationLabel`). `origin = "APP:<pkg>"`. No guardar en bitácora los IGNORED de apps no bancarias (privacidad y ruido): solo los POSSIBLE/OK/DUPLICATE.
4. **SMS** (`SmsReceiver` y `SmsImporter`): con nivel != NORMAL procesar también remitentes que no son bancos (códigos cortos y números). `sourceLabel` = nombre conocido si se puede deducir del texto (Movistar, Claro, Tigo, Uber, DiDi, Rappi...) o el remitente. No registrar en bitácora los IGNORED de remitentes no bancarios.
5. **Correo** (`mail/MailReader` + `MailWorker`): con nivel != NORMAL, además de la búsqueda por remitentes de bancos, buscar correos con términos de recibo: `OrTerm` de `SubjectTerm`/`BodyTerm` con: "pago", "pagaste", "compra", "recibo", "factura", "pedido", "viaje", "total", "transferencia", "cobro", "comprobante". Para remitentes que no son bancos: texto = asunto + " " + cuerpo (máx. 3000 car.), `sourceLabel` = nombre del remitente (personal del From, p. ej. "Uber", "DiDi") o dominio. En AMPLIO saltar remitentes de publicidad obvia (dirección que contenga `market`, `news`, `promo`, `mercadeo`, `marketing`, `offers`). Mantener los Message-ID procesados.
6. **Omitir siempre este tipo**: al omitir un movimiento POSIBLE (desde Revisar, el editor o la notificación), ofrecer "Omitir siempre este tipo" que crea una `CustomRule` IGNORAR con `remitente` = paquete/remitente/correo de origen y `contiene` = 2-4 palabras distintivas del texto (sin números), nombre "Ignorar: <sourceLabel>". Mostrar snackbar "Ya no te mostraré avisos así de <sourceLabel>. Puedes cambiarlo en Reglas de lectura."
7. **Revisar el año** (Ajustes → Detección): botón "Buscar posibles movimientos desde el 1 de enero" que corre `SmsImporter` (desde 2026-01-01, nivel actual) y la búsqueda de correo amplia "Todo desde 1 de enero", sin avisos. Antes, diálogo: "Esto puede traer muchos movimientos viejos a Por revisar. Lo que registres de antes de tu inicio cambia el 'Inicio del mes' y los saldos. Puedes omitirlos en bloque." En Revisar, si hay más de 20 pendientes anteriores al mes actual, mostrar botón "Omitir todos los de antes de <mes actual>".
8. **Por revisar**: los posibles se marcan visualmente ("🔎 Posible · Uber") para distinguirlos de los de bancos.

## B. Pestaña "Frecuentes" (⚡)
1. Nueva pestaña `Tabs.HABITS` ("Frecuentes", ícono rayo/flash), activa por defecto **después de Inicio** (para usuarios existentes: migración única como se hizo con BALANCES; respetar si luego la quitan).
2. ViewModel: `habits: StateFlow<List<Habit>>` = `Habits.suggest(últimos 60 días de movimientos, now)`, recalculado al abrir la pestaña y cada minuto mientras está visible.
3. Pantalla: título "Tus gastos frecuentes", subtítulo "Lo que sueles pagar a esta hora y este día". Lista de tarjetas: ícono y nombre del concepto (o comercio), categoría › concepto, monto grande, banco, "~1:30 p. m. · L-V". Botón grande **Registrar** (crea el movimiento CONFIRMED con monto, banco, categoría, concepto, comercio, nota del hábito y hora actual; snackbar "Registrado: Almuerzo $15.000 · Deshacer"). Botón "Editar" abre el editor normal prellenado. Si `!pendingToday`: tarjeta atenuada con "✓ Ya registrado hoy" (se puede registrar otra vez).
   - Arriba, la primera tarjeta destacada "Ahora probablemente:" si su score es alto y está pendiente.
   - Vacío: "Cuando registres el mismo gasto 3 veces o más (almuerzo, transporte...), aparecerá aquí para registrarlo con un toque."
4. Opcional si es sencillo: en el aviso de Inicio, banner "⚡ ¿Ya pagaste el almuerzo? Toca para registrarlo" cuando el hábito más probable está a ±45 min de su hora y pendiente.

## C. Versión, pruebas, instalación
- `versionCode 21`, `versionName "1.10.0"` (a mano).
- Pruebas: `powershell -ExecutionPolicy Bypass -File herramientas/proyectos.ps1 -Proyecto MisFinanzas -Accion pruebas` (desde `C:/Users/<usuario>\Videos\proyectos perosnales`). Deben pasar todas (Parser, EmailParser, Balances, Thousands, BroadParser, Habits).
- **Memoria del PC escasa**: antes de cada compilación `gradlew --stop`; nunca dos builds a la vez; al terminar `gradlew --stop`.
- Instalar la personal con `-Accion compilar-instalar` (encima; nunca desinstalar). Luego la pública: `gradlew.bat :app:assembleRelease "-Pfinanzas.serverUrl="` y copiar a `finanzas/MisFinanzas-publica.apk`.
- Verificar en el POCO (adb `<SERIAL_ADB>`): Ajustes muestra "Qué detectar" en Amplio; pestaña Frecuentes aparece y lista hábitos reales del usuario (almuerzo, moto, papa); NO pulses Registrar en hábitos reales ni "Revisar el año" (datos reales del usuario). Puedes probar la detección amplia con `adb shell cmd notification post -S bigtext -t "Uber" prueba "Gracias por viajar con Uber. Total \$12.300"` y luego OMITIR ese movimiento de prueba y borrarlo.

## Prohibido
Mostrar/subir `.env*`, `keystore.properties`, `*.jks`; tocar servidor; deploy; desconectar el correo; leer chats (WhatsApp/Telegram/etc. quedan en SKIP_APPS).
