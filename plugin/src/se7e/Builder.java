package se7e;

import org.bukkit.*;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/**
 * Constrói o mapa do 67Play como nos vídeos de 2014:
 * - spawn: coliseu de faixas de quartzo e lâmpada, templo grego no meio (onde se nasce, entre as placas),
 *   4 escadarias até os portais MINA / PVP / LOJA / PORTAIS com título de ouro e ícone em cima;
 * - loja verde (esmeralda + lâmpada) com os itens flutuando em cima de lajes;
 * - sala de portais, encantamentos e arena;
 * - minas num mundo separado ("minas"), cada uma fechada e com a sua loja.
 * Coordenadas relativas à origem; y = 0 é o piso.
 */
final class Builder {
    static World w;
    static int ox, oy, oz;
    static final BlockData LAMP = lamp();
    static final int R = 45, WALL = 48; // raio e altura do coliseu

    interface Pat { BlockData at(int x, int y, int z); }

    static BlockData lamp() {
        Lightable l = (Lightable) REDSTONE_LAMP.createBlockData();
        l.setLit(true);
        return l;
    }

    static Pat solid(Material m) { BlockData d = m.createBlockData(); return (x, y, z) -> d; }

    static Pat mix(long seed, Material a, Material b, double chanceB) {
        BlockData da = a.createBlockData(), db = b == REDSTONE_LAMP ? LAMP : b.createBlockData();
        return (x, y, z) -> new Random(seed ^ (x * 73856093L) ^ (y * 19349663L) ^ (z * 83492791L)).nextDouble() < chanceB ? db : da;
    }

    static void use(World world, int x, int y, int z) { w = world; ox = x; oy = y; oz = z; }

    static void build() {
        var data = Se7ePlay.plugin.data;
        for (String t : List.of("areas", "mines", "portals")) data.set(t, null);
        // warps antigos com hífen (mina-pvp...) viraram minapvp, minalapis...
        var old = data.getConfigurationSection("warps");
        if (old != null) for (String k : old.getKeys(false)) if (k.startsWith("mina-")) data.set("warps." + k, null);
        World hub = Hub.world();
        use(hub, 0, hub.getMinHeight() + 3, 0); // mundo plano: grama em -61
        spawn();
        // cada lugar bem longe do outro (1000 blocos)
        shopRoom(0, 1000);
        vipShopRoom(1000, 1000);
        portalsRoom(0, -1000);
        enchantRoom(1000, -1000);
        eventsRoom(-1000, -1000);
        fishingRoom(-1000, 1000);
        repairRoom(1000, 0);
        farmsRoom(0, 2000);
        arena(-1000, 0);
        use(Hub.minesWorld(), 0, 64, 0);
        minesLobby();
        minePrincipal(-1000, 0);
        mineLapis(1000, 0);
        mineMadeira(0, -1000);
        minePvp(0, 1000);
        mineVip(1000, 1000);
        mineAreia(-1000, -1000);
        Se7ePlay.plugin.data.set("warps.mundolivre", null); // no original não tinha portal pro Mundo Livre
        World plots = Bukkit.getWorld(Plots.WORLD);
        if (plots != null) {
            use(plots, 0, Plots.H, 0);
            plotSpawn();
            Plots.signAll();
        }
        Se7ePlay.plugin.save();
    }

    // ===================== helpers =====================

    static Block at(int x, int y, int z) { return w.getBlockAt(ox + x, oy + y, oz + z); }
    static void set(int x, int y, int z, Material m) { at(x, y, z).setType(m, false); }
    static void set(int x, int y, int z, BlockData d) { at(x, y, z).setBlockData(d, false); }

    static void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, m);
    }

    static void warp(String name, double x, double y, double z, float yaw) {
        Se7ePlay.plugin.setWarp(name, new Location(w, ox + x + 0.5, oy + y, oz + z + 0.5, yaw, 0));
    }

    static void area(String id, int x1, int y1, int z1, int x2, int y2, int z2, boolean pvp) {
        Hub.save("areas", id, w, BoundingBox.of(at(x1, y1, z1), at(x2, y2, z2)), pvp, null);
    }

    /** Apaga o que tinha na área (blocos, item frames e itens de vitrine) antes de construir de novo. */
    static void clear(int x1, int z1, int x2, int z2, int height) {
        fill(x1, 1, z1, x2, height, z2, AIR);
        w.getNearbyEntities(BoundingBox.of(at(x1, -1, z1), at(x2, height, z2)), e -> e instanceof ItemFrame || e instanceof Item || e instanceof TextDisplay || e instanceof Mannequin).forEach(Entity::remove);
    }

    /** Nome flutuando (text display nativo, sem plugin): sempre virado pra quem olha, com sombra e fundo escuro. */
    static void hologram(double x, double y, double z, String text) { hologram(x, y, z, text, 1.5f); }

    /** Texto flutuando menor (os avisos do spawn: 0.8 é mais ou menos o tamanho de uma placa). */
    static void hologram(double x, double y, double z, String text, float scale) {
        w.spawn(new Location(w, ox + x, oy + y, oz + z), TextDisplay.class, d -> {
            d.setText(Se7ePlay.color(text));
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(160, 0, 0, 0)); // fundo mais escuro: dá pra ler na frente de parede clara
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            d.setPersistent(true);
        });
    }

    static void writeSign(Block b, String... lines) {
        Sign s = (Sign) b.getState();
        for (int i = 0; i < lines.length; i++) s.getSide(Side.FRONT).setLine(i, Se7ePlay.color(lines[i]));
        s.setWaxed(true); // ninguém edita
        s.update(true, false);
    }

    /** Texto brilhando (dá pra ler no escuro); só em poucas placas: em centenas ele derruba o FPS (a loja tem ~700). */
    static void glow(int x, int y, int z) {
        Sign s = (Sign) at(x, y, z).getState();
        s.getSide(Side.FRONT).setGlowingText(true);
        s.update(true, false);
    }

    static void wallSign(int x, int y, int z, BlockFace facing, String... lines) {
        WallSign d = (WallSign) OAK_WALL_SIGN.createBlockData();
        d.setFacing(facing);
        set(x, y, z, d);
        writeSign(at(x, y, z), lines);
    }

    /** Placa num poste de cerca. */
    static void postSign(int x, int z, int y, BlockFace facing, String... lines) {
        set(x, y, z, OAK_FENCE);
        org.bukkit.block.data.type.Sign d = (org.bukkit.block.data.type.Sign) OAK_SIGN.createBlockData();
        d.setRotation(facing);
        set(x, y + 1, z, d);
        writeSign(at(x, y + 1, z), lines);
    }

    static void frame(int x, int y, int z, BlockFace facing, ItemStack item) {
        w.spawn(at(x, y, z).getLocation(), ItemFrame.class, f -> {
            f.setFacingDirection(facing, true);
            f.setItem(item, false);
            f.setFixed(true);
            f.setInvulnerable(true);
        });
    }

    /** Item girando em cima da laje (vitrine da loja); ninguém pega. */
    static void floating(int x, int y, int z, ItemStack it) {
        if (it == null) return;
        w.dropItem(at(x, y, z).getLocation().add(0.5, 0.6, 0.5), it, e -> {
            e.setGravity(false);
            e.setVelocity(new Vector());
            e.setCanPlayerPickup(false);
            e.setCanMobPickup(false);
            e.setUnlimitedLifetime(true);
            e.setWillAge(false);
            e.setInvulnerable(true);
            e.setPersistent(true);
            e.getPersistentDataContainer().set(Hub.DISPLAY, PersistentDataType.BYTE, (byte) 1);
        });
    }

    /** Vitrine: laje de pedra com o item flutuando, placa AdminShop na parede e (opcional) placa com o nome em português. */
    static void display(int x, int y, int z, BlockFace facing, int qty, String price, String item, String... label) {
        set(x, y, z, SMOOTH_STONE_SLAB);
        wallSign(x, y + 1, z, facing, "AdminShop", String.valueOf(qty), price, item);
        if (label.length > 0) wallSign(x, y + 2, z, facing, label); // nome em português logo em cima da placa de compra, sem pular fileira
        floating(x, y, z, Se7ePlay.shopItem(item, 1));
    }

    /** Loja da Mina Principal: item frame em cima da placa. */
    static void frameShop(int x, int y, int z, BlockFace facing, int qty, String price, String item) {
        wallSign(x, y, z, facing, "AdminShop", String.valueOf(qty), price, item);
        ItemStack it = Se7ePlay.shopItem(item, 1);
        if (it != null) frame(x, y + 1, z, facing, it);
    }

    static void portal(String warp, int x1, int y1, int z1, int x2, int y2, int z2) {
        Hub.save("portals", warp + "@" + w.getName() + "_" + (ox + x1) + "_" + (oy + y1) + "_" + (oz + z1), w, BoundingBox.of(at(x1, y1, z1), at(x2, y2, z2)), false, warp);
    }

    /** Portal de água 3x4 numa moldura, com placa num poste (linha 1 vermelha). */
    static void gate(String warp, int cx, int by, int cz, BlockFace facing, Material frameMat, String label) {
        int ux = -facing.getModZ(), uz = facing.getModX();
        for (int a = -2; a <= 2; a++)
            for (int h = 0; h <= 5; h++)
                set(cx + a * ux, by + h, cz + a * uz, Math.abs(a) == 2 || h == 0 || h == 5 ? frameMat : WATER);
        portal(warp, cx - ux, by + 1, cz - uz, cx + ux, by + 4, cz + uz);
        // nome flutuando na frente do portal (sem placa), virado pra quem olha
        hologram(cx + 0.5 + facing.getModX() * 1.2, by + 3.4, cz + 0.5 + facing.getModZ() * 1.2, "&c&l" + label + "\n&7Entre no portal");
    }

    static BlockData facing(Material m, BlockFace f) {
        Directional d = (Directional) m.createBlockData();
        d.setFacing(f);
        return d;
    }

    static Stairs stairs(Material m, BlockFace facing) {
        Stairs s = (Stairs) m.createBlockData();
        s.setFacing(facing);
        return s;
    }

    /** Sala fechada: piso, paredes e teto pelos padrões. */
    static void room(int cx, int cz, int hx, int hz, int h, Pat floor, Pat wall, Pat roof) {
        clear(cx - hx, cz - hz, cx + hx, cz + hz, h + 2);
        for (int x = cx - hx; x <= cx + hx; x++)
            for (int z = cz - hz; z <= cz + hz; z++) {
                boolean edge = Math.abs(x - cx) == hx || Math.abs(z - cz) == hz;
                set(x, 0, z, (edge ? wall : floor).at(x, 0, z));
                if (edge) for (int y = 1; y <= h; y++) set(x, y, z, wall.at(x, y, z));
                set(x, h + 1, z, roof.at(x, h + 1, z));
            }
        area(roomId(cx, cz), cx - hx, 0, cz - hz, cx + hx, h + 1, cz + hz, false);
    }

    static String roomId(int cx, int cz) { return w.getName() + "_" + cx + "_" + cz; }

    // ===================== letreiros de blocos =====================

    static final Map<Character, String[]> FONT = Map.ofEntries(
            Map.entry('A', new String[]{".XX.", "X..X", "XXXX", "X..X", "X..X"}),
            Map.entry('I', new String[]{"XXX", ".X.", ".X.", ".X.", "XXX"}),
            Map.entry('J', new String[]{"..X", "..X", "..X", "X.X", ".X."}),
            Map.entry('L', new String[]{"X..", "X..", "X..", "X..", "XXX"}),
            Map.entry('M', new String[]{"X...X", "XX.XX", "X.X.X", "X...X", "X...X"}),
            Map.entry('N', new String[]{"X..X", "XX.X", "X.XX", "X..X", "X..X"}),
            Map.entry('O', new String[]{".XX.", "X..X", "X..X", "X..X", ".XX."}),
            Map.entry('P', new String[]{"XXX.", "X..X", "XXX.", "X...", "X..."}),
            Map.entry('R', new String[]{"XXX.", "X..X", "XXX.", "X.X.", "X..X"}),
            Map.entry('S', new String[]{".XXX", "X...", ".XX.", "...X", "XXX."}),
            Map.entry('T', new String[]{"XXX", ".X.", ".X.", ".X.", ".X."}),
            Map.entry('V', new String[]{"X...X", "X...X", "X...X", ".X.X.", "..X.."}),
            Map.entry('E', new String[]{"XXX", "X..", "XXX", "X..", "XXX"}),
            Map.entry('Y', new String[]{"X...X", ".X.X.", "..X..", "..X..", "..X.."}),
            Map.entry('6', new String[]{"XXX", "X..", "XXX", "X.X", "XXX"}),
            Map.entry('7', new String[]{"XXX", "..X", "..X", ".X.", ".X."}),
            Map.entry(' ', new String[]{"..", "..", "..", "..", ".."}));

    // ícones em pixel art em cima dos títulos (D diamante, E esmeralda, G ouro, B madeira, K carvão)
    static final Map<String, String[]> ICONS = Map.of(
            "PVP", new String[]{"..........DD.", ".........DDD.", "........DDD..", ".......DDD...", "....G.DDD....", "....GGDD.....",
                    ".....GG......", "....B.GG.....", "...B.........", "..B..........", ".GG..........", ".G..........."}, // cabo no meio da lâmina
            "MINA", new String[]{"..DDDDD..", ".D..B..D.", "D...B...D", "....B....", "....B....", "....B....", "....B...."},
            "LOJA", new String[]{"DD.....DD", "DDD...DDD", "DDDDDDDDD", ".DDDDDDD.", ".DDDDDDD.", ".DDDDDDD.", ".DDDDDDD."},
            "PORTAIS", new String[]{"..EEEEE..", ".EKKKKKE.", "EKKKKKKKE", "EKKKKKKKE", "EKKKKKKKE", ".EKKKKKE.", "..EEEEE.."}); // o dono montou assim no jogo
    static final Map<Character, Material> ICON_BLOCKS = Map.of('D', DIAMOND_BLOCK, 'E', EMERALD_BLOCK, 'G', GOLD_BLOCK, 'B', OAK_PLANKS, 'K', COAL_BLOCK);

    static int width(String s) {
        int wd = -1;
        for (char c : s.toCharArray()) wd += FONT.get(c)[0].length() + 1;
        return wd;
    }

    /** Retângulo vertical centrado em (cx, cz), da altura y para cima, deslocando ±half na direção (rx, rz). */
    static void rect(int cx, int y, int cz, int rx, int rz, int half, int height, BlockData d) {
        for (int t = -half; t <= half; t++)
            for (int h = 0; h < height; h++) set(cx + rx * t, y + h, cz + rz * t, d);
    }

    /** Letreiro de 5 de altura centrado; y = linha de baixo; (rx, rz) = sentido da leitura. */
    static void text(String s, int cx, int y, int cz, int rx, int rz, Material ink) {
        int t = -width(s) / 2;
        for (char c : s.toCharArray()) {
            String[] g = FONT.get(c);
            for (int row = 0; row < 5; row++)
                for (int col = 0; col < g[row].length(); col++)
                    if (g[row].charAt(col) == 'X') set(cx + rx * (t + col), y + 4 - row, cz + rz * (t + col), ink);
            t += g[0].length() + 1;
        }
    }

    /**
     * Letreiro grande num plano que corre no eixo z (lido de norte pra sul por quem olha pro leste): só as letras,
     * com glowstone em volta delas (o dono não quis fundo); cada ponto da fonte vira um quadrado scale x scale.
     * Devolve o z do meio de cada letra.
     */
    static int[] wallText(String s, int x, int y, int cz, int scale, Material ink) {
        int wd = width(s) * scale, h = 5 * scale, z0 = cz - wd / 2;
        boolean[][] on = new boolean[wd + 2][h + 2]; // [z - z0 + 1][y - y0 + 1], com 1 de folga em volta
        int[] mid = new int[s.length()];
        int t = 0;
        for (int i = 0; i < s.length(); i++) {
            String[] g = FONT.get(s.charAt(i));
            for (int row = 0; row < 5; row++)
                for (int col = 0; col < g[row].length(); col++)
                    if (g[row].charAt(col) == 'X')
                        for (int a = 0; a < scale; a++)
                            for (int b = 0; b < scale; b++) on[t + col * scale + a + 1][(4 - row) * scale + b + 1] = true;
            mid[i] = z0 + t + g[0].length() * scale / 2;
            t += (g[0].length() + 1) * scale;
        }
        for (int dz = 0; dz < wd + 2; dz++)
            for (int dy = 0; dy < h + 2; dy++) {
                boolean near = false;
                for (int i = -1; i <= 1 && !near; i++)
                    for (int j = -1; j <= 1 && !near; j++) {
                        int zz = dz + i, yy = dy + j;
                        near = zz >= 0 && yy >= 0 && zz < wd + 2 && yy < h + 2 && on[zz][yy];
                    }
                if (on[dz][dy]) set(x, y + dy - 1, z0 + dz - 1, ink);
                else if (near) set(x, y + dy - 1, z0 + dz - 1, GLOWSTONE);
            }
        return mid;
    }

    static void icon(String[] rows, int cx, int y, int cz, int rx, int rz) {
        int t0 = -rows[0].length() / 2;
        for (int row = 0; row < rows.length; row++)
            for (int col = 0; col < rows[row].length(); col++) {
                Material m = ICON_BLOCKS.get(rows[row].charAt(col));
                if (m != null) set(cx + rx * (t0 + col), y + rows.length - 1 - row, cz + rz * (t0 + col), m);
            }
    }

    // ===================== SPAWN =====================

    static void spawn() {
        clear(-R - 4, -R - 4, R + 4, R + 4, DOME_TOP + 2);
        fill(-R - 4, 0, -R - 4, R + 4, 0, R + 4, GRASS_BLOCK);
        for (int x = -R - 4; x <= R + 4; x++)
            for (int z = -R - 4; z <= R + 4; z++) {
                double d = Math.sqrt(x * x + z * z);
                // muro: faixas verticais de coluna de quartzo e lâmpada acesa, fechando um pouco no topo
                BlockData column = Math.floorMod(Math.round(Math.atan2(z, x) * R), 4) == 0 ? LAMP : QUARTZ_PILLAR.createBlockData();
                // perto de cada portal o muro vira uma fachada reta, pro título não sumir atrás da curva
                int s = Math.max(Math.abs(x), Math.abs(z)), t = Math.min(Math.abs(x), Math.abs(z));
                if (t <= 21) {
                    boolean facade = s >= R && s <= R + 2 || t >= 19 && d >= R - 0.5 && s <= R + 2;
                    if (facade) fill(x, 1, z, x, WALL, z, t % 4 == 0 ? REDSTONE_LAMP : QUARTZ_PILLAR);
                    if (facade && t % 4 == 0) for (int y = 1; y <= WALL; y++) set(x, y, z, LAMP);
                    if (s >= R - 1 || d >= R) { set(x, 0, z, QUARTZ_BLOCK); continue; }
                } else {
                    for (int y = 1; y <= WALL; y++) {
                        double lean = y > 38 ? (y - 38) * 0.6 : 0;
                        if (d >= R - lean && (d < R + 2.5 - lean || y > 38 && s <= R + 2)) set(x, y, z, column); // maciço até a borda em cima: sem fresta do lado da fachada
                    }
                    if (d >= R) { set(x, 0, z, QUARTZ_BLOCK); continue; }
                }
                // chão: praça de pedra em volta do templo, quartzo branco e jardins de grama
                Material floor = QUARTZ_BLOCK;
                if (d < 13) floor = STONE_BRICKS;
                else if (d < 14) floor = NETHER_BRICKS;
                else if (Math.min(Math.abs(x), Math.abs(z)) >= 9 && d >= 17 && d < R - 4) floor = GRASS_BLOCK;
                if (d >= 14 && d < 15) set(x, 0, z, LAMP);
                else set(x, 0, z, floor);
            }
        // árvores de verdade nos jardins (o próprio jogo gera) e farinha de osso pra ter grama e flor
        TreeType[] kinds = {TreeType.TREE, TreeType.BIRCH, TreeType.BIG_TREE};
        int n = 0;
        for (int[] t : new int[][]{{24, 24}, {-24, 24}, {24, -24}, {-24, -24}, {33, 12}, {-33, 12}, {33, -12}, {-33, -12}, {12, 33}, {-12, 33}, {12, -33}, {-12, -33}})
            w.generateTree(at(t[0], 1, t[1]).getLocation(), kinds[n++ % kinds.length]);
        Random bone = new Random(7);
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++)
                if (at(x, 0, z).getType() == GRASS_BLOCK && at(x, 1, z).getType() == AIR && bone.nextInt(25) == 0) at(x, 0, z).applyBoneMeal(BlockFace.UP);

        BlockFace[] dirs = {NORTH, EAST, SOUTH, WEST};
        String[] titles = {"MINA", "PVP", "LOJA", "PORTAIS"};
        String[] warps = {"minas", "pvp", "loja", "portais"};
        Material[] frames = {QUARTZ_BLOCK, QUARTZ_BLOCK, GOLD_BLOCK, LAPIS_BLOCK}; // portal das minas é todo branco
        for (int i = 0; i < 4; i++) {
            BlockFace d = dirs[i];
            int dx = d.getModX(), dz = d.getModZ(), rx = -dz, rz = dx;
            // caminho: pedra no meio, meio-fio de nether brick, faixa de lâmpada e quartzo (sem cerca viva: o dono tirou)
            for (int s = 14; s <= R - 19; s++)
                for (int p = -6; p <= 6; p++) {
                    int x = dx * s + rx * p, z = dz * s + rz * p, ap = Math.abs(p);
                    if (ap <= 2) set(x, 0, z, STONE_BRICKS);
                    else if (ap == 3) { set(x, 0, z, NETHER_BRICKS); set(x, 1, z, NETHER_BRICKS); }
                    else if (ap == 4) set(x, 0, z, LAMP);
                    else if (ap == 5) set(x, 0, z, QUARTZ_BLOCK);
                }
            // baús do fim no pé da escada e placas de VIP
            for (int p : new int[]{-5, 5}) {
                set(dx * (R - 21) + rx * p, 1, dz * (R - 21) + rz * p, ENDER_CHEST);
                set(dx * (R - 20) + rx * p, 1, dz * (R - 20) + rz * p, ENDER_CHEST);
            }
            hologram(dx * 17 + rx * 5 + 0.5, 3.2, dz * 17 + rz * 5 + 0.5,
                    "&6&l★ &e&lQUER SER VIP? &6&l★\n&fDigite &a&l/comprarvip\n&7Fly, Mina VIP, Loja VIP\n&7e 30% de desconto na loja", 1.3f);
            // escadaria de pedra com corrimão de nether brick subindo até o portal no muro
            for (int k = 1; k <= 15; k++)
                for (int p = -2; p <= 2; p++) {
                    int s = R - 19 + k, x = dx * s + rx * p, z = dz * s + rz * p;
                    if (Math.abs(p) <= 1) {
                        fill(x, 1, z, x, k - 1, z, STONE_BRICKS);
                        set(x, k, z, stairs(STONE_BRICK_STAIRS, d));
                    } else fill(x, 1, z, x, k + 1, z, NETHER_BRICKS); // corrimão: mureta 1 acima do degrau
                }
            for (int s = R - 3; s <= R - 2; s++)
                for (int p = -2; p <= 2; p++) {
                    int x = dx * s + rx * p, z = dz * s + rz * p;
                    fill(x, 1, z, x, Math.abs(p) <= 1 ? 15 : 16, z, Math.abs(p) <= 1 ? STONE_BRICKS : NETHER_BRICKS);
                }
            bigPortal(warps[i], dx * (R - 1), 15, dz * (R - 1), d, frames[i], titles[i]);
        }
        house(-22, 12); // depois dos caminhos: abre a cerca viva na frente da porta
        temple();
        staffWall();
        // telhado de vidro em cúpula: continua a curva do muro (que vem fechando do 38 ao 48) e vai subindo em degraus
        // até fechar lá em cima. Onde a cúpula não chega (em cima do muro e das fachadas retas dos portais) é quartzo
        for (int x = -R - 3; x <= R + 3; x++)
            for (int z = -R - 3; z <= R + 3; z++) {
                int hi = (int) Math.floor(dome(Math.hypot(x, z)));
                if (hi <= WALL) { set(x, WALL + 1, z, Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0 ? LAMP : QUARTZ_BLOCK.createBlockData()); continue; }
                // desce até a altura do vizinho mais baixo, pra não ficar fresta entre um degrau e outro
                int lo = hi;
                for (int[] nb : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    lo = Math.min(lo, Math.max(WALL + 1, (int) Math.floor(dome(Math.hypot(x + nb[0], z + nb[1])))));
                fill(x, Math.min(hi, lo + 1), z, x, hi, z, GLASS);
            }
        area("spawn", -R, 0, -R, R, DOME_TOP + 2, R, false);
    }

    // cúpula: esfera que encosta no topo do muro (raio R - 6 no 48) com a mesma inclinação dele (0.6 por bloco)
    static final double DOME_R0 = R - 6, DOME_YC = WALL - 0.6 * DOME_R0, DOME_RS = Math.hypot(DOME_R0, WALL - DOME_YC);
    static final int DOME_TOP = (int) (DOME_YC + DOME_RS) + 1;

    /** Altura do vidro da cúpula a uma distância d do meio (abaixo do muro quando está fora dela). */
    static double dome(double d) { return d >= DOME_RS ? 0 : DOME_YC + Math.sqrt(DOME_RS * DOME_RS - d * d); }

    /** Portal redondo de água no muro, borda de lâmpada, título de ouro sobre vermelho e ícone em cima. */
    static void bigPortal(String warp, int cx, int by, int cz, BlockFace out, Material frameMat, String title) {
        int ux = -out.getModZ(), uz = out.getModX(), r = 5;
        for (int a = -6; a <= 6; a++)
            for (int h = 1; h < by; h++) set(cx + a * ux, h, cz + a * uz, QUARTZ_BLOCK); // base embutida no muro
        for (int a = -r - 1; a <= r + 1; a++)
            for (int h = -1; h <= 2 * r + 1; h++) {
                int x = cx + a * ux, y = by + h, z = cz + a * uz;
                if (inOct(a, h, r)) {
                    boolean edge = !inOct(a - 1, h, r) || !inOct(a + 1, h, r) || !inOct(a, h - 1, r) || !inOct(a, h + 1, r);
                    set(x, y, z, edge ? frameMat : WATER);
                } else if (inOct(a - 1, h, r) || inOct(a + 1, h, r) || inOct(a, h - 1, r) || inOct(a, h + 1, r))
                    set(x, y, z, title.equals("MINA") ? QUARTZ_BLOCK : GLOWSTONE); // contorno de glowstone (o da MINA é todo branco)
            }
        portal(warp, cx - (r - 1) * ux, by + 1, cz - (r - 1) * uz, cx + (r - 1) * ux, by + 2 * r - 1, cz + (r - 1) * uz);
        // quem olha da praça (de frente para o muro) lê da esquerda para a direita
        int y0 = by + 2 * r + 3, half = Math.min(width(title) / 2 + 2, 17); // moldura até 18 do meio: mais longe ela fica atrás das colunas da fachada
        rect(cx, y0 - 1, cz, ux, uz, half + 1, 9, LAMP);
        rect(cx, y0, cz, ux, uz, half, 7, RED_WOOL.createBlockData());
        text(title, cx - out.getModX(), y0 + 1, cz - out.getModZ(), ux, uz, GOLD_BLOCK); // letras saltadas um bloco da lã, pra fora (pro lado da praça)
        icon(ICONS.get(title), cx, y0 + 9, cz, ux, uz);
    }

    static boolean inOct(int a, int h, int r) { return Math.abs(a) <= r && h >= 0 && h <= 2 * r && Math.abs(a) + Math.abs(h - r) <= r + 3; }

    /**
     * Casinha branca do jardim (sg0, no caminho do spawn): quartzo com colunas, janelas de vidro, porta com moldura de
     * ouro, telhado de duas águas de escada de quartzo e degrau na frente. Porta virada pro caminho (norte).
     */
    static void house(int cx, int cz) {
        int hx = 4, hz = 3, h = 3;
        for (int x = cx - hx - 1; x <= cx + hx + 1; x++)
            for (int z = cz - hz - 2; z <= cz + hz + 1; z++) fill(x, 1, z, x, h + 6, z, AIR);
        for (int x = cx - hx; x <= cx + hx; x++)
            for (int z = cz - hz; z <= cz + hz; z++) {
                set(x, 0, z, QUARTZ_BLOCK);
                boolean edge = Math.abs(x - cx) == hx || Math.abs(z - cz) == hz;
                if (!edge) continue;
                boolean corner = Math.abs(x - cx) == hx && Math.abs(z - cz) == hz;
                for (int y = 1; y <= h; y++) set(x, y, z, corner ? QUARTZ_PILLAR : y == 2 ? GLASS : QUARTZ_BLOCK);
            }
        // porta com moldura de ouro na parede da frente (norte)
        int zd = cz - hz;
        for (int y = 1; y <= h; y++) { set(cx - 1, y, zd, GOLD_BLOCK); set(cx + 1, y, zd, GOLD_BLOCK); set(cx, y, zd, y == h ? GOLD_BLOCK.createBlockData() : AIR.createBlockData()); }
        for (int x = cx - 2; x <= cx + 2; x++) set(x, 0, zd - 1, QUARTZ_SLAB);
        for (int x = cx - hx - 1; x <= cx + hx + 1; x++) fill(x, 1, zd - 3, x, 2, zd - 2, AIR); // tira a cerca viva da frente
        // telhado de duas águas (cumeeira no x do meio)
        for (int k = 0; k <= hx + 1; k++)
            for (int z = cz - hz - 1; z <= cz + hz + 1; z++) {
                int y = h + 1 + k;
                if (k == hx + 1) { set(cx, y - 1, z, QUARTZ_BLOCK); continue; }
                set(cx - hx - 1 + k, y, z, stairs(QUARTZ_STAIRS, EAST));
                set(cx + hx + 1 - k, y, z, stairs(QUARTZ_STAIRS, WEST));
                if (Math.abs(z - cz) == hz + 1 || Math.abs(z - cz) == hz) for (int x = cx - hx + k; x <= cx + hx - k; x++) set(x, y, z, QUARTZ_BLOCK);
            }
        // é o tutorial: título em cima do telhado (na frente ele entrava no beiral) e as placas por dentro
        hologram(cx + 0.5, h + hx + 3.2, cz + 0.5, "&e&lTUTORIAL\n&7Entre e leia as placas");
        String[][] tips = {{"&1&l1. Login", "/register", "senha senha", "/login senha"},
                {"&1&l2. Kit", "/kit pvp", "a cada", "10 minutos"},
                {"&1&l3. Minas", "portal MINA", "minere e venda", "na loja da mina"},
                {"&1&l4. Rankup", "/rankup", "libera minas", "melhores"},
                {"&1&l5. Loja", "portal LOJA", "direito compra", "esquerdo vende"},
                {"&1&l6. PvP", "portal PVP", "arenas e a", "Mina PvP"},
                {"&1&l7. Plot", "/plot claim", "/p h pra ir", "VIP tem /fly"},
                {"&1&l8. Ajuda", "/comandos", "/tpa /sethome", "/money /pay"}};
        for (int i = 0; i < tips.length; i++) {
            boolean west = i < 4;
            int z = cz - hz + 1 + (i % 4) * 2 - (i % 4 > 1 ? 1 : 0);
            if (Math.abs(z - cz) >= hz) z = cz + hz - 1;
            wallSign(west ? cx - hx + 1 : cx + hx - 1, 2, z, west ? EAST : WEST, tips[i]);
        }
    }

    /**
     * Staff no spawn (sg0, no caminho do spawn pro portal MINA, do lado esquerdo): pra cada Dono/Admin/Mod, o boneco em
     * pé num pedestal de quartzo com a skin da pessoa e o nome e o cargo flutuando em cima (sem painel atrás: o dono tirou).
     * Refeito no se7e build e quando alguém ganha ou perde cargo de staff.
     */
    static void staffWall() {
        int xf = -6, z0 = -16, max = 9; // ponytail: 9 lugares (z -17 a -25); mais staff que isso, aumentar o mural
        var ranks = Se7ePlay.plugin.data.getConfigurationSection("ranks");
        List<String> order = List.of("dono", "admin", "mod");
        List<String[]> staff = new java.util.ArrayList<>();
        if (ranks != null)
            for (String rank : order)
                for (String u : ranks.getKeys(false))
                    if (rank.equals(ranks.getString(u))) {
                        String name = Bukkit.getOfflinePlayer(java.util.UUID.fromString(u)).getName();
                        if (name != null && staff.size() < max) staff.add(new String[]{name, rank});
                    }
        w.getNearbyEntities(BoundingBox.of(at(xf - 1, 0, z0 - max - 2), at(xf + 2, 7, z0 + 1)), e -> e instanceof Mannequin || e instanceof TextDisplay).forEach(Entity::remove);
        fill(xf - 1, 1, z0, xf, 5, z0 - max - 1, AIR); // onde ficava o painel de quartzo
        for (int k = 1; k <= max; k++) {
            int z = z0 - k;
            int i = k - 1;
            if (i >= staff.size()) continue;
            String name = staff.get(i)[0], rank = staff.get(i)[1];
            String color = Board.nameColor(Se7ePlay.color(Board.ranks().getString(rank + ".prefix"))).toString();
            String label = rank.equals("mod") ? "Moderador" : Se7ePlay.titleCase(rank);
            set(xf, 1, z, CHISELED_QUARTZ_BLOCK); // pedestal
            w.spawn(new Location(w, ox + xf + 0.5, oy + 2, oz + z + 0.5, -90, 0), Mannequin.class, m -> {
                m.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile().name(name).build()); // skin pelo nick
                m.setCustomName(Se7ePlay.color(color + "&l" + name));
                m.setCustomNameVisible(true);
                m.setDescription(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(Se7ePlay.color(color + label)));
                m.setImmovable(true);
                m.setInvulnerable(true);
                m.setAI(false);
                m.setCollidable(false);
                m.setSilent(true);
                m.setRemoveWhenFarAway(false);
                m.setPersistent(true);
            });
        }
    }

    /** Refaz só o mural (quando muda o cargo de alguém da staff). */
    static void refreshStaffWall() {
        World hub = Hub.world();
        use(hub, 0, hub.getMinHeight() + 3, 0);
        staffWall();
    }

    /** Templo grego de quartzo: plataforma com degraus, colunas, viga de nether brick, frontão e beacon no meio. */
    static void temple() {
        fill(-7, 1, -7, 7, 2, 7, QUARTZ_BLOCK);
        for (BlockFace d : new BlockFace[]{NORTH, EAST, SOUTH, WEST})
            for (int p = -2; p <= 2; p++) {
                int rx = -d.getModZ(), rz = d.getModX();
                set(d.getModX() * 8 + rx * p, 1, d.getModZ() * 8 + rz * p, stairs(QUARTZ_STAIRS, d.getOppositeFace()));
                set(d.getModX() * 7 + rx * p, 2, d.getModZ() * 7 + rz * p, stairs(QUARTZ_STAIRS, d.getOppositeFace()));
            }
        for (int x = -6; x <= 6; x++)
            for (int z = -6; z <= 6; z++)
                set(x, 2, z, x % 3 == 0 && z % 3 == 0 && !(x == 0 && z == 0) ? LAMP : CHISELED_QUARTZ_BLOCK.createBlockData());
        fill(-1, 1, -1, 1, 2, 1, IRON_BLOCK); // base de ferro embaixo e em volta: o beacon fica embutido no piso (como o dono deixou)
        set(0, 2, 0, BEACON);
        Beacon beacon = (Beacon) at(0, 2, 0).getState();
        beacon.setPrimaryEffect(PotionEffectType.SPEED); // o feixe; Velocidade II, Regeneração e Super Pulo vêm do Hub.spawnBuffs
        beacon.update(true, false);
        for (int[] c : new int[][]{{6, 6}, {6, -6}, {-6, 6}, {-6, -6}, {2, 6}, {-2, 6}, {2, -6}, {-2, -6}, {6, 2}, {6, -2}, {-6, 2}, {-6, -2}})
            fill(c[0], 3, c[1], c[0], 9, c[1], QUARTZ_PILLAR);
        for (int x = -7; x <= 7; x++)
            for (int z = -7; z <= 7; z++)
                set(x, 10, z, Math.max(Math.abs(x), Math.abs(z)) >= 6 ? NETHER_BRICKS : Math.abs(x) <= 1 && Math.abs(z) <= 1 ? GLASS : SMOOTH_QUARTZ);
        // telhado de duas águas (cumeeira norte-sul), frontões triangulares na frente e atrás
        for (int h = 0; h <= 6; h++)
            for (int z = -7; z <= 7; z++)
                for (int x = -(7 - h); x <= 7 - h; x++) {
                    if (x == 0 && Math.abs(z) <= 1) set(x, 11 + h, z, GLASS); // feixe do beacon
                    else if (Math.abs(x) == 7 - h) set(x, 11 + h, z, stairs(QUARTZ_STAIRS, x < 0 ? EAST : WEST));
                    else set(x, 11 + h, z, QUARTZ_BLOCK);
                }
        set(0, 15, -7, LAMP);
        set(0, 15, 7, LAMP);
        for (int[] c : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) set(c[0], 3, c[1], ENDER_CHEST);
        // textos do spawn (eram as placas dos vídeos), flutuando
        hologram(4.5, 3.8, 4.5, "&5Bem Vindo ao\n&c&lFullPvP &6&l67&e&lPlay\n&7Farme a sua &6&lAURA", 0.8f);
        hologram(-3.5, 3.8, 4.5, "&cDIGITE\n&f/register senha senha\n&cpara registrar", 0.8f);
        hologram(-3.5, 3.8, -3.5, "&cDIGITE\n&f/login senha\n&cpara logar", 0.8f);
        hologram(4.5, 3.8, -3.5, "&fPara saber mais comandos\n&fdigite &c/comandos", 0.8f);
        hologram(5.5, 3.8, 0.5, "&f&lRegras:\n&fRespeite todos\n&fSem hack/fake\n&cHack = ban", 0.8f);
        hologram(-4.5, 3.8, 0.5, "&fA staff não se responsabiliza\n&fpor itens perdidos", 0.8f);
        hologram(-4.5, 2.6, -14.5, "&e&lSugestões\n&fDigite &e/sugestao <sua ideia>", 0.8f); // do lado do mural da staff
        warp("spawn", 0, 3, 0, 180); // nasce em cima do beacon embutido (no feixe de luz), no meio das placas, olhando para a MINA
        w.setSpawnLocation(Se7ePlay.plugin.warp("spawn"));
    }

    // ===================== LOJA (verde) =====================

    /** Armas especiais: nas duas lojas, bem na frente de quem entra. Preço da Loja VIP; na loja normal é 5x. */
    static final Object[][] SPECIALS = {{"Raio", 500000}, {"Flechas", 450000}, {"Platina", 400000}, {"Terremoto", 600000}, {"Antimagia", 550000}}; // VIP ainda paga 30% a menos

    /** Nome da arma na placa igual ao do item (mesma cor e negrito), quebrado em 2 linhas: "&6&lEspada" / "&6&lTerremoto". */
    static String[] weaponLabel(String id) {
        String name = Se7ePlay.plugin.getConfig().getString("weapons." + id.toLowerCase() + ".name", id);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^((?:&[0-9a-fk-or])*)(.*)$").matcher(name);
        m.matches();
        String codes = m.group(1), text = m.group(2);
        int sp = text.indexOf(' ');
        return sp < 0 ? new String[]{codes + text, ""} : new String[]{codes + text.substring(0, sp), codes + text.substring(sp + 1)};
    }

    /**
     * Loja principal: na frente de quem entra as armas especiais e as maçãs douradas; atrás, corredores de prateleiras
     * com todos os blocos, um tipo por lado de prateleira. Cada item tem as placas em triângulo (1; 16, 32 e 64).
     */
    static void shopRoom(int cx, int cz) {
        int hx = 24, hz = 37;
        Pat wall = (x, y, z) -> Math.floorMod(x + z + y, 4) == 0 ? LAMP : EMERALD_BLOCK.createBlockData();
        room(cx, cz, hx, hz, 8, (x, y, z) -> Math.floorMod(x - z, 4) == 0 ? LAMP : EMERALD_BLOCK.createBlockData(), wall, solid(GLASS));
        // prateleiras (1 de grossura, placas dos dois lados) com corredores entre elas; no fundo sobram 3 blocos pra
        // passar de um corredor pro outro
        int[] shelves = {-17, -11, -5, 5, 11, 17};
        for (int s : shelves)
            for (int z = cz - 33; z <= cz + 14; z++)
                for (int y = 1; y <= 5; y++) set(cx + s, y, z, wall.at(cx + s, y, z));
        // cada lado: x da coluna das placas, para onde elas olham, categoria e itens {material, preço de 1}
        Object[][][] sides = {
                {{cx - 23, EAST, "&2&lNATUREZA", ""}, {DIRT, 10}, {GRASS_BLOCK, 20}, {SAND, 15}, {RED_SAND, 20}, {GRAVEL, 15}, {CLAY, 40},
                        {MOSS_BLOCK, 30}, {ICE, 40}, {PACKED_ICE, 80}, {SNOW_BLOCK, 30}, {OAK_LEAVES, 15}, {CACTUS, 30}},
                {{cx - 18, WEST, "&2&lMADEIRAS", "&2Toras"}, {OAK_LOG, 60}, {SPRUCE_LOG, 60}, {BIRCH_LOG, 60}, {JUNGLE_LOG, 60}, {ACACIA_LOG, 60},
                        {DARK_OAK_LOG, 60}, {MANGROVE_LOG, 60}, {CHERRY_LOG, 60}, {PALE_OAK_LOG, 60}, {CRIMSON_STEM, 80}, {WARPED_STEM, 80}, {BAMBOO_BLOCK, 60}},
                {{cx - 16, EAST, "&2&lMADEIRAS", "&2Tabuas"}, {OAK_PLANKS, 20}, {SPRUCE_PLANKS, 20}, {BIRCH_PLANKS, 20}, {JUNGLE_PLANKS, 20},
                        {ACACIA_PLANKS, 20}, {DARK_OAK_PLANKS, 20}, {MANGROVE_PLANKS, 20}, {CHERRY_PLANKS, 20}, {PALE_OAK_PLANKS, 20},
                        {CRIMSON_PLANKS, 25}, {WARPED_PLANKS, 25}, {BAMBOO_PLANKS, 20}},
                {{cx - 12, WEST, "&7&lPEDRAS", ""}, {STONE, 30}, {COBBLESTONE, 15}, {MOSSY_COBBLESTONE, 40}, {SMOOTH_STONE, 40}, {STONE_BRICKS, 90},
                        {MOSSY_STONE_BRICKS, 100}, {CRACKED_STONE_BRICKS, 100}, {CHISELED_STONE_BRICKS, 100}, {ANDESITE, 30}, {POLISHED_ANDESITE, 40},
                        {DIORITE, 30}, {POLISHED_DIORITE, 40}},
                {{cx - 10, EAST, "&7&lPEDRAS", "&7Deepslate"}, {GRANITE, 30}, {POLISHED_GRANITE, 40}, {DEEPSLATE, 40}, {COBBLED_DEEPSLATE, 30},
                        {POLISHED_DEEPSLATE, 50}, {DEEPSLATE_BRICKS, 60}, {DEEPSLATE_TILES, 60}, {TUFF, 30}, {TUFF_BRICKS, 60}, {CALCITE, 40},
                        {BLACKSTONE, 40}, {POLISHED_BLACKSTONE, 60}},
                {{cx - 6, WEST, "&c&lTIJOLOS", "&cE Arenito"}, {BRICKS, 110}, {MUD_BRICKS, 60}, {NETHER_BRICKS, 60}, {RED_NETHER_BRICKS, 80},
                        {END_STONE_BRICKS, 80}, {PRISMARINE, 80}, {PRISMARINE_BRICKS, 100}, {DARK_PRISMARINE, 120}, {SANDSTONE, 40},
                        {CUT_SANDSTONE, 50}, {SMOOTH_SANDSTONE, 50}, {RED_SANDSTONE, 50}},
                {{cx - 4, EAST, "&4&lPVP", ""}, {DIAMOND_HELMET, 7000}, {DIAMOND_CHESTPLATE, 8000}, {DIAMOND_LEGGINGS, 3000}, {DIAMOND_BOOTS, 2000},
                        {DIAMOND_SWORD, 6000}, {BOW, 3000}, {ARROW, 31}, {EXPERIENCE_BOTTLE, 156}, {MUSHROOM_STEW, 50}, {COBWEB, 125},
                        {FERMENTED_SPIDER_EYE, 4000}, {GLASS_BOTTLE, 31}},
                {{cx + 4, WEST, "&f&lQUARTZO", "&fE Minerios"}, {QUARTZ_BLOCK, 94}, {QUARTZ_PILLAR, 94}, {CHISELED_QUARTZ_BLOCK, 100}, {SMOOTH_QUARTZ, 100},
                        {QUARTZ_BRICKS, 100}, {IRON_BLOCK, 900}, {GOLD_BLOCK, 1800}, {DIAMOND_BLOCK, 9000}, {EMERALD_BLOCK, 9000}, {LAPIS_BLOCK, 400},
                        {REDSTONE_BLOCK, 300}, {COAL_BLOCK, 150}},
                {{cx + 6, EAST, "&e&lLUZ", "&eE Decoracao"}, {GLOWSTONE, 200}, {SEA_LANTERN, 250}, {REDSTONE_LAMP, 250}, {SHROOMLIGHT, 200},
                        {LANTERN, 120}, {TORCH, 8}, {END_ROD, 100}, {BOOKSHELF, 150}, {CRAFTING_TABLE, 30}, {FURNACE, 40}, {LADDER, 10}, {OBSIDIAN, 125}},
                {{cx + 10, WEST, "&b&lVIDROS", ""}, {GLASS, 125}, {TINTED_GLASS, 300}, {GLASS_PANE, 50}, {WHITE_STAINED_GLASS, 150},
                        {ORANGE_STAINED_GLASS, 150}, {MAGENTA_STAINED_GLASS, 150}, {LIGHT_BLUE_STAINED_GLASS, 150}, {YELLOW_STAINED_GLASS, 150},
                        {LIME_STAINED_GLASS, 150}, {PINK_STAINED_GLASS, 150}, {GRAY_STAINED_GLASS, 150}, {LIGHT_GRAY_STAINED_GLASS, 150}},
                {{cx + 12, EAST, "&b&lVIDROS", "&bE Utilidades"}, {CYAN_STAINED_GLASS, 150}, {PURPLE_STAINED_GLASS, 150}, {BLUE_STAINED_GLASS, 150},
                        {BROWN_STAINED_GLASS, 150}, {GREEN_STAINED_GLASS, 150}, {RED_STAINED_GLASS, 150}, {BLACK_STAINED_GLASS, 150}, {IRON_BARS, 60},
                        {WATER_BUCKET, 7000}, {LAVA_BUCKET, 7000}, {CHEST, 300}, {HOPPER, 1000}},
                {{cx + 16, WEST, "&d&lLAS", ""}, {WHITE_WOOL, 47}, {ORANGE_WOOL, 47}, {MAGENTA_WOOL, 47}, {LIGHT_BLUE_WOOL, 47}, {YELLOW_WOOL, 47},
                        {LIME_WOOL, 47}, {PINK_WOOL, 47}, {GRAY_WOOL, 47}, {LIGHT_GRAY_WOOL, 47}, {CYAN_WOOL, 47}, {PURPLE_WOOL, 47}, {BLUE_WOOL, 47}},
                {{cx + 18, EAST, "&d&lLAS", "&dE Concreto"}, {BROWN_WOOL, 47}, {GREEN_WOOL, 47}, {RED_WOOL, 47}, {BLACK_WOOL, 47},
                        {WHITE_CONCRETE, 80}, {ORANGE_CONCRETE, 80}, {MAGENTA_CONCRETE, 80}, {LIGHT_BLUE_CONCRETE, 80}, {YELLOW_CONCRETE, 80},
                        {LIME_CONCRETE, 80}, {PINK_CONCRETE, 80}, {GRAY_CONCRETE, 80}},
                {{cx + 23, WEST, "&6&lCONCRETO", "&6E Terracota"}, {LIGHT_GRAY_CONCRETE, 80}, {CYAN_CONCRETE, 80}, {PURPLE_CONCRETE, 80},
                        {BLUE_CONCRETE, 80}, {BROWN_CONCRETE, 80}, {GREEN_CONCRETE, 80}, {RED_CONCRETE, 80}, {BLACK_CONCRETE, 80}, {TERRACOTTA, 60},
                        {WHITE_TERRACOTTA, 60}, {RED_TERRACOTTA, 60}, {ORANGE_TERRACOTTA, 60}}};
        for (Object[][] side : sides) {
            int x = (int) side[0][0];
            BlockFace face = (BlockFace) side[0][1];
            for (int k = 1; k < side.length; k++) {
                int z = cz + 12 - 4 * (k - 1); // o primeiro (com a placa da categoria) fica do lado da entrada
                if (k == 1) slot(x, z, face, (Material) side[k][0], (int) side[k][1], "", (String) side[0][2], (String) side[0][3], "");
                else slot(x, z, face, (Material) side[k][0], (int) side[k][1]);
            }
        }
        // frente (quem chega pelo portal olha pra ela): armas especiais (5x o preço da Loja VIP) e as maçãs douradas
        frontStand(cx, cz + 20, EMERALD_BLOCK, 5, 20000, 1000);
        // paredes do lado da frente: encantamento e poções
        Object[][] west = {{NETHER_WART, 234}, {GHAST_TEAR, 2000}, {BLAZE_ROD, 4000}, {BREWING_STAND, 20000}};
        Object[][] east = {{ENDER_CHEST, 20000}, {ANVIL, 30000}, {ENCHANTING_TABLE, 45000}, {BEACON, 100000}};
        for (int k = 0; k < 4; k++) {
            slot(cx - hx + 1, cz + 19 + 4 * k, EAST, (Material) west[k][0], (int) west[k][1]);
            slot(cx + hx - 1, cz + 19 + 4 * k, WEST, (Material) east[k][0], (int) east[k][1]);
        }
        wideGate("spawn", cx, cz + hz - 1, NORTH, GOLD_BLOCK, "Spawn");
        gate("lojavip", cx + 12, 0, cz + hz - 1, NORTH, GOLD_BLOCK, "Loja VIP");
        gate("farms", cx - 12, 0, cz + hz - 1, NORTH, OAK_LOG, "Farms"); // área de farms: compra pra montar e venda do que produz
        warp("loja", cx, 1, cz + hz - 6, 180);
    }

    /** Nome do item na linha 4 da placa (cabe 15 letras); avisa no console se a placa não achar o item. */
    static String signName(Material m) {
        String full = Se7ePlay.titleCase(m.name().replace('_', ' ').toLowerCase());
        String s = full.length() <= 15 ? full : full.substring(0, 15).trim();
        ItemStack it = Se7ePlay.shopItem(s, 1);
        if (it == null || it.getType() != m) Se7ePlay.plugin.getLogger().warning("Placa da loja não acha " + m + " (\"" + s + "\")");
        return s;
    }

    /** Vitrine de compra: item flutuando na laje e as placas em triângulo (1 em cima; 16, 32 e 64 embaixo). */
    static void slot(int x, int z, BlockFace face, Material m, int unit, String... label) {
        String name = signName(m);
        int rx = face.getModZ(), rz = -face.getModX(); // direita de quem olha pra placa
        set(x, 1, z, SMOOTH_STONE_SLAB);
        floating(x, 1, z, Se7ePlay.shopItem(name, 1));
        if (m.getMaxStackSize() >= 64) {
            int[] q = {16, 32, 64};
            for (int k = 0; k < 3; k++) wallSign(x + (k - 1) * rx, 2, z + (k - 1) * rz, face, "AdminShop", String.valueOf(q[k]), "B " + unit * q[k], name);
            wallSign(x, 3, z, face, "AdminShop", "1", "B " + unit, name);
        } else wallSign(x, 2, z, face, "AdminShop", "1", "B " + unit, name);
        if (label.length > 0) wallSign(x, 4, z, face, label);
    }

    /**
     * Loja VIP (vídeo OSG 1:30): sala amarela e dourada com itens encantados até VII (combina com o Se7e).
     * Só VIP entra (checado no Hub.onTeleport pela área "loja-vip").
     */
    static void vipShopRoom(int cx, int cz) {
        int hx = 14, hz = 15;
        room(cx, cz, hx, hz, 8, (x, y, z) -> ((x + z) & 1) == 0 ? QUARTZ_BLOCK.createBlockData() : GLOWSTONE.createBlockData(),
                (x, y, z) -> y == 5 ? DIAMOND_BLOCK.createBlockData() : Math.floorMod(x + z + y, 3) == 0 ? GLOWSTONE.createBlockData() : YELLOW_WOOL.createBlockData(),
                solid(GLASS));
        Se7ePlay.plugin.data.set("areas." + roomId(cx, cz), null);
        area("loja-vip", cx - hx, 0, cz - hz, cx + hx, 9, cz + hz, false);
        String[][] front = {{"B 50000", "Pic Diamante 7", "&4Picareta", "&4Diamante VII"}, {"B 90000", "Pic Netherite 7", "&4Picareta", "&4Netherite VII"},
                {"B 40000", "Machado Dima 7", "&4Machado", "&4Diamante VII"}, {"B 300000", "Espada Dima 7", "&4Espada", "&4Diamante VII"},
                {"B 350000", "Espada Nether 7", "&4Espada", "&4Netherite VII"}, {"B 50000", "Arco 7", "&4Arco", "&4VII"}};
        for (int i = 0; i < front.length; i++)
            display(cx - 5 + 2 * i, 1, cz - hz + 1, SOUTH, 1, front[i][0], front[i][1], "", front[i][2], front[i][3], "");
        frontStand(cx, cz, GOLD_BLOCK, 1, 10000, 500);
        // spawners (o mob vem no item; coloca na plot, nasce até no claro, e vende os drops na loja normal)
        String[][] spawners = {{"B 40000", "Spawner Zombie", "&4De Zumbi", ""}, {"B 50000", "Spawner Skelet", "&4De Esqueleto", ""},
                {"B 50000", "Spawner Spider", "&4De Aranha", ""}, {"B 60000", "Spawner Cave Sp", "&4De Aranha", "&4Da Caverna"},
                {"B 70000", "Spawner Creeper", "&4De Creeper", ""}, {"B 120000", "Spawner Blaze", "&4De Blaze", ""}};
        int[] spawnerX = {-11, -9, -7, 7, 9, 11};
        for (int i = 0; i < spawners.length; i++)
            display(cx + spawnerX[i], 1, cz - hz + 1, SOUTH, 1, spawners[i][0], spawners[i][1], "&4Spawner", spawners[i][2], spawners[i][3], "");
        hologram(cx + 0.5, 6.2, cz - hz + 1.5, "&6&lSPAWNERS\n&eColoque na sua plot: nasce em qualquer lugar", 0.8f);
        String[][] west = {{"1", "B 500", "Lead", "&4Laco", ""}, {"64", "B 1500", "Golden Carrot", "&4Cenoura", "&4Dourada"}, // pérola do fim é proibida
                {"64", "B 8000", "Experience Bott", "&4Garrafa De", "&4Experiencia"}, {"1", "B 20000", "Shulker Box", "&4Caixa De", "&4Shulker"}};
        String[][] east = {{"1", "B 1000", "Hopper", "&4Funil", ""}, {"1", "B 2000", "Name Tag", "&4Etiqueta", ""},
                {"16", "B 800", "Sugar Cane", "&4Cana De", "&4Acucar"}, {"1", "B 15000", "Spawner Pig", "&4Spawner", "&4De Porco"}};
        int[] sideZ = {-7, -5, 5, 7};
        for (int i = 0; i < 4; i++) {
            display(cx - hx + 1, 1, cz + sideZ[i], EAST, Integer.parseInt(west[i][0]), west[i][1], west[i][2], "", west[i][3], west[i][4], "");
            display(cx + hx - 1, 1, cz + sideZ[i], WEST, Integer.parseInt(east[i][0]), east[i][1], east[i][2], "", east[i][3], east[i][4], "");
        }
        // venda de farm aqui também (plantação na parede da esquerda, drop de mob na da direita): o preço da placa é o da
        // sala Farms e o VIP recebe a mais conforme o nível, como em toda placa
        int[] farmZ = {-13, -11, -9, 9, 11, 13};
        for (int i = 0; i < 6; i++) {
            Object[] pl = FARM_PLANTS[i], mb = FARM_MOBS[i];
            display(cx - hx + 1, 1, cz + farmZ[i], EAST, (int) pl[0], "S " + pl[1], (String) pl[2], "", (String) pl[3], (String) pl[4], "");
            display(cx + hx - 1, 1, cz + farmZ[i], WEST, (int) mb[0], "S " + mb[1], (String) mb[2], "", (String) mb[3], (String) mb[4], "");
        }
        hologram(cx - hx + 1.5, 4.6, cz - 10.5, "&2&lVENDA DE FARM\n&eVIP vende de 10% a 40% a mais", 0.8f);
        hologram(cx + hx - 0.5, 4.6, cz - 10.5, "&2&lVENDA DE MOB\n&eVIP vende de 10% a 40% a mais", 0.8f);
        String[][] dima = {{"B 40000", "Elmo Dima 7", "&4Capacete"}, {"B 50000", "Peito Dima 7", "&4Peitoral"}, {"B 45000", "Calca Dima 7", "&4Calça"}, {"B 40000", "Bota Dima 7", "&4Bota"}};
        for (int i = 0; i < dima.length; i++)
            display(cx + hx - 1, 1, cz - 3 + 2 * i, WEST, 1, dima[i][0], dima[i][1], "", dima[i][2], "&4Diamante VII", "");
        String[][] nether = {{"B 70000", "Elmo Nether 7", "&4Capacete"}, {"B 80000", "Peito Nether 7", "&4Peitoral"}, {"B 75000", "Calca Nether 7", "&4Calça"}, {"B 70000", "Bota Nether 7", "&4Bota"}};
        for (int i = 0; i < nether.length; i++)
            display(cx - hx + 1, 1, cz - 3 + 2 * i, EAST, 1, nether[i][0], nether[i][1], "", nether[i][2], "&4Netherite VII", "");
        wideGate("loja", cx, cz + hz - 1, NORTH, GOLD_BLOCK, "Voltar");
        // parede do portal: maçã dourada encantada e poções, dos dois lados do portal
        String[][] back = {{"1", "B 3000", "Potion Strength", "&4Pocao De", "&4Forca"},
                {"1", "B 2000", "Potion Speed", "&4Pocao De", "&4Velocidade"}, {"1", "B 2000", "Potion Healing", "&4Pocao De", "&4Cura"},
                {"1", "B 2500", "Splash Healing", "&4Cura", "&4Arremessavel"}, {"1", "B 3000", "Potion Regen", "&4Pocao De", "&4Regeneracao"},
                {"1", "B 2000", "Potion Fire Res", "&4Pocao De", "&4Resist. Fogo"}};
        int[] backX = {-12, -10, -8, 6, 8, 10};
        for (int i = 0; i < back.length; i++)
            display(cx + backX[i], 1, cz + hz - 1, NORTH, Integer.parseInt(back[i][0]), back[i][1], back[i][2], "", back[i][3], back[i][4], "");
        warp("lojavip", cx, 1, cz + 4, 180);
    }

    /**
     * Frente da loja, solta das paredes e de frente para quem entra: as 5 armas especiais no meio (preço vezes "times")
     * e dos lados as maçãs dourada encantada e dourada com as placas em triângulo (1; 16, 32 e 64).
     */
    static void frontStand(int cx, int zWall, Material back, int times, int enchantedApple, int goldenApple) {
        fill(cx - 10, 1, zWall, cx + 10, 5, zWall, back);
        for (int i = 0; i < SPECIALS.length; i++) {
            Object[] s = SPECIALS[i];
            String[] label = weaponLabel((String) s[0]);
            display(cx - 4 + 2 * i, 1, zWall + 1, SOUTH, 1, "B " + times * (int) s[1], (String) s[0], "", label[0], label[1], "");
        }
        wallSign(cx, 4, zWall + 1, SOUTH, "", "&6&lArmas", "&6&lEspeciais", "");
        slot(cx - 8, zWall + 1, SOUTH, ENCHANTED_GOLDEN_APPLE, enchantedApple, "", "&6Maca Dourada", "&6&lEncantada", "");
        slot(cx + 8, zWall + 1, SOUTH, GOLDEN_APPLE, goldenApple, "", "&6Maca", "&6&lDourada", "");
    }

    static void shopRow(int x, int z, BlockFace facing, Object[] item) {
        display(x, 1, z, facing, (int) item[0], (String) item[1], (String) item[2]);
    }

    // ===================== PORTAIS / ENCANTAMENTOS / ARENA =====================

    /**
     * Sala PORTAIS (sg0 3:44): chão de quartzo em quadrados com faixas de glowstone, paredes de quartzo com lâmpada e
     * teto de vidro; na parede da frente os portais pra Plots, Encantamento, Eventos, Pescaria e Sala de Reparos.
     */
    static void portalsRoom(int cx, int cz) {
        int hx = 16, hz = 11;
        room(cx, cz, hx, hz, 8, (x, y, z) -> Math.floorMod(x - cx, 4) == 0 || Math.floorMod(z - cz, 4) == 0 ? GLOWSTONE.createBlockData() : QUARTZ_BLOCK.createBlockData(),
                (x, y, z) -> Math.floorMod(x + z + 2 * y, 7) == 0 ? LAMP : QUARTZ_BLOCK.createBlockData(), solid(GLASS));
        int row = cz - hz + 1;
        gate("plots", cx - 12, 0, row, SOUTH, BRICKS, "Plots");
        gate("encantamentos", cx - 6, 0, row, SOUTH, BOOKSHELF, "Encantamento");
        gate("eventos", cx, 0, row, SOUTH, SPONGE, "Eventos");
        gate("pescaria", cx + 6, 0, row, SOUTH, PRISMARINE_BRICKS, "Pescaria");
        gate("reparos", cx + 12, 0, row, SOUTH, IRON_BLOCK, "Sala De Reparos");
        for (int x : new int[]{cx - 9, cx - 3}) fill(x, 1, row, x, 2, row, ENDER_CHEST);
        gate("spawn", cx, 0, cz + hz - 1, NORTH, QUARTZ_BLOCK, "Spawn");
        for (int x : new int[]{cx - 4, cx - 3, cx + 3, cx + 4}) set(x, 1, cz + hz - 1, ENDER_CHEST);
        warp("portais", cx, 1, cz + 5, 180);
    }

    /** Venda do que as farms produzem {quantidade, preço na loja normal, item, nome em 2 linhas}; o VIP vende de 10% a 40% a mais. */
    static final Object[][] FARM_PLANTS = {{64, 640, "Cactus", "&2Cacto", ""}, {64, 640, "Sugar Cane", "&2Cana De", "&2Acucar"},
            {64, 320, "Melon Slice", "&2Fatia De", "&2Melancia"}, {64, 960, "Pumpkin", "&2Abobora", ""}, {64, 320, "Bamboo", "&2Bambu", ""},
            {64, 640, "Wheat", "&2Trigo", ""}};
    static final Object[][] FARM_MOBS = {{64, 400, "Rotten Flesh", "&4Carne", "&4Podre"}, {64, 800, "Bone", "&4Osso", ""},
            {64, 800, "String", "&4Linha", ""}, {64, 1600, "Gunpowder", "&4Polvora", ""}, {32, 800, "Spider Eye", "&4Olho De", "&4Aranha"},
            {16, 1600, "Blaze Rod", "&4Vara De", "&4Blaze"}};

    /**
     * Farms (portal na parede da loja): as farms de exemplo de cacto, cana e mob no meio, a compra do que precisa pra
     * montar a sua na plot na parede da frente e a venda do que ela produz nas dos lados (o VIP paga 30% a menos e vende de 10% a 40% a mais).
     */
    static void farmsRoom(int cx, int cz) {
        int hx = 15, hz = 11;
        room(cx, cz, hx, hz, 8, (x, y, z) -> ((x + z) & 1) == 0 ? GRASS_BLOCK.createBlockData() : MOSS_BLOCK.createBlockData(),
                (x, y, z) -> Math.floorMod(x + z + 2 * y, 6) == 0 ? GLOWSTONE.createBlockData() : OAK_PLANKS.createBlockData(), solid(GLASS));
        int row = cz - hz + 1;
        String[][] buy = {{"16", "B 800", "Cactus", "&2Cacto", ""}, {"16", "B 800", "Sugar Cane", "&2Cana De", "&2Acucar"},
                {"64", "B 960", "Sand", "&2Areia", ""}, {"1", "B 7000", "Water Bucket", "&2Balde De", "&2Agua"}, {"1", "B 1000", "Hopper", "&2Funil", ""},
                {"1", "B 300", "Chest", "&2Bau", ""}, {"64", "B 640", "Oak Fence", "&2Cerca", ""},
                {"1", "B 80000", "Spawner Zombie", "&4Spawner", "&4De Zumbi"}, {"1", "B 100000", "Spawner Skelet", "&4Spawner", "&4De Esqueleto"},
                {"1", "B 100000", "Spawner Spider", "&4Spawner", "&4De Aranha"}};
        for (int i = 0; i < buy.length; i++)
            display(cx - 9 + 2 * i, 1, row, SOUTH, Integer.parseInt(buy[i][0]), buy[i][1], buy[i][2], "", buy[i][3], buy[i][4], "");
        hologram(cx + 0.5, 5.6, row + 1.5, "&2&lFARMS\n&fCompre aqui, monte na sua plot\n&fe venda o que ela produz", 1.1f);
        for (int i = 0; i < 6; i++) {
            Object[] pl = FARM_PLANTS[i], mb = FARM_MOBS[i];
            display(cx - hx + 1, 1, cz - 7 + 2 * i, EAST, (int) pl[0], "S " + pl[1], (String) pl[2], "", (String) pl[3], (String) pl[4], "");
            display(cx + hx - 1, 1, cz - 7 + 2 * i, WEST, (int) mb[0], "S " + mb[1], (String) mb[2], "", (String) mb[3], (String) mb[4], "");
        }
        // de exemplo (paradas: no hub nada cresce nem quebra): cacto em areia com espaço entre eles, cana na beira da
        // água e o spawner (vazio, não solta mob aqui) numa caixa de pedra com a frente de vidro
        int fz = cz + 2;
        for (int dx = -2; dx <= 2; dx += 2)
            for (int dz = -2; dz <= 2; dz += 2) {
                set(cx - 9 + dx, 0, fz + dz, SAND);
                fill(cx - 9 + dx, 1, fz + dz, cx - 9 + dx, 2, fz + dz, CACTUS);
            }
        hologram(cx - 8.5, 4.2, fz + 0.5, "&a&lFarm De Cacto\n&fAreia, cacto e uma cerca\n&fdo lado pra quebrar", 1.1f);
        for (int x = cx - 3; x <= cx + 3; x++) {
            set(x, 0, fz, WATER);
            for (int z : new int[]{fz - 1, fz + 1}) { set(x, 0, z, SAND); fill(x, 1, z, x, 3, z, SUGAR_CANE); }
        }
        hologram(cx + 0.5, 4.8, fz + 0.5, "&a&lFarm De Cana\n&fCana na beira da água", 1.1f);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int h = 1; h <= 4; h++)
                    set(cx + 9 + dx, h, fz + dz, h == 4 ? COBBLESTONE.createBlockData() : !edge ? AIR.createBlockData() : dz == 2 ? GLASS.createBlockData() : COBBLESTONE.createBlockData());
            }
        set(cx + 9, 1, fz, SPAWNER);
        hologram(cx + 9.5, 5.6, fz + 0.5, "&a&lFarm De Mob\n&fSpawner aqui ou na\n&fLoja VIP &a(mais barato)", 1.1f);
        gate("loja", cx, 0, cz + hz - 1, NORTH, OAK_LOG, "Voltar");
        warp("farms", cx, 1, cz + hz - 4, 180);
    }

    /** Eventos: salão grande com palco de ouro e quartzo na frente (a staff faz os eventos aqui). Sem PvP. */
    static void eventsRoom(int cx, int cz) {
        int hx = 20, hz = 20, h = 14;
        room(cx, cz, hx, hz, h, (x, y, z) -> ((x + z) & 1) == 0 ? SMOOTH_QUARTZ.createBlockData() : QUARTZ_BRICKS.createBlockData(),
                (x, y, z) -> Math.floorMod(x + z + 2 * y, 6) == 0 ? LAMP : QUARTZ_BLOCK.createBlockData(), solid(GLASS));
        for (int x = cx - 10; x <= cx + 10; x++)
            for (int z = cz - hz + 1; z <= cz - hz + 7; z++) {
                fill(x, 1, z, x, 2, z, QUARTZ_BLOCK);
                set(x, 3, z, Math.abs(x - cx) == 10 || z == cz - hz + 7 ? GOLD_BLOCK : SMOOTH_QUARTZ);
            }
        for (int x = cx - 2; x <= cx + 2; x++) { set(x, 1, cz - hz + 8, stairs(QUARTZ_STAIRS, NORTH)); set(x, 2, cz - hz + 7, stairs(QUARTZ_STAIRS, NORTH)); }
        hologram(cx + 0.5, 8, cz - hz + 3.5, "&6&lEVENTOS\n&e67Play");
        gate("portais", cx, 0, cz + hz - 1, NORTH, SPONGE, "Voltar");
        warp("eventos", cx, 1, cz + hz - 5, 180);
    }

    /** Pescaria: lago grande no meio com borda de areia e vitórias-régias, teto de vidro e a venda de peixe. */
    static void fishingRoom(int cx, int cz) {
        int hx = 18, hz = 18, h = 10;
        room(cx, cz, hx, hz, h, solid(GLOWSTONE), (x, y, z) -> y % 4 == 2 ? SEA_LANTERN.createBlockData() : PRISMARINE_BRICKS.createBlockData(), solid(GLASS));
        // lago retangular grande no meio, borda de arenito liso
        for (int x = cx - 14; x <= cx + 14; x++)
            for (int z = cz - 11; z <= cz + 11; z++) {
                boolean rim = Math.abs(x - cx) == 14 || Math.abs(z - cz) == 11;
                if (rim) { set(x, 0, z, SMOOTH_SANDSTONE); continue; }
                set(x, -4, z, SAND);
                fill(x, -3, z, x, 0, z, WATER);
            }
        // quiosque de madeira (telhado de tábua em postes de cerca) com a venda: vara, bolsa de tinta e os peixes (barco é proibido)
        int zb = cz - hz + 1;
        for (int x = cx - 7; x <= cx + 7; x++)
            for (int z = zb; z <= zb + 4; z++) set(x, 5, z, OAK_PLANKS);
        for (int[] c : new int[][]{{-7, 4}, {7, 4}, {-7, 0}, {7, 0}}) fill(cx + c[0], 1, zb + c[1], cx + c[0], 4, zb + c[1], OAK_FENCE);
        for (int x = cx - 6; x <= cx + 6; x++) set(x, 0, zb + 4, OAK_PLANKS);
        Object[][] shop = {{1, "B 1000", "Fishing Rod"}, {16, "S 800", "Ink Sac"}, {64, "S 320", "Cod"}, {1, "B 15000", "Vara 3"},
                {64, "S 640", "Salmon"}, {16, "S 400", "Pufferfish"}, {16, "S 400", "Tropical Fish"}};
        for (int i = 0; i < shop.length; i++) {
            set(cx - 6 + 2 * i, 0, zb, QUARTZ_BLOCK);
            shopRow(cx - 6 + 2 * i, zb, SOUTH, shop[i]);
        }
        wallSign(cx, 3, zb, SOUTH, "", "&b&lVara", "&b&lEncantada", ""); // a do meio: Sorte do Mar III, Isca III, Inquebrável III e Remendo
        hologram(cx + 0.5, 4, cz - hz + 2.5, "&3&lPESCARIA\n&7Pesque e venda aqui");
        gate("portais", cx, 0, cz + hz - 1, NORTH, PRISMARINE_BRICKS, "Voltar");
        warp("pescaria", cx, 1, cz + hz - 4, 180);
    }

    /** Sala de Reparos: bigornas e as placas [Reparar] que consertam armadura e o item da mão por Dollars. */
    static void repairRoom(int cx, int cz) {
        int hx = 9, hz = 9, h = 7;
        room(cx, cz, hx, hz, h, (x, y, z) -> ((x + z) & 1) == 0 ? POLISHED_ANDESITE.createBlockData() : STONE_BRICKS.createBlockData(),
                (x, y, z) -> y % 3 == 0 ? IRON_BLOCK.createBlockData() : STONE_BRICKS.createBlockData(), solid(GLASS));
        for (int x = cx - 6; x <= cx + 6; x += 2) set(x, 1, cz - 2, ANVIL);
        int row = cz - hz + 1;
        wallSign(cx - 2, 2, row, SOUTH, "&1[Reparar]", "Tudo", "&2B 5000", "&7armadura+mao");
        wallSign(cx, 2, row, SOUTH, "&1[Reparar]", "Mao", "&2B 2000", "&7item da mao");
        wallSign(cx + 2, 2, row, SOUTH, "&1[Reparar]", "Armadura", "&2B 4000", "&7so armadura");
        for (int x = cx - 2; x <= cx + 2; x += 2) glow(x, 2, row);
        slot(cx + 6, row, SOUTH, EXPERIENCE_BOTTLE, 156, "", "&1Garrafa De", "&1Experiencia", "");
        hologram(cx + 0.5, 4.5, row + 1.5, "&7&lSALA DE REPAROS\n&fClique na placa pra consertar");
        gate("portais", cx, 0, cz + hz - 1, NORTH, IRON_BLOCK, "Voltar");
        warp("reparos", cx, 1, cz + hz - 4, 180);
    }

    /**
     * Sala de Encantamento (vídeo 2014): salão com paredes de estante, teto todo de lâmpada acesa e chão de tábua; as
     * mesas de encantamento em fileira a 2 blocos das paredes (as estantes dão o nível) e bigornas no meio.
     */
    static void enchantRoom(int cx, int cz) {
        int hx = 16, hz = 14, h = 6;
        room(cx, cz, hx, hz, h, solid(OAK_PLANKS), solid(BOOKSHELF), solid(GLASS));
        // mesas a 2 blocos da parede de estante, de 4 em 4, com um toco de estante (2 de fundo e 2 de altura) saindo da
        // parede entre elas: cada mesa pega 18 estantes (15 já dá o nível 30) e o vão em volta dela fica livre
        for (int k = -8; k <= 8; k += 4)
            for (int sx : new int[]{-1, 1}) {
                set(cx + sx * (hx - 2), 1, cz + k, ENCHANTING_TABLE);
                for (int dz : new int[]{-2, 2})
                    for (int o = 1; o <= 2; o++) fill(cx + sx * (hx - o), 1, cz + k + dz, cx + sx * (hx - o), 2, cz + k + dz, BOOKSHELF);
            }
        for (int k = -12; k <= 12; k += 4) {
            set(cx + k, 1, cz - hz + 2, ENCHANTING_TABLE);
            for (int dx : new int[]{-2, 2})
                for (int o = 1; o <= 2; o++) fill(cx + k + dx, 1, cz - hz + o, cx + k + dx, 2, cz - hz + o, BOOKSHELF);
        }
        // no meio da sala: a venda de XP e de livro num balcão de estante, com as bigornas entre elas
        fill(cx - 5, 1, cz - 1, cx + 5, 4, cz - 1, BOOKSHELF);
        slot(cx - 3, cz, SOUTH, EXPERIENCE_BOTTLE, 156, "", "&1Garrafa De", "&1Experiencia", "");
        slot(cx + 3, cz, SOUTH, BOOK, 500, "", "&1Livro", "", "");
        for (int x = cx - 1; x <= cx + 1; x++) set(x, 1, cz, ANVIL);
        hologram(cx + 0.5, 5.4, cz - 0.5, "&5&lEncantamentos\n&7As mesas pegam nível 30");
        gate("portais", cx, 0, cz + hz - 1, NORTH, BOOKSHELF, "Voltar");
        warp("encantamentos", cx, 1, cz + hz - 4, 180);
    }

    /** Arena PvP: chão de vidro em cima de lava e paredes de mosaico. */
    /**
     * Área PvP (sg0 6:10): saguão de quartzo com glowstone e caminhos de lâmpada com borda de esmeralda; nas paredes
     * dos lados os portais em arco das arenas (Fogo, Gelo, Egito e Diamante); seguindo reto, a abertura com o título
     * ARENA (diamante sobre ouro, moldura preta) e a escada que sobe pra Arena Principal (coliseu de gladiador).
     * Atrás de quem chega, o portal largo de volta pro spawn. O saguão não tem PvP; passou da abertura, tem.
     */
    static void arena(int cx, int cz) {
        int hx = 18, hz = 22, h = 29; // teto de vidro lá em cima, na altura do do coliseu
        int[] cross = {cz - 8, cz + 2}; // altura dos portais das paredes dos lados
        Pat wall = mix(23, QUARTZ_BLOCK, GLOWSTONE, 0.45);
        Pat floor = (x, y, z) -> {
            int dx = Math.abs(x - cx), dz = Math.min(Math.abs(z - cross[0]), Math.abs(z - cross[1]));
            if (dx <= 1 || dz <= 1) return LAMP;
            if (dx == 2 || dz == 2) return EMERALD_BLOCK.createBlockData();
            return SMOOTH_SANDSTONE.createBlockData();
        };
        room(cx, cz, hx, hz, h, floor, wall, solid(GLASS));
        archGate("arenafogo", cx - hx + 1, cross[0], EAST, RED_NETHER_BRICKS, "&4&lArena De Fogo");
        archGate("arenagelo", cx - hx + 1, cross[1], EAST, PACKED_ICE, "&b&lArena De Gelo");
        archGate("arenaegito", cx + hx - 1, cross[0], WEST, CHISELED_SANDSTONE, "&6&lArena Do Egito");
        archGate("arenadiamante", cx + hx - 1, cross[1], WEST, DIAMOND_BLOCK, "&3&lArena De Diamante");
        // portal largo de volta pro spawn, atrás de quem chega
        int zb = cz + hz - 1;
        for (int a = -4; a <= 4; a++)
            for (int y = 0; y <= 4; y++) set(cx + a, y, zb, Math.abs(a) == 4 || y == 0 || y == 4 ? QUARTZ_BLOCK : WATER);
        portal("spawn", cx - 3, 1, zb, cx + 3, 3, zb);
        hologram(cx + 0.5, 5.4, zb - 0.8, "&a&lSpawn\n&7Entre no portal");
        warp("pvp", cx, 1, cz + hz - 6, 180);
        // seguindo reto: a abertura com o título ARENA e a moldura preta
        int zw = cz - hz;
        for (int a = -6; a <= 6; a++)
            for (int y = 1; y <= 7; y++) set(cx + a, y, zw, Math.abs(a) == 6 || y == 7 ? OBSIDIAN : AIR);
        for (int a = -14; a <= 14; a++) // fundo de ouro com folga em volta das letras
            for (int y = 8; y <= 16; y++) set(cx + a, y, zw, Math.abs(a) == 14 || y == 8 || y == 16 ? OBSIDIAN : GOLD_BLOCK);
        text("ARENA", cx, 10, zw + 1, 1, 0, DIAMOND_BLOCK);
        coliseum("arena-principal", "arenaprincipal", null, cx, zw,
                new ArenaTheme(solid(SAND), SANDSTONE, mix(41, QUARTZ_BLOCK, GLOWSTONE, 0.3), QUARTZ_STAIRS, STONE_BRICKS), null);
        // as quatro arenas temáticas no mesmo molde, cada uma no seu canto: a warp (portal do saguão) cai no começo da
        // escada; tem água, planta, árvore, lava, parkour e uma vilinha pra se esconder
        for (int[] old : new int[][]{{-150, 0}, {-150, 100}, {150, 0}, {150, 100}}) clear(cx + old[0] - 16, cz + old[1] - 16, cx + old[0] + 16, cz + old[1] + 16, 12); // as arenas quadradas antigas
        coliseum("arenafogo", "arenafogo", "&4&lArena De Fogo", cx - 150, cz + 60,
                new ArenaTheme((x, y, z) -> new Random(x * 31L + z * 17L).nextInt(9) == 0 ? MAGMA_BLOCK.createBlockData() : NETHERRACK.createBlockData(),
                        NETHERRACK, mix(31, NETHER_BRICKS, GLOWSTONE, 0.15), NETHER_BRICK_STAIRS, NETHER_BRICKS),
                (ax, az, y) -> {
                    arenaDeco(ax, az, y, RED_NETHER_BRICKS, NETHER_BRICK_SLAB, "crimson", CRIMSON_NYLIUM,
                            new Material[]{CRIMSON_ROOTS, WARPED_ROOTS, CRIMSON_FUNGUS, NETHER_SPROUTS}, BLACKSTONE, LAVA);
                    pool(ax + 13, az - 2, y, 2, LAVA, NETHER_BRICKS); // mais lava
                    Random r = new Random(5);
                    for (int i = 0; i < 25; i++) { // fogo aceso no chão (queima quem pisa; não espalha)
                        int x = ax + r.nextInt(37) - 18, z = az + r.nextInt(37) - 18;
                        if (Math.hypot(x - ax, z - az) < 19 && at(x, y, z).getType() == NETHERRACK && at(x, y + 1, z).getType() == AIR) set(x, y + 1, z, FIRE);
                    }
                });
        coliseum("arenagelo", "arenagelo", "&b&lArena De Gelo", cx - 150, cz + 170,
                new ArenaTheme((x, y, z) -> ((x + z) & 1) == 0 ? PACKED_ICE.createBlockData() : BLUE_ICE.createBlockData(),
                        PACKED_ICE, mix(32, SNOW_BLOCK, SEA_LANTERN, 0.12), QUARTZ_STAIRS, PACKED_ICE),
                (ax, az, y) -> {
                    arenaDeco(ax, az, y, SNOW_BLOCK, QUARTZ_SLAB, "spruce", PODZOL, new Material[]{FERN, SWEET_BERRY_BUSH, SHORT_GRASS}, BLUE_ICE, WATER);
                    for (int[] c : new int[][]{{4, 4}, {-3, -9}, {14, -1}, {-2, 16}}) // neve fofa: afunda e congela
                        for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) fill(ax + c[0] + dx, y - 1, az + c[1] + dz, ax + c[0] + dx, y, az + c[1] + dz, POWDER_SNOW);
                    pool(ax + 11, az + 10, y, 2, LAVA, PACKED_ICE);
                });
        coliseum("arenaegito", "arenaegito", "&6&lArena Do Egito", cx + 150, cz + 60,
                new ArenaTheme((x, y, z) -> ((x + z) & 1) == 0 ? SAND.createBlockData() : CUT_SANDSTONE.createBlockData(), SANDSTONE,
                        (x, y, z) -> y % 4 == 2 ? ORANGE_TERRACOTTA.createBlockData() : y % 4 == 0 ? CHISELED_SANDSTONE.createBlockData() : CUT_SANDSTONE.createBlockData(),
                        SANDSTONE_STAIRS, CUT_SANDSTONE),
                (ax, az, y) -> {
                    arenaDeco(ax, az, y, SANDSTONE, SANDSTONE_SLAB, "palm", SAND, new Material[]{DEAD_BUSH, CACTUS}, CHISELED_SANDSTONE, WATER); // oásis
                    pool(ax + 11, az + 10, y, 2, LAVA, CUT_SANDSTONE);
                });
        coliseum("arenadiamante", "arenadiamante", "&3&lArena De Diamante", cx + 150, cz + 170,
                new ArenaTheme((x, y, z) -> ((x + z) & 1) == 0 ? DIAMOND_BLOCK.createBlockData() : QUARTZ_BLOCK.createBlockData(), QUARTZ_BLOCK,
                        mix(33, DIAMOND_BLOCK, SEA_LANTERN, 0.15), QUARTZ_STAIRS, DIAMOND_BLOCK),
                (ax, az, y) -> {
                    arenaDeco(ax, az, y, QUARTZ_BLOCK, QUARTZ_SLAB, "oak", GRASS_BLOCK, new Material[]{POPPY, DANDELION, BLUE_ORCHID, AZURE_BLUET, SHORT_GRASS}, DIAMOND_BLOCK, WATER);
                    pool(ax + 11, az + 10, y, 2, LAVA, DIAMOND_BLOCK);
                });
    }

    /** Portal largo de volta (loja): água de 9 x 4 com moldura do material e nome flutuando. */
    static void wideGate(String warp, int cx, int z, BlockFace facing, Material frameMat, String label) {
        for (int a = -5; a <= 5; a++)
            for (int y = 0; y <= 5; y++) set(cx + a, y, z, Math.abs(a) == 5 || y == 0 || y == 5 ? frameMat : WATER);
        portal(warp, cx - 4, 1, z, cx + 4, 4, z);
        hologram(cx + 0.5, 6.4, z + 0.5 + facing.getModZ() * 1.2, "&a&l" + label + "\n&7Entre no portal");
    }

    /** Portal em arco (topo arredondado) na parede: moldura do material, água dentro, nome flutuando na frente. */
    static void archGate(String warp, int x, int cz, BlockFace facing, Material frameMat, String label) {
        for (int a = -3; a <= 3; a++)
            for (int h = 0; h <= 7; h++) {
                if (!inArch(a, h)) continue;
                boolean edge = !inArch(a - 1, h) || !inArch(a + 1, h) || !inArch(a, h - 1) || !inArch(a, h + 1);
                set(x, h, cz + a, edge ? frameMat : WATER);
            }
        portal(warp, x, 1, cz - 1, x, 5, cz + 1);
        hologram(x + 0.5 + facing.getModX() * 1.2, 6.4, cz + 0.5, label + "\n&7Entre no portal");
    }

    static boolean inArch(int a, int h) { return h >= 0 && (Math.abs(a) <= 2 && h <= 5 || Math.abs(a) <= 1 && h == 6 || a == 0 && h == 7); }

    /** Materiais de uma arena no molde do coliseu: chão (e o que vai embaixo), muro de fora, degraus da arquibancada e mureta. */
    record ArenaTheme(Pat floor, Material base, Pat wall, Material seat, Material rim) {}

    /** O que vai em cima do chão da arena (obstáculos); cx, cz = meio da arena, y = altura do chão. */
    interface Deco { void build(int cx, int cz, int y); }

    /**
     * Arena no molde do coliseu de gladiador: chão do tema, mureta com faixa de concreto vermelho em cima, arquibancada
     * de degraus subindo em volta e muro alto com teto de vidro. Entra pela escada (a do coliseu sai da abertura ARENA
     * do saguão; as temáticas, de uma salinha onde a warp cai) que termina em cima da mureta, sem PvP, igual à passarela
     * da Mina PvP; pulou no chão da arena, PvP. Dá pra subir na arquibancada pra assistir. Sai com /spawn ou /warp.
     */
    static void coliseum(String id, String warpName, String label, int cx, int zw, ArenaTheme th, Deco deco) {
        int R = 24, top = 4, cz = zw - R - 12;
        boolean landing = label != null; // temática: salinha de chegada no começo da escada
        clear(cx - R - 11, cz - R - 11, cx + R + 11, landing ? zw + 6 : zw - 1, 30);
        Pat outer = th.wall();
        for (int x = cx - R - 10; x <= cx + R + 10; x++)
            for (int z = cz - R - 10; z <= cz + R + 10; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d >= R + 11) continue;
                set(x, 30, z, GLASS); // teto de vidro
                if (d < R) { fill(x, 0, z, x, top - 1, z, th.base()); set(x, top, z, th.floor().at(x, top, z)); }
                else if (d < R + 1) { fill(x, 0, z, x, top + 1, z, th.rim()); set(x, top + 2, z, RED_CONCRETE); } // mureta, faixa vermelha
                else if (d < R + 9) {                                                               // arquibancada (começa acima da mureta)
                    int k = (int) (d - R - 1), y = top + 3 + k;
                    fill(x, 0, z, x, y - 1, z, th.rim());
                    double ax = x - cx, az = z - cz;
                    BlockFace out = Math.abs(ax) > Math.abs(az) ? (ax > 0 ? EAST : WEST) : (az > 0 ? SOUTH : NORTH);
                    set(x, y, z, stairs(th.seat(), out));
                } else for (int y = 0; y < 30; y++) set(x, y, z, outer.at(x, y, z));             // muro de fora
            }
        // entrada: escada de quartzo atravessando a arquibancada até em cima da mureta; a beirada é de concreto vermelho
        // e dali se pula 2 blocos no chão da arena
        for (int z = zw - 1; z >= cz + R; z--) {
            int step = zw - z;
            for (int x = cx - 5; x <= cx + 5; x++) {
                boolean side = Math.abs(x - cx) == 5;
                boolean inside = Math.hypot(x - cx, z - cz) < R + 9; // já passou do muro de fora: aberto pra arquibancada
                int floorY = Math.min(step, top + 2);
                if (side && inside) continue; // sem parede: dá pra subir na arquibancada e assistir
                fill(x, 0, z, x, floorY - 1, z, QUARTZ_BLOCK);
                if (side) { fill(x, floorY, z, x, 10, z, outer.at(x, 5, z).getMaterial()); continue; }
                set(x, floorY, z, z == cz + R ? RED_CONCRETE.createBlockData() : step <= top + 2 ? stairs(QUARTZ_STAIRS, NORTH) : QUARTZ_BLOCK.createBlockData());
                fill(x, floorY + 1, z, x, inside ? 29 : 9, z, AIR); // dentro do coliseu sem teto
                if (!inside) set(x, 10, z, QUARTZ_BLOCK);
            }
        }
        if (landing) { // salinha de chegada (a warp do portal) no pé da escada
            for (int x = cx - 5; x <= cx + 5; x++)
                for (int z = zw; z <= zw + 5; z++) {
                    boolean edge = Math.abs(x - cx) == 5 || z == zw + 5;
                    set(x, 0, z, QUARTZ_BLOCK);
                    for (int y = 1; y <= 9; y++) set(x, y, z, edge ? outer.at(x, y, z) : AIR.createBlockData());
                    set(x, 10, z, Math.abs(x - cx) <= 1 && z == zw + 2 ? LAMP : QUARTZ_BLOCK.createBlockData());
                }
            hologram(cx + 0.5, 3.4, zw + 2.5, label + "\n&7Suba a escada e pule na arena", 0.8f);
        }
        if (deco != null) deco.build(cx, cz, top);
        // PvP só no chão da arena: até 2 acima dele no círculo todo (quem está na mureta ou na arquibancada fica de fora)
        // e, mais alto, só no meio (onde estão as casinhas, o parkour e as árvores), em 3 caixas que não chegam na mureta.
        // As de PvP vêm antes: o areaAt pega a primeira
        area(id, cx - R, 0, cz - R, cx + R, top + 2, cz + R, true);
        area(id + "-alto1", cx - 20, top + 2, cz - 9, cx + 20, 29, cz + 9, true);
        area(id + "-alto2", cx - 9, top + 2, cz - 20, cx + 9, 29, cz + 20, true);
        area(id + "-alto3", cx - 15, top + 2, cz - 15, cx + 15, 29, cz + 15, true);
        area(id + "-coliseu", cx - R - 10, 0, cz - R - 10, cx + R + 10, 30, landing ? zw + 5 : zw - 1, false);
        if (landing) warp(warpName, cx, 1, zw + 3, 180);
        else warp(warpName, cx, top + 1, cz, 180);
    }

    /**
     * Obstáculos das arenas temáticas (fora do meio da beirada da escada, onde se cai): a vilinha de 3 casas a noroeste,
     * o parkour subindo até uma plataforma a nordeste, o lago (água, ou lava na de fogo) com árvores a sudoeste, a lava a
     * sudeste, muretas no meio pra se esconder e plantas espalhadas.
     */
    static void arenaDeco(int cx, int cz, int y, Material house, Material roof, String tree, Material soil, Material[] plants, Material parkour, Material pond) {
        for (int[] h : new int[][]{{-12, -6}, {-6, -12}, {-13, 1}}) miniHouse(cx + h[0], cz + h[1], y, house, roof, cx, cz);
        int[][] steps = {{5, -4}, {7, -4}, {9, -5}, {11, -6}, {12, -8}, {12, -10}, {11, -12}, {9, -13}}; // cada pulo sobe 1
        for (int i = 0; i < steps.length; i++) set(cx + steps[i][0], y + 1 + i, cz + steps[i][1], parkour);
        fill(cx + 5, y + steps.length, cz - 14, cx + 7, y + steps.length, cz - 12, parkour); // plataforma lá em cima
        pool(cx - 11, cz + 9, y, 4, pond, house);
        for (int[] tr : new int[][]{{-16, 3}, {-5, 15}, {16, 5}, {-17, 12}}) tree(cx + tr[0], cz + tr[1], y, tree, soil);
        for (int[] c : new int[][]{{-1, -7, 1, -7}, {7, 1, 7, 3}, {-6, 1, -6, 3}, {1, 7, 3, 7}}) fill(cx + c[0], y + 1, cz + c[1], cx + c[2], y + 2, cz + c[3], house);
        Random r = new Random(cx * 7L + cz);
        for (int i = 0; i < 60; i++) {
            int x = cx + r.nextInt(39) - 19, z = cz + r.nextInt(39) - 19;
            boolean landingZone = Math.abs(x - cx) < 6 && z - cz > 14; // onde se cai da escada fica livre
            if (landingZone || Math.hypot(x - cx, z - cz) > 20 || at(x, y + 1, z).getType() != AIR || at(x, y, z).isLiquid()) continue;
            set(x, y, z, soil);
            Material m = plants[r.nextInt(plants.length)];
            set(x, y + 1, z, m == SWEET_BERRY_BUSH ? berries() : m.createBlockData());
            if (m == CACTUS) set(x, y + 2, z, CACTUS);
        }
    }

    static BlockData berries() {
        org.bukkit.block.data.Ageable b = (org.bukkit.block.data.Ageable) SWEET_BERRY_BUSH.createBlockData();
        b.setAge(3); // grande: machuca e deixa lento quem passa
        return b;
    }

    /** Lago/poço redondo no nível do chão, 2 de fundo, com borda do material. */
    static void pool(int px, int pz, int y, int r, Material liquid, Material rim) {
        for (int dx = -r - 1; dx <= r + 1; dx++)
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= r) fill(px + dx, y - 1, pz + dz, px + dx, y, pz + dz, liquid);
                else if (d <= r + 1) { set(px + dx, y, pz + dz, rim); if (liquid == LAVA) set(px + dx, y + 1, pz + dz, rim); } // a de lava tem mureta de 1
            }
    }

    /** Casinha 5x5 (paredes de 3, telhado de laje), porta virada pro meio da arena e uma janela em cada outra parede. */
    static void miniHouse(int hx, int hz, int y, Material wall, Material roof, int cx, int cz) {
        int ddx = cx - hx, ddz = cz - hz;
        int doorX = Math.abs(ddx) >= Math.abs(ddz) ? Integer.signum(ddx) * 2 : 0, doorZ = doorX == 0 ? Integer.signum(ddz) * 2 : 0;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int h = 1; h <= 3; h++) set(hx + dx, y + h, hz + dz, edge ? wall : AIR);
                set(hx + dx, y + 4, hz + dz, roof);
            }
        fill(hx + doorX, y + 1, hz + doorZ, hx + doorX, y + 2, hz + doorZ, AIR);
        for (int[] wnd : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) if (wnd[0] != doorX || wnd[1] != doorZ) set(hx + wnd[0], y + 2, hz + wnd[1], AIR);
    }

    /** Árvore do tema: carvalho e pinheiro o próprio jogo gera; palmeira e fungo carmesim são montados aqui. */
    static void tree(int x, int z, int y, String kind, Material soil) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(x + dx, y, z + dz, soil);
        switch (kind) {
            case "oak" -> w.generateTree(at(x, y + 1, z).getLocation(), TreeType.TREE);
            case "spruce" -> w.generateTree(at(x, y + 1, z).getLocation(), TreeType.REDWOOD);
            case "palm" -> {
                fill(x, y + 1, z, x, y + 6, z, JUNGLE_LOG);
                BlockData leaf = leaf(JUNGLE_LEAVES);
                set(x, y + 7, z, leaf);
                for (BlockFace f : new BlockFace[]{NORTH, EAST, SOUTH, WEST}) {
                    for (int k = 1; k <= 3; k++) set(x + f.getModX() * k, y + 7, z + f.getModZ() * k, leaf);
                    set(x + f.getModX() * 4, y + 6, z + f.getModZ() * 4, leaf); // a ponta da folha caída
                }
                for (int[] dg : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) set(x + dg[0], y + 7, z + dg[1], leaf);
            }
            case "crimson" -> {
                fill(x, y + 1, z, x, y + 5, z, CRIMSON_STEM);
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++)
                        for (int h = 5; h <= 7; h++) {
                            int rr = h == 7 ? 1 : 3;
                            if (Math.abs(dx) + Math.abs(dz) > rr || dx == 0 && dz == 0 && h < 6) continue;
                            set(x + dx, y + h, z + dz, (dx * 3 + dz + h) % 5 == 0 ? SHROOMLIGHT : NETHER_WART_BLOCK);
                        }
            }
        }
    }

    static BlockData leaf(Material m) {
        Leaves l = (Leaves) m.createBlockData();
        l.setPersistent(true);
        return l;
    }

    /**
     * Praça de chegada do mundo das plots, no lote -1;-1 (reservado, ninguém constrói): piso de quartzo com faixas de
     * glowstone, chafariz no meio, postes de lanterna, cerca viva em volta com saída no meio de cada lado e o portal de
     * volta pro spawn no lado norte.
     */
    static void plotSpawn() {
        int a = -Plots.CELL + Plots.ROAD, b = a + Plots.SIZE - 1, c = a + Plots.SIZE / 2; // lote de a até b, meio em c
        clear(a, a, b, b, 12);
        Leaves hedge = (Leaves) OAK_LEAVES.createBlockData();
        hedge.setPersistent(true);
        for (int x = a; x <= b; x++)
            for (int z = a; z <= b; z++) {
                int d = Math.max(Math.abs(x - c), Math.abs(z - c));
                set(x, 0, z, d % 4 == 0 ? GLOWSTONE.createBlockData() : ((x + z) & 1) == 0 ? QUARTZ_BLOCK.createBlockData() : SMOOTH_QUARTZ.createBlockData());
                boolean gap = Math.abs(x - c) <= 2 || Math.abs(z - c) <= 2;
                if ((x == a || x == b || z == a || z == b) && !gap) { set(x, 1, z, hedge); set(x, 2, z, hedge); }
            }
        // chafariz: borda de laje, água e a coluna com lanterna do mar
        for (int x = c - 3; x <= c + 3; x++)
            for (int z = c - 3; z <= c + 3; z++) {
                int d = Math.max(Math.abs(x - c), Math.abs(z - c));
                if (d == 3) set(x, 1, z, QUARTZ_SLAB);
                else set(x, 0, z, WATER);
            }
        fill(c, 0, c, c, 2, c, QUARTZ_PILLAR);
        set(c, 3, c, SEA_LANTERN);
        for (int[] p : new int[][]{{-9, -9}, {9, -9}, {-9, 9}, {9, 9}}) {
            fill(c + p[0], 1, c + p[1], c + p[0], 3, c + p[1], OAK_FENCE);
            set(c + p[0], 4, c + p[1], LANTERN);
        }
        gate("spawn", c, 0, a, SOUTH, QUARTZ_BLOCK, "Spawn");
        for (int x : new int[]{c - 4, c + 4}) set(x, 1, a + 1, facing(ENDER_CHEST, SOUTH));
        hologram(c + 0.5, 4.6, c + 0.5, "&a&lMundo Das Plots\n&f/plot claim &7pega a sua\n&f/p h &7vai pra sua\n&f/p h <nick> &7visita a de alguém");
        Se7ePlay.plugin.data.set("plots." + Plots.SPAWN + ".owner", "spawn");
        warp("plots", c, 1, a + 4, 0);
    }

    // ===================== MINAS (mundo "minas") =====================

    static void minesLobby() {
        Pat zig = (x, y, z) -> Math.floorMod(x + z + (y % 4 < 2 ? y % 4 : 4 - y % 4), 5) == 0 || Math.floorMod(x - z, 7) == 0 ? LAMP : QUARTZ_BLOCK.createBlockData();
        room(0, 0, 16, 12, 7, zig, zig, zig); // teto de quartzo com lâmpadas, como o piso (vídeo de 2014, 6:33)
        pvpArch(zig);
        hologram(0.5, 6.6, -9.2, "&4&lMina PvP\n&7Entre no portal"); // na frente e acima das lajes, fora da parede
        // portais das minas sempre nas paredes dos lados; a parede do spawn fica só com o portal do spawn
        gate("minaprincipal", -15, 0, -7, EAST, IRON_ORE, "Mina Principal");
        gate("minamadeira", -15, 0, 0, EAST, OAK_LOG, "Mina Madeira");
        gate("minaareia", -15, 0, 7, EAST, SANDSTONE, "Mina Areia");
        gate("minalapis", 15, 0, -7, WEST, LAPIS_ORE, "Mina Lapis");
        gate("minavip", 15, 0, 0, WEST, DIAMOND_BLOCK, "Mina VIP");
        gate("spawn", 0, 0, 11, NORTH, EMERALD_BLOCK, "Spawn");
        // baús do fim empilhados dos dois lados do portal de esmeralda do spawn (sg0 5:23)
        for (int x : new int[]{-5, -4, 4, 5}) fill(x, 1, 11, x, 3, 11, ENDER_CHEST);
        hologram(-3.5, 2.2, 9.5, "&6/rankup &7libera novas minas\n&6/ranks &7mostra todas");
        warp("minas", 0, 1, 7, 180);
    }

    /**
     * Portal da Mina PvP (vídeo de 2014, 7:00): arco meio circular de lajes de pedra lisa na parede da frente,
     * com água dentro e as lâmpadas da parede aparecendo atrás. Quem chega e corre reto entra nele.
     */
    static void pvpArch(Pat wall) {
        // sg0 3:53 / OSG 7:00: meio círculo de lajes de pedra lisa saindo da parede com água dentro (as lâmpadas da parede
        // aparecem atrás), do jeito que o dono montou no jogo (b = laje de baixo, T = laje de cima)
        int wz = -12;                          // parede norte do saguão: inteira atrás do arco (o dono não quis buraco nela)
        String[] rows = {          // de y = 5 (em cima) até y = 1; coluna 0 = x -7
                "...bbbbbbbbb.....",
                "..b.........b....",
                ".b...........Tb..",
                "..b..........b...",
                "...b........b...."};
        for (int r = 0; r < rows.length; r++) {
            int y = 5 - r, first = -1, last = -1;
            for (int c = 0; c < rows[r].length(); c++) {
                char ch = rows[r].charAt(c);
                if (ch == '.') continue;
                set(c - 7, y, wz + 1, slab(ch == 'T' ? Slab.Type.TOP : Slab.Type.BOTTOM, false));
                if (first < 0) first = c;
                last = c;
            }
            // água em toda a região dentro das lajes
            if (r > 0) for (int c = first + 1; c < last; c++) if (rows[r].charAt(c) == '.') set(c - 7, y, wz + 1, WATER);
        }
        portal("minapvp", -6, 1, wz + 1, 6, 4, wz + 1);
    }

    static Slab slab(Slab.Type type, boolean water) {
        Slab s = (Slab) SMOOTH_STONE_SLAB.createBlockData();
        s.setType(type);
        s.setWaterlogged(water);
        return s;
    }

    /**
     * Mina como no original: um cubo de minério EM PÉ em cima do piso (reseta sozinho), corredor em volta,
     * escada de quartzo para subir até o topo, paredes altas e céu aberto (teto invisível).
     * Entrada e loja no chão, na parede norte.
     */
    static int mineEdge;

    static void minePit(String name, int cx, int cz, int r, int height, Pat wall, Pat floor) { minePit(name, cx, cz, r, r + 6, height, wall, floor); }

    /** e = distância do meio até o muro (o corredor em volta do cubo vai de r+1 até e-1). */
    static void minePit(String name, int cx, int cz, int r, int e, int height, Pat wall, Pat floor) { minePit(name, cx, cz, r, e, e, height, wall, floor); }

    /** Lados e fundo com o muro em e; a parede da entrada (norte) mais longe, em eN (espaço entre o portal e a mina). */
    static void minePit(String name, int cx, int cz, int r, int e, int eN, int height, Pat wall, Pat floor) {
        int ceil = height + 14;
        mineEdge = eN;
        clear(cx - e, cz - eN, cx + e, cz + e, ceil + 1);
        for (int x = cx - e; x <= cx + e; x++)
            for (int z = cz - eN; z <= cz + e; z++) {
                int m = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                if (Math.abs(x - cx) == e || z == cz + e || z == cz - eN) for (int y = 0; y < ceil; y++) set(x, y, z, wall.at(x, y, z));
                else set(x, 0, z, m <= r ? GLOWSTONE.createBlockData() : floor.at(x, 0, z));
                set(x, ceil, z, BARRIER); // teto invisível: céu aberto como no original, mas ninguém sai
            }
        Hub.save("mines", name, w, BoundingBox.of(at(cx - r, 1, cz - r), at(cx + r, height, cz + r)), false, null);
        boolean pvp = Se7ePlay.plugin.getConfig().getBoolean("mines.types." + name + ".pvp");
        area("mina-" + name, cx - e, 0, cz - eN, cx + e, ceil, cz + e, pvp);
        if (!noGate) gate("minas", cx, 0, cz - eN + 1, SOUTH, QUARTZ_BLOCK, "Voltar");
        noGate = false;
        warp("mina" + name, cx, 1, cz - eN + 4, 0);
    }

    /** Ligado antes do minePit quando a mina faz o próprio portal (hexágono, estrela). */
    static boolean noGate;

    /** Posições das vitrines na parede de entrada (dos dois lados do portal). */
    /** Vitrines lado a lado (um item por bloco) num balcão contínuo à direita do portal, como no original. */
    static final int[] SHOP_X = {4, 5, 6, 7, 8, 9, 10, 11, 12};

    static void counter(int cx, int cz) {
        for (int x = cx + 3; x <= cx + mineEdge - 2; x++) set(x, 1, cz - mineEdge + 1, SMOOTH_STONE_SLAB);
    }

    /** Mina Principal (sg0 3:56-4:19): no padrão da Lápis com o mosaico e a lã vermelha do vídeo, portal de ferro. */
    static void minePrincipal(int cx, int cz) {
        Pat mosaic = (x, y, z) -> {
            int v = new Random(x * 341873128712L + y * 132897987541L + z * 42317861L).nextInt(7);
            return v == 0 ? DIAMOND_BLOCK.createBlockData() : v == 1 ? QUARTZ_BLOCK.createBlockData() : v == 2 ? LAMP
                    : v == 3 ? GLOWSTONE.createBlockData() : ORANGE_TERRACOTTA.createBlockData();
        };
        Pat stripes = (x, y, z) -> Math.max(Math.abs(x - cx), Math.abs(z - cz)) % 3 == 0 ? GLOWSTONE.createBlockData() : RED_WOOL.createBlockData();
        standardMine("principal", cx, cz, 17, 20, new Theme(mosaic, stripes, RED_WOOL, QUARTZ_PILLAR, QUARTZ_BLOCK, QUARTZ_SLAB, IRON_ORE), new String[][]{
                {"1", "B FREE", "Iron Pickaxe", "&1Picareta De", "&1Ferro"}, {"1", "B 3000", "Diamond Pickaxe", "&1Picareta De", "&1Diamante"},
                {"1720", "S 5000", "Redstone", "&1Redstone", ""}, {"1720", "S 5000", "Coal", "&1Carvao", ""},
                {"1720", "S 5000", "Quartz Block", "&1Bloco De", "&1Quartzo"}, {"1720", "S 3000", "Cobblestone", "&1Pedregulho", ""}});
    }

    /** Materiais de cada mina no padrão da Lápis (a Lápis é de quartzo, a Areia de arenito, a Madeira de tábua...). */
    record Theme(Pat wall, Pat floor, Material base, Material ring, Material step, Material stepSlab, Material frame) {}

    static Pat zigzag(Material m) {
        return (x, y, z) -> Math.floorMod(x + z + (y % 4 < 2 ? y % 4 : 4 - y % 4), 5) == 0 ? GLOWSTONE.createBlockData() : m.createBlockData();
    }

    static Pat checker(Material a, Material b) { return (x, y, z) -> ((x + z) & 1) == 0 ? a.createBlockData() : b.createBlockData(); }

    /** Mina de Lápis (vídeos zWIn_uN32ok e YSLRCVR6IYo 5:40-6:11): o modelo das outras minas, de quartzo. */
    static void mineLapis(int cx, int cz) {
        standardMine("lapis", cx, cz, 22, 26, new Theme(zigzag(QUARTZ_BLOCK), checker(QUARTZ_BLOCK, CHISELED_QUARTZ_BLOCK), OAK_PLANKS, OAK_LOG,
                QUARTZ_BLOCK, QUARTZ_SLAB, LAPIS_ORE), new String[][]{
                {"1", "B FREE", "Iron Pickaxe", "&1Picareta De", "&1Ferro"}, {"1", "B 5000", "Diamond Pickaxe", "&1Picareta De", "&1Diamante"},
                {"64", "S 1500", "Emerald", "&1Esmeralda", ""}, {"64", "S 1000", "Diamond", "&1Diamante", ""},
                {"1780", "S 5000", "Lapis Lazuli", "&1Lapis", "&1Lazuli"}, {"1780", "S 6500", "Lapis Block", "&1Bloco De", "&1Lapis Lazuli"},
                {"1780", "S 5500", "Lapis Ore", "&1Minerio De", "&1Lapis"}});
    }

    /**
     * Padrão de todas as minas (menos a PvP), igual à Lápis do vídeo: o bloco de minério em pé em cima da base com faixas
     * de lâmpada; em volta, um bloco acima do corredor, vidro com lâmpada embaixo, o anel do tema, vidro de novo e o
     * degrau (bloco e laje); 3 blocos de corredor dos lados e uns 10 da entrada até o degrau. Na parede da entrada, da
     * esquerda pra direita: lixo e bigornas, portal hexágono deitado, loja, baús do fim em volta das mesas de craft e, no
     * canto, a abóbada de estantes com a mesa de encantamento. Devolve a distância do meio até a parede dos lados.
     */
    static int standardMine(String name, int cx, int cz, int r, int height, Theme th, String[][] items) {
        r = Math.max(r, 17); // menor que isso não cabe a parede da entrada
        int e = r + 9, eN = r + 16;
        noGate = true;
        minePit(name, cx, cz, r, e, eN, height, th.wall(), th.floor());
        for (int x = cx - e + 1; x <= cx + e - 1; x++)
            for (int z = cz - eN + 1; z <= cz + e - 1; z++) {
                int m = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                if (m <= r) set(x, 0, z, Math.floorMod(x - cx, 5) == 0 ? LAMP : th.base().createBlockData()); // embaixo do bloco
                else if (m == r + 1 || m == r + 3) { set(x, 0, z, LAMP); set(x, 1, z, GLASS); }              // vidro com lâmpada embaixo
                else if (m == r + 2) set(x, 1, z, th.ring());                                                // anel do tema (tronco na Lápis)
                else if (m == r + 4) set(x, 1, z, th.step());                                                // degrau de cima
                else if (m == r + 5) set(x, 1, z, th.stepSlab());                                            // degrau de baixo (laje)
            }
        int row = cz - eN + 1;
        int x1 = cx + e - 1;
        int s1 = x1 - 15, s0 = s1 - items.length + 1, px = s0 - 12;
        hexGate("minas", px, row, th.frame(), "Voltar", 7, 3);
        warp("mina" + name, px, 1, row + 4, 0);
        for (int i = 0; i < items.length; i++) {
            String[] it = items[i];
            display(s0 + i, 1, row, SOUTH, Integer.parseInt(it[0]), it[1], it[2], "", it[3], it[4], "");
        }
        hologram((s0 + s1) / 2.0 + 0.5, 5.4, row + 1.5, "&a&lVENDA\n&fEsquerdo: 1 pack &7| &fShift+Esquerdo: tudo\n&7ou digite &e/vender", 0.8f);
        for (int x = s0; x <= s1; x++) set(x, 4, row, slab(Slab.Type.TOP, false));             // moldura de cima, sem os cantos (o dono tirou)
        for (int y = 2; y <= 3; y++) { set(s0 - 1, y, row, slab(Slab.Type.TOP, false)); set(s1 + 1, y, row, slab(Slab.Type.TOP, false)); }
        // baús do fim em losango em volta das mesas de craft, encostados na parede (como o dono montou na Lápis)
        String[] chests = {"..EEE..", ".ECCCE.", "ECCCCCE", ".ECCCE.", "..EEE.."}; // de y 5 (em cima) até y 1; coluna 0 = x1 - 13
        for (int r2 = 0; r2 < chests.length; r2++)
            for (int c = 0; c < 7; c++) {
                char ch = chests[r2].charAt(c);
                if (ch != '.') set(x1 - 13 + c, 5 - r2, row, ch == 'E' ? facing(ENDER_CHEST, SOUTH) : CRAFTING_TABLE.createBlockData());
            }
        // no canto, a pirâmide de estantes (o dono montou): de 6 a 2 de altura descendo pelas duas paredes e duas colunas
        // de 2 na frente; a mesa de encantamento no meio pega todas (nível 30). O XP e o livro à venda nas lajes dos lados
        for (int k = 0; k <= 4; k++) {
            fill(x1 - k, 1, row, x1 - k, 6 - k, row, BOOKSHELF);
            fill(x1, 1, row + k, x1, 6 - k, row + k, BOOKSHELF);
        }
        fill(x1 - 4, 1, row + 1, x1 - 4, 2, row + 1, BOOKSHELF);
        fill(x1 - 1, 1, row + 4, x1 - 1, 2, row + 4, BOOKSHELF);
        set(x1 - 2, 1, row + 2, ENCHANTING_TABLE);
        display(x1 - 4, 1, row + 2, SOUTH, 64, "B 10000", "Experience Bott");
        display(x1 - 2, 1, row + 4, WEST, 1, "B 1000", "Book");
        // à esquerda do portal: bigornas e o lixo
        set(px - 11, 1, row + 1, ANVIL);
        set(px - 12, 1, row + 1, ANVIL);
        set(px - 16, 1, row + 1, CAULDRON);
        hologram(px - 15.5, 2.6, row + 1.5, "&8&lLixo\n&7Clique para jogar fora");
        return e;
    }

    /**
     * Portal hexágono deitado (a Lápis do vídeo): mais largo que alto, rw de meia largura e rh de meia altura,
     * moldura do material, água dentro e o nome no chão, na frente.
     */
    static void hexGate(String warp, int cx, int z, Material frameMat, String label, int rw, int rh) {
        w.getNearbyEntities(BoundingBox.of(at(cx - rw - 2, 0, z - 3), at(cx + rw + 2, 2 * rh + 4, z + 3)), en -> en instanceof TextDisplay).forEach(Entity::remove);
        for (int a = -rw; a <= rw; a++)
            for (int hh = 0; hh <= 2 * rh; hh++) {
                if (!inHex(a, hh, rw, rh)) continue;
                boolean edge = !inHex(a - 1, hh, rw, rh) || !inHex(a + 1, hh, rw, rh) || !inHex(a, hh - 1, rw, rh) || !inHex(a, hh + 1, rw, rh);
                set(cx + a, hh, z, edge ? frameMat : WATER);
            }
        portal(warp, cx - rw + 1, 1, z, cx + rw - 1, 2 * rh - 1, z);
        hologram(cx + 0.5, 1.8, z + 1.8, "&c&l" + label + "\n&7Entre no portal"); // em cima do chão, na frente da água
    }

    static boolean inHex(int a, int h, int rw, int rh) { return h >= 0 && h <= 2 * rh && Math.abs(a) <= rw - Math.max(0, Math.abs(h - rh) - 1); }


    /** Portal de volta em forma de estrela (octógono pontudo) na parede, moldura do material, água dentro. */
    static void starGate(String warp, int cx, int z, Material frameMat, String label) { starGate(warp, cx, z, frameMat, label, 3, 1); }

    /** r = meia largura; cut = quanto os cantos ficam (maior = mais quadrado). r 4 e cut 2: o hexágono enorme da Lápis. */
    static void starGate(String warp, int cx, int z, Material frameMat, String label, int r, int cut) {
        // tira o nome do portal quadrado que o minePit pôs aqui antes (senão ficam dois "Voltar")
        w.getNearbyEntities(BoundingBox.of(at(cx - r - 2, 0, z - 3), at(cx + r + 2, 2 * r + 4, z + 3)), en -> en instanceof TextDisplay).forEach(Entity::remove);
        for (int a = -r; a <= r; a++)
            for (int h = 0; h <= 2 * r; h++) {
                if (!inStar(a, h, r, cut)) continue;
                boolean edge = !inStar(a - 1, h, r, cut) || !inStar(a + 1, h, r, cut) || !inStar(a, h - 1, r, cut) || !inStar(a, h + 1, r, cut);
                set(cx + a, h, z, edge ? frameMat : WATER);
            }
        portal(warp, cx - r + 1, 1, z, cx + r - 1, 2 * r - 1, z);
        hologram(cx + 0.5, 2 * r + 0.9, z + 1.4, "&c&l" + label + "\n&7Entre no portal");
    }

    static boolean inStar(int a, int h, int r, int cut) { return Math.abs(a) <= r && h >= 0 && h <= 2 * r && Math.abs(a) + Math.abs(h - r) <= r + cut; }

    /** Mina de Madeira no padrão da Lápis, de tábua (e o anel de tronco de pinheiro), portal de tronco. */
    static void mineMadeira(int cx, int cz) {
        standardMine("madeira", cx, cz, 17, 20, new Theme(zigzag(OAK_PLANKS), checker(OAK_PLANKS, SPRUCE_PLANKS), SPRUCE_PLANKS, SPRUCE_LOG,
                OAK_PLANKS, OAK_SLAB, OAK_LOG), new String[][]{
                {"1", "B FREE", "Iron Axe", "&1Machado De", "&1Ferro"}, {"1", "B 5000", "Diamond Axe", "&1Machado De", "&1Diamante"},
                {"64", "S 500", "Oak Log", "&1Madeira De", "&1Carvalho"}, {"64", "S 500", "Spruce Log", "&1Madeira De", "&1Pinheiro"},
                {"64", "S 500", "Birch Log", "&1Madeira De", "&1Betula"}, {"64", "S 500", "Dark Oak Log", "&1Madeira De", "&1Carvalho Esc."}});
    }

    /**
     * Mina PvP (vídeo YSLRCVR6IYo 6:24–7:48, medido pelo F3 do vídeo): campo de minério gigante com 40 de fundo e muros
     * de quartzo com manchas de glowstone até o limite de altura. No lado leste fica a faixa sem PvP: chegada e corredor
     * de quartzo com teto de vidro e baús do fim no muro de fora, escada de tijolo no fim subindo até a passarela com
     * corrimão de vidro, 6 blocos acima do campo. Pulou da passarela: PvP. Para voltar, portais de 2 colunas de água.
     */
    static void minePvp(int cx, int cz) {
        int r = 50, top = 12, F = top - 40;      // campo de minério de top-39 até top; F = chão de bedrock
        int W = cx + r + 1;                      // muro do campo no lado leste; corredor de W+1 a W+6; muro de fora em W+7
        int H = w.getMaxHeight() - 1 - oy;       // muros até o limite de altura do mundo
        int zN = cz - 22, zS = cz + 18;          // corredor de zN a zS: chegada no norte (cantinho da janela), escada no sul
        int zP = zN - 5;                         // portal de volta 5 blocos atrás da chegada (pedido do dono)
        Pat wall = (x, y, z) -> new Random((x >> 1) * 73856093L ^ (y >> 1) * 19349663L ^ (z >> 1) * 83492791L).nextInt(4) == 0
                ? GLOWSTONE.createBlockData() : QUARTZ_BLOCK.createBlockData();
        clear(cx - r - 1, cz - r - 1, W + 18, cz + r + 1, top + 40); // até W + 18: apaga a chegada de lado antiga
        for (int x = cx - r - 1; x <= W + 7; x++)
            for (int z = cz - r - 1; z <= cz + r + 1; z++) {
                if (x == cx - r - 1 || x == W + 7 || Math.abs(z - cz) == r + 1) {
                    for (int y = F; y <= H; y++) set(x, y, z, wall.at(x, y, z));
                    continue;
                }
                set(x, F, z, BEDROCK);
                if (x >= W) for (int y = F + 1; y <= top + 5; y++) set(x, y, z, wall.at(x, y, z)); // faixa do lado leste, maciça
            }
        Hub.save("mines", "pvp", w, BoundingBox.of(at(cx - r, F + 1, cz - r), at(cx + r, top, cz + r)), false, null);
        // corredor: piso de quartzo branco (no cantinho da chegada com quadrados de glowstone) e teto de vidro
        for (int z = zP; z <= zS; z++)
            for (int x = W + 1; x <= W + 6; x++) {
                set(x, top, z, z <= zN + 5 && ((x + z) & 1) == 0 ? GLOWSTONE : QUARTZ_BLOCK);
                for (int y = top + 1; y <= top + 5; y++) set(x, y, z, AIR); // o teto é o piso da passarela
            }
        // parede do corredor do lado do campo: vidro com manchas de glowstone (dá pra ver o campo)
        for (int z = zP; z <= zS + 6; z++)
            for (int y = top + 1; y <= top + 5; y++)
                set(W, y, z, wall.at(W, y, z).getMaterial() == GLOWSTONE ? GLOWSTONE : GLASS);
        // chegada igual ao vídeo (YSLRCVR6IYo 6:30): cantinho no começo do corredor, de frente pra uma janela que dá pro
        // campo, com a fileira de placas BOM PVP em cercas na frente dela; o portal de volta na parede do fundo
        for (int z = zN + 1; z <= zN + 5; z++) {
            set(W, top + 1, z, QUARTZ_BLOCK);
            fill(W, top + 2, z, W, top + 4, z, GLASS);
            set(W, top + 5, z, QUARTZ_BLOCK);
            postSign(W + 1, z, top + 1, EAST, "", (z & 1) == 0 ? "&5&lBOM PVP" : "&3&lBOM PVP", "", "");
        }
        gate("minas", W + 4, top, zP, SOUTH, QUARTZ_BLOCK, "Voltar");
        hologram(W + 1.5, top + 3.6, zN + 3.5, "&4&lMINA PVP\n&cPvP só dentro da mina", 0.8f);
        // no muro de fora do corredor (à esquerda de quem desce pra escada): baús do fim (2 de altura) e bigornas
        // alternando, com placas [Reparar] em cima
        for (int z = zN + 8; z <= zS - 2; z++) {
            if (Math.floorMod(z - zN, 2) == 1) {
                Directional chest = (Directional) ENDER_CHEST.createBlockData();
                chest.setFacing(WEST);
                set(W + 6, top + 1, z, chest);
                set(W + 6, top + 2, z, chest);
            } else set(W + 6, top + 1, z, ANVIL);
            if (Math.floorMod(z - zN, 8) == 1) wallSign(W + 6, top + 3, z, WEST, "&1[Reparar]", "Tudo", "&2B 5000", "&7Repare aqui");
        }
        // passarela 6 blocos acima do campo cobrindo a faixa toda até o muro, sem degrau: borda de concreto vermelho
        // (ainda sem PvP; passou dela e caiu no campo, "Passo daki PvP on"), quartzo com glowstone e vidro em cima do corredor
        for (int z = cz - r; z <= cz + r; z++)
            for (int x = W; x <= W + 6; x++)
                set(x, top + 6, z, x == W ? RED_CONCRETE.createBlockData()
                        : x >= W + 1 && z >= zP && z <= zS + 6 ? GLASS.createBlockData() : wall.at(x, top + 6, z)); // vidro em cima do corredor e da escada
        // escada de tijolo no fim do corredor subindo até a passarela (YSLRCVR6IYo 6:39);
        // em cima dela nada (o último degrau fica no nível da passarela)
        for (int k = 1; k <= 6; k++) { // só a escada de tijolo, na largura do corredor (sem corrimão de nether: o dono tirou)
            int z = zS + k, y = top + k;
            for (int x = W + 1; x <= W + 6; x++) {
                fill(x, top, z, x, y - 1, z, BRICKS);
                set(x, y, z, stairs(BRICK_STAIRS, SOUTH));
                if (y < top + 6) fill(x, y + 1, z, x, top + 6, z, AIR);
            }
        }
        Object[][] items = {{1, "B FREE", "Iron Pickaxe"}, {1, "B 3000", "Diamond Pickaxe"}, {64, "S 1000", "Diamond"}, {64, "S 1500", "Emerald"},
                {64, "S 400", "Raw Gold"}, {64, "S 300", "Raw Iron"}};
        for (int i = 0; i < items.length; i++)
            display(W + 6, top + 1, zN + 1 + i, WEST, (int) items[i][0], (String) items[i][1], (String) items[i][2]); // loja no cantinho da chegada
        // saída (desenho do dono): portinha de alçapão no meio do muro do fundo; fechado ele bloqueia a passagem.
        // Clica pra abrir, entra e anda 2 blocos no túnel até a água, que leva pro alto da escada (sem PvP)
        int xd = cx - r - 1;
        for (int x = xd - 4; x <= xd - 1; x++)
            for (int y = top; y <= top + 3; y++)
                for (int z = cz - 1; z <= cz + 1; z++) set(x, y, z, wall.at(x, y, z));
        // só passa deitado: o túnel tem 1 de altura e o alçapão fica na altura da cabeça na entrada.
        // Entra embaixo dele, fecha (clica) e o jogo te deixa deitado; aí engatinha até a água
        TrapDoor door = (TrapDoor) OAK_TRAPDOOR.createBlockData();
        door.setHalf(org.bukkit.block.data.Bisected.Half.BOTTOM);
        door.setFacing(NORTH); // aberto ele encosta na lateral e deixa entrar em pé
        door.setOpen(true);
        set(xd, top + 1, cz, AIR);
        set(xd, top + 2, cz, door);
        fill(xd - 1, top + 1, cz, xd - 2, top + 1, cz, AIR);
        set(xd - 3, top + 1, cz, WATER);
        portal("minapvptopo", xd - 3, top + 1, cz, xd - 3, top + 1, cz);
        mineEdge = r + 1;
        area("campo-pvp", cx - r - 5, F, cz - r - 1, W - 1, H, cz + r + 1, true); // PvP (e as armas) só depois da borda vermelha: campo e túnel até o portal
        area("mina-pvp", W, F, cz - r - 1, W + 17, H, cz + r + 1, false);         // chegada, corredor, passarela e a borda vermelha: sem PvP
        warp("minapvp", W + 3, top + 1, zN + 3, 90); // chega olhando pra janela
        // letreiro no alto do muro de cima do corredor; quem sai pelo alçapão do fundo aparece no "7" e cai na passarela
        // sem PvP (sem dano de queda: Hub.safeLanding)
        // placa solta uma linha antes da faixa vermelha (em cima da passarela), não colada no muro
        fill(W + 1, top + 41, cz - r, W + 1, top + 60, cz + r, AIR); // o clear() só vai até top + 40: sem isso o letreiro antigo ficava embaixo do novo
        int[] title = wallText("67PLAY", W + 1, top + 44, cz, 2, GOLD_BLOCK);
        wallText("MINA PVP", W + 1, top + 30, cz, 2, GOLD_BLOCK);
        warp("minapvptopo", W + 2, top + 48, title[1], 90);
    }

    /** Mina de Areia no padrão da Lápis, de arenito, portal de arenito. */
    static void mineAreia(int cx, int cz) {
        standardMine("areia", cx, cz, 17, 20, new Theme(zigzag(SANDSTONE), checker(SMOOTH_SANDSTONE, CHISELED_SANDSTONE), SMOOTH_SANDSTONE, CUT_SANDSTONE,
                SMOOTH_SANDSTONE, SMOOTH_SANDSTONE_SLAB, SANDSTONE), new String[][]{
                {"1", "B FREE", "Iron Shovel", "&1Pa De", "&1Ferro"}, {"1", "B 3000", "Diamond Shovel", "&1Pa De", "&1Diamante"},
                {"64", "S 300", "Sand", "&1Areia", ""}, {"64", "S 600", "Sandstone", "&1Arenito", ""}});
    }

    /**
     * Minas VIP Tier 1, 2 e 3 lado a lado, no padrão da Lápis: paredes brancas, chão de lã da cor do tier, teto de vidro,
     * portal de diamante e uma passagem em casinha na parede do lado pra ir andando pro próximo tier (só passa quem tem o
     * VIP dele: Hub.onMove).
     */
    static void mineVip(int cx, int cz) {
        Material[] wool = {YELLOW_WOOL, LIGHT_BLUE_WOOL, LIME_WOOL};
        String[][][] shops = {
                {{"1", "B FREE", "Diamond Pickaxe", "&1Picareta De", "&1Diamante"}, {"64", "S 1500", "Diamond", "&1Diamante", ""},
                        {"64", "S 2000", "Emerald", "&1Esmeralda", ""}, {"64", "S 600", "Raw Gold", "&1Ouro", "&1Bruto"},
                        {"64", "S 300", "Lapis Lazuli", "&1Lapis", "&1Lazuli"}, {"64", "S 200", "Redstone", "&1Redstone", ""},
                        {"64", "S 400", "Raw Iron", "&1Ferro", "&1Bruto"}, {"64", "S 2700", "Iron Block", "&1Bloco De", "&1Ferro"}},
                {{"1", "B FREE", "Diamond Pickaxe", "&1Picareta De", "&1Diamante"}, {"64", "S 1500", "Diamond", "&1Diamante", ""},
                        {"64", "S 2000", "Emerald", "&1Esmeralda", ""}, {"64", "S 5400", "Gold Block", "&1Bloco De", "&1Ouro"},
                        {"64", "S 13500", "Diamond Block", "&1Bloco De", "&1Diamante"}, {"64", "S 2700", "Lapis Block", "&1Bloco De", "&1Lapis"}, {"64", "S 2700", "Iron Block", "&1Bloco De", "&1Ferro"}},
                {{"1", "B FREE", "Netherite Pickaxe", "&1Picareta De", "&1Netherite"}, {"64", "S 15000", "Diamond Block", "&1Bloco De", "&1Diamante"},
                        {"64", "S 20000", "Emerald Block", "&1Bloco De", "&1Esmeralda"}, {"64", "S 6000", "Gold Block", "&1Bloco De", "&1Ouro"},
                        {"64", "S 8000", "Ancient Debris", "&1Detritos", "&1Antigos"}, {"64", "S 2700", "Iron Block", "&1Bloco De", "&1Ferro"}}};
        String[] need = {"VIP Prata+", "VIP Ouro+", "VIP Diamante"};
        int e = 26;
        for (int t = 0; t < 3; t++) {
            int x0 = cx + t * 2 * e;
            // paredes brancas com o zigue-zague de glowstone das outras minas e faixas de glowstone no chão de lã (ilumina)
            Pat glow = zigzag(WHITE_CONCRETE);
            Pat white = (x, y, z) -> glow.at(x, y, z).getMaterial() == GLOWSTONE ? GLOWSTONE.createBlockData()
                    : y % 5 == 0 ? QUARTZ_BLOCK.createBlockData() : WHITE_CONCRETE.createBlockData();
            Material w0 = wool[t];
            Pat floor = (x, y, z) -> Math.max(Math.abs(x - x0), Math.abs(z - cz)) % 4 == 0 ? GLOWSTONE.createBlockData() : w0.createBlockData();
            e = standardMine(t == 0 ? "vip" : "vip" + (t + 1), x0, cz, 17, 20,
                    new Theme(white, floor, wool[t], GOLD_BLOCK, QUARTZ_BLOCK, QUARTZ_SLAB, DIAMOND_BLOCK), shops[t]);
            for (int x = x0 - e + 1; x <= x0 + e - 1; x++)
                for (int z = cz - e - 7 + 1; z <= cz + e - 1; z++) set(x, 30, z, GLASS); // teto de vidro
            int px = x0 + e - 1 - 15 - shops[t].length + 1 - 12;
            hologram(px + 0.5, 8.5, cz - e - 7 + 2.5, "&6&lMina VIP Tier " + (t + 1) + "\n&e" + need[t]);
            // beacon do lado de fora, atrás da parede da entrada: o feixe aparece pelo teto de vidro e a Pressa II (pra
            // quem está dentro da mina) vem do Hub.spawnBuffs
            int bz = cz - e - 10;
            fill(x0 - 1, 0, bz - 1, x0 + 1, 0, bz + 1, IRON_BLOCK);
            set(x0, 1, bz, BEACON);
            Beacon beacon = (Beacon) at(x0, 1, bz).getState();
            beacon.setPrimaryEffect(PotionEffectType.HASTE);
            beacon.update(true, false);
        }
        // passagens em casinha pro próximo tier na parede do lado, no corredor da entrada (entre a parede dos baús e o
        // degrau), não no meio da mina; a parede é a mesma das duas minas
        int zp = cz - e - 6 + 7;
        for (int t = 0; t < 2; t++) {
            int xw = cx + t * 2 * e + e;
            for (int z = zp - 2; z <= zp + 2; z++)
                for (int y = 1; y <= 5; y++) {
                    boolean frame = Math.abs(z - zp) == 2 || y >= 4;
                    set(xw, y, z, frame ? BLACK_CONCRETE : AIR);
                }
            for (int z = zp - 2; z <= zp + 2; z++) { set(xw - 1, 5, z, stairs(QUARTZ_STAIRS, EAST)); set(xw + 1, 5, z, stairs(QUARTZ_STAIRS, WEST)); }
            hologram(xw - 1.5, 4.6, zp + 0.5, "&e&lTier " + (t + 2) + " &f->\n&7" + need[t + 1]);
        }
    }
}
