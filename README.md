# 67Play

Servidor FullPvP para o **Minecraft atual**: aceita clientes do **1.8 até a versão mais nova**.
É a recriação do Se7ePlay, servidor brasileiro de 2013–2014, com o PvP do 1.5.2: sem cooldown de ataque, sem escudo, sem sweep e sem totem.
Tudo roda no servidor, sem mod no cliente.

Página do projeto: https://edsuuu.github.io/se7eplay/

![Spawn](prints/spawn.jpg)

## O que tem

| | |
|---|---|
| **Spawn** | Coliseu de quartzo com faixas de lâmpada e templo grego no meio (você nasce em cima, entre as placas). 4 portais: MINA, PVP, LOJA e PORTAIS. Ninguém sai do mapa. |
| **Login** | `/register senha senha` e `/login senha` (os nomes `/registrar` e `/logar` também funcionam). Aceita jogador pirata e original, e quem tem conta original aparece com a skin e o rosto no TAB. Senha com PBKDF2. Nick duplicado não derruba quem já está online. |
| **Cargos** | Dono / Admin / Mod / VIP Diamante / Ouro / Prata / Bronze / Membro, com prefixo no TAB, em cima do nick e no chat. `/rank <nick> <cargo>`. |
| **Proteção** | Jogador comum não quebra, não coloca e não abre menu no spawn nem nas minas (só staff). Comandos vanilla ficam escondidos e bloqueados. |
| **Minas** | Mundo separado (`minas`) com Principal, Madeira, Areia, Lápis (só lápis), PvP (todos os minérios, PvP ligado) e VIP (VIP Prata ou maior). Resetam a cada 10 min. |
| **Rankup** | `/rankup` e `/ranks`: patentes de Recruta a Marechal. Cada uma vende 2% mais caro. |
| **Loja** | Placas AdminShop (ChestShop) com o item flutuando em cima da laje. Botão direito compra e esquerdo vende, com venda proporcional. Moeda: Dollars. |
| **Armas especiais** | Machado do Thor (o "raio": chance de raio por hit, sem cooldown), VIP7, a espada de flechas (segura o botão direito para soltar 64 flechas, depois recarrega 20 s; cada espada recarrega sozinha), Espada Platina, Espada Terremoto (onda de 5 de largura que anda até 100 blocos ou até bater numa parede e joga para o alto quem pega) e Espada Anti-Magia (netherite). Flechas e Terremoto só funcionam onde tem PvP ou na plot (na plot ninguém toma dano de queda). |
| **Loja VIP** | Sala amarela onde só VIP entra, com picaretas, espadas, arco e armaduras encantados até VII. As armas especiais ficam nas duas lojas, bem na frente de quem entra; na loja normal custam 5x mais. |
| **Clans** | `/clan create|invite|accept|leave|kick|disband|list|info|chat`: tag no chat, sem dano entre membros e ranking por KDR. |
| **Plots** | Estilo PlotMe: `/plot claim`, `/p h`, `/plot add <nick>`, `/plot remove <nick>`, `/plot delete`. VIP tem `/fly` (Bronze+) e WorldEdit (Ouro+) só dentro da plot dele. |
| **Outros** | `/kit pvp`, sopa que cura, combat log, kill feed, killstreak, `/tpa`, `/sethome`, `/home`, `/tell`, `/r`, `/pay`, `/warps`, HUD lateral alternando Top 5 de money e Stats. |
| **VIPs** | Bronze, Prata, Ouro e Diamante, todos de 30 dias (não existe permanente). `/darvip <nick> <tipo> [dias]` para Dono/Admin. |
| **Staff** | `/ban`, `/tempban <nick> <30m/2h/7d>`, `/banip`, `/unban`, `/unbanip`, `/kick`, `/mute`, `/unmute`. |
| **MySQL** | Log de tudo na tabela `se7e_logs`: entrada, chat, comandos (senha nunca), mortes, blocos, loja, pagamentos, punições, rankup e VIP. |
| **Site** | Loja VIP em Laravel (`site/`): carrinho, nick e Pagar. O VIP chega no servidor sozinho em segundos. O pagamento ainda é simulado, só para teste (`STORE_FAKE_PAYMENT=true`). Com `APP_ENV=production`, o pedido fica pendente e o VIP não é entregue. |

## Pastas

```
plugin/   código do plugin (Java, compila sem Maven/Gradle)
server/   servidor Paper (só os scripts e o server.properties vão pro git)
site/     loja VIP em Laravel 13 + Livewire 4 (template edsuuu/template-laravel)
prints/   prints do servidor x vídeos originais
page/     página do projeto (GitHub Pages)
tools/    scripts em Python: pacote de texturas, blocos, ícone e fotos
```

## Visual do site

![Loja VIP](prints/site.jpg)

- A abertura recria em 3D o spawn do servidor, com as medidas de `plugin/src/se7e/Builder.java` (`site/resources/js/spawn/`). Se o spawn mudar no plugin, mude lá também. Sem WebGL, ou com movimento reduzido, entra uma foto da cena.
- Cores, placas, botões e blocos ficam em `site/resources/css/`. Para ver tudo funcionando, abra http://localhost:8000/design-system com `APP_ENV=local`.
- As texturas da cena e dos blocos são desenho próprio e saem de `python3 tools/make_blocks.py`. As fotos da seção Servidor são prints do jogo.
- Bibliotecas e letras novas: [three.js](https://github.com/mrdoob/three.js) (MIT), [Jersey 10](https://fonts.google.com/specimen/Jersey+10) e [Hanken Grotesk](https://fonts.google.com/specimen/Hanken+Grotesk) (SIL Open Font License 1.1). O build baixa as letras e o próprio site as entrega.

## Rodar no Windows

Você precisa de **Java 25+** e de **Python 3** (para o pacote de texturas). Para o site, também de **PHP 8.4, Composer, Node/pnpm e MySQL**.

1. Dê dois cliques em `setup-windows.bat`. Ele baixa o Paper e os plugins, pergunta sobre o EULA e compila o plugin.
2. Ligue o MySQL, crie o banco `se7eplay` e confira usuário e senha em `server/plugins/Se7ePlay/config.yml` (seção `mysql`). Esse arquivo é criado na primeira vez que o servidor liga.
3. Gere o pacote de texturas, uma vez só. Sem ele você não consegue entrar: veja [Pacote de texturas](#pacote-de-texturas).
4. Ligue com `ligar-servidor.bat`. Na primeira vez, quando aparecer `Done`, digite no console:
   - `se7e build` para construir o mapa inteiro;
   - `op SEU_NICK` (ou `rank SEU_NICK dono`).
5. Site: `cd site`, depois `composer setup`, `php artisan migrate` e `start.bat`. A loja abre em http://localhost:8000.

## Rodar no Mac/Linux

Gere antes o [pacote de texturas](#pacote-de-texturas), uma vez só. Depois:

```bash
bash ligar-servidor.sh
```

Ele liga o MySQL do Docker, o pacote e o servidor, nessa ordem, e o console fica no terminal. `server/restart.sh` reinicia só o servidor, em segundo plano, e não liga o pacote. O instalador que baixa o Paper e os plugins (`setup-windows.bat`) só existe para Windows; no Mac e no Linux, baixe à mão os arquivos listados nele.

Para recompilar o plugin: `plugin/build.sh`. Os comandos de console vão para o servidor assim: `echo "se7e build" > server/console.in`. O site sobe com `cd site && composer dev`.

## Pacote de texturas

O pacote desenha a aura colorida das armas e armaduras VIP. Ele é obrigatório: `server/server.properties` manda o jogo baixar `http://127.0.0.1:8124/se7e.zip` na hora de entrar, e o servidor recusa quem não aceita.

**Ele não vem no repositório.** A aura da armadura é pintada em cima de texturas do Minecraft, que são da Mojang e não podem ser distribuídas aqui. Você gera o arquivo no seu computador, a partir do seu próprio jogo.

### Gerar (uma vez só)

1. No launcher oficial, instale e abra uma vez o Minecraft **26.3**. O script lê o `26.3.jar` que o launcher baixa.
2. Na pasta do projeto, rode:

   ```bash
   # Windows (acha o jogo sozinho)
   pip install pillow
   python tools/build_resourcepack.py

   # Mac
   pip3 install pillow
   python3 tools/build_resourcepack.py ~/Library/Application\ Support/minecraft/versions/26.3/26.3.jar

   # Linux
   pip3 install pillow
   python3 tools/build_resourcepack.py ~/.minecraft/versions/26.3/26.3.jar
   ```

   Se o `pip3` recusar a instalação, crie antes um ambiente: `python3 -m venv .venv && source .venv/bin/activate`.
3. O script grava `server/resourcepack/se7e.zip` e mostra uma linha `sha1`. Compare com `resource-pack-sha1` em `server/server.properties`. Se for diferente, troque pelo seu: o jogo confere esse número e recusa o arquivo que não bate. O número gravado no repositório pode não bater com o seu, porque o sistema e a versão do Pillow mudam o arquivo.

### Ligar

A ordem é MySQL, pacote, servidor e só então entrar no jogo. `ligar-servidor.bat` (Windows) e `ligar-servidor.sh` (Mac e Linux) fazem isso. Quem liga por `server/start.bat`, `server/start.sh` ou `server/restart.sh` precisa deixar o pacote no ar em outro terminal:

```bash
python3 -m http.server 8124 --bind 127.0.0.1 --directory server/resourcepack
```

No Windows, o comando é `python` em vez de `python3`. Para conferir, abra http://127.0.0.1:8124/se7e.zip no navegador: tem de baixar o arquivo. Se der erro 404, falta gerar o pacote; se não conectar, falta ligar.

### Jogar de outro computador

`127.0.0.1` é sempre o computador de quem está jogando, então o endereço padrão só serve para quem joga na mesma máquina do servidor. Para outros entrarem, troque `127.0.0.1` pelo IP do servidor em `resource-pack`, ligue o pacote com `--bind 0.0.0.0` e reinicie o servidor. Isso abre a porta 8124 para a rede.

### Jogar sem o pacote

Com `require-resource-pack=false` em `server/server.properties`, o pacote vira opcional: dá para recusar e entrar. Os itens VIP funcionam igual, só sem a aura.

## Configuração

Tudo fica em `server/plugins/Se7ePlay/config.yml`: cargos, rankup, minas (`rank`, `vip`, `pvp` e blocos de cada uma), armas (chance do raio, recargas, altura do terremoto), pacotes VIP do site e MySQL. Depois de editar, rode `se7e reload`. Se mudar algo do mapa, rode `se7e build`.
