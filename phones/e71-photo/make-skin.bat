@echo off
rem Builds the E71 photo skin: cuts the phone out of source\product.png (the 550x529 product picture, the
rem front view on the left), enlarges it four times with Real-ESRGAN, brings it to four pixels per phone pixel
rem and removes the white around it, and draws the key lettering again. Needs WSL with engine\setup-upscaler.sh run once, and a JDK. About a
rem quarter of an hour on the processor.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; R=\"$(wslpath '%CD%')/phones\"; P=\"$R/e71-photo\"; W=/root/.nokiaemu/sr; $W/venv/bin/python -I \"$P/prep.py\" crop \"$P/source/product.png\" $W/work/photo71.png; $W/venv/bin/python \"$R/n95-8gb-photo/upscale.py\" $W/models/RealESRGAN_x4plus.pth $W/work/photo71.png $W/work/photo71-4x.png --tile 256; $W/venv/bin/python -I \"$P/prep.py\" fit $W/work/photo71-4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\e71-photo\MakeSkinE71.java || exit /b 1
java -cp out\skin MakeSkinE71
