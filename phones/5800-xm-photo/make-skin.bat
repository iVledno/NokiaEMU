@echo off
rem Builds the 5800 photo skin: enlarges source\photo.png (your own 469x1000 photograph of the phone on white)
rem four times with Real-ESRGAN, then cuts the phone out of it. Needs WSL with engine\setup-upscaler.sh run
rem once, and a JDK. About five minutes on the processor.
setlocal
cd /d "%~dp0..\.."
set WSLENV=
wsl.exe -d Ubuntu -u root -- bash -c "set -e; R=\"$(wslpath '%CD%')/phones\"; P=\"$R/5800-xm-photo\"; W=/root/.nokiaemu/sr; python3 -c \"import sys; from PIL import Image; im=Image.open(sys.argv[1]).convert('RGBA'); bg=Image.new('RGB', im.size, (255,255,255)); bg.paste(im, mask=im.split()[3]); bg.save(sys.argv[2])\" \"$P/source/photo.png\" $W/work/photo58.png; $W/venv/bin/python \"$R/n95-8gb-photo/upscale.py\" $W/models/RealESRGAN_x4plus.pth $W/work/photo58.png $W/work/photo58-4x.png --tile 256; cp $W/work/photo58-4x.png \"$P/source/photo-4x.png\"" || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\n95-8gb-photo\MakeSkin.java phones\n95-8gb-photo\Lettering.java phones\5800-xm-photo\MakeSkin5800.java || exit /b 1
java -cp out\skin MakeSkin5800
