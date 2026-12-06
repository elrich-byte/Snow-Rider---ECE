@echo off
rem Lance les tests automatiques (compile au besoin).
cd /d "%~dp0"
if not exist out\snowride\tests\Tests.class call compiler.bat
java -cp out snowride.tests.Tests
pause
