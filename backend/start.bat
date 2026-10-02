@echo off
cd /d %~dp0
if not exist .venv\Scripts\python.exe py -3 -m venv .venv
.venv\Scripts\python.exe -m pip install -r requirements.lock
.venv\Scripts\python.exe init_db.py
if errorlevel 1 exit /b %errorlevel%
.venv\Scripts\python.exe -m uvicorn app:app --host 0.0.0.0 --port 8080
