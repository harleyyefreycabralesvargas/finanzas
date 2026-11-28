@echo off
rem Pruebas + sube la version + compila + instala
title MisFinanzas - nueva-version
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0..\herramientas\proyectos.ps1" -Proyecto MisFinanzas -Accion nueva-version
echo.
pause
