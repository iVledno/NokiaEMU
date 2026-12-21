@echo off
rem Builds the N86 8MP photo skin from source\n86.webp (your own 906x2000 picture of the black phone slid open):
rem turns it into a PNG, makes it upright, brings it to four pixels per phone pixel (a plain smooth enlargement), cuts the
rem ground away and blanks the screen. Needs ffmpeg and a JDK.
setlocal
cd /d "%~dp0..\.."
ffmpeg -loglevel error -y -i phones\n86-photo\source\n86.webp phones\n86-photo\source\n86.png || exit /b 1
if not exist out\skin mkdir out\skin
javac -encoding UTF-8 -d out\skin phones\CleanEdge.java phones\n86-photo\MakeSkinN86.java || exit /b 1
java -cp out\skin MakeSkinN86 || exit /b 1
