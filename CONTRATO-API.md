# Mis Finanzas — contrato app ↔ servidor

Servidor: Next.js 15 en Vercel + Postgres (Neon). Un solo usuario (el dueño).
Zona horaria de negocio: America/Bogota (UTC-5 fijo). Montos en pesos colombianos enteros.
Fechas: milisegundos epoch (number).

## Modelos

```ts
Category {
  id: string            // "c-mercado" (por defecto) o UUID (creadas por el usuario)
  name: string
  icon: string          // emoji
  color: string         // "#RRGGBB"
  kind: "EXPENSE" | "INCOME" | "TRANSFER"
  budget: number | null // presupuesto mensual (solo EXPENSE)
  sort: number
  archived: boolean
  deleted: boolean
  updatedAt: number     // ms, lo pone quien edita
}

Concept {               // subcategoría creada por el usuario ("Almuerzo" dentro de "Comida")
  id: string            // UUID
  categoryId: string
  name: string
  sort: number
  deleted: boolean
  updatedAt: number
}

Transaction {
  id: string            // UUID generado por quien lo crea
  conceptId: string | null  // concepto elegido (opcional)
  amount: number        // pesos, entero >= 0
  type: "EXPENSE" | "INCOME" | "TRANSFER"   // TRANSFER = entre mis cuentas, no cuenta como gasto ni ingreso
  bank: string          // NEQUI | BANCOLOMBIA | DAVIPLATA | DAVIVIENDA | NU | LULO | BOGOTA | EFECTIVO | OTRO
  categoryId: string | null
  merchant: string | null   // comercio / persona
  note: string | null
  occurredAt: number    // ms
  status: "PENDING" | "CONFIRMED" | "SKIPPED"   // PENDING = detectado, falta revisar; SKIPPED = omitido
  source: "NOTIFICATION" | "SMS" | "MANUAL" | "WEB"
  raw: string | null    // texto original de la notificación/SMS
  deleted: boolean      // borrado lógico (para propagar borrados)
  updatedAt: number
}
```

Los reportes y totales solo cuentan `status = CONFIRMED AND NOT deleted`.

Categorías por defecto: ver `server/lib/defaults.ts` (mismos ids en la app).

## Autenticación

- Panel web: cookie de sesión tras `POST /api/auth/login {password}` (= `ADMIN_PASSWORD`).
- App: `POST /api/v1/login {password, deviceName}` → `{ token }`. Luego `Authorization: Bearer <token>`.

Errores: `{ error: CODE, message: "texto en español" }` con HTTP 4xx/5xx.
Códigos: `BAD_CREDENTIALS` 401, `UNAUTHORIZED` 401, `TOO_MANY_ATTEMPTS` 429, `INVALID_INPUT` 400.

## Sincronización

`POST /api/v1/sync` (Bearer)

```json
{ "since": 0, "categories": [Category...], "concepts": [Concept...], "transactions": [Transaction...] }
```

1. El servidor hace upsert de lo enviado: gana el `updatedAt` mayor (en empate, gana lo entrante).
   Cada escritura en servidor asigna un `rev` nuevo (secuencia global).
2. Responde todo lo que tenga `rev > since` (incluye borrados), máximo 1000 transacciones:

```json
{ "rev": 1234, "more": false, "categories": [...], "concepts": [...], "transactions": [...] }
```

La app guarda `rev` y, si `more` es true, repite con `since = rev` y listas vacías.
Al aplicar lo recibido, la app solo sobrescribe filas locales cuyo `updatedAt` sea <= al recibido.
Máximo 500 transacciones por envío.

## Reporte mensual

Cron de Vercel el día 1 a las 13:00 UTC (8:00 a.m. Colombia) → `GET /api/cron/monthly-report`
(protegido con `CRON_SECRET`). Envía por Resend a `REPORT_EMAIL` el resumen del mes anterior +
histórico mensual completo, con CSV adjuntos (mes y todo el histórico).

## Límites y cabeceras (2026-11-10, compatible con APKs ya instalados)

- Cuerpo JSON máximo: 1 MB (en `POST /api/v1/sync`, 2 MB). Si se pasa: `413 {"error":"PAYLOAD_TOO_LARGE","message":...}`. Las apps normales nunca se acercan a ese tamaño.
- `429 TOO_MANY_ATTEMPTS` ahora trae la cabecera `Retry-After` (segundos, igual a la ventana de bloqueo). El cuerpo no cambió.
- Todas las respuestas llevan `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin` y `Permissions-Policy`. Sin CSP a propósito (podría romper el panel).

