@echo off
setlocal
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0compilar-windows.ps1"
if errorlevel 1 (
  echo.
  echo A compilacao nao foi concluida. Confira a mensagem acima.
)
pause
