@echo off
rem Builds the photo skin from two front-on photos: source\open.png (keypad slid out, transparent
rem background, 400x600) and source\closed.png (closed phone on white, 500x650). Each is enlarged four
rem times smoothly by plain4x.py (no AI enlarger: that one invents detail and the phone came out looking
rem painted; upscale.py is the old Real-ESRGAN step, kept for reference), compose.py puts the two side by
rem side, and MakeSkin cuts the phones out and redraws the lettering. Needs WSL with
rem engine\setup-upscaler.sh run once (for its Python), and a JDK.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; P=\"$(wslpath '%CD%')/phones/n95-8gb-photo\"; W=/root/.nokiaemu/sr; for n in open closed; do $W/venv/bin/python -I \"$P/plain4x.py\" \"$P/source/$n.png\" $W/work/$n-plain4x.png; done; $W/venv/bin/python \"$P/compose.py\" \"$P/source/open.png\" $W/work/open-plain4x.png $W/work/closed-plain4x.png $W/work/photo-plain4x.png; cp $W/work/photo-plain4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\n95-8gb-photo\MakeSkin.java phones\n95-8gb-photo\Lettering.java || exit /b 1
java -cp out\skin MakeSkin
