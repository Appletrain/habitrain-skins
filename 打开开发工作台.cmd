@echo off
where pwsh.exe >nul 2>nul
if errorlevel 1 (
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\workbench\Start.ps1" %*
) else (
    pwsh.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\workbench\Start.ps1" %*
)
set "workbench_result=%errorlevel%"
if not "%workbench_result%"=="0" pause
exit /b %workbench_result%
