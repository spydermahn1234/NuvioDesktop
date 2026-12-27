@echo off
rem Prove It (scripts\prove\README.md): reads Nuvio's log and marks the checks of TESTING.md that it proves.
rem   prove.cmd          marks them, saves that on Spyder, and opens the page
rem   prove.cmd build    the same without the page: build.cmd calls it after its pull
rem   prove.cmd look     only the page; nothing is marked
rem It always ends well: a build must not stop because of it.
setlocal
if "%ROOT%"=="" set ROOT=D:\NuvioBuild
if not exist "%JAVA_HOME%\bin\java.exe" set JAVA_HOME=%ROOT%\tools\jdk21
set SAVE=--push
if /i "%1"=="look" set SAVE=
"%JAVA_HOME%\bin\java.exe" -Dstdout.encoding=UTF-8 "%~dp0Prove.java" --repo "%~dp0..\.." --data "%ROOT%\out\Nuvio\data" --out "%ROOT%\prove.html" %SAVE%
if /i not "%1"=="build" if exist "%ROOT%\prove.html" start "" "%ROOT%\prove.html"
exit /b 0
