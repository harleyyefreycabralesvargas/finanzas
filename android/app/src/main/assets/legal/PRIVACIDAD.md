# Política de privacidad y tratamiento de datos — MisFinanzas

## 1. Resumen

MisFinanzas se diseña para que el usuario sea el único dueño de sus datos. Toda la información se procesa y se guarda únicamente en el dispositivo del usuario. El autor no recibe, no ve y no almacena ningún dato del usuario, no tiene servidor de recuperación y no usa analítica ni publicidad.

## 2. Qué datos lee la app

La app lee tres tipos de información que ya están en el teléfono del usuario:

- **Notificaciones** de las apps bancarias instaladas.
- **SMS** recibidos de los bancos.
- **Correos electrónicos** de alerta de bancos, únicamente si el usuario lo activa, y solo de una cuenta de Gmail del propio usuario.

La app filtra esos mensajes por remitente y por contenido para quedarse solo con los que parecen avisos de bancos. Cualquier otro mensaje se ignora.

## 3. Para qué usa esos datos

- Proponer movimientos de ingreso o gasto con su categoría, para llevar el control personal de gastos.
- Mostrar resúmenes y estadísticas dentro de la app, siempre de forma local.
- Generar el archivo de respaldo (JSON o CSV) que el usuario exporta.

La app no usa esos datos para publicidad, perfiles, análisis de comportamiento ni para ningún fin distinto al control de gastos.

## 4. Dónde se guardan

- En el almacenamiento interno del propio teléfono, en una base de datos local.
- El autor no tiene acceso remoto a esa base de datos. No hay copia en la nube ni sincronización.

## 5. Contraseña de aplicación de Gmail

- Para leer los correos, la app pide una **contraseña de aplicación de Google**, no la contraseña normal de la cuenta. El usuario la crea en su propia cuenta de Google y la escribe en la app.
- Esa contraseña se guarda **cifrada en el teléfono**, protegida con el almacén de llaves de Android (Android Keystore). Nunca sale del dispositivo en texto claro.
- El usuario puede borrarla desde la app en cualquier momento.
- También puede revocarla en la configuración de seguridad de su cuenta de Google: al revocarla, la app deja de poder leer el correo.
- Se recomienda usar una contraseña de aplicación exclusiva para esta app y no compartirla con nadie.

## 6. Permisos de Android que pide la app

- **Acceso a notificaciones**: para leer los avisos de las apps bancarias.
- **Leer y recibir SMS**: para detectar los mensajes de los bancos.
- **Publicar notificaciones**: solo para mostrar avisos propios de la app.
- **Acceso a internet**: únicamente para conectarse al servidor de correo del propio usuario (Gmail). No se usa para enviar datos a ningún otro sitio.

Cada permiso se pide solo cuando se usa la función que lo necesita y se puede denegar en cualquier momento desde los ajustes de Android.

## 7. Cómo borrar todo

- **Opción "Empezar de cero"** dentro de la app: borra los movimientos guardados. La contraseña de aplicación se borra en Ajustes → Correo de bancos → Desconectar.
- **Desinstalar la app**: elimina todos los datos locales, incluida la contraseña de aplicación.
- Para borrar el correo de la cuenta de Google: revocar la contraseña de aplicación en Google.

## 8. Derechos del usuario (Ley 1581 de 2012)

El usuario puede ejercer sus derechos de acceso, rectificación, cancelación u oposición, en la medida en que apliquen, porque el tratamiento ocurre en su propio dispositivo:

- **Acceso y rectificación**: consultar, corregir o eliminar movimientos desde la misma app.
- **Copia**: exportar un respaldo en JSON o CSV.
- **Cancelación y supresión**: usar "Empezar de cero" o desinstalar la app.
- **Oposición y revocación**: dejar de entregar datos, revocar la contraseña de aplicación y desinstalar.

Si el usuario elimina un respaldo que había exportado, ese archivo deja de existir por completo. Para dudas o solicitudes: tu-correo@ejemplo.com

## 9. Menores de edad

La app está pensada para mayores de edad. Si el usuario es menor de edad, debe usarla con autorización de su representante legal y bajo la supervisión correspondiente.

## 10. Cambios a esta política

Esta política puede actualizarse. La versión vigente es la que acompaña a la app. Los cambios no afectan los datos ya guardados en el dispositivo del usuario.

Última actualización: 7 de octubre de 2026