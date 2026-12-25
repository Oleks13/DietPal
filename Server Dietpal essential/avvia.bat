@echo off
rem ============================================================
rem  DietPal - ACCENDE il server (doppio clic). Per spegnerlo: ferma.bat
rem    1. Docker Desktop + database    3. API su http://127.0.0.1:8000
rem    2. Ollama                       4. ngrok (indirizzo pubblico per l'app)
rem ============================================================
setlocal
cd /d "%~dp0"
title DietPal - accensione

rem --- impostazioni da .env (righe CHIAVE=valore, ignora i commenti) ---
if not exist ".env" (
    echo [ERRORE] Manca il file .env in %CD%
    pause & exit /b 1
)
for /f "usebackq eol=# tokens=1,* delims==" %%a in (".env") do set "%%a=%%b"

rem --- 1. Docker Desktop e database ---
echo [1/4] Docker e database...
docker info >nul 2>&1
if errorlevel 1 (
    start "" "%LOCALAPPDATA%\Programs\DockerDesktop\Docker Desktop.exe"
    for /l %%i in (1,1,60) do (
        timeout /t 3 /nobreak >nul
        docker info >nul 2>&1 && goto docker_ok
    )
    echo [ERRORE] Docker non risponde dopo 3 minuti.
    pause & exit /b 1
)
:docker_ok
rem --wait: aspetta che il database sia pronto (healthcheck in docker-compose.yml) prima di avviare l'API
docker compose up -d --wait --wait-timeout 120
if errorlevel 1 (
    echo [ERRORE] Il database non parte. Controlla Docker Desktop.
    pause & exit /b 1
)

rem --- 2. Ollama ---
echo [2/4] Ollama...
curl.exe -s -o nul http://127.0.0.1:11434/api/version
if errorlevel 1 (
    start "" "%LOCALAPPDATA%\Programs\Ollama\ollama app.exe"
    for /l %%i in (1,1,20) do (
        timeout /t 2 /nobreak >nul
        curl.exe -s -o nul http://127.0.0.1:11434/api/version && goto ollama_ok
    )
    echo [ERRORE] Ollama non risponde.
    pause & exit /b 1
)
:ollama_ok

rem --- 3. API (se e' gia' accesa non ne apre una seconda) ---
echo [3/4] API...
curl.exe -s -o nul http://127.0.0.1:8000/salute
if errorlevel 1 (
    start "DietPal API" /d "%~dp0api" cmd /k ".venv\Scripts\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8000"
    for /l %%i in (1,1,45) do (
        timeout /t 2 /nobreak >nul
        curl.exe -s -o nul http://127.0.0.1:8000/salute && goto api_ok
    )
    echo [ERRORE] L'API non risponde: guarda la finestra "DietPal API".
    pause & exit /b 1
)
:api_ok

rem --- 4. ngrok (se e' gia' acceso non ne apre un secondo) ---
echo [4/4] ngrok...
if "%NGROK_DOMAIN%"=="" (
    echo [ERRORE] Manca NGROK_DOMAIN in .env: senza, l'app funziona solo dall'emulatore.
    pause & exit /b 1
)
set "NGROK=ngrok"
where ngrok >nul 2>&1 || set "NGROK=%LOCALAPPDATA%\Microsoft\WinGet\Packages\Ngrok.Ngrok_Microsoft.Winget.Source_8wekyb3d8bbwe\ngrok.exe"
tasklist /fi "imagename eq ngrok.exe" | find /i "ngrok.exe" >nul
if errorlevel 1 start "DietPal ngrok" cmd /k "%NGROK%" http 127.0.0.1:8000 --url=https://%NGROK_DOMAIN%

echo.
echo Server ACCESO: https://%NGROK_DOMAIN%
curl.exe -s http://127.0.0.1:8000/salute
echo.
echo.
echo Per spegnerlo: ferma.bat. Questa finestra si chiude da sola tra 10 secondi.
timeout /t 10 >nul
