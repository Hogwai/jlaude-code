@echo off
setlocal enabledelayedexpansion

set "SCRIPT_DIR=%~dp0"
set "BINARY=%SCRIPT_DIR%app\build\native\nativeCompile\jlaude.exe"

if "%~1"=="build" goto :build

if exist "%BINARY%" goto :run

:build
REM Use GRAALVM_HOME if set and valid, otherwise fall back to JAVA_HOME
if defined GRAALVM_HOME (
    if exist "%GRAALVM_HOME%\bin\native-image.cmd" (
        set "JAVA_HOME=%GRAALVM_HOME%"
        goto :dobuild
    )
)
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\native-image.cmd" (
        goto :dobuild
    )
)
echo GraalVM not found. Set JAVA_HOME to a GraalVM installation:
echo   set JAVA_HOME=C:\path\to\graalvm-jdk-25
echo Or install with: winget install Oracle.GraalVM.JDK.25
exit /b 1

:dobuild
set "GRAALVM_HOME=!JAVA_HOME!"
echo Building native binary with JAVA_HOME=!JAVA_HOME!
call "%SCRIPT_DIR%gradlew.bat" nativeCompile --no-configuration-cache "-Dorg.gradle.java.home=!JAVA_HOME!"
if errorlevel 1 (
    echo Build failed.
    exit /b 1
)
echo Binary ready at: %BINARY%
if "%~1"=="build" exit /b 0

:run
"%BINARY%" %*
