@echo off
setlocal EnableExtensions
chcp 65001 >nul
cd /d "%~dp0"
set "ROOT=%CD%"
set "BUILD_EXIT_CODE=0"
if /i "%~1"=="--no-pause" set "NOPAUSE=1"

echo.
echo ============================================================
echo   倾读 · 正式版 APK 一键构建
echo ============================================================
echo.

rem ---------- 1. 检查 Java ----------
set "JAVA_EXE=java.exe"
set "KEYTOOL=keytool.exe"
set "JAVA_CANDIDATE=%JAVA_HOME%"
set "JAVA_HOME="
for /f "delims=" %%J in ('powershell -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\scripts\find-jdk17.ps1" -Candidate "%JAVA_CANDIDATE%" 2^>nul') do set "JAVA_HOME=%%J"
if not defined JAVA_HOME goto :no_java
if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if exist "%JAVA_HOME%\bin\keytool.exe" set "KEYTOOL=%JAVA_HOME%\bin\keytool.exe"
set "PATH=%JAVA_HOME%\bin;%PATH%"
"%JAVA_EXE%" -version >nul 2>&1
if errorlevel 1 goto :no_java
echo [1/5] Java 环境正常

rem ---------- 2. 检查 Android SDK ----------
set "SDK_DIR="
if exist "%ROOT%\local.properties" for /f "usebackq tokens=1,* delims==" %%A in ("%ROOT%\local.properties") do (
    if /i "%%A"=="sdk.dir" for /f "tokens=*" %%C in ("%%B") do set "SDK_DIR=%%C"
)
if defined SDK_DIR for %%I in ("%SDK_DIR%") do set "SDK_DIR=%%~fI"
if defined SDK_DIR if exist "%SDK_DIR%" goto :sdk_found
set "SDK_DIR="
if defined ANDROID_HOME if exist "%ANDROID_HOME%" set "SDK_DIR=%ANDROID_HOME%"
if defined SDK_DIR goto :sdk_found
if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%" set "SDK_DIR=%ANDROID_SDK_ROOT%"
if defined SDK_DIR goto :sdk_found
if defined LOCALAPPDATA if exist "%LOCALAPPDATA%\Android\Sdk" set "SDK_DIR=%LOCALAPPDATA%\Android\Sdk"
if defined SDK_DIR goto :sdk_found
if not defined SDK_DIR goto :no_sdk
:sdk_found
for %%I in ("%SDK_DIR%") do set "SDK_DIR=%%~fI"
if not exist "%SDK_DIR%" goto :no_sdk
set "ANDROID_HOME=%SDK_DIR%"
set "ANDROID_SDK_ROOT=%SDK_DIR%"
if not exist "%SDK_DIR%\platforms\android-35" echo [提示] 未检测到 Android 35 平台，Gradle 可能会报错
echo [2/5] Android SDK: %SDK_DIR%

rem ---------- 3. 准备签名证书 ----------
set "STORE_FILE=keystore/qingdu-release.jks"
if exist "%ROOT%\keystore.properties" goto :signing_ready
if exist "%ROOT%\%STORE_FILE%" goto :orphan_keystore

if not exist "%ROOT%\keystore" mkdir "%ROOT%\keystore"
for /f "usebackq delims=" %%P in (`powershell -NoProfile -ExecutionPolicy Bypass -Command "[guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')"`) do set "STORE_PASSWORD=%%P"
if not defined STORE_PASSWORD goto :keygen_failed

echo [3/5] 首次构建，正在生成发布签名证书...
"%KEYTOOL%" -genkeypair -noprompt -keystore "%ROOT%\%STORE_FILE%" -storetype PKCS12 -storepass "%STORE_PASSWORD%" -keypass "%STORE_PASSWORD%" -alias qingdu -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Qingdu Reader, OU=Personal, O=Qingdu, L=Local, ST=Local, C=CN" >nul 2>nul
if errorlevel 1 goto :keygen_failed

> "%ROOT%\keystore.properties" echo storeFile=keystore/qingdu-release.jks
>> "%ROOT%\keystore.properties" echo storePassword=%STORE_PASSWORD%
>> "%ROOT%\keystore.properties" echo keyAlias=qingdu
>> "%ROOT%\keystore.properties" echo keyPassword=%STORE_PASSWORD%
set "STORE_PASSWORD="
echo       签名证书已生成，请妥善备份 keystore 目录与 keystore.properties
goto :build

:signing_ready
if not exist "%ROOT%\%STORE_FILE%" goto :missing_keystore
echo [3/5] 已找到发布签名配置

rem ---------- 4. 构建 Release ----------
:build
echo [4/5] 正在执行 Release 构建...
call "%ROOT%\gradlew.bat" :app:assembleRelease --console=plain
if errorlevel 1 goto :build_failed

rem ---------- 5. 校验并归档 APK ----------
set "APK=%ROOT%\app\build\outputs\apk\release\app-release.apk"
if not exist "%APK%" goto :unsigned_apk

set "VERSION=1.0.0"
for /f "tokens=3" %%V in ('findstr /c:"versionName = " "%ROOT%\app\build.gradle.kts"') do set "VERSION=%%V"
set "VERSION=%VERSION:"=%"
if not exist "%ROOT%\dist" mkdir "%ROOT%\dist"
set "DIST_FILE=%ROOT%\dist\qingdu-v%VERSION%-release.apk"
copy /y "%APK%" "%DIST_FILE%" >nul
if errorlevel 1 goto :copy_failed
echo [5/5] 已生成：%DIST_FILE%

set "APKSIGNER="
for /f "delims=" %%D in ('dir /b /ad /o-n "%SDK_DIR%\build-tools" 2^>nul') do (
    if not defined APKSIGNER if exist "%SDK_DIR%\build-tools\%%D\apksigner.bat" set "APKSIGNER=%SDK_DIR%\build-tools\%%D\apksigner.bat"
)
if defined APKSIGNER (
    call "%APKSIGNER%" verify --min-sdk-version 23 "%DIST_FILE%" >nul 2>&1
    if errorlevel 1 goto :verify_failed
    echo       签名校验通过（v1 + v2）
) else (
    echo       [提示] 未找到 apksigner，跳过签名校验
)

echo.
echo ------------------------------------------------------------
echo   APK: %DIST_FILE%
echo SHA-256:
certutil -hashfile "%DIST_FILE%" SHA256 | findstr /r "^[0-9a-fA-F][0-9a-fA-F]*$"
echo ------------------------------------------------------------
echo   提示：升级已安装应用时，请始终使用同一份签名证书。
echo.
goto :finish

:no_java
echo [错误] 未找到可用的 Java。请安装 JDK 17 或更高版本，并配置 JAVA_HOME。
goto :fail
:no_sdk
echo [错误] 未找到 Android SDK。请在 local.properties 中配置 sdk.dir，或设置 ANDROID_HOME。
goto :fail
:keygen_failed
echo [错误] 发布签名证书生成失败。请检查 JDK 的 keytool 是否可用。
goto :fail
:orphan_keystore
echo [错误] 已存在 keystore 证书，但缺少 keystore.properties 密码文件。
echo        为避免覆盖已有证书，请恢复该文件后重试。
goto :fail
:missing_keystore
echo [错误] keystore.properties 指向的证书不存在，请检查 storeFile 配置。
goto :fail
:build_failed
echo.
echo [错误] Release 构建失败，请查看上方 Gradle 输出。
goto :fail
:unsigned_apk
echo [错误] 未找到已签名的 app-release.apk，构建产物可能未正确签名。
goto :fail
:copy_failed
echo [错误] APK 复制到 dist 目录失败，请检查文件占用或磁盘空间。
goto :fail
:verify_failed
echo [错误] APK 签名校验失败，请勿分发该文件。
goto :fail

:fail
set "BUILD_EXIT_CODE=1"
:finish
if not defined NOPAUSE pause
endlocal & exit /b %BUILD_EXIT_CODE%
