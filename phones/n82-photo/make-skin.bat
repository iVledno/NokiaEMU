@echo off
rem Builds the N82 photo skin: cuts the phone out of source\n82.webp (your own 940x1223 product picture of the
rem phone upright on white), enlarges it four times with Real-ESRGAN, brings it to four pixels per phone pixel
rem and removes the white around it. Needs WSL with engine\setup-upscaler.sh run once, and a JDK. About a
rem quarter of an hour on the processor.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; R=\"$(wslpath '%CD%')/phones\"; P=\"$R/n82-photo\"; W=/root/.nokiaemu/sr; $W/venv/bin/python -I \"$P/prep.py\" crop \"$P/source/n82.webp\" $W/work/photo82.png; $W/venv/bin/python \"$R/n95-8gb-photo/upscale.py\" $W/models/RealESRGAN_x4plus.pth $W/work/photo82.png $W/work/photo82-4x.png --tile 256; $W/venv/bin/python -I \"$P/prep.py\" fit $W/work/photo82-4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\n82-photo\MakeSkinN82.java || exit /b 1
java -cp out\skin MakeSkinN82
