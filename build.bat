@echo off
rem Compiles nokiaemu into out\classes. Needs a JDK 21 (javac) on PATH.
setlocal
cd /d "%~dp0"
where javac >nul 2>nul || (echo javac was not found. Install JDK 21 and put it on PATH. & exit /b 1)
if exist out\classes rmdir /s /q out\classes
mkdir out\classes
dir /s /b app\src\*.java > out\sources.txt
javac -nowarn -encoding UTF-8 --release 21 -d out\classes @out\sources.txt || exit /b 1
echo Built out\classes
