package se7e;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mundos e regras do mapa:
 * - hub (spawn, loja, portais, arena) e "minas" (mundo vazio separado, pra não pesar o spawn) são protegidos;
 * - jogador comum só anda dentro das áreas construídas, não quebra, não coloca e não abre menus;
 * - portais de água levam para as warps; minas resetam sozinhas.
 */
public final class Hub implements Listener {
    static final String MINES_WORLD = "minas", FREE_WORLD = "mundo_livre";
    static final NamespacedKey DISPLAY = new NamespacedKey("se7e", "display");

    record Area(String id, World world, BoundingBox box, boolean pvp, String warp) {}

    static final Map<String, Area> areas = new LinkedHashMap<>();   // regiões onde dá pra andar
    static final Map<String, Area> mines = new LinkedHashMap<>();   // miolo de minério de cada mina
    static final List<Area> portals = new ArrayList<>();            // água dos portais -> warp

    static World world() { return Bukkit.getWorlds().get(0); }
    static World minesWorld() { return Bukkit.getWorld(MINES_WORLD); }

    static boolean isProtected(World w) { return w.equals(world()) || w.getName().equals(MINES_WORLD); }

    /** Cria os mundos extras antes de carregar o data.yml (que tem warps neles). */
    static void createWorlds() {
        Bukkit.createWorld(new WorldCreator(FREE_WORLD));
        Bukkit.createWorld(new WorldCreator(MINES_WORLD).generator(new ChunkGenerator() {})); // mundo vazio
        Bukkit.createWorld(new WorldCreator(Plots.WORLD).generator(new Plots()));
    }

    /** Nos vídeos de 2014 as minas aparecem sempre de noite; o relógio do mundo é um só, então a noite é por jogador. */
    static void sky(Player p) {
        if (p.getWorld().getName().equals(MINES_WORLD)) p.setPlayerTime(18000, false);
        else p.resetPlayerTime();
    }

    static void start() {
        for (World w : List.of(world(), minesWorld(), Bukkit.getWorld(Plots.WORLD))) {
            // sempre de dia, sem mob, sem chuva, sem fogo espalhando
            w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
            w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
            w.setGameRule(GameRule.DO_FIRE_TICK, false);
            w.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
            w.setTime(6000);
            w.setStorm(false);
        }
        load();
        Bukkit.getPluginManager().registerEvents(new Hub(), Se7ePlay.plugin);
        long ticks = Se7ePlay.plugin.getConfig().getLong("mines.reset-minutes") * 60 * 20;
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, Hub::resetMines, ticks, ticks);
        long clear = Se7ePlay.plugin.getConfig().getLong("clear-ground-minutes") * 60 * 20;
        if (clear > 0) Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, Hub::warnClearGround, clear, clear);
    }

    // ===================== limpar o chão (ClearLag do Se7ePlay) =====================

    static void warnClearGround() {
        Bukkit.broadcastMessage("§4[AntiLag] §cITENS/MONSTROS serão REMOVIDOS em 1 MINUTO!");
        Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, () -> Bukkit.broadcastMessage("§4[AntiLag] §cLimpando itens do chão em 5s"), 55 * 20);
        Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, Hub::clearGround, 60 * 20);
    }

    /** Remove itens no chão (menos as vitrines da loja), flechas e monstros. */
    static int clearGround() {
        int removed = 0;
        for (World w : Bukkit.getWorlds())
            for (Entity e : w.getEntities()) {
                boolean drop = e instanceof Item && !isDisplay(e);
                if (drop || e instanceof AbstractArrow || e instanceof ExperienceOrb || e instanceof Monster) {
                    e.remove();
                    removed++;
                }
            }
        Bukkit.broadcastMessage("§4[ClearLag] §cRemoved " + removed + " Entities!");
        Database.log("clear_ground", null, null, null, removed + " entidades");
        return removed;
    }

    static void load() {
        areas.clear();
        mines.clear();
        portals.clear();
        ConfigurationSection d = Se7ePlay.plugin.data;
        for (String type : List.of("areas", "mines", "portals")) {
            ConfigurationSection s = d.getConfigurationSection(type);
            if (s == null) continue;
            for (String k : s.getKeys(false)) {
                World w = Bukkit.getWorld(s.getString(k + ".world", ""));
                if (w == null) continue;
                Area a = new Area(k, w, (BoundingBox) s.get(k + ".box"), s.getBoolean(k + ".pvp"), s.getString(k + ".warp"));
                switch (type) {
                    case "areas" -> areas.put(k, a);
                    case "mines" -> mines.put(k, a);
                    default -> portals.add(a);
                }
            }
        }
    }

    /** Usado pelo Builder. */
    static void save(String type, String id, World w, BoundingBox box, boolean pvp, String warp) {
        var d = Se7ePlay.plugin.data;
        d.set(type + "." + id + ".world", w.getName());
        d.set(type + "." + id + ".box", box);
        d.set(type + "." + id + ".pvp", pvp);
        d.set(type + "." + id + ".warp", warp);
        Se7ePlay.plugin.save();
    }

    static Area areaAt(Location l) {
        for (Area a : areas.values()) if (a.world.equals(l.getWorld()) && a.box.contains(l.toVector())) return a;
        return null;
    }

    static boolean inMine(Location l) {
        for (Area a : mines.values()) if (a.world.equals(l.getWorld()) && a.box.contains(l.toVector())) return true;
        return false;
    }

    /** PvP desligado: áreas seguras do hub/minas e o mundo de plots. Mundo Livre e áreas PvP: liberado. */
    static boolean isSafe(Location l) {
        if (l.getWorld().getName().equals(Plots.WORLD)) return true;
        Area a = areaAt(l);
        return a != null ? !a.pvp : isProtected(l.getWorld());
    }

    /** Enche cada mina com os blocos sorteados pelo peso do config e joga quem estava dentro para o topo. */
    static void resetMines() {
        for (var mine : mines.entrySet()) {
            ConfigurationSection weights = Se7ePlay.plugin.getConfig().getConfigurationSection("mines.types." + mine.getKey() + ".blocks");
            if (weights == null) continue;
            List<Material> pool = new ArrayList<>();
            for (String k : weights.getKeys(false))
                for (int i = 0; i < weights.getInt(k); i++) pool.add(Material.valueOf(k));
            if (pool.isEmpty()) continue;
            Area a = mine.getValue();
            BoundingBox b = a.box;
            for (Player p : a.world.getPlayers())
                if (b.clone().expand(0, 0, 0, 0, 3, 0).contains(p.getLocation().toVector()))
                    p.teleport(p.getLocation().set(p.getX(), b.getMaxY() + 1, p.getZ()));
            for (int x = (int) b.getMinX(); x < b.getMaxX(); x++)
                for (int y = (int) b.getMinY(); y < b.getMaxY(); y++)
                    for (int z = (int) b.getMinZ(); z < b.getMaxZ(); z++)
                        a.world.getBlockAt(x, y, z).setType(pool.get(ThreadLocalRandom.current().nextInt(pool.size())), false);
            Bukkit.broadcastMessage("§a[Se7ePlay] §d" + title(mine.getKey()) + " foi resetada automaticamente!");
        }
    }

    static String title(String s) { return Se7ePlay.titleCase(s.replace('-', ' ')); }

    // ===================== andar: portais e limite do mapa =====================

    final Map<UUID, Long> warned = new HashMap<>();

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        Player p = e.getPlayer();
        if (!Se7ePlay.plugin.isLoggedIn(p)) return;
        Location to = e.getTo();
        for (Area portal : portals)
            if (portal.world.equals(to.getWorld()) && portal.box.contains(to.toVector())) {
                Se7ePlay.plugin.teleportNow(p, portal.warp);
                return;
            }
        boolean wasSafe = isSafe(e.getFrom()), safe = isSafe(to);
        if (wasSafe && !safe) p.sendMessage("§b** Passo daki PvP on");
        if (!wasSafe && safe) p.sendMessage("§b** Passo daki PvP off");
        if (areas.isEmpty() || !isProtected(to.getWorld()) || Board.isStaff(p) || areaAt(to) != null) return;
        // tentou sair do mapa: volta
        if (areaAt(e.getFrom()) != null) {
            e.setTo(e.getFrom());
            if (System.currentTimeMillis() - warned.getOrDefault(p.getUniqueId(), 0L) > 3000) {
                warned.put(p.getUniqueId(), System.currentTimeMillis());
                p.sendMessage("§cVocê não pode sair daqui!");
            }
        } else Se7ePlay.plugin.teleportNow(p, "spawn");
    }

    /** Mina do rankup: precisa do rank (ou de VIP, na Mina VIP) para entrar, minerar e vender lá. */
    static boolean canEnterMine(Player p, String mine) {
        if (Board.isStaff(p)) return true;
        var cfg = Se7ePlay.plugin.getConfig().getConfigurationSection("mines.types." + mine);
        if (cfg == null) return true;
        int vipLevel = cfg.getInt("vip-level");
        if (vipLevel > 0 && Board.vipLevel(p) < vipLevel) {
            p.sendMessage("§cSó VIP " + Board.vipName(vipLevel) + " §cou maior entra nessa mina. §7/comprarvip");
            return false;
        }
        int need = Board.rankupIndex(cfg.getString("rank", ""));
        if (Board.rankupIndex(p) < need) {
            p.sendMessage("§cVocê precisa do rank " + Board.rankupName(need) + " §cpara entrar nessa mina. §7/rankup");
            return false;
        }
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        // Mundo Livre: só Dono, Admin e Mod
        if (e.getTo().getWorld().getName().equals(FREE_WORLD) && !Board.isStaff(e.getPlayer())) {
            e.getPlayer().sendMessage("§cO Mundo Livre é só da staff.");
            e.setCancelled(true);
            return;
        }
        Area a = areaAt(e.getTo());
        if (a == null || areaAt(e.getFrom()) == a) return;
        if (a.id.startsWith("mina-") && !canEnterMine(e.getPlayer(), a.id.substring(5))) e.setCancelled(true);
        // Loja VIP: só VIP (qualquer nível) ou staff
        if (a.id.equals("loja-vip") && Board.vipLevel(e.getPlayer()) < 1 && !Board.isStaff(e.getPlayer())) {
            e.getPlayer().sendMessage("§cSó VIP entra na Loja VIP. §7/comprarvip");
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPearl(PlayerTeleportEvent e) {
        var c = e.getCause();
        if ((c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || c == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT)
                && isProtected(e.getTo().getWorld()) && !areas.isEmpty() && areaAt(e.getTo()) == null && !Board.isStaff(e.getPlayer()))
            e.setCancelled(true);
    }

    @EventHandler
    public void onNetherPortal(PlayerPortalEvent e) { if (isProtected(e.getFrom().getWorld())) e.setCancelled(true); }

    // ===================== proteção =====================

    static boolean canBuild(Player p, Block b) {
        if (Board.isStaff(p)) return true;
        World w = b.getWorld();
        if (w.getName().equals(Plots.WORLD)) return Plots.canUse(p, b.getLocation());
        if (isProtected(w)) return inMine(b.getLocation());
        return true; // Mundo Livre
    }

    /** Menus que o jogador pode abrir no hub: só mesa de encantamento e bigorna (sala de encantamentos). */
    static boolean canOpen(Player p, Block b) {
        if (Board.isStaff(p)) return true;
        World w = b.getWorld();
        if (w.getName().equals(Plots.WORLD)) return Plots.canUse(p, b.getLocation());
        if (isProtected(w)) return b.getType() == Material.ENCHANTING_TABLE || b.getType().name().endsWith("ANVIL");
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { if (!canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { if (!canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        if (e.getAction() == org.bukkit.event.block.Action.PHYSICAL) {
            if (!canBuild(e.getPlayer(), b)) e.setCancelled(true); // pisar em plantação etc.
        } else if (e.getAction().isRightClick() && !canOpen(e.getPlayer(), b)) {
            e.setUseInteractedBlock(Event.Result.DENY); // não abre baú/porta/menu, mas ainda usa o item da mão
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof Hanging || e.getRightClicked() instanceof ArmorStand)
            if (!canBuild(e.getPlayer(), e.getRightClicked().getLocation().getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (!canBuild(e.getPlayer(), e.getRightClicked().getLocation().getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        if (isProtected(e.getEntity().getWorld()) && !(e.getRemover() instanceof Player p && Board.isStaff(p))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecorDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Hanging || e.getEntity() instanceof ArmorStand)) return;
        Player p = Se7ePlay.attacker(e.getDamager());
        if (isProtected(e.getEntity().getWorld()) && !(p != null && Board.isStaff(p))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) { if (!canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) { if (!canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (isProtected(e.getBlock().getWorld()) && !(e.getPlayer() != null && Board.isStaff(e.getPlayer()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSignEdit(SignChangeEvent e) { if (!canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    // água dos portais, lava da arena, lâmpadas e folhas do hub ficam paradas
    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) { if (isProtected(e.getBlock().getWorld())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent e) {
        if (e.getBlock().getType() == Material.REDSTONE_LAMP && isProtected(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent e) { if (isProtected(e.getBlock().getWorld())) e.setCancelled(true); }

    // ===================== itens flutuando nas lajes da loja =====================

    static boolean isDisplay(Entity e) { return e.getPersistentDataContainer().has(DISPLAY, PersistentDataType.BYTE); }

    @EventHandler
    public void onMerge(ItemMergeEvent e) { if (isDisplay(e.getEntity()) || isDisplay(e.getTarget())) e.setCancelled(true); }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) { if (isDisplay(e.getItem())) e.setCancelled(true); }

    @EventHandler
    public void onHopper(InventoryPickupItemEvent e) { if (isDisplay(e.getItem())) e.setCancelled(true); }

    // ===================== /se7e =====================

    static boolean command(CommandSender s, String[] a) {
        switch (a.length > 0 ? a[0].toLowerCase() : "") {
            case "reload" -> { Se7ePlay.plugin.reloadConfig(); load(); s.sendMessage("§aConfig recarregada."); }
            case "resetmines" -> resetMines();
            case "limpar", "clear" -> clearGround();
            case "build" -> {
                s.sendMessage("§eConstruindo o mapa... (pode travar uns segundos)");
                Builder.build();
                load();
                resetMines();
                Bukkit.getOnlinePlayers().forEach(p -> { if (!Board.isStaff(p)) Se7ePlay.plugin.teleportNow(p, "spawn"); });
                s.sendMessage("§aMapa construído! Spawn, loja, portais, arena e minas prontos.");
            }
            default -> s.sendMessage("§e/se7e build §7- (re)constrói o mapa inteiro\n§e/se7e resetmines\n§e/se7e limpar §7- limpa o chão agora\n§e/se7e reload");
        }
        return true;
    }
}
