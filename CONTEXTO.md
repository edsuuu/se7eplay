# Contexto do projeto 67Play (para quem for continuar)

Documento de passagem. Explica o que o dono quer, as referências em vídeo, o que já está feito, como testar e o que ainda falta.
Leia junto com `README.md` (visão geral) e `COMO-RODAR.md` (como ligar).

---

## 1. Objetivo

O **67Play** revive o servidor brasileiro **Se7ePlay**, um FullPvP Minecraft **1.5.2** de 2013–2015 (IP antigo `pvp.se7eplay.net`), num Minecraft atual:
- PvP do 1.5.2: sem cooldown de ataque, sem escudo, sem sweep e sem totem;
- **servidor**, nada de mod no cliente;
- aceita **pirata e original** (`online-mode=false` + `/registrar` e `/logar`);
- funciona do **1.8 até a versão mais nova** (ViaVersion, ViaBackwards e ViaRewind);
- o dono é **muito crítico com os detalhes visuais**: tudo tem que ficar igual aos vídeos.

O dono quer **entrar e jogar**. Testar "dentro do jogo" de verdade é obrigatório, e ele quer prints comparando com o vídeo.

## 2. Preferências do dono (seguir sempre)

- Código **em inglês**, comentários em **pt-BR**, texto para o jogador em **pt-BR**.
- Site em **Laravel**, a partir do template `edsuuu/template-laravel` (Laravel 13 + Livewire 4 + Flux + Tailwind 4).
  Seguir as regras dele:
  - `Route::view` + blade intermediária;
  - no Livewire, `mount()` primeiro e `render()` por último;
  - `Log::channel(...)` com mensagem `[ERRO]`/`[INFO]`;
  - escrita no banco em try/catch;
  - PHPStan nível 9.
- **Git**:
  - nunca commit/push sem pedir na hora;
  - sempre em branch (`feat/...`), nunca na `main`;
  - sem `Co-Authored-By`;
  - mensagem de uma linha (`feat: ...`).
- Nomes nas placas sempre com **primeira letra maiúscula**.
- **MySQL** é o que já roda na máquina dele, na porta **3306** (`root`/`root`), banco `se7eplay`.

## 3. Vídeos de referência

São vídeos do YouTube com mais de 9 anos. As falas abaixo são do dono.

| Vídeo | Data | O que mostra |
|---|---|---|
| `sg0hTOaZ_cY` ("Divulgando Server Se7ePlay 1.5.2") | mar/2014 | **O mais importante.** 1:12 login, 1:48 templo do spawn, 2:00–3:00 **Loja verde**, 3:12–3:28 escadaria e portal MINA, 3:44 sala de portais, **5:12 portais das minas, Mina de Lápis e lugares de vender** ("olha o espaço entre o portal e a mina e os lugares para vender"), 6:00–8:00 spawn de cima. Chat: "PARA DE USAR TERREMOTO, LAGA O SERVER" e "using **Espada Platina**". |
| `OSG-iAvWhkU` ("Conheçendo Servidor se7eplay") | abr/2014 | **7:01 caminho completo até a Mina PvP** ("replica a mina pvp igual"). 0:05–1:05 mina VIP/diamante (parede de minério, piso de glowstone). 1:30–2:30 loja dourada com espadas VIP ("Espada Vip", "Bota De Thor", "Faz Thor") e placas de nome. 6:33 saguão das minas (quartzo + lâmpada). 6:39–6:55 sala de arenito com piso de lã vermelha e listras vermelho/branco. |
| `Apc53TSklUM` ("Divulgação Se7ePlay FullPvP 1.5.2") | jun/2014 | Coliseu do spawn: muro de faixas de quartzo e lâmpada, títulos PVP, LOJA e MINA com ícones (espada, peitoral), escadarias com corrimão de nether brick e o templo grego. |
| `wV9GwsAHyn0` (28 min) | fev/2014 | Minas: Principal (paredes de diamante, piso de glowstone, loja com item frame), Lápis, Madeira e sala de portais. |
| `Z3H7yx9-eEk` | jul/2014 | Outra fase do mapa, mais medieval. Mina PvP com lã vermelha, placar "Top 5"/"Stats", "shot by X using VIP 7". |
| `FOVk5LKyQZg`, `69HBi2K4lzA` | 2013 | Spawn antigo de colunas de quartzo, regras, "/kit pvp" e formato do chat. |

Os prints de comparação ficam em `prints/`: `*-original-2014.jpg` é o vídeo, sem sufixo é o nosso.

### O que o dono descreveu de memória (vale mais que o vídeo)

- **Spawn de quartzo branco** e a **loja é verde**.
- **Machado do Thor** (id `raio`): solta raio de acordo com os hits, **não pode ser sempre**.
- **Espada de Flechas**: segurando o botão direito sai uma sequência de **64 flechas** (2 por clique, ~10/s), depois **20 s de recarga**. A recarga é **de cada espada**, não de todas do inventário.
- **Espada Platina**.
- **Espada Terremoto**: uma onda de **5 de largura (o meio na mira e 2 para cada lado) corre até 100 blocos** pelo chão (para antes se bater numa parede); quem é pego **voa para o lado**, longe. **0,5 s de recarga por espada** (`/se7e delay terremoto <s>` muda) e sem barulho de TNT (só o som do chão quebrando).
- **Flechas e Terremoto** só funcionam onde tem PvP ou no mundo das plots; na plot o terremoto joga a pessoa e **ninguém toma dano de queda**. Onde não tem PvP **ninguém perde fome**.
- O **beacon do spawn** dá **Velocidade** (o dono pediu "pressa para correr mais rápido").
- **Enderchest** abre para Membro no spawn e nas minas.
- **Espada Anti-Magia** (netherite): eu interpretei assim. O hit tira as poções do inimigo, e quem segura é imune a raio e terremoto. **Confirmar com o dono.**
- As espadas VIP ficam **bem na frente de quem entra na loja**, nas **duas lojas** (normal e VIP). Na loja normal custam **5x** o preço da Loja VIP (`Builder.SPECIALS`).
- **Minas**: ficam em outro mundo, por causa do lag. O minério é um **bloco em pé em cima do piso**, não um buraco. Tem Mina de Lápis (só lápis) e Mina VIP (só minério bom).
- PvP **desligado** nas minas normais, onde vale **keep inventory**. Onde tem PvP, dropa tudo.
- Jogador **não pode sair do mapa**, nem quebrar, colocar ou abrir menu (só staff), a não ser nas minas e na plot dele.
- Itens da loja **flutuando em cima de laje**.
- Plots para guardar itens, `/fly` só VIP e só na plot, e WorldEdit (machado de madeira).
- Limpar o chão (ClearLag), Top Money no placar, tipos de VIP **Bronze, Prata, Ouro e Diamante**, **sem VIP permanente**.
- Banimentos (`ban`, `banip`, `tempban`, `kick`), log de tudo no MySQL, e site da loja com carrinho, nick e "Pagar" que entrega o VIP sozinho (pagamento ainda simulado).
- Comandos vanilla **não podem** aparecer para o jogador.

## 4. O que já está feito

O código fica em `plugin/src/se7e/`:

| Arquivo | Faz |
|---|---|
| `Se7ePlay.java` | Login/registro (PBKDF2), PvP 1.5.2, chat `[G] [Rank] [Cargo]`, money (Dollars), loja AdminShop (B/S, venda proporcional), kit, sopa, combat log, killstreak, keep inventory sem PvP, `/fly`, `/tpa`, `/home`, `/tell`, warps com 3 s de espera, bloqueio de comandos vanilla |
| `Board.java` | Cargos (Dono, Admin, Mod, Diamante, Ouro, Prata, Bronze, Membro) no TAB, no nick e no chat; placar lateral alternando Top 5 e Stats; rankup; `giveVip` |
| `Hub.java` | Mundos (`world` = hub, `minas` vazio, `plots`, `mundo_livre`), áreas com limite do mapa e PvP por área, proteção, portais de água, reset das minas, ClearLag, `/se7e` |
| `Builder.java` | Constrói **todo o mapa** com `se7e build`: spawn coliseu, loja verde, sala de portais, encantamentos, arena, saguão das minas e as 5 minas |
| `Weapons.java` | Raio, Flechas, Platina, Terremoto e Anti-Magia (números no `config.yml`) |
| `Plots.java` | Gerador estilo PlotMe e `/plot` |
| `Punish.java` | `ban`, `tempban`, `banip`, `kick`, `mute` |
| `Database.java` | Logs no MySQL (`se7e_logs`), pacotes (`se7e_packages`), pedidos do site (`se7e_orders`), entrega e expiração de VIP |
| `WorldEditHook.java` | VIP só edita dentro da própria plot |

O site fica em `site/`: `app/Livewire/Store/Index.php`, os models `Package` e `Order`, `config/store.php` e a view `livewire/store/index.blade.php`.

## 5. Como testar

- **Bots** (mineflayer 4.39, Node): entram como jogador real, pirata e sem OP. Os scripts estavam no scratchpad do Mac. Recriar com `npm i mineflayer`.
  - Mineflayer 26.1 **ignora** o pacote de velocidade (empurrão/terremoto). Para testar empurrão, use o cliente de verdade e `data get entity <nick> Pos`.
  - No modo criativo o bot apaga o bloco só na tela dele. Para saber se a proteção funcionou, confira com outro bot.
- **Jogo de verdade**: launcher oficial com perfil 26.3, Multiplayer → `localhost`.
- **Já passou nos testes**:
  - os **24 portais** levam para a warp certa;
  - proteção nos ~30 pontos da estrutura;
  - minério da mina e própria plot quebram, o resto não;
  - Mina de Lápis exige rank e Mina VIP exige Prata ou maior;
  - `/darvip` funciona para Dono e Admin e é negado para Mod e Membro;
  - clientes 1.8.8, 1.12.2, 1.21.4 e 26.3 entram;
  - Terremoto (cliente real voou 57 blocos para o lado) e Flechas (32 e recarga de 20 s);
  - ClearLag não apaga as vitrines;
  - compra no site entrega o VIP em cerca de 2 s.

## 6. Onde parei (sessão de 10/10/2026 no Mac): continuar no Windows

Último commit enviado: `28605c6` (loja VIP VII, clans, skins, ícone, lugares a 1000 blocos, comandos em inglês).
**Tudo abaixo está no working tree e ainda NÃO foi testado no Windows.** Confira com `git status` e `git diff`.

### Feito e testado no jogo real (cliente original do dono + bots)

1. **Mundo Livre só para staff** (Dono/Admin/Mod/OP).
   - Em `Hub.onTeleport`, quem não é staff tem o teleporte cancelado ("O Mundo Livre é só da staff.").
   - Em `welcome()`, quem não é staff e loga parado no `mundo_livre` vai para o spawn.
   - `/sethome` agora só funciona na plot (e no Mundo Livre, para a staff).
   - Teste: bot comum → tp cancelado, PASS.
2. **Login em até 15 s, senão kick.** Config `login-timeout-seconds: 15` em `plugin/config.yml`. Testado no jogo: kickou com "Você demorou demais para logar (15s)".
3. **Senha não vaza mais no log.** O Paper gravava "issued server command: /login SENHA" em `latest.log`. Agora um filtro do log4j (`hidePasswordsFromLog` no `Se7ePlay`) esconde `/login /logar /l /register /registrar /reg`. Testado: zero linhas com /login no log.
   - **Os logs antigos (`server/logs/*.log.gz` e `server.log`) ainda têm senhas.** Apague-os se for compartilhar a pasta.
4. **Original entra sem `/login`** (FastLogin + ProtocolLib, baixados com autorização do dono).
   - Jars em `server/plugins`:
     - `FastLoginBukkit.jar`: CodeMC build #1329, 2.890.335 bytes;
     - `ProtocolLib.jar`: dev-build do GitHub, 10.567.022 bytes.
   - O `setup-windows.bat` já baixa os dois.
   - Hook novo `plugin/src/se7e/FastLoginHook.java` (AuthPlugin: `forceLogin` e `forceRegister`), mais `Se7ePlay.autoLogin()`. `plugin.yml` tem `softdepend: [WorldEdit, FastLogin]`, e `build.sh`/`build.bat` põem o FastLogin no classpath.
   - `/register` recusa nick que é conta original (cache do `Skins`).
   - **A config do FastLogin já vai no git** (`server/plugins/FastLogin/config.yml` e `messages.yml`, com exceção no `.gitignore`):
     - `config.yml`: `autoRegister: true`, `secondAttemptCracked: false`, `premiumUuid: false`;
     - `messages.yml`: em pt-BR, com `auto-login` e `auto-register` vazios para não mostrar a senha aleatória no chat.
     - Conta original que **já tinha senha** precisa ser marcada uma vez pelo console: `premium <nick>`. Já fiz isso para o `wN1212` (dono, conta original).
   - Testes, todos PASS:
     - original logou sozinho ("Minecraft original confirmado, logado automaticamente!");
     - pirata com o nick `Notch` foi kickado com a mensagem acima;
     - pirata com nick novo conseguiu `/register`.
   - Atenção: o FastLogin quebra no Paper 26.3 (issue #1368). **Não atualize o Paper sem testar.**
5. **Portal da Mina PvP é um arco meio circular de lajes** (o dono reclamou; vídeo OSG 7:00).
   - `Builder.pvpArch()`: meia-elipse de 17 de largura e cerca de 5 de altura, na parede norte do saguão (z=-12). Tem lajes de pedra lisa (TOP/DOUBLE, waterlogged na curva), uma aba saindo 1 bloco, a soleira e a água com a parede de lâmpadas atrás.
   - Quem chega no saguão e corre reto entra nele. Testado: foi para a Mina PvP.
   - O **teto do saguão** virou quartzo com lâmpadas, como no vídeo (antes era vidro).
6. **Noite nas minas** (nos vídeos de 2014 as minas aparecem sempre de noite).
   - No 26.x o relógio é um só para todos os mundos, então a noite é por jogador: `Hub.sky(p)` faz `setPlayerTime(18000)` no mundo `minas` e `resetPlayerTime()` fora dele. Ele roda no join e na troca de mundo.
   - Falta ver no jogo depois de reiniciar (eu tinha usado `time set` no console e depois voltei para 6000).
7. **`server/restart.sh`**: zera o `server.log` antes de subir. Antes, o "Done (" do log antigo fazia o script achar que o servidor já estava no ar.
8. **Prints** em `prints/tour/`:
   - `server_list_icon.jpg`: ícone e MOTD na lista de servidores;
   - `lobby_arch_ours.jpg`: arco novo;
   - `pvp_ours_1..8.jpg`: caminho da Mina PvP, ainda com o desenho antigo e de dia/noite;
   - `login_automatico_original.jpg`.
   - Quadros do vídeo: extraia com ffmpeg do OSG-iAvWhkU de 6:30 a 8:35. A sala de chegada fica em 7:04, o corredor de 7:05 a 7:12 e o alto do muro de 7:13 a 7:30.

### Começado e NÃO terminado

1. **Site responsivo** (pedido: "ajusta o site também junto com o responsivo"). Um workflow de agentes mexeu em `site/` mas foi interrompido no meio, então **nada foi verificado**.
   - O que o diff mostra:
     - carrinho trocado por "um VIP por pedido" (`selectPackage`, `#[Locked] packageId`);
     - nick validado e com trim;
     - removidas as telas de aparência e o logo, favicon e `ExampleTest` do template;
     - adicionados `site/public/favicon.png`, `site/tests/Feature/StoreTest.php` e `site/.env.testing`.
   - **Revise o `git diff -- site/`**. Depois:

     ```bash
     cd site && pnpm build && vendor/bin/pint --test && vendor/bin/phpstan analyse --memory-limit=1G && php artisan test
     ```

     Confira o site em 375px, 768px e no desktop: sem rolagem horizontal, logo do 67Play, sem os links "Entrar/Registre-se", carrinho fácil de achar no celular e botões com 44px ou mais.
   - Antes das mudanças, o topo no celular ficava apertado e ainda tinha o logo do Laravel e os links "Entrar/Registre-se" do template.
2. **PRIORIDADE: Mina PvP e Mina de Lápis com os 2 vídeos novos** que o dono mandou (veja `VIDEOS.md`):
   - **Mina PvP**: igual ao final do `YSLRCVR6IYo` (6:28–7:44). Ali ela é de **quartzo branco com manchas de glowstone** (não de stone brick como no OSG):
     - corredor de chegada com teto de vidro e baús do fim;
     - passarela branca descendo colada no muro, com corrimão de painel de vidro;
     - campo de minério gigante e denso;
     - muros até o limite de altura;
     - portal de 2 colunas de água no campo para voltar (pedido da mensagem 71).
   - **Mina de Lápis**: igual ao `zWIn_uN32ok` (1:10–3:40), com paredes e blocos de minério de lápis, corredor comprido, faixa de lâmpada/glowstone no chão e loja AdminShop na entrada (0:10–0:50).
   - Baixe com `yt-dlp`, tire os quadros com `ffmpeg` nesses trechos, construa, rode `se7e build` e tire prints nos mesmos ângulos para comparar antes de dar como pronto.
3. **Mina PvP pelo vídeo antigo (OSG), análise anterior**. O dono disse de novo: "a mina pvp ainda não está igual ao vídeo, por favor ajuste".
   - O que comparei nos quadros (OSG 7:02–7:30):
     - **sala de chegada**: muros de stone brick e cobblestone com manchas de glowstone, teto de vidro em grade (painel), placas na parede;
     - **corredor**: 3 de largura, muros de stone brick e cobble com manchas de glowstone, piso stone brick com glowstone, teto de vidro, **baús do fim empilhados na parede da ESQUERDA de quem anda** (o nosso está na direita: hoje fica em `cx-2`, tem que ir para `cx+2`);
     - **escada**: escada de tijolo subindo, laterais de nether brick com cerca de nether brick e vidro em cima;
     - **saída**: abertura no muro, que continua bem alto acima;
     - **descida**: caminho de tijolo descendo colado no muro, com corrimão de painel de vidro do lado do campo. É mais comprido e mais alto que o nosso (hoje desce só 9 blocos, `B-top`), e o campo fica bem lá embaixo;
     - **campo**: enorme, escuro e cheio de minério, com muros altíssimos.
   - O workflow de 3 analistas, mais o implementador, foi interrompido antes de mudar o código. O `minePvp` continua o antigo.
   - **Pedido novo (mensagem 71 de `MENSAGENS.md`):**
     - os muros da Mina PvP sobem **até o limite de altura do mundo**;
     - **não deve ter escada para voltar**: quem pulou no campo volta por um **portal de 2 colunas de água** dentro da mina (que leva de volta para a chegada/saguão).
4. **Retestar os 25 portais.** O script de bot (lê `portals` e `warps` do `data.yml`, dá tp em cada caixa, pula e confere a warp de destino) morreu por timeout antes de imprimir o resultado. Rode de novo com mais tempo.
5. Depois de mudar o `Builder`: `se7e build` no console (reconstrói o mapa inteiro; avise quem estiver online) e prints nos mesmos ângulos do vídeo para o dono comparar.

### Ainda falta (antigo)

- **Espada Anti-Magia**: confirmar o efeito com o dono. Hoje o hit tira as poções do inimigo e quem tem ela no inventário fica imune a raio e terremoto.
- **Pagamento real** no site: hoje ele é simulado com `STORE_FAKE_PAYMENT=true`, e só fora de produção. Com `APP_ENV=production` o pedido fica pendente.
- **Testar os `.bat` no Windows**, agora com o FastLogin e o ProtocolLib.
- **Senha de teste do `wN1212`**: hoje é a que o dono digitou no chat. O `server/senha-teste.txt` está desatualizado, mas o original agora entra sem senha.

### Pedidos do dono nesta sessão (literal; todas as mensagens estão em `MENSAGENS.md`)

- "Faça tudo tire print frame por frame e continua"
- "Ajusta o site tbm junto com o responsivo, testa dentro do jogo antes de finalizar"
- "nenhum jogador pode ir para o mundo aberto corrija isso" / "apenas os donos, mod, admin"
- "e a pessoa precisa conseguir digitar a senha em até 15 segundos se não é kikada"
- "quem tiver mine original não precisa de login, pois vai está logado na microsoft"
- "o portal da mina pvp não está igual, o portal é meio circular"
- "a mina pvp ainda nao está igual ao video, por favor ajuste"

## 6b. Sessão no Windows (10/10/2026, tarde): o que mudou e foi testado

Rodou tudo no Windows (Java 25 Temurin, MySQL no Docker do WSL, launcher oficial com o dono logado). Testes por bot (mineflayer) e no cliente do dono.

- **Os 25 portais**: bot passou em todos (25/25).
- **Mina PvP refeita** pelo vídeo `YSLRCVR6IYo` (medida pelo F3 do vídeo) e pelo desenho do dono:
  - campo de 101x101 com **40 de fundo**, muros de quartzo com glowstone **até o limite do mundo**;
  - **chegada de lado** no meio do corredor (baús do fim à esquerda, loja à direita), corredor com parede de vidro e glowstone do lado do campo;
  - escada de tijolo (3 de altura livre, com 2 a cabeça batia) até a passarela, que fica **na mesma altura até o muro** (sem degrau) com **borda de concreto vermelho** (ainda sem PvP; passou dela e caiu no campo: "Passo daki PvP on");
  - **sem PvP** na chegada/corredor/passarela (`mina-pvp`), PvP só no campo (`campo-pvp`);
  - **saída só pelo fundo**: alçapão na altura da cabeça e túnel de 1 bloco (**só passa deitado**: entra, fecha o alçapão e engatinha até a água); leva pro "7" do letreiro **67PLAY / MINA PVP** e a pessoa cai na passarela **sem dano de queda**;
  - dentro do campo `/spawn`, `/warp` e `/home` não funcionam.
- **Portal da Mina PvP no saguão**: água embutida na parede com o meio círculo desenhado por lajes saindo da parede (sg0 3:53, OSG 7:00).
- **Mina de Lápis** (vídeo `zWIn_uN32ok`), **Mina Principal** (portal de ferro; pedra, redstone, quartzo e carvão; piso de lã vermelha com listras de glowstone) e **Mina de Areia** nova.
- **Warps sem hífen**: `minapvp`, `minalapis`, `minaprincipal`, `minamadeira`, `minavip`, `minaareia`.
- **Loja principal nova**: corredores com ~170 blocos (um tipo por lado de prateleira), placas em **triângulo 1 / 16-32-64**, armas especiais e maçãs na frente; nome das armas na placa igual ao do item. Loja VIP com poções e maçãs.
- **Armas**: VIP7 (ex-Flechas, 64 flechas, recarga de 20 s **por espada**), **Machado do Thor** (ex-Raio), Terremoto (onda de 5 de largura até 100 blocos ou até a parede, **joga reto pra cima**, 0,5 s por espada, sem som de TNT, morte da queda conta pra quem soltou). Anti-Magia protege **segurando na mão**. `/se7e delay <arma> <s>`.
- **Combate**: 30 s, aviso ao entrar/sair, **barra no topo** com o tempo, deslogou em combate perde os itens, sem `/spawn` em combate.
- **Outros**: nunca dá fome; beacon do spawn com Velocidade (embutido no piso, como o dono deixou); teto de vidro no spawn; enderchest e `/enderchest` para todos; `/visao` (visão noturna nas minas); `/construir` (nem a staff mexe sem ligar); "Você não tem permissão"; `/fly` só na plot e `/fly-staff`; tag de clan colorida no TAB; venda de cacto e peixe.
- **Bots de teste** (scripts no scratchpad do Windows, não estão no git): clans BOA/BLOOD/ZIKA full netherite com armas VIP, mineradores full diamante/ferro e o `Se7eLixeiro`. Nicks como `BOA_Bot1` são contas originais e o FastLogin barra; use `Se7e...`.

## 7. Windows

- `setup-windows.bat` baixa Paper 26.1.2, ViaVersion, ViaBackwards, ViaRewind e WorldEdit, pergunta sobre o EULA e compila o plugin.
- `plugin\build.bat` compila. O classpath vai num arquivo de argumentos, por causa do limite de tamanho do cmd.
- `server\start.bat` liga o servidor.
- `site\start.bat` sobe o site (antes: `composer setup` e `php artisan migrate`).
- **Esses scripts ainda não foram testados no Windows.** Esse é o primeiro trabalho do agente Windows.
- Primeira vez, no console do servidor: `list`, `se7e build`, `op <nick>`. O primeiro comando depois de ligar às vezes falha (bug do Paper), por isso o `list` antes.
- MySQL: criar o banco `se7eplay` e ajustar `server/plugins/Se7ePlay/config.yml` → `mysql`.
