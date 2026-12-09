@echo off
cd /d "%~dp0"
REM Local test mode for the automation: e-mail codes show on screen and login limits are relaxed. Never on the live site.
REM Every start uses a fresh test database, so the ready-made accounts (qa.youel...) are new again.
set ERSHEIN_TEST_MODE=true
set ERSHEIN_DB=jdbc:sqlite:ershein-test.db
if exist ershein-test.db del /q ershein-test.db ershein-test.db-wal ershein-test.db-shm 2>nul
java --enable-native-access=ALL-UNNAMED -jar release\ershein.jar --open
pause
