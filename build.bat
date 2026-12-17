@echo off
rem Compiles nokiaemu into out\classes. Needs a JDK 21 (javac) on PATH.
setlocal enabledelayedexpansion
cd /d "%~dp0"
where javac >nul 2>nul || (echo javac was not found. Install JDK 21 and put it on PATH. & exit /b 1)
if exist out\classes rmdir /s /q out\classes
mkdir out\classes
rem every source file, as a relative path with forward slashes (the folder name may contain spaces)
pushd app\src
(for /r %%f in (*.java) do @(set "p=%%f" & set "p=!p:%CD%\=!" & echo app/src/!p:\=/!)) > ..\..\out\sources.txt
popd
javac -nowarn -encoding UTF-8 --release 21 -d out\classes @out\sources.txt || exit /b 1
echo Built out\classes
