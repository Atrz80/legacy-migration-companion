@echo off
setlocal EnableExtensions EnableDelayedExpansion
title Legacy Migration Companion - portable start (no admin)
cd /d "%~dp0"

rem ============================================================
rem  Legacy Migration Companion - PORTABLE Windows launcher
rem  Double-click this file. NO admin rights, NO installers,
rem  NO changes to the system PATH or the registry.
rem  Everything it downloads lives in ".companion-tools" next
rem  to this file, from official sources only, and every
rem  environment variable (JAVA_HOME, PATH, TESSDATA_PREFIX,
rem  OLLAMA_MODELS) exists only inside this console window.
rem  Delete the ".companion-tools" folder and it is all gone.
rem
rem  First run download sizes, only with your yes each time:
rem    Java 21 Temurin zip ~205 MB (skipped if Java 21+ present)
rem    Maven 3.9.11 zip     ~9 MB   (skipped if Maven present)
rem    Ollama zip           ~1.6-1.8 GB (optional, big: GPU libs)
rem    AI model             ~1 GB   (optional)
rem  Everything accepted: about 3 GB. Without Ollama/model:
rem  about 215 MB. Tesseract has no official portable build,
rem  so it is optional here (see step 4).
rem ============================================================

set "ZIP_URL=https://github.com/Atrz80/legacy-migration-companion/archive/refs/heads/main.zip"
set "APP_NAME=legacy-migration-companion"
set "MODEL=qwen2.5-coder:1.5b"
set "MAVEN_VERSION=3.9.11"
set "MAVEN_URL=https://archive.apache.org/dist/maven/maven-3/%MAVEN_VERSION%/binaries/apache-maven-%MAVEN_VERSION%-bin.zip"
set "JDK_URL=https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse"
set "OLLAMA_URL=https://github.com/ollama/ollama/releases/latest/download/ollama-windows-amd64.zip"
set "TOOLS_DIR=%~dp0.companion-tools"
set "TESSERACT_ARG="
set "OLLAMA_OK=0"

echo ============================================================
echo  Legacy Migration Companion - PORTABLE mode
echo  No admin, no installers, nothing touches your system.
echo  Downloads go to: "%TOOLS_DIR%"
echo  Nothing is downloaded without asking you first.
echo ============================================================
echo.

rem ------------------------------------------------------------
rem  1. Java 21+: system Java if present, else Temurin zip
rem ------------------------------------------------------------
echo [1/6] Checking Java 21 or newer...
call :check_java
if "!JAVA_OK!"=="1" goto java_done
rem Maybe a portable JDK from a previous run is already here.
call :find_portable_jdk
if defined PORTABLE_JDK (
    set "JAVA_HOME=!PORTABLE_JDK!"
    set "PATH=!PORTABLE_JDK!\bin;!PATH!"
    call :check_java
    if "!JAVA_OK!"=="1" goto java_done
)
echo   Java 21+ was not found on this PC.
echo   A portable Eclipse Temurin 21 zip (official Adoptium
echo   source, about 205 MB) can be downloaded into
echo   "%TOOLS_DIR%" - no install, no admin.
call :ask "Download portable Java 21 now?"
if not "!ANSWER!"=="Y" goto java_missing
if not exist "%TOOLS_DIR%" mkdir "%TOOLS_DIR%"
call :download "%JDK_URL%" "%TOOLS_DIR%\jdk21.zip"
if errorlevel 1 goto java_fail
call :unzip "%TOOLS_DIR%\jdk21.zip" "%TOOLS_DIR%\jdk21"
if errorlevel 1 goto java_fail
del /q "%TOOLS_DIR%\jdk21.zip" >nul 2>nul
call :find_portable_jdk
if not defined PORTABLE_JDK goto java_fail
set "JAVA_HOME=!PORTABLE_JDK!"
set "PATH=!PORTABLE_JDK!\bin;!PATH!"
call :check_java
if "!JAVA_OK!"=="1" goto java_done
goto java_fail
:java_missing
echo   Java 21+ is required to build and run the companion.
echo   Either say yes to the portable download, or install a
echo   JDK 21 yourself and double-click this file again.
goto fail
:java_fail
echo   Could not download or unpack portable Java.
echo   Check your internet connection and run this file again.
goto fail
:java_done
echo   OK: Java !JAVA_VER! (session only, system untouched)
echo.

rem ------------------------------------------------------------
rem  2. Maven: system Maven if present, else portable zip
rem ------------------------------------------------------------
echo [2/6] Checking Maven...
set "MVN_CMD="
where mvn >nul 2>nul
if not errorlevel 1 set "MVN_CMD=mvn"
if defined MVN_CMD goto maven_done
if exist "%TOOLS_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd" set "MVN_CMD=%TOOLS_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd"
if defined MVN_CMD goto maven_done
echo   Maven not found. Downloading portable Maven %MAVEN_VERSION%
echo   (official Apache archive, about 9 MB) into "%TOOLS_DIR%" ...
if not exist "%TOOLS_DIR%" mkdir "%TOOLS_DIR%"
call :download "%MAVEN_URL%" "%TOOLS_DIR%\maven.zip"
if errorlevel 1 goto maven_fail
call :unzip "%TOOLS_DIR%\maven.zip" "%TOOLS_DIR%"
if errorlevel 1 goto maven_fail
del /q "%TOOLS_DIR%\maven.zip" >nul 2>nul
if exist "%TOOLS_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd" set "MVN_CMD=%TOOLS_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd"
if not defined MVN_CMD goto maven_fail
:maven_done
echo   OK: Maven ready.
echo.
goto source_step
:maven_fail
echo   Could not download or unpack portable Maven.
echo   Check your internet connection and run this file again.
goto fail

rem ------------------------------------------------------------
rem  3. Source code: local checkout or GitHub ZIP (no Git)
rem ------------------------------------------------------------
:source_step
echo [3/6] Getting the companion code...
set "APP_DIR="
if exist "%~dp0pom.xml" if exist "%~dp0src" set "APP_DIR=%~dp0"
if defined APP_DIR (
    echo   Using the code next to this script: !APP_DIR!
    goto source_done
)
if exist "%~dp0%APP_NAME%\pom.xml" (
    set "APP_DIR=%~dp0%APP_NAME%"
    echo   Using the code already downloaded: !APP_DIR!
    goto source_done
)
echo   Downloading the ZIP from GitHub (no Git needed)...
call :download "%ZIP_URL%" "%~dp0%APP_NAME%.zip"
if errorlevel 1 goto source_fail
call :unzip "%~dp0%APP_NAME%.zip" "%~dp0"
if errorlevel 1 goto source_fail
del /q "%~dp0%APP_NAME%.zip" >nul 2>nul
if exist "%~dp0%APP_NAME%-main\pom.xml" ren "%~dp0%APP_NAME%-main" "%APP_NAME%"
if exist "%~dp0%APP_NAME%\pom.xml" set "APP_DIR=%~dp0%APP_NAME%"
if not defined APP_DIR goto source_fail
:source_done
echo   OK: code in !APP_DIR!
echo.
goto tesseract_step
:source_fail
echo   Could not download the code from GitHub.
echo   Check your internet connection and run this file again.
goto fail

rem ------------------------------------------------------------
rem  4. Tesseract OCR: optional, no official portable build
rem ------------------------------------------------------------
:tesseract_step
echo [4/6] Checking Tesseract OCR (reads your screen locally)...
where tesseract >nul 2>nul
if not errorlevel 1 goto tesseract_done
if exist "%TOOLS_DIR%\tesseract\tesseract.exe" (
    set TESSERACT_ARG=--companion.screen.tesseract-path="%TOOLS_DIR%\tesseract\tesseract.exe"
    if exist "%TOOLS_DIR%\tesseract\tessdata" set "TESSDATA_PREFIX=%TOOLS_DIR%\tesseract\tessdata"
    goto tesseract_done
)
if exist "%ProgramFiles%\Tesseract-OCR\tesseract.exe" (
    set TESSERACT_ARG=--companion.screen.tesseract-path="%ProgramFiles%\Tesseract-OCR\tesseract.exe"
    goto tesseract_done
)
echo   Tesseract was not found. It has no official portable
echo   Windows build (only an installer), and this launcher
echo   will not fetch binaries from unofficial mirrors.
echo   The companion will still start, but screen advice stays
echo   OFF until OCR is available - it will say so in the panel
echo   instead of guessing at your screen.
echo   To enable it later, either install Tesseract yourself
echo   or drop a portable copy into:
echo     "%TOOLS_DIR%\tesseract\"  (tesseract.exe + tessdata)
goto tesseract_end
:tesseract_done
echo   OK: Tesseract ready.
:tesseract_end
echo.

rem ------------------------------------------------------------
rem  5. Ollama + model: portable zip, rules-only fallback
rem ------------------------------------------------------------
echo [5/6] Checking Ollama (local AI)...
set "OLLAMA_CMD="
set "OLLAMA_MODELS=%TOOLS_DIR%\ollama-models"
where ollama >nul 2>nul
if not errorlevel 1 set "OLLAMA_CMD=ollama"
if not defined OLLAMA_CMD if exist "%TOOLS_DIR%\ollama\ollama.exe" set "OLLAMA_CMD=%TOOLS_DIR%\ollama\ollama.exe"
if defined OLLAMA_CMD goto ollama_present
echo   Ollama was not found. Without it the companion still
echo   works, but advice comes from the rule engine only
echo   (clearly labelled in the panel).
echo   The official portable zip from the ollama/ollama GitHub
echo   releases is big: about 1.6-1.8 GB (it bundles GPU libs).
call :ask "Download portable Ollama now?"
if not "!ANSWER!"=="Y" goto ollama_skip
if not exist "%TOOLS_DIR%" mkdir "%TOOLS_DIR%"
call :download "%OLLAMA_URL%" "%TOOLS_DIR%\ollama.zip"
if errorlevel 1 goto ollama_fail
call :unzip "%TOOLS_DIR%\ollama.zip" "%TOOLS_DIR%\ollama"
if errorlevel 1 goto ollama_fail
del /q "%TOOLS_DIR%\ollama.zip" >nul 2>nul
if exist "%TOOLS_DIR%\ollama\ollama.exe" set "OLLAMA_CMD=%TOOLS_DIR%\ollama\ollama.exe"
if not defined OLLAMA_CMD goto ollama_fail
goto ollama_present
:ollama_fail
echo   Could not download or unpack portable Ollama.
echo   Continuing with rules only.
goto ollama_end
:ollama_present
rem Start the server only if it is not already answering.
rem OLLAMA_MODELS keeps models inside .companion-tools, not
rem in your user profile. Note: if an Ollama you installed
rem yourself is already running, it keeps its own model folder.
curl.exe -s -o nul --max-time 3 http://localhost:11434/api/version
if not errorlevel 1 goto ollama_model
echo   Starting the Ollama server in the background...
if not exist "%OLLAMA_MODELS%" mkdir "%OLLAMA_MODELS%"
start "Ollama server (portable)" /min cmd /c "set OLLAMA_MODELS=%OLLAMA_MODELS%&& "!OLLAMA_CMD!" serve"
set /a OLLAMA_TRIES=0
:ollama_wait
timeout /t 2 /nobreak >nul
curl.exe -s -o nul --max-time 3 http://localhost:11434/api/version
if not errorlevel 1 goto ollama_model
set /a OLLAMA_TRIES+=1
if !OLLAMA_TRIES! LSS 15 goto ollama_wait
echo   Ollama server did not answer; continuing with rules only.
goto ollama_end
:ollama_model
"!OLLAMA_CMD!" list 2>nul | findstr /i /c:"%MODEL%" >nul
if not errorlevel 1 (
    set "OLLAMA_OK=1"
    echo   OK: Ollama running, model %MODEL% present.
    goto ollama_end
)
echo   Model %MODEL% is not downloaded yet (about 1 GB, CPU).
call :ask "Download the model now?"
if not "!ANSWER!"=="Y" (
    echo   Continuing without the model: rules only.
    goto ollama_end
)
"!OLLAMA_CMD!" pull %MODEL%
if errorlevel 1 (
    echo   Model download failed; continuing with rules only.
    goto ollama_end
)
set "OLLAMA_OK=1"
echo   OK: model %MODEL% ready.
goto ollama_end
:ollama_skip
echo   Continuing without Ollama: advice from rules only.
:ollama_end
echo.

rem ------------------------------------------------------------
rem  6. Build and start
rem ------------------------------------------------------------
echo [6/6] Building the companion (tests skipped here for speed;
echo       the full test suite runs in CI on GitHub)...
pushd "!APP_DIR!"
call "!MVN_CMD!" -q -DskipTests package
if errorlevel 1 (
    popd
    echo   Build failed. Read the Maven error above: it is usually
    echo   a network problem downloading dependencies. Fix that
    echo   and double-click this file again.
    goto fail
)
set "JAR="
for %%F in (target\legacy-migration-companion-*.jar) do (
    echo %%~nxF | findstr /i /c:".original" >nul
    if errorlevel 1 set "JAR=%%~fF"
)
if not defined JAR (
    popd
    echo   Build finished but no runnable jar was found in target\.
    goto fail
)
echo   OK: built !JAR!
echo.
echo ============================================================
echo  Starting the companion with screen watching ON.
echo  Panel: http://localhost:8090  (opens in your browser)
echo  Click "Float" in the panel for the always-on-top window,
echo  then code wherever you like - Codespaces, IDE, browser.
echo  Press Ctrl+C in this window to stop the companion.
echo  Portable reminder: delete "%TOOLS_DIR%"
echo  and every download from this launcher is gone.
echo ============================================================
echo.
rem Open the browser once the panel answers (background waiter).
start "" /min powershell -NoProfile -Command "for($i=0;$i -lt 60;$i++){ try { Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 http://localhost:8090 | Out-Null; Start-Process 'http://localhost:8090'; break } catch { Start-Sleep -Seconds 2 } }"
java -jar "!JAR!" --companion.screen.enabled=true !TESSERACT_ARG!
set "EXIT_CODE=!ERRORLEVEL!"
popd
echo.
echo Companion stopped (exit code !EXIT_CODE!).
pause
exit /b !EXIT_CODE!

rem ============================================================
rem  Subroutines
rem ============================================================

:ask
rem %~1 = question. Sets ANSWER to Y or N (default N).
set "ANSWER=N"
set /p "REPLY=%~1 [y/N] "
if /i "!REPLY!"=="y" set "ANSWER=Y"
if /i "!REPLY!"=="yes" set "ANSWER=Y"
exit /b 0

:check_java
rem Sets JAVA_OK=1 and JAVA_VER when java 21+ is on PATH.
set "JAVA_OK=0"
set "JAVA_VER="
where java >nul 2>nul
if errorlevel 1 exit /b 0
for /f "tokens=3" %%V in ('java -version 2^>^&1 ^| findstr /i /c:"version"') do set "JAVA_VER=%%~V"
if not defined JAVA_VER exit /b 0
for /f "tokens=1,2 delims=." %%A in ("!JAVA_VER!") do (
    set "JAVA_MAJOR=%%A"
    if "%%A"=="1" set "JAVA_MAJOR=%%B"
)
if !JAVA_MAJOR! GEQ 21 set "JAVA_OK=1"
exit /b 0

:find_portable_jdk
rem Sets PORTABLE_JDK to the folder holding bin\java.exe under
rem .companion-tools\jdk21 (the Temurin zip wraps everything
rem in a jdk-21... folder).
set "PORTABLE_JDK="
if exist "%TOOLS_DIR%\jdk21\bin\java.exe" set "PORTABLE_JDK=%TOOLS_DIR%\jdk21"
if defined PORTABLE_JDK exit /b 0
for /d %%D in ("%TOOLS_DIR%\jdk21\jdk-21*") do (
    if exist "%%D\bin\java.exe" set "PORTABLE_JDK=%%D"
)
exit /b 0

:download
rem %~1 = URL, %~2 = destination file. curl.exe ships with Windows.
curl.exe -L --fail --progress-bar -o "%~2" "%~1"
exit /b !ERRORLEVEL!

:unzip
rem %~1 = zip file, %~2 = destination folder. tar.exe ships with
rem Windows 10/11 and reads zip; PowerShell Expand-Archive is
rem the fallback (a -Command, so no execution-policy change).
if not exist "%~2" mkdir "%~2"
where tar >nul 2>nul
if not errorlevel 1 (
    tar -xf "%~1" -C "%~2"
    if not errorlevel 1 exit /b 0
)
powershell -NoProfile -Command "Expand-Archive -LiteralPath '%~1' -DestinationPath '%~2' -Force"
exit /b !ERRORLEVEL!

:fail
echo.
echo Stopped. Nothing was changed beyond what you approved above.
pause
exit /b 1
