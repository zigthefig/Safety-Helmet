@echo off
echo ==================================================
echo      Smart Helmet App - Launcher
echo ==================================================
echo.

IF NOT EXIST "local.properties" (
    echo [ERROR] local.properties not found.
    echo Please open this project in Android Studio at least once.
    pause
    exit /b
)

echo [INFO] Attempting to install Debug APK on device...
call gradlew.bat installDebug

IF %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Build Failed! 
    echo Possible reasons:
    echo 1. Java Version mismatch (You need Java 17+)
    echo 2. Device not connected/authorized
    echo.
    echo Please just open Android Studio and click the Green Play Button.
    pause
) ELSE (
    echo.
    echo [SUCCESS] App installed! Look at your phone.
    pause
)
