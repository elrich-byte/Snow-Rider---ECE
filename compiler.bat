@echo off
rem Compile toutes les sources dans le dossier out.
rem javac suit les dependances a partir des trois classes principales (-sourcepath).
cd /d "%~dp0"
if exist out rmdir /s /q out
javac -encoding UTF-8 -d out -sourcepath src src\snowride\Main.java src\snowride\tests\Tests.java src\snowride\vue\gui\CaptureEcran.java src\snowride\experimentation\ExperienceCapacite.java
if errorlevel 1 (
  echo Echec de la compilation.
  exit /b 1
)
echo Compilation terminee.
