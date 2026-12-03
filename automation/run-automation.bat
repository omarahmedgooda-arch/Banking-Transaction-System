@echo off
cd /d "%~dp0"
echo Running Ershak automation (make sure run-for-automation.bat is open first)...
call mvn -q test
start "" "reports\ErshakReport.html"
pause
