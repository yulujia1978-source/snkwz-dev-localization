@echo off
cd /d "%~dp0"
if not exist ".venv\Scripts\python.exe" (
  py -3 -m venv .venv
  if errorlevel 1 exit /b 1
)
fc /b requirements.txt .venv\installed-requirements >nul 2>&1
if errorlevel 1 (
  .venv\Scripts\python.exe -m pip install -r requirements.txt
  if errorlevel 1 exit /b 1
  copy /y requirements.txt .venv\installed-requirements >nul
)
if not defined STUDIO_PORT set STUDIO_PORT=8765
echo Open http://127.0.0.1:%STUDIO_PORT% in your browser
.venv\Scripts\python.exe -m uvicorn server:app --host 127.0.0.1 --port %STUDIO_PORT%
