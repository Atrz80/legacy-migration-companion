@echo off
setlocal EnableExtensions EnableDelayedExpansion
title Legacy Migration Companion - one-click start
cd /d "%~dp0"

rem ============================================================
rem  Legacy Migration Companion - Windows one-click launcher
rem  Double-click this file. No admin rights and no PowerShell
rem  execution-policy changes are needed: this is a plain .bat.
rem  It checks Java, Maven, the source code, Tesseract and
rem  Ollama, asks before installing anything, builds the app
rem  and starts it with screen watching enabled.
rem ============================================================

set "REPO_URL=https://github.com/Atrz80/legacy-migration-companion.git"
set "ZIP_URL=https://github.com/Atrz80/legacy-migration-companion/archive/refs/heads/main.zip"
set "APP_NAME=legacy-migration-companion"
set "MODEL=qwen2.5-coder:1.5b"
set "MAVEN_VERSION=3.9.11"
set "MAVEN_URL=https://archive.apache.org/dist/maven/maven-3/%MAVEN_VERSION%/binaries/apache-maven-%MAVEN_VERSION%-bin.zip"
set "TOOLS_DIR=%~dp0.companion-tools"
set "TESSERACT_ARG="
set "OLLAMA_OK=0"

echo ============================================================
echo  Legacy Migration Companion
echo  One click: check tools, get the code, build, start.
echo  Nothing is installed without asking you first.
echo ============================================================
echo.

rem ------------------------------------------------------------
rem  1. Java 21+
rem ------------------------------------------------------------
echo [1/6] Checking Java 21 or newer...
call :check_java
if "!JAVA_OK!"=="1" goto java_done
echo   Java 21+ was not found on PATH.
where winget >nul 2>nul
if errorlevel 1 goto java_no_winget
call :ask "Install Microsoft OpenJDK 21 with winget now?"
if "!ANSWER!"=="Y" goto java_install
goto java_missing
:java_install
echo   Installing Microsoft OpenJDK 21 via winget...
winget install -e --id Microsoft.OpenJDK.21 --accept-source-agreements --accept-package-agreements
call :find_java_home
call :check_java
if "!JAVA_OK!"=="1" goto java_done
echo   Java was installed but is not visible in this window yet.
echo   Close this window and double-click start-companion.bat again.
goto fail
:java_no_winget
echo   winget is not available on this PC, so I cannot install Java for you.
:java_missing
echo   Please install a JDK 21 (for example Microsoft OpenJDK 21 or
echo   Eclipse Temurin 21), make sure "java -version" works in a new
echo   Command Prompt, then double-click this file again.
goto fail
:java_done
echo   OK: Java !JAVA_VER!
echo.

rem ------------------------------------------------------------
rem  2. Maven (portable download if missing, no admin needed)
rem ------------------------------------------------------------
echo [2/6] Checking Maven...
set "MVN_CMD="
where mvn >nul 2>nul
if not errorlevel 1 set "MVN_CMD=mvn"
if defined MVN_CMD goto maven_done
if exist "%TOOLS_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd" set "MVN_CMD=%TOOLS_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd"
if defined MVN_CMD goto maven_done
echo   Maven not found. Downloading a portable copy (no admin, no install)
echo   into "%TOOLS_DIR%" ...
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
echo   Check your internet connection, or install Maven yourself and
echo   make sure "mvn -version" works, then run this file again.
goto fail

rem ------------------------------------------------------------
rem  3. Source code: local checkout, git clone/pull, or ZIP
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
    where git >nul 2>nul
    if not errorlevel 1 if exist "!APP_DIR!\.git" (
        echo   Updating existing checkout with git pull...
        git -C "!APP_DIR!" pull --ff-only
        if errorlevel 1 echo   git pull did not complete; continuing with the code already on disk.
    )
    goto source_done
)
where git >nul 2>nul
if errorlevel 1 goto source_zip
echo   Cloning %REPO_URL% ...
git clone "%REPO_URL%" "%~dp0%APP_NAME%"
if errorlevel 1 goto source_zip
set "APP_DIR=%~dp0%APP_NAME%"
goto source_done
:source_zip
echo   Git not available or clone failed. Downloading the ZIP from GitHub...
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
echo   Check your internet connection and run this file again, or clone
echo   %REPO_URL% yourself and put this .bat inside that folder.
goto fail

rem ------------------------------------------------------------
rem  4. Tesseract OCR (needed to read your screen)
rem ------------------------------------------------------------
:tesseract_step
echo [4/6] Checking Tesseract OCR (reads your screen locally)...
where tesseract >nul 2>nul
if not errorlevel 1 goto tesseract_done
if exist "%ProgramFiles%\Tesseract-OCR\tesseract.exe" (
    set TESSERACT_ARG=--companion.screen.tesseract-path="%ProgramFiles%\Tesseract-OCR\tesseract.exe"
    goto tesseract_done
)
echo   Tesseract was not found. Without it the companion cannot read
echo   your screen, so screen advice will not work.
where winget >nul 2>nul
if errorlevel 1 goto tesseract_skip
call :ask "Install Tesseract OCR with winget now?"
if not "!ANSWER!"=="Y" goto tesseract_skip
winget install -e --id UB-Mannheim.TesseractOCR --accept-source-agreements --accept-package-agreements
if exist "%ProgramFiles%\Tesseract-OCR\tesseract.exe" set TESSERACT_ARG=--companion.screen.tesseract-path="%ProgramFiles%\Tesseract-OCR\tesseract.exe"
where tesseract >nul 2>nul
if not errorlevel 1 goto tesseract_done
if defined TESSERACT_ARG goto tesseract_done
echo   Tesseract install did not become visible; continuing without OCR.
goto tesseract_end
:tesseract_skip
echo   Continuing without Tesseract: the panel will open, but screen
echo   watching will report that OCR is unavailable.
goto tesseract_end
:tesseract_done
echo   OK: Tesseract ready.
:tesseract_end
echo.

rem ------------------------------------------------------------
rem  5. Ollama + model (local AI; rules-only fallback without it)
rem ------------------------------------------------------------
echo [5/6] Checking Ollama (local AI)...
set "OLLAMA_CMD="
where ollama >nul 2>nul
if not errorlevel 1 set "OLLAMA_CMD=ollama"
if not defined OLLAMA_CMD if exist "%LOCALAPPDATA%\Programs\Ollama\ollama.exe" set "OLLAMA_CMD=%LOCALAPPDATA%\Programs\Ollama\ollama.exe"
if defined OLLAMA_CMD goto ollama_present
echo   Ollama was not found. Without it the companion still works,
echo   but advice comes from the rule engine only (clearly labelled).
where winget >nul 2>nul
if errorlevel 1 goto ollama_skip
call :ask "Install Ollama with winget now?"
if not "!ANSWER!"=="Y" goto ollama_skip
winget install -e --id Ollama.Ollama --accept-source-agreements --accept-package-agreements
where ollama >nul 2>nul
if not errorlevel 1 set "OLLAMA_CMD=ollama"
if not defined OLLAMA_CMD if exist "%LOCALAPPDATA%\Programs\Ollama\ollama.exe" set "OLLAMA_CMD=%LOCALAPPDATA%\Programs\Ollama\ollama.exe"
if not defined OLLAMA_CMD (
    echo   Ollama was installed but is not visible in this window yet.
    echo   Continuing with rules only; next run will pick it up.
    goto ollama_end
)
:ollama_present
rem Make sure the Ollama server answers; start it minimized if not.
curl.exe -s -o nul --max-time 3 http://localhost:11434/api/version
if not errorlevel 1 goto ollama_model
echo   Starting the Ollama server in the background...
start "Ollama server" /min "!OLLAMA_CMD!" serve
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
echo   Model %MODEL% is not downloaded yet (about 1 GB, runs on CPU).
call :ask "Download the model now?"
if not "!ANSWER!"=="Y" (
    echo   Continuing without the model: advice will come from rules only.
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
echo   Continuing without Ollama: advice will come from rules only.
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
    echo   Build failed. Read the Maven error above: it is usually a
    echo   network problem downloading dependencies, or a JDK that is
    echo   not really 21+. Fix that and double-click this file again.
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

:find_java_home
rem After a winget JDK install, PATH in this window is stale: look in
rem the usual install folders and prepend the newest JDK 21+ found.
for /d %%D in ("%ProgramFiles%\Microsoft\jdk-21*" "%ProgramFiles%\Eclipse Adoptium\jdk-21*" "%ProgramFiles%\Java\jdk-21*") do (
    if exist "%%D\bin\java.exe" (
        set "JAVA_HOME=%%D"
        set "PATH=%%D\bin;!PATH!"
    )
)
exit /b 0

:download
rem %~1 = URL, %~2 = destination file. Uses curl.exe shipped with Windows.
curl.exe -L --fail --progress-bar -o "%~2" "%~1"
exit /b !ERRORLEVEL!

:unzip
rem %~1 = zip file, %~2 = destination folder. tar.exe ships with
rem Windows 10/11 and reads zip; PowerShell Expand-Archive is the
rem fallback (a -Command, so no execution-policy change is needed).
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
