<div align="center">

<img src="docs/icon.svg" width="128" alt="Ícono de HC Finanzas">

# HC Finanzas

**Registra gastos a partir de SMS y notificaciones bancarias. App Android + servidor Next.js.**

<img alt="licencia MIT" src="https://img.shields.io/badge/licencia%20MIT-2ea44f?style=flat-square"> <img alt="Android 10+" src="https://img.shields.io/badge/Android%2010%2B-3DDC84?style=flat-square&logo=android&logoColor=white"> <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white"> <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white"> <img alt="Next.js" src="https://img.shields.io/badge/Next.js-000000?style=flat-square&logo=nextdotjs&logoColor=white">

</div>

## Capturas

<p align="center">
  <img src="docs/screens/inicio.png" width="190" alt="inicio">
  <img src="docs/screens/deteccion.png" width="190" alt="deteccion">
  <img src="docs/screens/personalizar.png" width="190" alt="personalizar">
  <img src="docs/screens/respaldo.png" width="190" alt="respaldo">
</p>

## La familia HC

HC Finanzas forma parte de la familia de apps **HC**: apps Android hechas con Kotlin y Jetpack Compose, cada una con su propio repositorio.

## Estructura

- `android/`: App Android (Kotlin + Jetpack Compose)
- `docs/`: Recursos de la documentación (ícono, capturas)
- `server/`: Servidor Next.js: API y panel web
- `tutorial/`: Video del tutorial
- `web/`: Versión web

## Compilar la app

1. Abre `android/` en Android Studio, o crea `android/local.properties` con `sdk.dir=<ruta de tu SDK>`.
2. Versión de pruebas: `cd android && ./gradlew assembleDebug` (en Windows `gradlew.bat assembleDebug`).
3. Versión release: copia `android/keystore.properties.example` como `android/keystore.properties` y rellénalo con **tu** llave de firma (nunca la subas).

## Servidor

```bash
cd server
npm install
cp .env.example .env.local   # pon TUS credenciales
npm run dev
```

La app trae una URL de servidor de ejemplo: cámbiala por la tuya (`gradle.properties` o dentro de la app). El contrato app ↔ servidor está en `CONTRATO-API.md` o `ARQUITECTURA.md`.

## Pruebas

La lógica (cuentas, fechas, reglas) vive en objetos puros con pruebas JVM:

```bash
cd android && ./gradlew testDebugUnitTest
```

## Privacidad

Este repositorio no incluye llaves de firma, archivos `.env`, contraseñas ni datos personales; el `.gitignore` los deja fuera.

## Licencia

[MIT](LICENSE)
