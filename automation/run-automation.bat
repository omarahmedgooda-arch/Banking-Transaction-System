@echo off
cd /d "%~dp0"
echo Running Ershein automation (make sure run-for-automation.bat is open first)...
call mvn -q test
start "" "reports\ErsheinReport.html"
pause
