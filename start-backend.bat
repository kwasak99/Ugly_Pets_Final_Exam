@echo off
REM Installs dependencies (first run only) and starts the API on port 3000.
cd /d "%~dp0backend"
call npm install
npm start
