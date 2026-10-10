@echo off
rem Liga o servidor Se7ePlay (2 GB de RAM)
cd /d "%~dp0"
java -Xms1G -Xmx2G -XX:+UseG1GC -jar paper.jar --nogui
pause
