# Como rodar o 67Play

## O que precisa estar instalado

| Para | Precisa |
|---|---|
| Servidor Minecraft | **Java 25+** (`java -version`) |
| Pacote de texturas | **Python 3** com Pillow |
| Banco de dados | **MySQL** na porta 3306 (usuário `root`, senha `root`, banco `se7eplay`) |
| Site da loja VIP | **PHP 8.4**, **Composer**, **Node + pnpm** |

Para criar o banco (uma vez só), use o MySQL do Docker:

```bash
docker exec mysql_container mysql -uroot -proot -e "CREATE DATABASE IF NOT EXISTS se7eplay CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

Gere também o **pacote de texturas** (uma vez só). Ele é obrigatório para entrar e não vem no repositório: o passo a passo está no [README](README.md#pacote-de-texturas).

---

## Mac / Linux

### 1. Ligar o servidor

```bash
bash ligar-servidor.sh
```

Ele liga o MySQL do Docker, o pacote de texturas e o servidor. O console fica neste terminal.

Para deixar em segundo plano, ligue o pacote em outro terminal (`python3 -m http.server 8124 --bind 127.0.0.1 --directory server/resourcepack`) e use `cd server && ./restart.sh`. O log fica em `server/server.log`.

### 2. Mandar comandos de console

```bash
echo "list" >> server/console.in
```

> O **primeiro** comando depois de ligar às vezes falha (é um bug do Paper). Mande um `list` antes.

Primeira vez (mapa novo):

```bash
echo "se7e build" >> server/console.in
echo "op SEU_NICK" >> server/console.in
```

### 3. Desligar

```bash
echo "stop" >> server/console.in
```

### 4. Recompilar o plugin depois de mexer no código

```bash
plugin/build.sh
cd server && ./restart.sh
```

### 5. Site da loja VIP

```bash
cd site
composer setup          # só na primeira vez
php artisan migrate     # só na primeira vez
php artisan serve --port=8000
```

A loja abre em http://localhost:8000.

---

## Windows

1. Instale o **Java 25+**, o **Git** e, para o site, **PHP 8.4, Composer, Node e pnpm**. Para baixar os vídeos de referência, instale também o yt-dlp e o ffmpeg (`winget install yt-dlp.yt-dlp Gyan.FFmpeg`; veja `VIDEOS.md`).
2. Dê dois cliques em **`setup-windows.bat`**. Ele baixa o Paper e os plugins (ViaVersion, ViaBackwards, ViaRewind, WorldEdit, **FastLogin e ProtocolLib**), pergunta sobre o EULA e compila o plugin. A config do FastLogin já vem no git, em `server/plugins/FastLogin/`.
3. Gere o pacote de texturas ([README](README.md#pacote-de-texturas)) e ligue tudo com **`ligar-servidor.bat`**. No log devem aparecer `Enabling ProtocolLib` e `Enabling FastLogin` sem erro.
4. Na primeira vez, quando aparecer `Done`, digite na janela do servidor:
   ```
   list
   se7e build
   op SEU_NICK
   ```
5. Site: abra o terminal em `site\` e rode `composer setup`, `php artisan migrate` e depois `start.bat`.

---

## Entrar no jogo

1. Abra o Minecraft (qualquer versão do **1.8 até a mais nova**, pirata ou original).
2. Multiplayer → Adicionar servidor → endereço **`localhost`**. De outro computador, use o IP do PC na rede e ajuste antes o endereço do [pacote de texturas](README.md#jogar-de-outro-computador). Quando o jogo perguntar, aceite o pacote.
3. **Minecraft original**: entra direto, sem senha (o FastLogin confirma a conta na Mojang). Se o nick original já tinha senha no servidor, marque uma vez pelo console: `premium <nick>`.
4. **Pirata**: na primeira vez `/register senha senha`; nas próximas, `/login senha`. Tem **15 segundos** para logar, senão é kickado. Pirata não consegue usar nick de conta original.

## Comandos de staff mais usados

| Comando | O que faz |
|---|---|
| `/se7e build` | (Re)constrói o mapa inteiro |
| `/construir` | Liga/desliga o modo construção: sem ele, nem a staff quebra ou coloca bloco nas áreas protegidas |
| `/fly-staff` | Staff voa em qualquer lugar (até no PvP) sem criativo. O `/fly` normal só funciona dentro da própria plot |
| `/visao` | Visão noturna nas minas (qualquer jogador) |
| `/enderchest` | Abre o baú do fim (qualquer jogador) |
| `/se7e reload` | Recarrega o `config.yml` |
| `/se7e resetmines` | Reseta todas as minas agora |
| `/se7e delay <arma> <segundos>` | Muda a recarga de uma arma (flechas, terremoto, raio) na hora, aceita 0.5; sem argumentos, mostra as atuais |
| `/se7e limpar` | Limpa itens do chão e monstros agora (também roda sozinho a cada 10 min) |
| `/rank <nick> <dono\|admin\|mod\|diamante\|ouro\|prata\|bronze\|membro>` | Muda o cargo |
| `/darvip <nick> <bronze\|prata\|ouro\|diamante> [dias]` | Dá VIP (padrão 30 dias; não existe VIP permanente) |
| `/eco give <nick> <valor>` | Dá dinheiro |
| `/arma <raio\|flechas\|platina\|terremoto> [nick]` | Dá arma especial |
| `/resetsenha <nick>` | Apaga a senha (o jogador registra de novo) |
| `/ban`, `/tempban <nick> 7d`, `/banip`, `/kick`, `/mute` | Punições |

## Onde mexer

- **Configuração do servidor**: `server/plugins/Se7ePlay/config.yml` (cargos, rankup, minas, armas, pacotes VIP, MySQL).
- **Dados** (senhas, money, warps, plots): `server/plugins/Se7ePlay/data.yml`.
- **Site**: `site/.env` (`STORE_FAKE_PAYMENT=true` deixa o pagamento simulado; com `APP_ENV=production` isso não vale e o pedido fica pendente).

## Dono: dinheiro e itens para você mesmo

```
/eco give SEU_NICK 100000        dinheiro
/arma terremoto                  arma especial na sua mão
/give SEU_NICK diamond 64        qualquer item (comando do OP)
/gamemode creative               modo criativo
```
