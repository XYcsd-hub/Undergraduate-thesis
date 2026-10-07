@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0backend"
if not exist ".venv\Scripts\python.exe" (
    echo [ERROR] Backend Python environment is missing. See backend\README.md.
    pause
    exit /b 1
)
".venv\Scripts\python.exe" setup_amap.py
set "AMAP_SETUP_EXIT_CODE=%errorlevel%"
echo.
pause
exit /b %AMAP_SETUP_EXIT_CODE%
