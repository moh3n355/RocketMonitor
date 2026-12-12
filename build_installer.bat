@echo off
rem Double-click to build Output\RocketMonitor-Setup.exe
cd /d "%~dp0"

python --version >nul 2>&1
if errorlevel 1 (
  echo Python was not found. Install it from python.org, tick "Add to PATH", then run this again.
  goto fail
)
python -m pip install --upgrade pyinstaller pyinstaller-hooks-contrib PySide6
if errorlevel 1 goto fail

if exist build rmdir /s /q build
if exist dist rmdir /s /q dist
if exist RocketMonitor.spec del RocketMonitor.spec
python -m PyInstaller --noconfirm --clean --onedir --noconsole --name RocketMonitor --icon rocket.ico RocketMonitor.py
if errorlevel 1 goto fail

if not exist redist mkdir redist
if not exist redist\vc_redist.x64.exe curl -fL -o redist\vc_redist.x64.exe https://aka.ms/vs/17/release/vc_redist.x64.exe
if errorlevel 1 goto fail
powershell -NoProfile -Command "$s=Get-AuthenticodeSignature 'redist\vc_redist.x64.exe'; if($s.Status -ne 'Valid' -or $s.SignerCertificate.Subject -notmatch 'O=Microsoft Corporation'){exit 1}"
if errorlevel 1 (
  echo VC++ file failed the Microsoft signature check. Deleting it.
  del redist\vc_redist.x64.exe
  goto fail
)

call :findiscc
if not defined ISCC (
  winget install -e --id JRSoftware.InnoSetup --accept-package-agreements --accept-source-agreements
  call :findiscc
)
if not defined ISCC (
  echo Inno Setup compiler ISCC.exe was not found.
  goto fail
)
"%ISCC%" RocketMonitor.iss
if errorlevel 1 goto fail
echo.
echo Done: %~dp0Output\RocketMonitor-Setup.exe
pause
exit /b 0

:findiscc
set "ISCC="
for %%V in (7 6) do for %%D in ("%LocalAppData%\Programs" "%ProgramFiles(x86)%" "%ProgramFiles%") do (
  if not defined ISCC if exist "%%~D\Inno Setup %%V\ISCC.exe" set "ISCC=%%~D\Inno Setup %%V\ISCC.exe"
)
exit /b 0

:fail
echo.
echo Build failed - see messages above.
pause
exit /b 1
