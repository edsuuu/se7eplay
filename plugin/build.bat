@echo off
rem Compila o plugin contra as libs do proprio Paper (sem Maven/Gradle) e instala em server\plugins
setlocal
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out\classes
rem o classpath vai num arquivo de argumentos porque passa do limite de tamanho do cmd
powershell -NoProfile -Command "$j = @((Get-ChildItem -Recurse -Filter *.jar ..\server\libraries, ..\server\versions).FullName) + @((Get-ChildItem ..\server\plugins -Filter worldedit*.jar).FullName) + @((Get-ChildItem ..\server\plugins -Filter FastLogin*.jar).FullName); Set-Content -Encoding ASCII out\args.txt ('-cp \"' + (($j -join ';') -replace '\\','/') + '\"')" || exit /b 1
javac --release 25 -nowarn -encoding UTF-8 @out\args.txt -d out\classes src\se7e\*.java || exit /b 1
copy /y plugin.yml out\classes\ >nul
copy /y config.yml out\classes\ >nul
if not exist ..\server\plugins mkdir ..\server\plugins
jar cf ..\server\plugins\Se7ePlay.jar -C out\classes . || exit /b 1
echo OK -^> server\plugins\Se7ePlay.jar
