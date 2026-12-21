@echo off
rem Builds the N79 photo skin from source\n79.webp (your own 1000x1957 picture of the white phone from the front):
rem turns it into a PNG, makes it upright, brings it to four pixels per phone pixel (a plain smooth enlargement), cuts the
rem ground away and blanks the screen. Needs ffmpeg and a JDK.
setlocal
cd /d "%~dp0..\.."
ffmpeg -loglevel error -y -i phones\n79-photo\source\n79.webp phones\n79-photo\source\n79.png || exit /b 1
if not exist out\skin mkdir out\skin
javac -encoding UTF-8 -d out\skin phones\CleanEdge.java phones\n79-photo\MakeSkinN79.java || exit /b 1
java -cp out\skin MakeSkinN79 || exit /b 1
