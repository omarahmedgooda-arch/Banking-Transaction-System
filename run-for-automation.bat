@echo off
cd /d "%~dp0"
REM Local test mode: e-mail codes are shown on screen and login limits are relaxed. Never use on the live site.
set ERSHAK_TEST_MODE=true
set ERSHAK_DB=jdbc:sqlite:ershak-test.db
java -jar release\ershak.jar --open
pause
