@echo off
rem Builds the 6124 classic photo skin: brings source\6124.png (your own 500x650 product picture of the phone
rem upright on white) to four pixels per phone pixel by smooth enlarging (no AI enlarger: see prep.py) and
rem removes the white around it. Needs WSL with engine\setup-upscaler.sh run once (for its Python), and a JDK.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; P=\"$(wslpath '%CD%')/phones/6124c-photo\"; /root/.nokiaemu/sr/venv/bin/python -I \"$P/prep.py\" plain \"$P/source/6124.png\" \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\6124c-photo\MakeSkin6124.java phones\6124c-photo\Lettering6124.java || exit /b 1
java -cp out\skin MakeSkin6124
