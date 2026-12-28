@echo off
setlocal EnableExtensions DisableDelayedExpansion
title Lee.pe - Firma local para Google Play
pushd "%~dp0" || exit /b 1
set "JAVA_HOME=%CD%\motor"
set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
set "PATH=%JAVA_HOME%\bin;%SystemRoot%\System32;%SystemRoot%"
set "JAVA_TOOL_OPTIONS="
set "_JAVA_OPTIONS="
set "JDK_JAVA_OPTIONS="
set "CLASSPATH="
set "RES=1"
if not exist "%JAVA_EXE%" goto incompleto
if not exist "%JAVA_HOME%\bin\keytool.exe" goto incompleto
if not exist "FirmaLeepe.jar" goto incompleto
if not exist "Leepe-sin-firmar.aab" goto incompleto
echo Lee.pe - Asistente portable para Windows x64
echo Motor local incluido. No hace falta instalar Java.
if /i "%~1"=="--verificar" goto verificar
"%JAVA_EXE%" -jar "FirmaLeepe.jar"
set "RES=%ERRORLEVEL%"
if not "%RES%"=="0" echo Revisa el aviso anterior. Se requiere Windows de 64 bits.
goto fin
:verificar
"%JAVA_EXE%" -jar "FirmaLeepe.jar" --verificar
set "RES=%ERRORLEVEL%"
goto fin
:incompleto
echo No se encontraron todos los archivos. Usa Extraer todo en el ZIP nuevo.
echo Abre la carpeta extraida y ejecuta Firmar-Leepe.cmd desde alli.
:fin
popd
if /i "%~1"=="--verificar" exit /b %RES%
echo.
pause
exit /b %RES%
