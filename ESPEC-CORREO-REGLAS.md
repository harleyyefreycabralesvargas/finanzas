# Especificación v1.8 — Correo de bancos (Gmail IMAP) + Reglas de lectura + Legal

Proyecto: `finanzas/` (Android en `android/`, web en `web/`). Responder/escribir en español.

## Ya hecho por el arquitecto (NO cambiar la lógica salvo bug real; si algo debe cambiar, avisar en el reporte)
- `capture/EmailParser.kt`: `EmailParser.SENDERS`, `bankForSender`, `htmlToText`, `spanishDate`, `extract(Mail): Extracted?` (texto listo para `Parser.parse` + banco).
- `capture/CustomRules.kt`: modelo `CustomRule`/`RulesFile` (JSON con claves en español), `CustomRules.apply(rules, text, origin, sender, bankHint): Outcome` (NoMatch | Ignored | Matched(parsed)), `validate`, `decode/encode`, `EXAMPLES`, `BUILT_IN_HELP`, `originKind(origin)`.
- `Parsed` ahora tiene `categoryId`/`conceptId` opcionales (los fija una regla).
- Pruebas: `EmailParserTest.kt` (deben seguir pasando), `RealMailsReport.kt` (solo corre con env FIN_MAILS; no tocar).
- Textos legales en `legal/TERMINOS.md`, `legal/PRIVACIDAD.md`, `legal/LICENCIA.md`.

## 1. Dependencia de correo
- `com.sun.mail:android-mail:1.6.7` y `com.sun.mail:android-activation:1.6.7` vía `gradle/libs.versions.toml`.
- `packaging { resources { excludes += META-INF/* duplicados que choquen } }` si hace falta.
- Reglas R8 en `proguard-rules.pro`: `-keep class com.sun.mail.** { *; }`, `-keep class javax.mail.** { *; }`, `-keep class javax.activation.** { *; }`, `-keep class myjava.awt.datatransfer.** { *; }` y los `-dontwarn` necesarios (java.awt.**, java.beans.**, javax.security.**...). El release (minify + shrinkResources) DEBE compilar y conectarse de verdad.
- Permiso INTERNET ya existe (verificar).

## 2. Credenciales (seguridad)
- `mail/MailCredentials.kt`: guarda correo + contraseña de aplicación CIFRADOS con Android Keystore (AES/GCM, alias `finanzas_mail`, IV junto al cifrado), en un SharedPreferences propio `mail_secure` (NO en el DataStore de Prefs, NO en el respaldo JSON).
- Excluir `mail_secure.xml` del backup automático de Android (`dataExtractionRules` / `fullBackupContent`; crear o ajustar los XML).
- La contraseña: quitar espacios al guardar. Nunca escribirla en logs, toasts, bitácora ni excepciones mostradas. `clear()` borra todo y la llave.

## 3. Lector IMAP
- `mail/MailReader.kt`: `imaps` a `imap.gmail.com:993`, timeouts (conexión 15 s, lectura 30 s). Abrir la carpeta con atributo `\All` (en español es `[Gmail]/Todos`; buscarla por atributo con `IMAPFolder.getAttributes()`), si no existe `INBOX`. SIEMPRE `Folder.READ_ONLY`: nunca marcar leído, mover ni borrar.
- Búsqueda: `OrTerm` de `FromStringTerm` para `EmailParser.SENDERS.keys` + remitentes (los que tengan `@` o dominio) de reglas activas con origen `CORREO` o `TODOS`; AND `ReceivedDateTerm(GE, desde)` (sin término de fecha si es "Todo").
- Por mensaje: remitente (dirección en minúsculas), asunto, fecha recibido, cuerpo: preferir `text/html` → `EmailParser.htmlToText`, si no `text/plain`; recorrer multipart; máximo ~200 KB de texto.
- Procesar cada correo UNA vez: guardar los `Message-ID` ya procesados (SharedPreferences, conjunto con tope ~3000, los más viejos se descartan).
- `testLogin(email, pass)`: conecta y cierra; devuelve error claro en español: contraseña incorrecta/revocada (`AuthenticationFailedException`), sin internet, IMAP desactivado, etc.

## 4. Integración con Repository
- `TxSource.EMAIL = "EMAIL"`. En la sincronización con la nube (`sync/`), al ENVIAR mapear `EMAIL` → `"NOTIFICATION"` (el servidor solo acepta NOTIFICATION|SMS|MANUAL|WEB; no tocar el servidor). En `web/src/core/types.ts` agregar `"EMAIL"` al tipo de source y en `FORMATO-RESPALDO.md` documentarlo.
- `Repository.capture(...)`: ANTES de `Parser.parse`, aplicar `CustomRules.apply(rules, text, origin, sender, bankHint)` (sender = lo que va después de `SMS:`/`APP:`/`MAIL:` en origin):
  - `Ignored` → bitácora resultado `"RULE_IGNORED"` y `IGNORED`.
  - `Matched` → usar `parsed`; si trae `categoryId`/`conceptId` mandan sobre el categorizador y el predictor.
  - `NoMatch` → como hoy.
- `Repository.captureEmail(mail: EmailParser.Mail, notify: Boolean): CaptureResult`: origin `"MAIL:<from>"`. 1) reglas sobre `asunto + " " + cuerpo`; 2) si no, `EmailParser.extract(mail)` → `capture(text, origin, bank, TxSource.EMAIL, eventTime = mail.receivedAt, notify, useTextDate = true)`; 3) si nada: `IGNORED` (registrar en bitácora solo si el remitente es de un banco conocido o de una regla).
  - Así un movimiento que llegó por SMS y por correo queda UNA vez (ya lo cubre el detector de duplicados: mismo texto o banco+monto ±15 min; y une avisos sin valor ±3 min). Verificarlo con una prueba unitaria o instrumentada si es viable.
- SMS y notificaciones: si el remitente/paquete NO es un banco conocido pero hay una regla activa cuyo `remitente` coincide (y el origen aplica), también pasar el mensaje por `capture` (hoy se descartan antes).
- Etiquetas: en Diagnóstico y CSV mostrar el origen `MAIL:` / source `EMAIL` como "Correo".

## 5. Trabajo en segundo plano
- `sync/MailWorker.kt` (WorkManager): periódico cada 15 min con red, nombre único `mail-check`, solo si hay credenciales y el interruptor "Revisar automáticamente" está activo. Busca desde `última revisión − 2 días`. Avisa (notify=true) solo de correos recibidos en las últimas 24 h; lo más viejo entra sin aviso a "Por revisar".
- Trabajo único "Revisar ahora" y "Traer correos anteriores" (30 días / 90 días / Todo): notify=false. Resultado: "N movimientos nuevos · M ya estaban".
- Guardar estado: hora de la última revisión, resultado/error, cuántos encontrados. Si falla la autenticación, mostrarlo en Ajustes ("Contraseña incorrecta o revocada: vuelve a conectar").

## 6. UI Android (mismo estilo de SettingsScreen/CustomizeAlertsScreen)
### Ajustes → tarjeta "Correo de bancos (Gmail)" (debajo de "Detección automática")
- Texto: "Algunos bancos no siempre mandan SMS, pero sí correo. La app lee SOLO los correos de alertas de tus bancos, sin marcarlos como leídos, y todo queda en este teléfono."
- Sin conectar: campo Correo, campo "Contraseña de aplicación (16 letras)" con `PasswordVisualTransformation` y ojo para ver, botón de texto "¿Cómo la creo?" que abre `https://myaccount.google.com/apppasswords`, botón "Conectar" (prueba login → guarda → revisa últimos 3 días sin aviso → programa el periódico).
- Conectado: correo, "Última revisión: hace X · N encontrados" o el error, interruptor "Revisar automáticamente (cada 15 min)", botón "Revisar ahora", fila "Traer correos anteriores: 30 días · 90 días · Todo", botón "Desconectar" (borra credenciales, cancela trabajos).
### Subpantalla "Reglas de lectura" (NavRow en la tarjeta Personalizar, como ALERTS/UI: `sub = "RULES"`)
- Arriba, desplegable "Cómo busca la app los movimientos" con `CustomRules.BUILT_IN_HELP`.
- "Probar un mensaje": campo de texto + origen (SMS/Notificación/Correo) + remitente opcional → muestra qué haría la app: regla que coincide (o "lector incluido") con tipo, valor, banco, comercio/persona, fecha; o "Se ignora"/"No se reconoce".
- Lista de reglas: interruptor activa, nombre, resumen; tocar = editar; botón eliminar con confirmación.
- Editor (diálogo o hoja): nombre; origen (chips Todos/SMS/Notificación/Correo); remitente; contiene; expresión regular (fuente monoespaciada) con ayuda: grupos `(?<monto>…)`, `(?<quien>…)`, `(?<llave>…)`, `(?<fecha>…)`; tipo (Gasto/Ingreso/Entre cuentas/Ignorar); banco (Automático + lista); categoría y concepto opcionales; campo "Probar con este texto" que muestra el resultado en vivo. Validar con `CustomRules.validate` antes de guardar.
- Botones "Exportar archivo" (SAF CreateDocument `reglas-misfinanzas.json`) e "Importar archivo" (OpenDocument; fusionar por `id`, mostrar error claro si el JSON no es válido).
- Almacenamiento: `data/RulesStore.kt` → `filesDir/reglas.json`, `StateFlow<List<CustomRule>>`; la primera vez se siembra con `CustomRules.EXAMPLES` (desactivadas). Inyectar en Graph/Repository.
### Legal
- Copiar `legal/*.md` a `android/app/src/main/assets/legal/`. Reemplazar en esas copias (y en `legal/`) la línea con `[CORREO_CONTACTO]` por: "Para dudas, escríbele al autor por el mismo medio por el que recibiste la app."
- Pantalla/hoja "Términos, privacidad y licencia" accesible desde Ajustes (fila al final, junto a la versión) con 3 pestañas; render simple de Markdown (`#`/`##` títulos, `- ` viñetas, `**negrita**`, saltos de párrafo).
- En el diálogo de bienvenida agregar: "Al usar la app aceptas los Términos y la Política de privacidad." con acceso a esa pantalla.

## 7. Web (`web/`)
- En `SettingsScreen.tsx` agregar sección "Términos, privacidad y licencia" (importar los .md con `?raw` desde `../../legal/` o copiarlos a `web/src/legal/`) con render simple. No agregar correo ni reglas a la web (IMAP no funciona en el navegador).
- `npm run build` y `npx vitest run` deben pasar.

## 8. Versión, compilación, instalación
- `versionCode 9`, `versionName "1.8.0"` (ponerlo a mano; `nueva-version` sube mal el versionName). Mantener `res/raw/keep.xml`.
- Todas las pruebas unitarias deben pasar (`ParserTest`, `ThousandsTest`, `EmailParserTest`).
- APK personal (con URL de servidor, como hoy) → copiar a `finanzas/MisFinanzas.apk`; APK pública con `-Pfinanzas.serverUrl=` → `MisFinanzas-publica.apk`.
- Instalar la personal en el POCO (`<SERIAL_ADB>`) con `herramientas/proyectos.ps1 -Proyecto MisFinanzas -Accion instalar` (actualización encima, misma firma; NUNCA desinstalar).
- Comprobar en el teléfono: la app abre, Ajustes muestra la tarjeta de correo, la pantalla de reglas abre y el probador funciona con un texto de ejemplo, la pantalla legal abre. NO configurar el correo del usuario (lo hace el arquitecto).
- Gradle con poca memoria (el PC se ha quedado sin memoria): no lanzar varios builds en paralelo.

## Prohibido
- Mostrar/subir `.env*`, `keystore.properties`, `*.jks`; regenerar o mover la llave.
- Leer o usar `C:/Users/<usuario>\Videos\proyectos perosnales\a.txt`.
- Deploy a Vercel.
