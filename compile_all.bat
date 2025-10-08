@echo off
javac --release 21 -d target\classes @sources.txt
if %ERRORLEVEL% neq 0 exit /b %ERRORLEVEL%

echo Compilation finished.
