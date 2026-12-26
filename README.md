# Se7ePlay

Servidor FullPvP para o **Minecraft atual**: aceita clientes do **1.8 até a versão mais nova**.
É a recriação do Se7ePlay de 2013–2014, com o PvP do 1.5.2: sem cooldown de ataque, sem escudo, sem sweep e sem totem.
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
| **Site** | Loja VIP em Laravel (`site/`): carrinho, nick e Pagar. O VIP chega no servidor sozinho em segundos. O pagamento ainda é simulado (`STORE_FAKE_PAYMENT=true`). |

## Pastas

```
plugin/   código do plugin Se7ePlay (Java, compila sem Maven/Gradle)
server/   servidor Paper (só os scripts e o server.properties vão pro git)
site/     loja VIP em Laravel 13 + Livewire 4 (template edsuuu/template-laravel)
prints/   prints do servidor x vídeos originais
page/     página do projeto (GitHub Pages)
```

## Visual do site

![Loja VIP](prints/site.jpg)

- A abertura recria em 3D o spawn do servidor, com as medidas de `plugin/src/se7e/Builder.java` (`site/resources/js/spawn/`). Se o spawn mudar no plugin, mude lá também. Sem WebGL, ou com movimento reduzido, entra uma foto da cena.
- Cores, placas, botões e blocos ficam em `site/resources/css/`. Para ver tudo funcionando, abra http://localhost:8000/design-system com `APP_ENV=local`.
- As texturas da cena e dos blocos são desenho próprio e saem de `python3 tools/make_blocks.py`. As fotos da seção Servidor são prints do jogo.
- Bibliotecas e letras novas: [three.js](https://github.com/mrdoob/three.js) (MIT), [Jersey 10](https://fonts.google.com/specimen/Jersey+10) e [Hanken Grotesk](https://fonts.google.com/specimen/Hanken+Grotesk) (SIL Open Font License 1.1). O build baixa as letras e o próprio site as entrega.

## Rodar no Windows

Você precisa de **Java 25+**. Para o site, também de **PHP 8.4, Composer, Node/pnpm e MySQL**.

1. Dê dois cliques em `setup-windows.bat`. Ele baixa o Paper e os plugins, pergunta sobre o EULA e compila o plugin.
2. Ligue o MySQL, crie o banco `se7eplay` e confira usuário e senha em `server/plugins/Se7ePlay/config.yml` (seção `mysql`). Esse arquivo é criado na primeira vez que o servidor liga.
3. Ligue com `server/start.bat`. Na primeira vez, quando aparecer `Done`, digite no console:
   - `se7e build` para construir o mapa inteiro;
   - `op SEU_NICK` (ou `rank SEU_NICK dono`).
4. Site: `cd site`, depois `composer setup`, `php artisan migrate` e `start.bat`. A loja abre em http://localhost:8000.

## Rodar no Mac/Linux

```bash
cd server && ./restart.sh
```

Para recompilar o plugin: `plugin/build.sh`. Os comandos de console vão para o servidor assim: `echo "se7e build" > server/console.in`. O site sobe com `cd site && composer dev`.

## Configuração

Tudo fica em `server/plugins/Se7ePlay/config.yml`: cargos, rankup, minas (`rank`, `vip`, `pvp` e blocos de cada uma), armas (chance do raio, recargas, altura do terremoto), pacotes VIP do site e MySQL. Depois de editar, rode `se7e reload`. Se mudar algo do mapa, rode `se7e build`.
