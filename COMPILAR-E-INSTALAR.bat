@echo off
rem Compila el APK, lo instala en el celular conectado y abre la app
title MisFinanzas - compilar-instalar
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0..\herramientas\proyectos.ps1" -Proyecto MisFinanzas -Accion compilar-instalar
echo.
pause
