@echo off
rem Builds the photo skin: enlarges source\photo.png four times (clean-up, Lanczos, light sharpening),
rem then cuts the two phones out of it. Needs ffmpeg and a JDK on PATH.
setlocal
cd /d "%~dp0..\.."
ffmpeg -loglevel error -y -i phones\n95-8gb-photo\source\photo.png -vf "hqdn3d=2:1.5:0:0,scale=4000:4000:flags=lanczos+accurate_rnd+full_chroma_int,unsharp=7:7:0.7:5:5:0.0" phones\n95-8gb-photo\source\photo-4x.png || exit /b 1
java phones\n95-8gb-photo\MakeSkin.java
