@echo off
rem Builds the photo skin: enlarges source\photo.png four times with Real-ESRGAN (a network that
rem rebuilds edges and lettering instead of blurring them up; about five minutes on the processor),
rem then cuts the two phones out of it. Needs WSL with engine\setup-upscaler.sh run once, and a JDK.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; P=\"$(wslpath '%CD%')/phones/n95-8gb-photo\"; W=/root/.nokiaemu/sr; cp \"$P/source/photo.png\" $W/work/photo.png; $W/venv/bin/python \"$P/upscale.py\" $W/models/RealESRGAN_x4plus.pth $W/work/photo.png $W/work/photo-4x.png --tile 256; cp $W/work/photo-4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\n95-8gb-photo\MakeSkin.java phones\n95-8gb-photo\Lettering.java || exit /b 1
java -cp out\skin MakeSkin
