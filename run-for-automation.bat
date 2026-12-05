@echo off
cd /d "%~dp0"
REM Local test mode for the automation: e-mail codes show on screen and login limits are relaxed. Never on the live site.
REM Every start uses a fresh test database, so the ready-made accounts (qa.youel...) are new again.
set ERSHAK_TEST_MODE=true
set ERSHAK_DB=jdbc:sqlite:ershak-test.db
if exist ershak-test.db del /q ershak-test.db ershak-test.db-wal ershak-test.db-shm 2>nul
java --enable-native-access=ALL-UNNAMED -jar release\ershak.jar --open
pause
