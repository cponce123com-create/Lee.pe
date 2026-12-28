@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "JAVA_EXE="
if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_EXE=%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-21*" "%ProgramFiles%\Microsoft\jdk-21*" "%ProgramFiles%\Java\jdk-21*") do if exist "%%~fD\bin\java.exe" set "JAVA_EXE=%%~fD\bin\java.exe"
if not defined JAVA_EXE set "JAVA_EXE=java.exe"
if /i "%~1"=="--verificar" goto verificar
"%JAVA_EXE%" -version >nul 2>&1
if errorlevel 1 (
 echo Instala JDK 21 para Windows. Consulta EMPIEZA-AQUI.txt.
 echo Cierra esta ventana y vuelve a abrir el asistente despues de instalarlo.
 goto fin
)
"%JAVA_EXE%" -jar "FirmaLeepe.jar"
if errorlevel 1 echo Si Java no puede iniciar, comprueba que tienes instalado JDK 21.
:fin
popd
pause
exit /b
:verificar
"%JAVA_EXE%" -jar "FirmaLeepe.jar" --verificar
set "RES=%ERRORLEVEL%"
popd
exit /b %RES%
