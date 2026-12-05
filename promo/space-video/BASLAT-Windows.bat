@echo off
chcp 65001 >nul
cd /d "%~dp0"
where node >nul 2>nul || (echo Node.js kurulu degil. https://nodejs.org adresinden LTS surumunu kurup tekrar calistirin. & pause & exit /b 1)
if not exist node_modules\three\ (
  echo Gerekli paketler indiriliyor, bir kez yapilir...
  call npm install || (pause & exit /b 1)
)
call npx playwright install chromium || (pause & exit /b 1)
node render-pc.js tr 2
pause
