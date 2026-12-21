@echo off
rem Builds the 6210 Navigator photo skin from source\6210.webp (your own 1537x2000 picture of the phone slid
rem open on a white ground): turns it into a PNG, brings it to four pixels per phone pixel (a plain smooth
rem enlargement), cuts the ground and its shadow away and blanks the screen. Needs ffmpeg and a JDK.
setlocal
cd /d "%~dp0..\.."
ffmpeg -loglevel error -y -i phones\6210n-photo\source\6210.webp phones\6210n-photo\source\6210.png || exit /b 1
if not exist out\skin mkdir out\skin
javac -d out\skin phones\6210n-photo\MakeSkin6210N.java || exit /b 1
java -cp out\skin MakeSkin6210N
