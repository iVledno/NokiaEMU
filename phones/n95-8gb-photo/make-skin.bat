@echo off
rem Builds the photo skin from two front-on photos: source\open.png (keypad slid out, transparent
rem background, 400x600) and source\closed.png (closed phone on white, 500x650). Each is enlarged four
rem times with Real-ESRGAN (a network that rebuilds edges instead of blurring them up; a few minutes
rem on the processor), compose.py puts the two side by side, and MakeSkin cuts the phones out and
rem redraws the lettering. Needs WSL with engine\setup-upscaler.sh run once, and a JDK.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; P=\"$(wslpath '%CD%')/phones/n95-8gb-photo\"; W=/root/.nokiaemu/sr; for n in open closed; do cp \"$P/source/$n.png\" $W/work/$n.png; $W/venv/bin/python \"$P/upscale.py\" $W/models/RealESRGAN_x4plus.pth $W/work/$n.png $W/work/$n-4x.png --tile 256; cp $W/work/$n-4x.png \"$P/source/$n-4x.png\"; done; $W/venv/bin/python \"$P/compose.py\" \"$P/source/open.png\" $W/work/open-4x.png $W/work/closed-4x.png $W/work/photo-4x.png; cp $W/work/photo-4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\n95-8gb-photo\MakeSkin.java phones\n95-8gb-photo\Lettering.java || exit /b 1
java -cp out\skin MakeSkin
