@echo off
rem Starts the Nokia emulator. Builds it first when needed.
setlocal
cd /d "%~dp0"
if not exist out\classes\nokiaemu\Main.class call "%~dp0build.bat" || exit /b 1
start "" javaw -cp out\classes nokiaemu.Main %*
