@echo off
rem Liga o 67Play no Windows: MySQL (Docker no WSL), o pacote de textura (porta 8124) e o servidor.
rem O console do servidor fica nesta janela; "stop" desliga.
cd /d "%~dp0"

rem MySQL: o Docker do WSL sobe sozinho com o WSL; a janela minimizada segura o WSL ligado
where wsl >nul 2>nul && start "67Play - WSL (MySQL)" /min wsl.exe -e sleep infinity
echo Esperando o MySQL (porta 3306)...
powershell -NoProfile -Command "for($i=0;$i -lt 60;$i++){try{(New-Object Net.Sockets.TcpClient('127.0.0.1',3306)).Close();exit 0}catch{Start-Sleep 1}};exit 1"
if errorlevel 1 echo AVISO: o MySQL nao respondeu em 60 s. O servidor liga, mas sem banco de dados.

rem pacote de textura obrigatorio (server.properties aponta pra http://127.0.0.1:8124/se7e.zip)
start "67Play - pacote de textura" /min python -m http.server 8124 --bind 127.0.0.1 --directory "%~dp0server\resourcepack"

call "%~dp0server\start.bat"
