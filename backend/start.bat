@echo off
cd /d "%~dp0"
if not exist .venv\Scripts\python.exe (
    echo Python environment missing. Follow backend/README.md to install dependencies first.
    exit /b 1
)
.venv\Scripts\python.exe serve.py
