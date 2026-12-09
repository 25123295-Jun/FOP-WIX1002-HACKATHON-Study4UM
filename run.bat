@echo off
if not exist out mkdir out
echo Compiling Study4UM (package umstudyspot)...
javac -encoding UTF-8 -d out umstudyspot\*.java
if %errorlevel% neq 0 (
    echo Compilation failed. Make sure Java JDK 8/11/17 is installed and in your PATH.
    pause
    exit /b %errorlevel%
)
echo Starting Study4UM (Console + HTML Web Map)...
java -cp out umstudyspot.MainApp
pause
