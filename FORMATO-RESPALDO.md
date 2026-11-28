# Formato del respaldo (Mis Finanzas)

Archivo JSON que exportan e importan **la app Android y la app web** (iPhone/PC). Sirve para:
- guardar una copia (quien usa la app sin nube),
- pasar los datos de un teléfono a otro o de Android a iPhone.

```json
{
  "app": "mis-finanzas",
  "version": 1,
  "exportedAt": 1791000000000,
  "categories":   [Category...],
  "concepts":     [Concept...],
  "transactions": [Transaction...],
  "rules":        [{ "key": "EXITO CALLE 80", "categoryId": "c-mercado", "conceptId": null, "updatedAt": 0 }],
  "ownerName": "NOMBRE COMO SALE EN EL BANCO",
  "alerts": { ... AlertSettings ... },
  "ui":     { ... UiSettings ... },
  "balances": { "NEQUI": { "amount": 485000, "at": 1791000000000 } }
}
```

- `Category`, `Concept` y `Transaction`: exactamente los modelos de `CONTRATO-API.md` (incluye `deleted` y `updatedAt`).
- `Transaction.source`: `NOTIFICATION` | `SMS` | `EMAIL` | `MANUAL` | `WEB`. `EMAIL` (movimiento leído de un correo de Gmail, solo Android) se conserva en el respaldo, pero al sincronizar con la nube el servidor lo recibe como `NOTIFICATION`.
- `rules`: lo aprendido "comercio → categoría/concepto" (`key` = primeras 3 palabras del comercio en mayúsculas sin tildes).
- `alerts` / `ui`: preferencias (`android/.../data/Customization.kt`). Campos desconocidos se ignoran.

- `balances` (opcional, solo Android; los respaldos viejos no lo traen): mapa código de banco -> `{ amount, at }`, el saldo que el usuario escribió como punto de partida y cuándo (ms). La app calcula el saldo actual sumando/restando los movimientos posteriores a `at`. Se carga solo junto con los ajustes y, al importar, se une con los locales (gana el del respaldo para el mismo banco).

**Importar = unir**: por cada elemento gana el de `updatedAt` más reciente. Importar dos veces el mismo archivo no duplica nada.
