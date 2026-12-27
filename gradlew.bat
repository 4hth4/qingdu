@rem Gradle startup script for Windows
@echo off
setlocal
set DIRNAME=%~dp0
if "%DIRNAME%"=="" set DIRNAME=.
set APP_BASE_NAME=%~n0
set APP_HOME=%DIRNAME%
call :configureAndroidSdk
call :configureJava
if errorlevel 1 exit /b 1
set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if not exist "%JAVA_EXE%" (
    echo ERROR: JAVA_HOME points to an invalid directory. 1>&2
    exit /b 1
)
set "PATH=%JAVA_HOME%\bin;%PATH%"
goto execute
:execute
"%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%APP_BASE_NAME%" -classpath "%APP_HOME%\gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
:end
if %ERRORLEVEL% equ 0 goto mainEnd
:fail
exit /b 1
:mainEnd
endlocal & exit /b 0

:configureJava
set "JAVA_CANDIDATE="
if defined JAVA_HOME set "JAVA_CANDIDATE=%JAVA_HOME:"=%"
set "JAVA_HOME="
for /f "delims=" %%J in ('powershell -NoProfile -ExecutionPolicy Bypass -File "%APP_HOME%scripts\find-jdk17.ps1" -Candidate "%JAVA_CANDIDATE%" 2^>nul') do set "JAVA_HOME=%%J"
if not defined JAVA_HOME (
    echo ERROR: JDK 17 or newer was not found. Install a JDK or set JAVA_HOME.
    exit /b 1
)
if not exist "%JAVA_HOME%\bin\java.exe" (
    echo ERROR: JAVA_HOME points to an invalid directory.
    exit /b 1
)
exit /b 0

:configureAndroidSdk
set "SDK_CANDIDATE="
if exist "%APP_HOME%local.properties" for /f "usebackq tokens=1,* delims==" %%A in ("%APP_HOME%local.properties") do (
    if /i "%%A"=="sdk.dir" set "SDK_CANDIDATE=%%B"
)
if defined SDK_CANDIDATE for %%I in ("%SDK_CANDIDATE%") do set "SDK_CANDIDATE=%%~fI"
if defined SDK_CANDIDATE if exist "%SDK_CANDIDATE%" goto sdkFound
set "SDK_CANDIDATE="
if defined ANDROID_HOME if exist "%ANDROID_HOME%" set "SDK_CANDIDATE=%ANDROID_HOME%"
if defined SDK_CANDIDATE goto sdkFound
if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%" set "SDK_CANDIDATE=%ANDROID_SDK_ROOT%"
if defined SDK_CANDIDATE goto sdkFound
if defined LOCALAPPDATA if exist "%LOCALAPPDATA%\Android\Sdk" set "SDK_CANDIDATE=%LOCALAPPDATA%\Android\Sdk"
if defined SDK_CANDIDATE goto sdkFound
if exist "D:\Android\Sdk" set "SDK_CANDIDATE=D:\Android\Sdk"
if not defined SDK_CANDIDATE exit /b 0

:sdkFound
for %%I in ("%SDK_CANDIDATE%") do set "SDK_CANDIDATE=%%~fI"
set "ANDROID_HOME=%SDK_CANDIDATE%"
set "ANDROID_SDK_ROOT=%SDK_CANDIDATE%"
exit /b 0
