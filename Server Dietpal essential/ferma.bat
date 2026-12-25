@echo off
rem ============================================================
rem  DietPal - SPEGNE il server (doppio clic). Per riaccenderlo: avvia.bat
rem  Ferma API, ngrok, database, Ollama e Docker Desktop.
rem  I dati del database (pgdata) restano: si usa "docker compose stop", mai "down".
rem ============================================================
setlocal
cd /d "%~dp0"
title DietPal - spegnimento

rem --- 1. API: la finestra aperta da avvia.bat e qualsiasi processo rimasto sulla porta 8000 ---
rem Chiudendo l'API si toglie anche il blocco della sospensione di Windows (TIENI_SVEGLIO).
echo [1/4] API...
for /f %%c in ('powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'cmd.exe' -and $_.CommandLine -like '*uvicorn main:app*' -and $_.CommandLine -notlike '*Get-CimInstance*' } | ForEach-Object { $_.ProcessId }"') do taskkill /pid %%c /t /f >nul 2>&1
for /f "tokens=5" %%p in ('netstat -ano ^| findstr /r /c:"127.0.0.1:8000 .*LISTENING" /c:"0.0.0.0:8000 .*LISTENING"') do taskkill /pid %%p /t /f >nul 2>&1

rem --- 2. ngrok ---
echo [2/4] ngrok...
for /f %%c in ('powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'cmd.exe' -and $_.CommandLine -like '*ngrok*http*' -and $_.CommandLine -notlike '*Get-CimInstance*' } | ForEach-Object { $_.ProcessId }"') do taskkill /pid %%c /t /f >nul 2>&1
taskkill /im ngrok.exe /f >nul 2>&1

rem --- 3. database (stop, NON down: pgdata resta intatta) ---
echo [3/4] Database...
docker info >nul 2>&1 && docker compose stop >nul 2>&1

rem --- 4. Ollama (con i modelli in GPU) e Docker Desktop ---
echo [4/4] Ollama e Docker Desktop...
taskkill /im "ollama app.exe" /f >nul 2>&1
taskkill /im ollama.exe /f >nul 2>&1
docker desktop stop >nul 2>&1 || taskkill /im "Docker Desktop.exe" /f >nul 2>&1

echo.
echo Server SPENTO. I dati del database restano in pgdata. Per riaccenderlo: avvia.bat
echo Questa finestra si chiude da sola tra 5 secondi.
timeout /t 5 >nul
