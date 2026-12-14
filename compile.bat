@echo off
rem Compile all java sources (JDK8) - output to classes directory
cd /d "%~dp0"
if not exist classes mkdir classes
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -cp "lib\mysql-connector-java-8.0.33.jar" -d classes @sources.txt
del sources.txt
echo Compile done. Run: run.bat
pause
