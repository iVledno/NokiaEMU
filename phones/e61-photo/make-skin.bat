@echo off
rem Builds the E61 photo skin from source\e61.webp (your own 1280x1920 picture of the phone upright): turns it
rem into a PNG, brings it to four pixels per phone pixel (a plain smooth enlargement, the picture is large
rem enough), cuts the phone out along its measured outline and blanks the screen. Needs ffmpeg and a JDK.
setlocal
cd /d "%~dp0..\.."
ffmpeg -loglevel error -y -i phones\e61-photo\source\e61.webp phones\e61-photo\source\e61.png || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\e61-photo\MakeSkinE61.java || exit /b 1
java -cp out\skin MakeSkinE61
