@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0debug-signed-release.ps1"
echo.
if errorlevel 1 (
    echo Build failed.
) else (
    echo Signed release APKs are in app\build\outputs\apk\release
)
pause
