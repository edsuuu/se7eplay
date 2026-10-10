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

## 6. PENDENTE (o dono pediu e ainda não foi feito)

1. **Tirar o portal "Mundo Livre"** da sala de portais. No original não existia (pedido explícito).
2. **Portal das minas no spawn é todo branco.** Ao entrar nele e **ir correndo reto**, você cai direto no **portal da Mina PvP, que é feito de lajes**.
   - Ou seja: o saguão das minas precisa estar alinhado para que, saindo do portal de chegada e indo reto, você entre no portal de lajes da PvP.
   - A moldura do portal da Mina PvP já foi trocada para lajes duplas de pedra. Falta refazer o saguão: chegada voltada para esse portal, portal de chegada/saída branco.
   - Rever `osg 6:33–6:37` e `sg0 5:12–5:40`.
3. **Mina PvP**: o dono disse duas vezes que "ainda está totalmente diferente". A versão atual (`Builder.minePvp`) segue o `OSG 7:01–7:25`:
   - sala de chegada de pedra e pedregulho com glowstone e teto de vidro;
   - corredor com parede de baús do fim;
   - escada de tijolo atravessando o muro, descendo colada no muro com corrimão de vidro;
   - campo de 91×91 quase todo pedra, com muros altíssimos.
   - **Ele ainda não viu essa última versão.** Mandar print e comparar com `OSG 7:01–7:25` e com o `sg0` a partir de 4:00 (piso de lã vermelha com linhas de lâmpada e paredes de minério com quartzo).
   - No caminho do OSG aparece também uma sala de **arenito com piso de lã vermelha e listras vermelho/branco** (6:39–6:55), antes do portal da PvP.
4. **Minas normais** (Principal, Lápis, Madeira, VIP): conferir com `sg0 5:12`.
   - Hoje: portal na parede norte, corredor de 6 entre a parede e o cubo, balcão de lajes contínuo à direita do portal e escada de quartzo até o topo.
   - O dono pediu atenção ao **espaço entre o portal e a mina** e aos **lugares de vender**.
5. **Espada Anti-Magia**: confirmar o efeito (seção 3).
6. **Pagamento real** no site. Hoje `STORE_FAKE_PAYMENT=true` e qualquer um se dá VIP. Não abrir o site ao público assim.
7. Quando o dono jogar, ele pode cair no meio de algo que mudou com `se7e build`. Avisar antes de reconstruir com ele online.
8. Skins de jogador original não aparecem em `online-mode=false`. Se ele pedir, avaliar SkinsRestorer.

## 7. Windows

- `setup-windows.bat` baixa Paper 26.1.2, ViaVersion, ViaBackwards, ViaRewind e WorldEdit, pergunta sobre o EULA e compila o plugin.
- `plugin\build.bat` compila. O classpath vai num arquivo de argumentos, por causa do limite de tamanho do cmd.
- `server\start.bat` liga o servidor.
- `site\start.bat` sobe o site (antes: `composer setup` e `php artisan migrate`).
- **Esses scripts ainda não foram testados no Windows.** Esse é o primeiro trabalho do agente Windows.
- Primeira vez, no console do servidor: `list`, `se7e build`, `op <nick>`. O primeiro comando depois de ligar às vezes falha (bug do Paper), por isso o `list` antes.
- MySQL: criar o banco `se7eplay` e ajustar `server/plugins/Se7ePlay/config.yml` → `mysql`.
