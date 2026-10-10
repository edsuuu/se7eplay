package se7e;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.util.*;

/**
 * Mundo de plots estilo PlotMe (como no Se7ePlay): terrenos 32x32 de grama, ruas de madeira e borda de laje.
 * Só o dono e quem ele adicionar constroem e abrem baús no terreno.
 */
public final class Plots extends ChunkGenerator {
    static final String WORLD = "plots";
    static final int SIZE = 32, ROAD = 7, CELL = SIZE + ROAD, H = 64;

    @Override
    public void generateSurface(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData d) {
        d.setRegion(0, info.getMinHeight(), 0, 16, info.getMinHeight() + 1, 16, Material.BEDROCK);
        d.setRegion(0, info.getMinHeight() + 1, 0, 16, H - 3, 16, Material.STONE);
        d.setRegion(0, H - 3, 0, 16, H, 16, Material.DIRT);
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) {
                int lx = Math.floorMod(chunkX * 16 + x, CELL), lz = Math.floorMod(chunkZ * 16 + z, CELL);
                boolean road = lx < ROAD || lz < ROAD;
                d.setBlock(x, H, z, road ? Material.OAK_PLANKS : Material.GRASS_BLOCK);
                if (!road && (lx == ROAD || lx == CELL - 1 || lz == ROAD || lz == CELL - 1)) d.setBlock(x, H + 1, z, Material.SMOOTH_STONE_SLAB);
            }
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) { return new Location(world, ROAD / 2.0, H + 1, ROAD / 2.0); }

    /** "x;z" do plot na posição, ou null se for rua. */
    static String id(Location l) {
        int x = l.getBlockX(), z = l.getBlockZ();
        if (Math.floorMod(x, CELL) < ROAD || Math.floorMod(z, CELL) < ROAD) return null;
        return Math.floorDiv(x, CELL) + ";" + Math.floorDiv(z, CELL);
    }

    static String owner(String id) { return id == null ? null : Se7ePlay.plugin.data.getString("plots." + id + ".owner"); }

    static boolean canUse(Player p, Location l) {
        String id = id(l), owner = owner(id);
        if (owner == null) return false;
        return owner.equals(p.getUniqueId().toString())
                || Se7ePlay.plugin.data.getStringList("plots." + id + ".members").contains(p.getUniqueId().toString());
    }

    static List<String> owned(Player p) {
        var s = Se7ePlay.plugin.data.getConfigurationSection("plots");
        if (s == null) return List.of();
        return s.getKeys(false).stream().filter(k -> p.getUniqueId().toString().equals(s.getString(k + ".owner"))).toList();
    }

    /** Na rua, de frente para o terreno. */
    static Location home(String id) {
        String[] c = id.split(";");
        int x = Integer.parseInt(c[0]) * CELL + ROAD + SIZE / 2, z = Integer.parseInt(c[1]) * CELL + ROAD - 2;
        return new Location(Bukkit.getWorld(WORLD), x + 0.5, H + 1, z + 0.5, 0, 0);
    }

    /** Primeiro terreno livre, em espiral a partir do centro. */
    static String findFree() {
        for (int r = 0; ; r++)
            for (int x = -r; x <= r; x++)
                for (int z = -r; z <= r; z++)
                    if (Math.max(Math.abs(x), Math.abs(z)) == r && owner(x + ";" + z) == null) return x + ";" + z;
    }

    static int limit(Player p) { return Se7ePlay.plugin.getConfig().getInt("plots-per-player." + Board.rank(p), 1); }

    static boolean command(Player p, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase() : "";
        var data = Se7ePlay.plugin.data;
        String here = p.getWorld().getName().equals(WORLD) ? id(p.getLocation()) : null;
        switch (sub) {
            case "claim", "auto" -> {
                if (owned(p).size() >= limit(p)) { p.sendMessage("§cVocê já tem o máximo de plots (" + limit(p) + "). Use /p h"); return true; }
                String id = here != null && owner(here) == null ? here : findFree();
                data.set("plots." + id + ".owner", p.getUniqueId().toString());
                Se7ePlay.plugin.save();
                p.teleport(home(id));
                p.sendMessage("§aPlot criada! Agora ela é sua para morar e guardar seus itens. §7(/p h para voltar)");
                Database.log("plot_claim", p, id);
            }
            case "h", "home" -> {
                List<String> mine = owned(p);
                if (mine.isEmpty()) { p.sendMessage("§cVocê não tem plot. Use /plot claim"); return true; }
                int n = a.length > 1 ? Math.max(1, Math.min(mine.size(), parseInt(a[1]))) : 1;
                Se7ePlay.plugin.teleportDelayed(p, home(mine.get(n - 1)), "sua plot");
            }
            case "add", "remove" -> {
                if (a.length < 2) { p.sendMessage("§cUse: /plot " + sub + " <nick>"); return true; }
                if (here == null || !p.getUniqueId().toString().equals(owner(here))) { p.sendMessage("§cFique dentro da sua plot."); return true; }
                String target = Bukkit.getOfflinePlayer(a[1]).getUniqueId().toString();
                List<String> members = new ArrayList<>(data.getStringList("plots." + here + ".members"));
                if (sub.equals("add")) { if (!members.contains(target)) members.add(target); }
                else members.remove(target);
                data.set("plots." + here + ".members", members);
                Se7ePlay.plugin.save();
                p.sendMessage(sub.equals("add") ? "§a" + a[1] + " agora pode construir na sua plot." : "§a" + a[1] + " foi removido da sua plot.");
                Database.log("plot_" + sub, p, here + " " + a[1]);
            }
            case "delete" -> {
                if (here == null || !(p.getUniqueId().toString().equals(owner(here)) || Board.isStaff(p))) { p.sendMessage("§cFique dentro da sua plot."); return true; }
                clear(here);
                data.set("plots." + here, null);
                Se7ePlay.plugin.save();
                p.sendMessage("§aPlot excluída e limpa.");
                Database.log("plot_delete", p, here);
            }
            case "info" -> {
                String o = owner(here);
                p.sendMessage(here == null ? "§cVocê está na rua." : o == null ? "§aPlot livre! Use /plot claim"
                        : "§ePlot " + here + " de §f" + Bukkit.getOfflinePlayer(UUID.fromString(o)).getName());
            }
            default -> p.sendMessage("""
                    §6===== §ePlots §6=====
                    §e/plot claim §7- cria sua plot para morar
                    §e/p h §7- te leva à sua plot
                    §e/plot add <nick> §7- deixa um amigo construir
                    §e/plot remove <nick> §7- tira o amigo
                    §e/plot delete §7- exclui sua plot
                    §e/plot info""");
        }
        return true;
    }

    static int parseInt(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 1; } }

    /** Volta o terreno ao original (grama). ponytail: limpa só até 60 blocos acima do chão. */
    static void clear(String id) {
        World w = Bukkit.getWorld(WORLD);
        String[] c = id.split(";");
        int x0 = Integer.parseInt(c[0]) * CELL + ROAD, z0 = Integer.parseInt(c[1]) * CELL + ROAD;
        for (int x = x0; x < x0 + SIZE; x++)
            for (int z = z0; z < z0 + SIZE; z++) {
                for (int y = H + 1; y <= H + 60; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                }
                for (int y = H - 3; y < H; y++) w.getBlockAt(x, y, z).setType(Material.DIRT, false);
                w.getBlockAt(x, H, z).setType(Material.GRASS_BLOCK, false);
                boolean edge = x == x0 || x == x0 + SIZE - 1 || z == z0 || z == z0 + SIZE - 1;
                if (edge) w.getBlockAt(x, H + 1, z).setType(Material.SMOOTH_STONE_SLAB, false);
            }
    }
}
