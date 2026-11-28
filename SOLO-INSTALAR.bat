@echo off
rem Instala en el celular el APK que ya esta en esta carpeta
title MisFinanzas - instalar
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0..\herramientas\proyectos.ps1" -Proyecto MisFinanzas -Accion instalar
echo.
pause
