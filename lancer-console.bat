@echo off
rem Lance l'interface console de SnowRide (compile au besoin).
cd /d "%~dp0"
if not exist out\snowride\Main.class call compiler.bat
java -cp out snowride.Main --console
pause
