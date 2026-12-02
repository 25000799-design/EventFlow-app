@echo off
title EventFlow Design Prototype
cd /d "%~dp0design-prototype"

echo ============================================
echo   EventFlow Prototype - starting server...
echo ============================================
echo.

echo Opening http://localhost:8090/index.html
echo (Keep this window open while using the prototype)
echo.
start "" http://localhost:8090/index.html
python -m http.server 8090

echo.
echo Prototype server stopped. Press any key to close this window.
pause >nul
