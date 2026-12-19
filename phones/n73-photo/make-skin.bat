@echo off
rem Builds the N73 photo skin: cuts the phone out of source\photo.webp (your own 1414x2000 photograph of the
rem phone upright on white), enlarges it four times with Real-ESRGAN, brings it to four pixels per phone pixel
rem and removes the white around it. Needs WSL with engine\setup-upscaler.sh run once, and a JDK. About a
rem quarter of an hour on the processor.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; R=\"$(wslpath '%CD%')/phones\"; P=\"$R/n73-photo\"; W=/root/.nokiaemu/sr; $W/venv/bin/python -I \"$P/prep.py\" crop \"$P/source/photo.webp\" $W/work/photo73.png; $W/venv/bin/python \"$R/n95-8gb-photo/upscale.py\" $W/models/RealESRGAN_x4plus.pth $W/work/photo73.png $W/work/photo73-4x.png --tile 256; $W/venv/bin/python -I \"$P/prep.py\" fit $W/work/photo73-4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\n73-photo\MakeSkinN73.java || exit /b 1
java -cp out\skin MakeSkinN73
