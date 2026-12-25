@echo off
rem Backup del database DietPal (vedi backup.ps1 per il ripristino)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0backup.ps1"
pause
