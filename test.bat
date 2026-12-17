@echo off
rem Builds and runs the unit tests. Run from anywhere; it changes to the repository root.
setlocal
cd /d "%~dp0"
call "%~dp0build.bat" || exit /b 1
if exist out\test-classes rmdir /s /q out\test-classes
mkdir out\test-classes
javac -nowarn -encoding UTF-8 --release 21 -cp out\classes -sourcepath app\test -d out\test-classes app\test\nokiaemu\TestMain.java || exit /b 1
java -cp out\classes;out\test-classes nokiaemu.TestMain
