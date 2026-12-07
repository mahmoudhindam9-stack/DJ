@echo off
setlocal
cd /d "%~dp0"
if exist "%~dp0web\setup.bat" (
    call "%~dp0web\setup.bat"
    exit /b %errorlevel%
)
if exist "%~dp0app\setup.bat" (
    call "%~dp0app\setup.bat"
    exit /b %errorlevel%
)
echo Could not find web\setup.bat
pause
exit /b 1
