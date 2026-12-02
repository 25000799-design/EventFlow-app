@echo off
title EventFlow Application
cd /d "%~dp0"

echo ============================================
echo   EventFlow - starting application...
echo ============================================
echo.

if not exist "target\event-manager-1.0.0.jar" (
    echo [!] Built jar not found. Building it now ^(requires Maven ^+ Java^)...
    echo.
    if exist "C:\temp\apache-maven-3.9.9\bin\mvn.cmd" (
        call "C:\temp\apache-maven-3.9.9\bin\mvn.cmd" -q package -DskipTests
    ) else (
        echo [X] Maven not found at C:\temp\apache-maven-3.9.9
        echo     Ask ILMUcode to rebuild the app, or install Maven and retry.
        pause
        exit /b 1
    )
)

echo Starting EventFlow at http://localhost:8080
echo (Keep this window open while using the app)
echo.
start "" http://localhost:8080
java -jar target\event-manager-1.0.0.jar

echo.
echo EventFlow stopped. Press any key to close this window.
pause >nul
