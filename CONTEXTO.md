# Contexto do projeto Se7ePlay (para quem for continuar)

Documento de passagem. Explica o que o dono quer, as referências em vídeo, o que já está feito, como testar e o que ainda falta.
Leia junto com `README.md` (visão geral) e `COMO-RODAR.md` (como ligar).

---

## 1. Objetivo

Reviver o servidor brasileiro **Se7ePlay**, um FullPvP Minecraft **1.5.2** de 2013–2015 (IP antigo `pvp.se7eplay.net`), num Minecraft atual:
- PvP do 1.5.2: sem cooldown de ataque, sem escudo, sem sweep e sem totem;
- **servidor**, nada de mod no cliente;
- aceita **pirata e original** (`online-mode=false` + `/registrar` e `/logar`);
- funciona do **1.8 até a versão mais nova** (ViaVersion, ViaBackwards e ViaRewind);
- o dono é **muito crítico com os detalhes visuais**: tudo tem que ficar igual aos vídeos.

O dono quer **entrar e jogar**. Testar "dentro do jogo" de verdade é obrigatório, e ele quer prints comparando com o vídeo.

## 2. Preferências do dono (seguir sempre)

- Código **em inglês**, comentários em **pt-BR**, texto para o jogador em **pt-BR**.
- Site em **Laravel**, a partir do template `~/projects/template-laravel` (Laravel 13 + Livewire 4 + Flux + Tailwind 4).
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
- **Machado do Raio**: solta raio de acordo com os hits, **não pode ser sempre**.
- **Espada de Flechas**: segurando o botão direito sai uma sequência de **32 flechas**, depois **20 s de recarga**.
- **Espada Platina**.
- **Espada Terremoto**: uma onda de **5×5 corre 20 blocos** pelo chão; quem é pego **voa para o lado**, longe. **Sem cooldown**.
- **Espada Anti-Magia** (netherite): eu interpretei assim. O hit tira as poções do inimigo, e quem segura é imune a raio e terremoto. **Confirmar com o dono.**
- As espadas VIP ficam **bem na frente de quem entra na loja**.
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

## 6. Status das pendências

### Feito na segunda rodada (testado com bots)

- **Portal Mundo Livre removido**, junto com a warp. O mundo `mundo_livre` continua existindo, mas sem acesso.
- **Portal MINA do spawn todo branco**: moldura e borda de quartzo.
- **Saguão das minas igual ao OSG 6:33**:
  - quartzo com lâmpada;
  - quem chega olha reto para o **portal largo de lajes duplas da Mina PvP**, e andando reto entra nele;
  - as outras minas ficam nas paredes laterais, com baús do fim.
- **Mina PvP**: campo de 101×101, quase todo pedra, com escada de tijolo descendo colada no muro (OSG 7:01–7:25).
- **Tudo a 1000 blocos um do outro**:
  - hub: loja (0,1000), Loja VIP (1000,1000), portais (0,−1000), encantamentos (1000,−1000), arena (−1000,0);
  - mundo `minas`: Principal (−1000,0), Lápis (1000,0), Madeira (0,−1000), PvP (0,1000), VIP (1000,1000).
- **Teto fechado em todo lugar**: barreira invisível no spawn, na arena e nas minas; as salas têm teto de vidro.
- **Loja VIP**:
  - sala amarela e dourada (OSG 1:30), em que só VIP entra (área `loja-vip`);
  - itens **encantados até VII**: picaretas de diamante e netherite (Eficiência/Fortuna/Inquebrável 7), machado, espadas (Afiação 7), arco (Força 7) e armaduras de diamante e netherite (Proteção 7);
  - os ids ficam em `weapons:` no config e na linha 4 da placa (ex: "Pic Diamante 7").
- **Armas especiais na frente** de quem entra na loja.
- **Clans** (`/clan create|invite|accept|leave|kick|disband|list|info|chat`):
  - tag no chat, sem dano entre membros, `/clan list` com KDR;
  - criar custa 10000.
- **Skin de jogador original**: no pré-login o servidor busca a skin na Mojang pelo nick, e o rosto aparece no TAB.
- **Barra de cooldown**: a velocidade de ataque é reaplicada ao entrar, renascer e trocar de mundo.
  - O indicador de ataque é uma opção do cliente (Opções → Vídeo → Indicador de ataque). O servidor só consegue deixar o ataque instantâneo.
- **Comandos e mensagens em inglês** onde era assim no original: `/register`, `/login` e `/pay`. Os nomes em português continuam funcionando.
- **Ícone do servidor** (`server/server-icon.png`), gerado por `tools/make_icon.py`.

### Ainda falta

1. **Prints de tudo** para o dono comparar com os vídeos: Mina PvP, saguão das minas, Loja VIP e títulos do spawn.
   O dono reclamou do cursor lento quando o agente controla a tela, então pergunte antes de pegar o controle.
2. **Espada Anti-Magia**: confirmar com o dono o efeito.
3. **Pagamento real** no site: hoje `STORE_FAKE_PAYMENT=true`.
4. **Testar os `.bat` no Windows.**
5. Avisar antes de rodar `se7e build` com gente online.

## 7. Windows

- `setup-windows.bat` baixa Paper 26.1.2, ViaVersion, ViaBackwards, ViaRewind e WorldEdit, pergunta sobre o EULA e compila o plugin.
- `plugin\build.bat` compila. O classpath vai num arquivo de argumentos, por causa do limite de tamanho do cmd.
- `server\start.bat` liga o servidor.
- `site\start.bat` sobe o site (antes: `composer setup` e `php artisan migrate`).
- **Esses scripts ainda não foram testados no Windows.** Esse é o primeiro trabalho do agente Windows.
- Primeira vez, no console do servidor: `list`, `se7e build`, `op <nick>`. O primeiro comando depois de ligar às vezes falha (bug do Paper), por isso o `list` antes.
- MySQL: criar o banco `se7eplay` e ajustar `server/plugins/Se7ePlay/config.yml` → `mysql`.
