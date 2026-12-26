@echo off
rem Prepara o servidor 67Play no Windows: baixa o Paper e os plugins e compila o plugin.
rem Precisa de Java 25 ou mais novo instalado (java -version).
setlocal
cd /d "%~dp0server"
if not exist plugins mkdir plugins

echo Baixando o Paper 26.1.2...
curl -L --fail -o paper.jar https://fill-data.papermc.io/v1/objects/1d70b1dab9cf4a6de615209a536f3a45a2186240253c428213ce2188ab95e5f7/paper-26.1.2-74.jar || goto erro

echo Baixando ViaVersion, ViaBackwards, ViaRewind (do 1.8 ate a versao mais nova) e WorldEdit...
curl -L --fail -o plugins\ViaVersion-5.12.1.jar https://cdn.modrinth.com/data/P1OZGk5p/versions/5WgnasGG/ViaVersion-5.12.1.jar || goto erro
curl -L --fail -o plugins\ViaBackwards-5.12.1.jar https://cdn.modrinth.com/data/NpvuJQoq/versions/dWw67APC/ViaBackwards-5.12.1.jar || goto erro
curl -L --fail -o plugins\ViaRewind-4.2.0.jar https://cdn.modrinth.com/data/TbHIxhx5/versions/EPLCoxMK/ViaRewind-4.2.0.jar || goto erro
curl -L --fail -o plugins\worldedit-bukkit-7.4.5.jar https://cdn.modrinth.com/data/1u6JkXh5/versions/F5ea2ov3/worldedit-bukkit-7.4.5.jar || goto erro
rem login automatico para quem tem Minecraft original (FastLogin precisa do ProtocolLib)
curl -L --fail -o plugins\FastLoginBukkit.jar https://ci.codemc.io/job/Games647/job/FastLogin/1329/artifact/bukkit/target/FastLoginBukkit.jar || goto erro
curl -L --fail -o plugins\ProtocolLib.jar https://github.com/dmulloy2/ProtocolLib/releases/download/dev-build/ProtocolLib.jar || goto erro

echo Preparando as bibliotecas do Paper...
java -Dpaperclip.patchonly=true -jar paper.jar || goto erro

if exist eula.txt goto compilar
set /p ACEITO=Voce aceita o EULA do Minecraft (https://aka.ms/MinecraftEULA)? [s/n] 
if /i "%ACEITO%"=="s" (echo eula=true> eula.txt) else (echo Sem aceitar o EULA o servidor nao liga.)

:compilar
cd /d "%~dp0plugin"
call "%~dp0plugin\build.bat" || goto erro

echo.
echo Pronto! Falta gerar o pacote de texturas (veja "Pacote de texturas" no README.md).
echo Depois, ligue com ligar-servidor.bat
echo Na primeira vez, quando aparecer "Done", digite no console:  se7e build   (constroi o mapa)
echo e depois:  op SEU_NICK
exit /b 0

:erro
echo Deu erro no setup. Veja a mensagem acima.
exit /b 1
