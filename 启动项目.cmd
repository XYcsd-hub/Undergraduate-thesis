@echo off
setlocal

rem Run from this file's location, including paths with spaces or other drives.
set "PROJECT_ROOT=%~dp0"

call :check_dependencies
if errorlevel 1 goto :failed

rem Check the prerequisites without opening windows or starting services.
if /i "%~1"=="--check" (
    echo [OK] Startup prerequisites are ready.
    exit /b 0
)

start "Campus EV - Backend" /D "%PROJECT_ROOT%backend" "%ComSpec%" /d /k "call start.bat"
if errorlevel 1 (
    echo [ERROR] Could not open the backend terminal.
    goto :failed
)

start "Campus EV - Frontend" /D "%PROJECT_ROOT%frontend" "%ComSpec%" /d /k "call npm.cmd run dev"
if errorlevel 1 (
    echo [ERROR] Could not open the frontend terminal.
    goto :failed
)

exit /b 0

:check_dependencies
if not exist "%PROJECT_ROOT%backend\start.bat" (
    echo [ERROR] backend\start.bat is missing.
    exit /b 1
)
if not exist "%PROJECT_ROOT%backend\.venv\Scripts\python.exe" (
    echo [ERROR] Backend Python environment is missing. See backend\README.md.
    exit /b 1
)
if not exist "%PROJECT_ROOT%frontend\package.json" (
    echo [ERROR] frontend\package.json is missing.
    exit /b 1
)
where npm.cmd >nul 2>&1
if errorlevel 1 (
    echo [ERROR] npm.cmd was not found. Install Node.js and reopen this file.
    exit /b 1
)
if not exist "%PROJECT_ROOT%frontend\node_modules\vite\bin\vite.js" (
    echo [ERROR] Frontend dependencies are missing. Run npm ci in frontend first.
    exit /b 1
)
if not exist "%PROJECT_ROOT%frontend\node_modules\.bin\vite.cmd" (
    echo [ERROR] The Vite command is missing. Run npm ci in frontend first.
    exit /b 1
)
exit /b 0

:failed
if /i not "%~1"=="--check" pause
exit /b 1
