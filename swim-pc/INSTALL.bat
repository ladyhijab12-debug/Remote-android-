@echo off
setlocal
title Swim - PC to Watch
cd /d "%~dp0"
if not exist "Swim-Watch.apk" goto noapk
if exist "platform-tools\adb.exe" goto ready
echo [1/4] Telechargement ADB (Google)...
curl.exe -fL -o pt.zip https://dl.google.com/android/repository/platform-tools-latest-windows.zip
if errorlevel 1 goto noadb
tar.exe -xf pt.zip
if not exist "platform-tools\adb.exe" goto noadb
del pt.zip
:ready
set "ADB=platform-tools\adb.exe"
"%ADB%" start-server
echo.
:askip
set "IP="
set /p "IP=[2/4] IP (192.168.x.x): "
if not defined IP goto askip
:pair
echo.
echo [3/4] PAIR NEW DEVICE
echo    Deja fait sur ce PC ? Appuyer sur ENTREE.
set "PP="
set "CODE="
set /p "PP=   PORT PAIR (5): "
if not defined PP goto connect
set /p "CODE=   CODE (6): "
"%ADB%" pair %IP%:%PP% %CODE% > result.txt 2>&1
type result.txt
findstr /c:"Successfully paired" result.txt >nul
if not errorlevel 1 goto connect
echo *** PAIR ERROR - nouveau code ***
goto pair
:connect
echo.
echo [4/4] WIRELESS DEBUGGING
set "CP="
set /p "CP=   PORT CONNECT (5): "
"%ADB%" connect %IP%:%CP% > result.txt 2>&1
type result.txt
findstr /c:"connected to" result.txt >nul
if not errorlevel 1 goto install
echo *** CONNECT ERROR - verifier le port, ou refaire PAIR ***
goto pair
:install
echo.
echo Installation...
"%ADB%" -s %IP%:%CP% install -r Swim-Watch.apk > result.txt 2>&1
type result.txt
findstr /c:"Success" result.txt >nul
if errorlevel 1 goto bad
echo Autorisations...
set "W=%ADB% -s %IP%:%CP% shell"
set "APP=com.remote.swim"
%W% pm grant %APP% android.permission.BODY_SENSORS >nul 2>&1
%W% pm grant %APP% android.permission.ACTIVITY_RECOGNITION >nul 2>&1
%W% pm grant %APP% android.permission.POST_NOTIFICATIONS >nul 2>&1
%W% appops set %APP% SYSTEM_ALERT_WINDOW allow >nul 2>&1
%W% appops set %APP% TURN_SCREEN_ON allow >nul 2>&1
%W% appops set %APP% USE_FULL_SCREEN_INTENT allow >nul 2>&1
%W% am start -n %APP%/com.remote.swim.wear.MainActivity >nul 2>&1
echo.
echo ===== OK : INSTALLATION REUSSIE =====
goto end
:bad
echo *** INSTALL ERROR - envoyer une photo ***
goto end
:noapk
echo *** Swim-Watch.apk introuvable : EXTRACT ALL d'abord ***
goto end
:noadb
echo *** Telechargement ADB impossible - verifier internet ***
:end
echo.
pause
