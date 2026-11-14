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
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
        boolean inMines = p.getWorld().getName().equals(MINES_WORLD);
        if (inMines) p.setPlayerTime(18000, false);
        else p.resetPlayerTime();
        // /visao: visão noturna só dentro das minas
        if (inMines && nightVision.contains(p.getUniqueId())) p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0, false, false, true));
        else p.removePotionEffect(PotionEffectType.NIGHT_VISION);
    }

    static final Set<UUID> nightVision = new HashSet<>();

    static boolean toggleVision(Player p) {
        if (!nightVision.remove(p.getUniqueId())) nightVision.add(p.getUniqueId());
        sky(p);
        p.sendMessage(nightVision.contains(p.getUniqueId()) ? "§aVisão noturna ligada nas minas. §7/visao de novo desliga." : "§cVisão noturna desligada.");
        return true;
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
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, Hub::resetMinedMines, ticks, ticks);
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, Hub::spawnBuffs, 40, 40);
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
                boolean farmMob = e instanceof Monster && w.getName().equals(Plots.WORLD); // farm de spawner na plot
                if (drop || e instanceof AbstractArrow || e instanceof ExperienceOrb || e instanceof Monster && !farmMob) {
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

    /**
     * Beacon do spawn: quem está na praça ganha Velocidade II, Regeneração e Super Pulo (Pulo II). O beacon de verdade
     * só dá um efeito, então o plugin renova os três a cada 2 s (duram 3 s: saiu do spawn, acaba logo).
     */
    static void spawnBuffs() {
        Area a = areas.get("spawn");
        if (a != null)
            for (Player p : a.world().getPlayers())
                if (a.box().contains(p.getLocation().toVector())) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 1, true, false, true));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 0, true, false, true));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 60, 1, true, false, true));
                }
        // beacon das Minas VIP: Pressa II e Velocidade II pra quem está dentro de cada uma
        for (String id : List.of("mina-vip", "mina-vip2", "mina-vip3")) {
            Area m = areas.get(id);
            if (m == null) continue;
            for (Player p : m.world().getPlayers())
                if (m.box().contains(p.getLocation().toVector())) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, 1, true, false, true));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 1, true, false, true));
                }
        }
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
    static void resetMines() { resetMines(null); }

    /** Enche as minas (todas, ou só as da lista) e esvazia a lista. */
    static void resetMines(Set<String> only) {
        for (var mine : mines.entrySet()) {
            if (only != null && !only.contains(mine.getKey())) continue;
            ConfigurationSection weights = Se7ePlay.plugin.getConfig().getConfigurationSection("mines.types." + mine.getKey() + ".blocks");
            if (weights == null) continue;
            List<Material> pool = new ArrayList<>();
            for (String k : weights.getKeys(false))
                for (int i = 0; i < weights.getInt(k); i++) pool.add(Material.valueOf(k));
            if (pool.isEmpty()) continue;
            Area a = mine.getValue();
            BoundingBox b = a.box;
            // só quem está dentro do minério (ia ficar preso, até com só a cabeça dentro) sobe para o topo; o resto fica onde está
            for (Player p : a.world.getPlayers())
                if (b.clone().expand(0.3, 2, 0.3).contains(p.getLocation().toVector()))
                    p.teleport(p.getLocation().set(p.getX(), b.getMaxY() + 1, p.getZ()));
            for (int x = (int) b.getMinX(); x < b.getMaxX(); x++)
                for (int y = (int) b.getMinY(); y < b.getMaxY(); y++)
                    for (int z = (int) b.getMinZ(); z < b.getMaxZ(); z++)
                        a.world.getBlockAt(x, y, z).setType(pool.get(ThreadLocalRandom.current().nextInt(pool.size())), false);
            String label = Se7ePlay.plugin.getConfig().getString("mines.types." + mine.getKey() + ".name", title(mine.getKey()));
            Bukkit.broadcastMessage("§6[67Play] §d" + label + " foi resetada automaticamente!");
        }
        if (only != null) only.clear();
    }

    static String title(String s) { return Se7ePlay.titleCase(s.replace('-', ' ')); }

    // ===================== andar: portais e limite do mapa =====================

    final Map<UUID, Long> warned = new HashMap<>();
    static final Set<UUID> building = new HashSet<>(); // staff com o /construir ligado

    /** Nem a staff mexe no mapa protegido sem antes ligar o modo construção (/construir). */
    static boolean builder(Player p) { return Board.isStaff(p) && building.contains(p.getUniqueId()); }

    static boolean toggleBuild(Player p) {
        if (building.remove(p.getUniqueId())) p.sendMessage("§cModo construção desligado: o mapa está protegido de novo.");
        else {
            building.add(p.getUniqueId());
            p.sendMessage("§aModo construção ligado: você pode quebrar e colocar blocos nas áreas protegidas. §7/construir de novo desliga.");
        }
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedPosition()) return;
        Player p = e.getPlayer();
        // espectador (staff no /telar) não recebe aviso de PvP, não entra em portal nem é barrado nas minas
        if (!Se7ePlay.plugin.isLoggedIn(p) || p.getGameMode() == GameMode.SPECTATOR) return;
        Location to = e.getTo();
        // portais checam qualquer passo (o de um bloco da Mina PvP dispara só encostando, sem trocar de bloco)
        for (Area portal : portals)
            if (portal.world.equals(to.getWorld()) && portal.box.contains(to.toVector())) {
                if ("minapvptopo".equals(portal.warp)) safeLanding.put(p.getUniqueId(), System.currentTimeMillis() + 10_000);
                Se7ePlay.plugin.teleportNow(p, portal.warp);
                return;
            }
        if (!e.hasChangedBlock()) return;
        // andou pra outra mina (as VIP Tier 1, 2 e 3 são ligadas): precisa poder entrar nela
        Area aTo = areaAt(to);
        if (aTo != null && aTo.id().startsWith("mina-") && aTo != areaAt(e.getFrom()) && !canEnterMine(p, aTo.id().substring(5))) { e.setTo(e.getFrom()); return; }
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

    /** Preso dentro de bloco (a mina resetou ou o mapa foi refeito em cima): sem dano e vai pro topo da mina (ou pro alto). */
    @EventHandler(ignoreCancelled = true)
    public void onSuffocate(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.SUFFOCATION || !(e.getEntity() instanceof Player p) || !isProtected(p.getWorld())) return;
        e.setCancelled(true);
        for (Area m : mines.values())
            if (m.world.equals(p.getWorld()) && m.box.clone().expand(0.3, 2, 0.3).contains(p.getLocation().toVector())) {
                p.teleport(p.getLocation().set(p.getX(), m.box.getMaxY() + 1, p.getZ()));
                return;
            }
        Location l = p.getLocation();
        while (l.getY() < p.getWorld().getMaxHeight() - 2 && (!l.getBlock().isPassable() || !l.clone().add(0, 1, 0).getBlock().isPassable())) l.add(0, 1, 0);
        p.teleport(l);
    }

    @EventHandler
    public void onNetherPortal(PlayerPortalEvent e) { if (isProtected(e.getFrom().getWorld())) e.setCancelled(true); }

    // ===================== proteção =====================

    static boolean canBuild(Player p, Block b) {
        if (builder(p)) return true;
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
        // enderchest é o baú pessoal de cada um: membro abre no spawn e nas minas (como no vídeo de 2014)
        if (isProtected(w)) return b.getType() == Material.ENDER_CHEST || b.getType() == Material.ENCHANTING_TABLE || b.getType() == Material.CRAFTING_TABLE || b.getType().name().endsWith("ANVIL")
                || b.getType().name().endsWith("_TRAPDOOR"); // alçapão da saída da Mina PvP
        return true;
    }

    /** Nas minas, detrito ancestral e bloco de netherite quebram na hora com picareta de diamante ou netherite. */
    @EventHandler(ignoreCancelled = true)
    public void onHardBlock(BlockDamageEvent e) {
        Material m = e.getBlock().getType(), tool = e.getItemInHand().getType();
        if ((m == Material.ANCIENT_DEBRIS || m == Material.NETHERITE_BLOCK) && (tool == Material.DIAMOND_PICKAXE || tool == Material.NETHERITE_PICKAXE)
                && inMine(e.getBlock().getLocation().add(0.5, 0.5, 0.5))) e.setInstaBreak(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!canBuild(e.getPlayer(), e.getBlock())) { deny(e.getPlayer(), e); return; }
        Location l = e.getBlock().getLocation().add(0.5, 0.5, 0.5); // alguém minerou: essa mina reseta no próximo ciclo
        for (var m : mines.entrySet())
            if (m.getValue().world.equals(l.getWorld()) && m.getValue().box.contains(l.toVector())) {
                mined.add(m.getKey());
                break;
            }
    }

    /** Minas que tiveram bloco quebrado desde o último reset. */
    static final Set<String> mined = new HashSet<>();

    /** Reset automático: só as minas que alguém minerou (pra não resetar à toa). */
    static void resetMinedMines() { resetMines(mined); }

    /** Creeper da farm (ou qualquer explosão) não quebra bloco nas plots; o dano em quem está perto continua. */
    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (e.getLocation().getWorld().getName().equals(Plots.WORLD)) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { if (!canPlace(e.getPlayer(), e.getBlock())) deny(e.getPlayer(), e); }

    /** Colocar bloco: na plot, no Mundo Livre ou com /construir. Nas minas só se quebra minério, não se coloca nada. */
    static boolean canPlace(Player p, Block b) {
        if (builder(p)) return true;
        if (b.getWorld().getName().equals(Plots.WORLD)) return Plots.canUse(p, b.getLocation());
        return !isProtected(b.getWorld());
    }

    /** Cancela e avisa (no máximo a cada 2 s para não encher o chat). */
    void deny(Player p, org.bukkit.event.Cancellable e) {
        e.setCancelled(true);
        if (System.currentTimeMillis() - warned.getOrDefault(p.getUniqueId(), 0L) < 2000) return;
        warned.put(p.getUniqueId(), System.currentTimeMillis());
        p.sendMessage("§cVocê não tem permissão para mexer aqui.");
        if (Board.isStaff(p)) p.sendMessage("§7Staff: digite /construir para liberar.");
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && b.getType() == Material.CAULDRON && isProtected(b.getWorld())) {
            e.setCancelled(true); // lixeira das minas: o que colocar some quando fecha
            e.getPlayer().openInventory(Bukkit.createInventory(new Trash(), 27, "§8Lixo §7(fechou, sumiu)"));
            return;
        }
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
        if (isProtected(e.getEntity().getWorld()) && !(e.getRemover() instanceof Player p && builder(p))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecorDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Hanging || e.getEntity() instanceof ArmorStand)) return;
        Player p = Se7ePlay.attacker(e.getDamager());
        if (isProtected(e.getEntity().getWorld()) && !(p != null && builder(p))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) { if (!canPlace(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) { if (!canBuild(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (isProtected(e.getBlock().getWorld()) && !(e.getPlayer() != null && builder(e.getPlayer()))) e.setCancelled(true);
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

    /** Na plot ninguém toma dano de queda (lá o terremoto pode jogar longe). */
    @EventHandler(ignoreCancelled = true)
    public void onHitMannequin(EntityDamageEvent e) {
        if (e.getEntity() instanceof Mannequin) e.setCancelled(true); // os bonecos do mural da staff não apanham
    }

    @EventHandler
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
        if (Weapons.inPlots(p) || safeLanding.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis()) e.setCancelled(true);
    }

    /** Quem sai pelo alçapão da Mina PvP aparece lá no alto (no "7" do letreiro) e cai sem dano. */
    static final Map<UUID, Long> safeLanding = new HashMap<>();

    /** Inventário da lixeira (o dono dele é só uma marca). */
    static final class Trash implements org.bukkit.inventory.InventoryHolder {
        public org.bukkit.inventory.Inventory getInventory() { return null; }
    }

    @EventHandler
    public void onTrashClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Trash) e.getInventory().clear();
    }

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
            case "delay" -> {
                // /se7e delay <arma> <segundos>: muda a recarga na hora e salva no config.yml
                ConfigurationSection weapons = Se7ePlay.plugin.getConfig().getConfigurationSection("weapons");
                String id = a.length > 1 ? a[1].toLowerCase() : "";
                double sec = -1;
                try { if (a.length > 2) sec = Double.parseDouble(a[2].replace(',', '.')); } catch (NumberFormatException ignored) { }
                if (!weapons.contains(id + ".cooldown-seconds") || sec < 0) {
                    for (String k : weapons.getKeys(false))
                        if (weapons.contains(k + ".cooldown-seconds")) s.sendMessage("§e" + k + "§7: " + weapons.getDouble(k + ".cooldown-seconds") + "s");
                    s.sendMessage("§eUse: /se7e delay <arma> <segundos>");
                    return true;
                }
                weapons.set(id + ".cooldown-seconds", sec);
                Se7ePlay.plugin.saveConfig();
                s.sendMessage("§aRecarga da " + id + " agora é " + sec + "s.");
            }
            default -> s.sendMessage("§e/se7e build §7- (re)constrói o mapa inteiro\n§e/se7e resetmines\n§e/se7e limpar §7- limpa o chão agora\n§e/se7e reload"
                    + "\n§e/se7e delay <arma> <segundos> §7- recarga das armas (flechas, terremoto, raio)");
        }
        return true;
    }
}
