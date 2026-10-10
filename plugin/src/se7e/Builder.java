package se7e;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/**
 * Constrói o mapa do Se7ePlay como nos vídeos de 2014:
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
        World hub = Hub.world();
        use(hub, 0, hub.getMinHeight() + 3, 0); // mundo plano: grama em -61
        spawn();
        // cada lugar bem longe do outro (1000 blocos)
        shopRoom(0, 1000);
        vipShopRoom(1000, 1000);
        portalsRoom(0, -1000);
        enchantRoom(1000, -1000);
        arena(-1000, 0);
        use(Hub.minesWorld(), 0, 64, 0);
        minesLobby();
        minePrincipal(-1000, 0);
        mineLapis(1000, 0);
        mineMadeira(0, -1000);
        minePvp(0, 1000);
        mineVip(1000, 1000);
        Se7ePlay.plugin.data.set("warps.mundolivre", null); // no original não tinha portal pro Mundo Livre
        World plots = Bukkit.getWorld(Plots.WORLD);
        if (plots != null) Se7ePlay.plugin.setWarp("plots", new Location(plots, Plots.ROAD / 2.0, Plots.H + 1, Plots.ROAD / 2.0, -45, 0));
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
        w.getNearbyEntities(BoundingBox.of(at(x1, -1, z1), at(x2, height, z2)), e -> e instanceof ItemFrame || e instanceof Item).forEach(Entity::remove);
    }

    static void writeSign(Block b, String... lines) {
        Sign s = (Sign) b.getState();
        for (int i = 0; i < lines.length; i++) s.getSide(Side.FRONT).setLine(i, Se7ePlay.color(lines[i]));
        s.setWaxed(true); // ninguém edita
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
        if (label.length > 0) wallSign(x, y + 2, z, facing, label);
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
        postSign(cx + 2 * facing.getModX() + 3 * ux, cz + 2 * facing.getModZ() + 3 * uz, by + 1, facing, "&c" + label, "&0Entre no portal");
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
            Map.entry('V', new String[]{"X...X", "X...X", "X...X", ".X.X.", "..X.."}));

    // ícones em pixel art em cima dos títulos (D diamante, E esmeralda, G ouro, B madeira, K carvão)
    static final Map<String, String[]> ICONS = Map.of(
            "PVP", new String[]{"........D", ".......DD", "......DD.", ".....DD..", ".G..DD...", "..GDD....", "...G.....", "..B.G....", ".B......."},
            "MINA", new String[]{"..DDDDD..", ".D..B..D.", "D...B...D", "....B....", "....B....", "....B....", "....B...."},
            "LOJA", new String[]{"DD.....DD", "DDD...DDD", "DDDDDDDDD", ".DDDDDDD.", ".DDDDDDD.", ".DDDDDDD.", ".DDDDDDD."},
            "PORTAIS", new String[]{"..EEEEE..", ".EEEEEEE.", "EEEKKKEEE", "EEKKKKKEE", "EEEKKKEEE", ".EEEEEEE.", "..EEEEE.."});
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
        clear(-R - 4, -R - 4, R + 4, R + 4, WALL + 2);
        fill(-R - 4, 0, -R - 4, R + 4, 0, R + 4, GRASS_BLOCK);
        Leaves leaves = (Leaves) OAK_LEAVES.createBlockData();
        leaves.setPersistent(true);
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
                        if (d >= R - lean && d < R + 2.5 - lean) set(x, y, z, column);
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
        // árvores nos jardins
        for (int[] t : new int[][]{{24, 24}, {-24, 24}, {24, -24}, {-24, -24}, {33, 12}, {-33, 12}, {33, -12}, {-33, -12}, {12, 33}, {-12, 33}, {12, -33}, {-12, -33}}) {
            fill(t[0], 1, t[1], t[0], 4, t[1], OAK_LOG);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int dy = 3; dy <= 6; dy++)
                        if (dx * dx + dz * dz + (dy - 4) * (dy - 4) <= 6 && !(dx == 0 && dz == 0 && dy <= 4)) set(t[0] + dx, dy, t[1] + dz, leaves);
        }

        BlockFace[] dirs = {NORTH, EAST, SOUTH, WEST};
        String[] titles = {"MINA", "PVP", "LOJA", "PORTAIS"};
        String[] warps = {"minas", "pvp", "loja", "portais"};
        Material[] frames = {QUARTZ_BLOCK, QUARTZ_BLOCK, GOLD_BLOCK, LAPIS_BLOCK}; // portal das minas é todo branco
        for (int i = 0; i < 4; i++) {
            BlockFace d = dirs[i];
            int dx = d.getModX(), dz = d.getModZ(), rx = -dz, rz = dx;
            // caminho: pedra no meio, meio-fio de nether brick, faixa de lâmpada, quartzo e cerca viva
            for (int s = 14; s <= R - 19; s++)
                for (int p = -6; p <= 6; p++) {
                    int x = dx * s + rx * p, z = dz * s + rz * p, ap = Math.abs(p);
                    if (ap <= 2) set(x, 0, z, STONE_BRICKS);
                    else if (ap == 3) { set(x, 0, z, NETHER_BRICKS); set(x, 1, z, NETHER_BRICKS); }
                    else if (ap == 4) set(x, 0, z, LAMP);
                    else if (ap == 5) set(x, 0, z, QUARTZ_BLOCK);
                    else if (s >= 16) { set(x, 1, z, leaves); set(x, 2, z, leaves); }
                }
            // baús do fim no pé da escada e placas de VIP
            for (int p : new int[]{-5, 5}) {
                set(dx * (R - 21) + rx * p, 1, dz * (R - 21) + rz * p, ENDER_CHEST);
                set(dx * (R - 20) + rx * p, 1, dz * (R - 20) + rz * p, ENDER_CHEST);
            }
            postSign(dx * 16 + rx * 5, dz * 16 + rz * 5, 1, d.getOppositeFace(), "&cQuer Compra", "&cVip???", "&cDigite", "&c/comprarvip");
            // escadaria de pedra com corrimão de nether brick subindo até o portal no muro
            for (int k = 1; k <= 15; k++)
                for (int p = -2; p <= 2; p++) {
                    int s = R - 19 + k, x = dx * s + rx * p, z = dz * s + rz * p;
                    if (Math.abs(p) <= 1) {
                        fill(x, 1, z, x, k - 1, z, STONE_BRICKS);
                        set(x, k, z, stairs(STONE_BRICK_STAIRS, d));
                    } else {
                        fill(x, 1, z, x, k, z, NETHER_BRICKS);
                        set(x, k + 1, z, NETHER_BRICK_FENCE);
                    }
                }
            for (int s = R - 3; s <= R - 2; s++)
                for (int p = -2; p <= 2; p++) {
                    int x = dx * s + rx * p, z = dz * s + rz * p;
                    fill(x, 1, z, x, 15, z, Math.abs(p) <= 1 ? STONE_BRICKS : NETHER_BRICKS);
                    if (Math.abs(p) == 2) set(x, 16, z, NETHER_BRICK_FENCE);
                }
            bigPortal(warps[i], dx * (R - 1), 15, dz * (R - 1), d, frames[i], titles[i]);
        }
        temple();
        // teto fechado e invisível: o céu continua aparecendo, mas ninguém sai por cima
        fill(-R - 3, WALL + 1, -R - 3, R + 3, WALL + 1, R + 3, BARRIER);
        area("spawn", -R, 0, -R, R, WALL + 6, R, false);
    }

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
                    set(x, y, z, title.equals("MINA") ? QUARTZ_BLOCK.createBlockData() : LAMP);
            }
        portal(warp, cx - (r - 1) * ux, by + 1, cz - (r - 1) * uz, cx + (r - 1) * ux, by + 2 * r - 1, cz + (r - 1) * uz);
        // quem olha da praça (de frente para o muro) lê da esquerda para a direita
        int y0 = by + 2 * r + 3, half = width(title) / 2 + 2;
        rect(cx, y0 - 1, cz, ux, uz, half + 1, 9, LAMP);
        rect(cx, y0, cz, ux, uz, half, 7, RED_WOOL.createBlockData());
        text(title, cx, y0 + 1, cz, ux, uz, GOLD_BLOCK);
        icon(ICONS.get(title), cx, y0 + 9, cz, ux, uz);
    }

    static boolean inOct(int a, int h, int r) { return Math.abs(a) <= r && h >= 0 && h <= 2 * r && Math.abs(a) + Math.abs(h - r) <= r + 3; }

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
        fill(-1, 2, -1, 1, 2, 1, IRON_BLOCK);
        set(0, 3, 0, BEACON);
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
        // placas do spawn (textos dos vídeos)
        postSign(4, 4, 3, SOUTH_EAST, "&5Bem Vindo", "&5ao", "&cFullPvP", "&aSe7ePlay");
        postSign(-4, 4, 3, SOUTH_WEST, "&cDIGITE", "/register", "senha senha", "&cp/ registrar");
        postSign(-4, -4, 3, NORTH_WEST, "&cDIGITE", "/login", "senha", "&cp/ logar");
        postSign(4, -4, 3, NORTH_EAST, "Para saber", "mais comandos", "Digite", "&c/comandos");
        postSign(5, 0, 3, EAST, "&lRegras:", "Respeite todos", "Sem hack/fake", "Hack = ban");
        postSign(-5, 0, 3, WEST, "Staff nao se", "responsabiliza", "por itens", "perdidos");
        warp("spawn", 0, 4, 0, 180); // nasce em cima do beacon (no feixe de luz), no meio das placas, olhando para a MINA
        w.setSpawnLocation(Se7ePlay.plugin.warp("spawn"));
    }

    // ===================== LOJA (verde) =====================

    static void shopRoom(int cx, int cz) {
        int hx = 16, hz = 11;
        room(cx, cz, hx, hz, 8,
                (x, y, z) -> Math.floorMod(x - z, 4) == 0 ? LAMP : EMERALD_BLOCK.createBlockData(),
                (x, y, z) -> Math.floorMod(x + z + y, 4) == 0 ? LAMP : EMERALD_BLOCK.createBlockData(),
                solid(GLASS));
        Object[][] north = {{1, "B 7000", "Diamond Helmet"}, {1, "B 8000", "Diamond Chestpl"}, {1, "B 3000", "Diamond Legging"},
                {1, "B 2000", "Diamond Boots"}, {1, "B 6000", "Diamond Sword"}, {1, "B 3000", "Bow"}, {64, "B 2000", "Arrow"},
                {1, "B 1000", "Golden Apple"}, {64, "B 10000", "Experience Bott"}, {64, "B 15000", "Nether Wart"},
                {1, "B 2000", "Ghast Tear"}, {1, "B 4000", "Blaze Rod"}, {1, "B 20000", "Brewing Stand"},
                {1, "B 4000", "Fermented Spide"}, {16, "B 500", "Glass Bottle"}, {1, "B 500", "Book"}};
        // parede da frente (quem chega pelo portal ou /warp loja olha pra ela): armas especiais no meio
        Object[][] vip = {{1, "B 80000", "Raio"}, {1, "B 60000", "Flechas"}, {1, "B 40000", "Platina"}, {1, "B 100000", "Terremoto"}, {1, "B 90000", "Antimagia"}};
        for (int i = 0; i < vip.length; i++) shopRow(cx - 4 + 2 * i, cz - hz + 1, SOUTH, vip[i]);
        wallSign(cx, 4, cz - hz + 1, SOUTH, "", "&6&lArmas", "&6&lEspeciais", "");
        int[] frontX = {-15, -13, -11, -9, -7, -6, 6, 7, 9, 11, 13, 15};
        for (int i = 0; i < frontX.length; i++) shopRow(cx + frontX[i], cz - hz + 1, SOUTH, north[i]);
        // o que sobrou vai pra parede do portal
        for (int i = frontX.length; i < north.length; i++) shopRow(cx - 13 + 2 * (i - frontX.length), cz + hz - 1, NORTH, north[i]);
        Object[][] east = {{1, "B 20000", "Ender Chest"}, {1, "B 30000", "Anvil"}, {1, "B 45000", "Enchanting Tabl"},
                {1, "B 100000", "Beacon"}, {1, "B 7000", "Water Bucket"}, {1, "B 7000", "Lava Bucket"}, {64, "B 8000", "Obsidian"},
                {64, "B 13000", "Glowstone"}, {8, "B 400", "Mushroom Stew"}, {64, "B 500", "Cooked Beef"}};
        for (int i = 0; i < east.length; i++) shopRow(cx + hx - 1, cz - 9 + 2 * i, WEST, east[i]);
        Object[][] west = {{64, "B 6000", "Jungle Log"}, {64, "B 4000", "Oak Log"}, {64, "B 6000", "Stone Bricks"},
                {64, "B 7000", "Bricks"}, {64, "B 3000", "White Wool"}, {64, "B 8000", "Glass"}, {64, "B 6000", "Quartz Block"},
                {64, "B 500", "Torch"}, {1, "B 300", "Chest"}, {16, "B 2000", "Cobweb"}};
        for (int i = 0; i < west.length; i++) shopRow(cx - hx + 1, cz - 9 + 2 * i, EAST, west[i]);
        gate("spawn", cx, 0, cz + hz - 1, NORTH, QUARTZ_BLOCK, "Spawn");
        gate("lojavip", cx + 9, 0, cz + hz - 1, NORTH, GOLD_BLOCK, "Loja VIP");
        warp("loja", cx, 1, cz + 5, 180);
    }

    /**
     * Loja VIP (vídeo OSG 1:30): sala amarela e dourada com itens encantados até VII (combina com o Se7e).
     * Só VIP entra (checado no Hub.onTeleport pela área "loja-vip").
     */
    static void vipShopRoom(int cx, int cz) {
        int hx = 14, hz = 9;
        room(cx, cz, hx, hz, 8, (x, y, z) -> ((x + z) & 1) == 0 ? QUARTZ_BLOCK.createBlockData() : GLOWSTONE.createBlockData(),
                (x, y, z) -> y == 5 ? DIAMOND_BLOCK.createBlockData() : Math.floorMod(x + z + y, 3) == 0 ? GLOWSTONE.createBlockData() : YELLOW_WOOL.createBlockData(),
                solid(GLASS));
        Se7ePlay.plugin.data.set("areas." + roomId(cx, cz), null);
        area("loja-vip", cx - hx, 0, cz - hz, cx + hx, 9, cz + hz, false);
        String[][] front = {{"B 50000", "Pic Diamante 7", "&4Picareta", "&4Diamante VII"}, {"B 90000", "Pic Netherite 7", "&4Picareta", "&4Netherite VII"},
                {"B 40000", "Machado Dima 7", "&4Machado", "&4Diamante VII"}, {"B 60000", "Espada Dima 7", "&4Espada", "&4Diamante VII"},
                {"B 100000", "Espada Nether 7", "&4Espada", "&4Netherite VII"}, {"B 50000", "Arco 7", "&4Arco", "&4VII"}};
        for (int i = 0; i < front.length; i++)
            display(cx - 5 + 2 * i, 1, cz - hz + 1, SOUTH, 1, front[i][0], front[i][1], "", front[i][2], front[i][3], "");
        String[][] dima = {{"B 40000", "Elmo Dima 7", "&4Capacete"}, {"B 50000", "Peito Dima 7", "&4Peitoral"}, {"B 45000", "Calca Dima 7", "&4Calça"}, {"B 40000", "Bota Dima 7", "&4Bota"}};
        for (int i = 0; i < dima.length; i++)
            display(cx + hx - 1, 1, cz - 3 + 2 * i, WEST, 1, dima[i][0], dima[i][1], "", dima[i][2], "&4Diamante VII", "");
        String[][] nether = {{"B 70000", "Elmo Nether 7", "&4Capacete"}, {"B 80000", "Peito Nether 7", "&4Peitoral"}, {"B 75000", "Calca Nether 7", "&4Calça"}, {"B 70000", "Bota Nether 7", "&4Bota"}};
        for (int i = 0; i < nether.length; i++)
            display(cx - hx + 1, 1, cz - 3 + 2 * i, EAST, 1, nether[i][0], nether[i][1], "", nether[i][2], "&4Netherite VII", "");
        gate("loja", cx, 0, cz + hz - 1, NORTH, GOLD_BLOCK, "Voltar");
        warp("lojavip", cx, 1, cz + 4, 180);
    }

    static void shopRow(int x, int z, BlockFace facing, Object[] item) {
        display(x, 1, z, facing, (int) item[0], (String) item[1], (String) item[2]);
    }

    // ===================== PORTAIS / ENCANTAMENTOS / ARENA =====================

    static void portalsRoom(int cx, int cz) {
        int hx = 16, hz = 11;
        room(cx, cz, hx, hz, 8, mix(11, QUARTZ_BLOCK, REDSTONE_LAMP, 0.2),
                (x, y, z) -> Math.floorMod(x + z + 2 * y, 7) == 0 ? LAMP : QUARTZ_BLOCK.createBlockData(), solid(GLASS));
        gate("plots", cx - 9, 0, cz - hz + 1, SOUTH, BRICKS, "Plots");
        gate("encantamentos", cx - 3, 0, cz - hz + 1, SOUTH, BOOKSHELF, "Encantamentos");
        gate("minas", cx + 3, 0, cz - hz + 1, SOUTH, GOLD_ORE, "Minas");
        gate("pvp", cx + 9, 0, cz - hz + 1, SOUTH, DIAMOND_BLOCK, "Arena PvP");
        gate("spawn", cx, 0, cz + hz - 1, NORTH, QUARTZ_BLOCK, "Spawn");
        for (int x : new int[]{cx - 4, cx - 3, cx + 3, cx + 4}) set(x, 1, cz + hz - 1, ENDER_CHEST);
        warp("portais", cx, 1, cz + 5, 180);
    }

    /** Encantamentos e reparos: mesa com estantes em volta e bigornas. */
    static void enchantRoom(int cx, int cz) {
        room(cx, cz, 7, 7, 7, (x, y, z) -> ((x + z) & 1) == 0 ? DARK_OAK_PLANKS.createBlockData() : SPRUCE_PLANKS.createBlockData(),
                (x, y, z) -> Math.floorMod(x + z, 4) == 0 ? GLOWSTONE.createBlockData() : BOOKSHELF.createBlockData(), solid(GLASS));
        set(cx, 1, cz, ENCHANTING_TABLE);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 2 && !(dx == 0 && dz == 2))
                    fill(cx + dx, 1, cz + dz, cx + dx, 2, cz + dz, BOOKSHELF);
        for (int z = -5; z <= -1; z += 2) set(cx - 5, 1, cz + z, ANVIL);
        gate("portais", cx, 0, cz + 6, NORTH, BOOKSHELF, "Voltar");
        warp("encantamentos", cx, 1, cz + 4, 180);
    }

    /** Arena PvP: chão de vidro em cima de lava e paredes de mosaico. */
    static void arena(int cx, int cz) {
        int r = 20;
        clear(cx - r, cz - r, cx + r, cz + r, 12);
        Pat mosaic = (x, y, z) -> {
            int v = new Random(x * 31L + y * 17L + z * 7L).nextInt(5);
            return v == 0 ? LAMP : (v == 1 ? NETHER_BRICKS : v == 2 ? STONE_BRICKS : v == 3 ? CHISELED_STONE_BRICKS : QUARTZ_BLOCK).createBlockData();
        };
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                boolean edge = Math.max(Math.abs(x - cx), Math.abs(z - cz)) == r, platform = z <= cz - r + 4;
                set(x, 12, z, BARRIER); // teto fechado e invisível
                if (edge) {
                    for (int y = 0; y <= 10; y++) set(x, y, z, mosaic.at(x, y, z));
                    set(x, 11, z, CHISELED_QUARTZ_BLOCK);
                } else if (platform) set(x, 0, z, QUARTZ_BLOCK);
                else { set(x, -1, z, LAVA); set(x, 0, z, GLASS); }
            }
        gate("spawn", cx, 0, cz - r + 1, SOUTH, QUARTZ_BLOCK, "Spawn");
        postSign(cx + 4, cz - r + 4, 1, SOUTH, "&k|||||", "&cArena", "&cPVP", "&k|||||");
        warp("pvp", cx, 1, cz - r + 4, 0);
        area("arena", cx - r, 0, cz - r, cx + r, 12, cz + r, true);
    }

    // ===================== MINAS (mundo "minas") =====================

    static void minesLobby() {
        Pat zig = (x, y, z) -> Math.floorMod(x + z + (y % 4 < 2 ? y % 4 : 4 - y % 4), 5) == 0 || Math.floorMod(x - z, 7) == 0 ? LAMP : QUARTZ_BLOCK.createBlockData();
        room(0, 0, 16, 12, 7, zig, zig, zig); // teto de quartzo com lâmpadas, como o piso (vídeo de 2014, 6:33)
        pvpArch(zig);
        postSign(-9, -10, 1, SOUTH, "&c&lMina PvP", "&0Entre no portal");
        gate("mina-principal", -15, 0, -6, EAST, EMERALD_BLOCK, "Mina Principal");
        gate("mina-madeira", -15, 0, 3, EAST, OAK_LOG, "Mina Madeira");
        gate("mina-lapis", 15, 0, -6, WEST, LAPIS_ORE, "Mina Lapis");
        gate("mina-vip", 15, 0, 3, WEST, DIAMOND_BLOCK, "Mina VIP");
        gate("spawn", 0, 0, 11, NORTH, QUARTZ_BLOCK, "Spawn");
        for (int z : new int[]{-10, -9, 7, 8}) { set(-15, 1, z, ENDER_CHEST); set(15, 1, z, ENDER_CHEST); }
        postSign(-4, 9, 1, NORTH, "&6/rankup", "&7para liberar", "&7novas minas", "&6/ranks");
        warp("minas", 0, 1, 7, 180);
    }

    /**
     * Portal da Mina PvP (vídeo de 2014, 7:00): arco meio circular de lajes de pedra lisa na parede da frente,
     * com água dentro e as lâmpadas da parede aparecendo atrás. Quem chega e corre reto entra nele.
     */
    static void pvpArch(Pat wall) {
        double a = 8.5, b = 4.6; // meia largura e altura do arco
        int wz = -12;            // parede norte do saguão
        for (int x = -9; x <= 9; x++) {
            double c = 1 + (Math.abs(x) < a ? b * Math.sqrt(1 - x * x / (a * a)) : 0); // altura da curva nessa coluna
            for (int y = 1; y <= 7; y++) {
                BlockData d;
                if (y + 1 <= c) d = WATER.createBlockData();                                     // abaixo da curva: água
                else if (y < c) d = slab(c - y >= 0.5 ? Slab.Type.TOP : Slab.Type.DOUBLE, c - y >= 0.5); // a curva passa aqui
                else if (y < c + 1) d = slab(Slab.Type.DOUBLE, false);                           // borda de lajes
                else continue;                                                                   // resto é parede
                set(x, y, wz, d);
                if (d.getMaterial() == WATER) set(x, y, wz - 1, wall.at(x, y, wz - 1));         // fundo com lâmpadas
                else set(x, y, wz + 1, slab(((Slab) d).getType(), false));                      // aba saindo da parede
            }
            if (Math.abs(x) < a) set(x, 1, wz + 1, slab(Slab.Type.BOTTOM, false)); // soleira
        }
        portal("mina-pvp", -8, 1, wz, 8, 5, wz);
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

    static void minePit(String name, int cx, int cz, int r, int height, Pat wall, Pat floor) {
        int e = r + 6, ceil = height + 14;
        mineEdge = e;
        clear(cx - e, cz - e, cx + e, cz + e, ceil + 1);
        for (int x = cx - e; x <= cx + e; x++)
            for (int z = cz - e; z <= cz + e; z++) {
                int m = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                if (m == e) for (int y = 0; y < ceil; y++) set(x, y, z, wall.at(x, y, z));
                else set(x, 0, z, m <= r ? GLOWSTONE.createBlockData() : floor.at(x, 0, z));
                set(x, ceil, z, BARRIER); // teto invisível: céu aberto como no original, mas ninguém sai
            }
        // escada de quartzo encostada no lado leste do cubo, subindo até o topo
        for (int k = 1; k <= height; k++) {
            int z = cz + r - k + 1;
            for (int x = cx + r + 1; x <= cx + r + 2; x++) {
                fill(x, 1, z, x, k - 1, z, QUARTZ_BLOCK);
                set(x, k, z, stairs(QUARTZ_STAIRS, NORTH));
            }
        }
        Hub.save("mines", name, w, BoundingBox.of(at(cx - r, 1, cz - r), at(cx + r, height, cz + r)), false, null);
        boolean pvp = Se7ePlay.plugin.getConfig().getBoolean("mines.types." + name + ".pvp");
        area("mina-" + name, cx - e, 0, cz - e, cx + e, ceil, cz + e, pvp);
        gate("minas", cx, 0, cz - e + 1, SOUTH, QUARTZ_BLOCK, "Voltar");
        warp("mina-" + name, cx, 1, cz - e + 4, 0);
    }

    /** Posições das vitrines na parede de entrada (dos dois lados do portal). */
    /** Vitrines lado a lado (um item por bloco) num balcão contínuo à direita do portal, como no original. */
    static final int[] SHOP_X = {4, 5, 6, 7, 8, 9, 10, 11, 12};

    static void counter(int cx, int cz) {
        for (int x = cx + 3; x <= cx + mineEdge - 2; x++) set(x, 1, cz - mineEdge + 1, SMOOTH_STONE_SLAB);
    }

    static void minePrincipal(int cx, int cz) {
        Pat checker = (x, y, z) -> ((x + y + z) & 1) == 0 ? DIAMOND_BLOCK.createBlockData() : QUARTZ_BLOCK.createBlockData();
        minePit("principal", cx, cz, 12, 18, checker, solid(GLOWSTONE));
        Object[][] items = {{1, "B FREE", "Iron Pickaxe"}, {1, "B 3000", "Diamond Pickaxe"}, {1720, "S 5000", "Redstone"},
                {1720, "S 5000", "Coal"}, {1720, "S 5500", "Raw Iron"}, {1720, "S 5000", "Quartz Block"}, {1720, "S 6000", "Raw Gold"}};
        for (int i = 0; i < items.length; i++)
            frameShop(cx + SHOP_X[i], 2, cz - mineEdge + 1, SOUTH, (int) items[i][0], (String) items[i][1], (String) items[i][2]);
    }

    static void mineLapis(int cx, int cz) {
        Pat zigzag = (x, y, z) -> Math.floorMod(x + z + (y % 4 < 2 ? y % 4 : 4 - y % 4), 5) == 0 ? GLOWSTONE.createBlockData() : QUARTZ_BLOCK.createBlockData();
        minePit("lapis", cx, cz, 12, 18, zigzag, solid(QUARTZ_BLOCK));
        counter(cx, cz);
        String[][] items = {{"1", "B FREE", "Iron Pickaxe", "&1Picareta De", "&1Ferro"}, {"1", "B 5000", "Diamond Pickaxe", "&1Picareta De", "&1Diamante"},
                {"1780", "S 5000", "Lapis Lazuli", "&1Lapis", "&1Lazuli"}, {"1780", "S 6500", "Lapis Block", "&1Bloco De", "&1Lapis Lazuli"},
                {"1780", "S 5500", "Lapis Ore", "&1Minerio De", "&1Lapis Lazuli"}};
        for (int i = 0; i < items.length; i++) {
            String[] it = items[i];
            display(cx + SHOP_X[i], 1, cz - mineEdge + 1, SOUTH, Integer.parseInt(it[0]), it[1], it[2], "", it[3], it[4], "");
        }
    }

    static void mineMadeira(int cx, int cz) {
        Pat logs = (x, y, z) -> Math.floorMod(x * 3 + y * 5 + z * 7, 6) == 0 ? GLOWSTONE.createBlockData() : OAK_LOG.createBlockData();
        minePit("madeira", cx, cz, 10, 14, logs, (x, y, z) -> ((x + z) & 1) == 0 ? OAK_PLANKS.createBlockData() : GLOWSTONE.createBlockData());
        counter(cx, cz);
        String[][] items = {{"1", "B FREE", "Iron Axe", "&1Machado De", "&1Ferro"}, {"1", "B 5000", "Diamond Axe", "&1Machado De", "&1Diamante"},
                {"64", "S 500", "Oak Log", "&1Madeira De", "&1Carvalho"}, {"64", "S 500", "Spruce Log", "&1Madeira De", "&1Pinheiro"},
                {"64", "S 500", "Birch Log", "&1Madeira De", "&1Betula"}};
        for (int i = 0; i < items.length; i++) {
            String[] it = items[i];
            display(cx + SHOP_X[i], 1, cz - mineEdge + 1, SOUTH, Integer.parseInt(it[0]), it[1], it[2], "", it[3], it[4], "");
        }
    }

    /**
     * Mina PvP (vídeo de 2014): sala de chegada e corredor de pedra com glowstone, teto de vidro e parede de
     * baús do fim; no fim uma escada de tijolo sobe até a passarela com corrimão de vidro no alto do muro,
     * de onde se pula num campo de minério gigante cercado por muros altíssimos.
     */
    static void minePvp(int cx, int cz) {
        int r = 50, top = 12, e = r + 1, C = 13, B = top + 9, H = B + 24;
        Random rnd = new Random(77);
        Pat stone = (x, y, z) -> {
            if (y % 7 == 0) return COBBLESTONE.createBlockData();
            int v = new Random(x * 341873128712L + y * 132897987541L + z * 42317861L).nextInt(20);
            return (v < 3 ? GLOWSTONE : v < 8 ? COBBLESTONE : STONE_BRICKS).createBlockData();
        };
        int wallZ = cz - e;
        clear(cx - e, wallZ - 37, cx + e, cz + e, H + 1);
        // campo de minério (reseta sozinho) e muros altíssimos em volta
        for (int x = cx - e; x <= cx + e; x++)
            for (int z = cz - e; z <= cz + e; z++) {
                int m = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                if (m == e) for (int y = 0; y <= H; y++) set(x, y, z, stone.at(x, y, z));
                else set(x, 0, z, BEDROCK);
                set(x, H + 1, z, BARRIER);
            }
        Hub.save("mines", "pvp", w, BoundingBox.of(at(cx - r, 1, cz - r), at(cx + r, top, cz + r)), false, null);
        // do outro lado do muro: patamar e escada de tijolo descendo colada no muro até o campo,
        // com corrimão de vidro dos dois lados (como no vídeo)
        for (int x = cx - 1; x <= cx + 1; x++) set(x, B, wallZ + 1, BRICKS);
        for (int k = 1; k <= B - top - 1; k++) {
            int y = B - k + 1;
            for (int z = wallZ + 1; z <= wallZ + 3; z++) {
                int x = cx + 1 + k;
                fill(x, top + 1, z, x, y - 1, z, BRICKS);
                set(x, y, z, stairs(BRICK_STAIRS, WEST));
                fill(x, y + 1, z, x, y + 3, z, AIR);
            }
            set(cx + 1 + k, y + 1, wallZ + 4, GLASS_PANE);
        }
        for (int x = cx - 1; x <= cx + 1; x++)
            for (int z = wallZ + 1; z <= wallZ + 3; z++) set(x, B, z, BRICKS);
        for (int x = cx - 2; x <= cx + 1; x++) set(x, B + 1, wallZ + 4, GLASS_PANE);
        // abertura no muro e escada de tijolo subindo do corredor até a passarela
        for (int x = cx - 1; x <= cx + 1; x++) {
            fill(x, B + 1, wallZ, x, B + 3, wallZ, AIR);
            set(x, B, wallZ, BRICKS);
            for (int k = 1; k <= 8; k++) {
                int z = wallZ - 9 + k;
                fill(x, C, z, x, C + k - 1, z, BRICKS);
                set(x, C + k, z, stairs(BRICK_STAIRS, SOUTH));
                fill(x, C + k + 1, z, x, C + k + 4, z, AIR);
            }
        }
        for (int k = 1; k <= 8; k++)
            for (int x : new int[]{cx - 2, cx + 2}) {
                int z = wallZ - 9 + k;
                fill(x, C, z, x, C + k, z, NETHER_BRICKS);
                set(x, C + k + 1, z, NETHER_BRICK_FENCE);
            }
        // corredor comprido (3 de largura) com teto de vidro e parede de baús do fim
        for (int z = wallZ - 30; z <= wallZ - 9; z++)
            for (int x = cx - 2; x <= cx + 2; x++) {
                set(x, C, z, rnd.nextInt(5) == 0 ? GLOWSTONE : STONE_BRICKS);
                boolean side = Math.abs(x - cx) == 2;
                for (int y = C + 1; y <= C + 4; y++) set(x, y, z, side ? stone.at(x, y, z) : AIR.createBlockData());
                set(x, C + 5, z, GLASS);
            }
        for (int z = wallZ - 24; z <= wallZ - 15; z++) {
            Directional chest = (Directional) ENDER_CHEST.createBlockData();
            chest.setFacing(EAST);
            set(cx - 2, C + 1, z, chest);
            set(cx - 2, C + 2, z, chest);
        }
        // sala de chegada com o portal de volta e a loja
        for (int x = cx - 6; x <= cx + 6; x++)
            for (int z = wallZ - 37; z <= wallZ - 30; z++) {
                boolean edge = Math.abs(x - cx) == 6 || z == wallZ - 37;
                set(x, C, z, rnd.nextInt(5) == 0 ? GLOWSTONE : STONE_BRICKS);
                for (int y = C + 1; y <= C + 5; y++) set(x, y, z, edge ? stone.at(x, y, z) : AIR.createBlockData());
                set(x, C + 6, z, GLASS);
            }
        gate("minas", cx, C, wallZ - 36, SOUTH, QUARTZ_BLOCK, "Voltar");
        postSign(cx + 3, wallZ - 31, C + 1, SOUTH, "&k|||||", "&4&lMINA PVP", "&cEntrae", "&k|||||");
        Object[][] items = {{1, "B FREE", "Iron Pickaxe"}, {1, "B 3000", "Diamond Pickaxe"}, {64, "S 1000", "Diamond"}, {64, "S 1500", "Emerald"},
                {64, "S 400", "Raw Gold"}, {64, "S 300", "Raw Iron"}};
        for (int i = 0; i < items.length; i++)
            display(cx + 5, C + 1, wallZ - 36 + 1 + i, WEST, (int) items[i][0], (String) items[i][1], (String) items[i][2]);
        mineEdge = e;
        area("mina-pvp", cx - e, 0, wallZ - 37, cx + e, H + 1, cz + e,
                Se7ePlay.plugin.getConfig().getBoolean("mines.types.pvp.pvp"));
        warp("mina-pvp", cx, C + 1, wallZ - 33, 0);
    }

    /** Mina VIP: só minério bom (esmeralda, diamante, ouro, lápis...); só VIP entra, minera e vende aqui. */
    static void mineVip(int cx, int cz) {
        Pat gold = (x, y, z) -> ((x + y + z) & 1) == 0 ? GOLD_BLOCK.createBlockData() : (y % 3 == 0 ? LAMP : QUARTZ_BLOCK.createBlockData());
        minePit("vip", cx, cz, 10, 14, gold, (x, y, z) -> ((x + z) & 1) == 0 ? GOLD_BLOCK.createBlockData() : QUARTZ_BLOCK.createBlockData());
        counter(cx, cz);
        Object[][] items = {{1, "B FREE", "Diamond Pickaxe"}, {64, "S 1500", "Diamond"}, {64, "S 2000", "Emerald"}, {64, "S 600", "Raw Gold"},
                {64, "S 300", "Lapis Lazuli"}, {64, "S 200", "Redstone"}, {64, "S 400", "Raw Iron"}};
        for (int i = 0; i < items.length; i++)
            display(cx + SHOP_X[i], 1, cz - mineEdge + 1, SOUTH, (int) items[i][0], (String) items[i][1], (String) items[i][2]);
        postSign(cx - 3, cz - mineEdge + 3, 1, SOUTH, "&k|||||", "&6&lMINA VIP", "&eVIP Prata+", "&k|||||");
    }
}
