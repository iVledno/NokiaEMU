@echo off
rem Builds the 6124 classic photo skin: cuts the phone out of source\6124.png (your own 500x650 product picture of the
rem phone upright on white), enlarges it four times with Real-ESRGAN, brings it to four pixels per phone pixel and
rem removes the white around it. Needs WSL with engine\setup-upscaler.sh run once, and a JDK. About a quarter of
rem an hour on the processor. (prep.py plain gives a smooth enlargement without the AI enlarger instead.)
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; R=\"$(wslpath '%CD%')/phones\"; P=\"$R/6124c-photo\"; W=/root/.nokiaemu/sr; $W/venv/bin/python -I \"$P/prep.py\" crop \"$P/source/6124.png\" $W/work/photo6124b.png; $W/venv/bin/python \"$R/n95-8gb-photo/upscale.py\" $W/models/RealESRGAN_x4plus.pth $W/work/photo6124b.png $W/work/photo6124b-4x.png --tile 256; $W/venv/bin/python -I \"$P/prep.py\" fit $W/work/photo6124b-4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\6124c-photo\MakeSkin6124.java || exit /b 1
java -cp out\skin MakeSkin6124
