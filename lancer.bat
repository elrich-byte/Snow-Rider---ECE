@echo off
rem Lance l'interface graphique de SnowRide (compile au besoin).
cd /d "%~dp0"
if not exist out\snowride\Main.class call compiler.bat
start "" javaw -cp out snowride.Main
