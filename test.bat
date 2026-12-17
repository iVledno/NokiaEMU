@echo off
rem Builds and runs the unit tests. Run from anywhere; it changes to the repository root.
setlocal
cd /d "%~dp0"
call build.bat || exit /b 1
if exist out\test-classes rmdir /s /q out\test-classes
mkdir out\test-classes
dir /s /b app\test\*.java > out\test-sources.txt
javac -nowarn -encoding UTF-8 --release 21 -cp out\classes -d out\test-classes @out\test-sources.txt || exit /b 1
java -cp out\classes;out\test-classes nokiaemu.TestMain
