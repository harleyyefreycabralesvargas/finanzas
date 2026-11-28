# Recomendaciones de Fable: MisFinanzas


> **Actualización (2026-11-23):** la segunda barrera admin (`requireAdmin` en `lib/admin.ts`, llamada en cada ruta `/api/admin/*`) ya existía; se añadieron pruebas con vitest que la vigilan (`npm test`). Ignora el punto sobre la segunda barrera.

Revisión del 2026-11-23. No cambié código. Lo marcado **(verificar)** es una sospecha por confirmar. Las recomendaciones comunes están en `../RECOMENDACIONES-FABLE.md`.

## Estado

- Android: versión 1.10.1 (código 22), 55 archivos Kotlin, 53 pruebas JVM.
- Servidor: Next.js 15.5.27, 14 rutas, **0 pruebas**.
- Web local (`web/`, PWA con Vite y Dexie): 2 archivos de prueba.
- Además: `openapi.yaml`, `legal/`, un tutorial en video y un APK «pública».

## Lo que está bien (no romperlo)

- El token y la clave del correo se cifran con el Keystore de Android (`data/TokenCrypto.kt`, `mail/MailCredentials.kt`).
- El servidor usa zod en las rutas, límite de intentos en el login y cabeceras de seguridad en `next.config.mjs`. No tiene `console.log` ni `any`.
- `CONTRATO-API.md` y `openapi.yaml` describen la API.

## Prioridad alta

1. **Room en la versión 1 con `exportSchema = false`** (`data/AppDatabase.kt`). El primer cambio de tabla necesitará una migración, y sin el esquema exportado no se puede probar. Si alguien pone `fallbackToDestructiveMigration`, se borrarían todos los movimientos. Activar `exportSchema = true` **ahora** (guardar `1.json`) y escribir la prueba de migración cuando llegue la versión 2.
2. **Las rutas `/api/admin/*` solo las protege el middleware.** Hoy funciona porque `matcher: ["/", "/api/admin/:path*"]` las cubre. Pero un error futuro en el `matcher` o una falla del framework las dejaría abiertas; una falla así ya pasó en Next.js con CVE-2025-29927 (versión instalada parcheada). Añadir una segunda barrera: un `requireAdmin(req)` al inicio de cada ruta de `app/api/admin/**/route.ts`.
3. **Pruebas del servidor.** Añadir vitest para `lib/` (resúmenes, repositorio, validaciones) y una prueba que compare las respuestas reales con `openapi.yaml`, para que el contrato con los APK instalados no se rompa sin aviso.

## Prioridad media

- **El lector de mensajes está escrito dos veces:** en Kotlin (`capture/`) y en TypeScript (`web/src/core/parser.ts`). Crear `fixtures/mensajes.json` con mensajes reales anonimizados y su resultado esperado, y usarlo desde JUnit y desde vitest. Así, si un banco cambia el formato, las dos versiones se arreglan y se prueban igual.
- **Dos `catch` vacíos en `mail/MailReader.kt` (líneas ~154 y ~203).** Si el correo falla, no queda rastro. Guardar el último error y su fecha, y mostrarlos en la pantalla de ajustes del correo.
- **Archivos grandes:** `data/Repository.kt` (497 líneas) y `ui/MainViewModel.kt` (460). Separarlos por tema (captura, reglas, sincronización, resúmenes) para que cada cambio toque menos.
- `sync/Api.kt:129` usa `runBlocking` dentro del interceptor de OkHttp para leer el token. Funciona porque corre en el hilo de red, pero conviene guardar el token en memoria y no leer DataStore en cada petición.
- 3 `items(` sin `key` y 4 `collectAsState(` sin `WithLifecycle`: cambiarlos (el resto de la app ya usa `collectAsStateWithLifecycle`).

## Ideas nuevas

- **Presupuesto por categoría** con aviso al llegar al 80 % y al 100 % del mes.
- **Widget «gasto del mes»** con el total y la categoría que más sube.
- **Exportar para la declaración de renta:** un CSV o PDF anual por categoría y por medio de pago.
- **Versión «pública»:** si algún día va a la Play Store, `READ_SMS`, `RECEIVE_SMS` y `QUERY_ALL_PACKAGES` serían rechazados. Esa versión debería leer solo notificaciones y correo (verificar qué incluye hoy `MisFinanzas-publica.apk`).

## Cómo comprobar

- `proyectos.ps1 -Proyecto MisFinanzas -Accion pruebas` y, en `server/`, `npx tsc --noEmit` más las pruebas nuevas.
- Para la segunda barrera: llamar a una ruta admin sin cookie, quitando temporalmente el `matcher` en un entorno local, y confirmar que responde 401.
