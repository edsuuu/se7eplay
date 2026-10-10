package se7e;

import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Armas especiais do Se7ePlay. Todos os números ficam no config.yml (weapons.<id>). */
public final class Weapons implements Listener {
    static final NamespacedKey KEY = new NamespacedKey("se7e", "weapon");
    final Map<UUID, Integer> burst = new HashMap<>();     // flechas já disparadas na rajada atual
    final Map<String, Long> cooldownEnd = new HashMap<>(); // "uuid:arma" -> fim da recarga (ms)

    static ConfigurationSection cfg(String id) { return Se7ePlay.plugin.getConfig().getConfigurationSection("weapons." + id); }

    static ItemStack create(String id) {
        ConfigurationSection c = cfg(id);
        if (c == null) return null;
        ItemStack it = new ItemStack(Material.valueOf(c.getString("material")));
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(Se7ePlay.color(c.getString("name")));
        m.setLore(c.getStringList("lore").stream().map(Se7ePlay::color).toList());
        ConfigurationSection enchants = c.getConfigurationSection("enchantments");
        if (enchants != null) for (String e : enchants.getKeys(false))
            m.addEnchant(Registry.ENCHANTMENT.get(NamespacedKey.minecraft(e)), enchants.getInt(e), true);
        m.setUnbreakable(c.getBoolean("unbreakable"));
        m.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, id);
        it.setItemMeta(m);
        return it;
    }

    static String id(ItemStack it) {
        return it == null || !it.hasItemMeta() ? null : it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
    }

    /** /arma <id com ou sem espaço> [nick] — ex: /arma terremoto, /arma pic diamante 7 Steve */
    static boolean command(CommandSender s, String[] a) {
        String id = String.join(" ", a).toLowerCase();
        Player target = s instanceof Player p ? p : null;
        if (create(id) == null && a.length > 1) {
            id = String.join(" ", Arrays.copyOf(a, a.length - 1)).toLowerCase();
            target = Bukkit.getPlayerExact(a[a.length - 1]);
        }
        if (a.length < 1 || create(id) == null) {
            s.sendMessage("§cUse: /arma <" + String.join("|", Se7ePlay.plugin.getConfig().getConfigurationSection("weapons").getKeys(false)) + "> [nick]");
            return true;
        }
        if (target == null) { s.sendMessage("§cJogador não encontrado."); return true; }
        target.getInventory().addItem(create(id));
        s.sendMessage("§aItem entregue para " + target.getName());
        return true;
    }

    /** true se ainda está recarregando (e avisa o jogador na action bar). */
    boolean onCooldown(Player p, String id) {
        long left = cooldownEnd.getOrDefault(p.getUniqueId() + ":" + id, 0L) - System.currentTimeMillis();
        if (left <= 0) return false;
        p.sendActionBar("§cRecarregando... §f" + (left / 1000 + 1) + "s");
        return true;
    }

    void startCooldown(Player p, String id, ItemStack it) {
        int seconds = cfg(id).getInt("cooldown-seconds");
        cooldownEnd.put(p.getUniqueId() + ":" + id, System.currentTimeMillis() + seconds * 1000L);
        p.setCooldown(it, seconds * 20); // mostra a barrinha de recarga no item
    }

    // ---------- Machado do Raio: cada hit tem uma chance de soltar raio (não pode ser sempre) ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)) return;
        ItemStack it = p.getInventory().getItemInMainHand();
        // Anti-Magia: o hit tira todos os efeitos de poção de quem apanha
        if ("antimagia".equals(id(it))) {
            target.getActivePotionEffects().forEach(effect -> target.removePotionEffect(effect.getType()));
            target.getWorld().spawnParticle(Particle.WITCH, target.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0);
            return;
        }
        if (!"raio".equals(id(it)) || isAntiMagic(target)) return;
        ConfigurationSection c = cfg("raio");
        if (ThreadLocalRandom.current().nextDouble(100) >= c.getDouble("chance-per-hit") || onCooldown(p, "raio")) return;
        target.getWorld().strikeLightningEffect(target.getLocation()); // raio só visual: não acerta o próprio dono
        e.setDamage(e.getDamage() + c.getDouble("lightning-damage"));
        target.setFireTicks(c.getInt("fire-ticks"));
        Database.log("weapon_raio", p, "alvo=" + target.getName());
        startCooldown(p, "raio", it);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player p = e.getPlayer();
        ItemStack it = e.getItem();
        String id = id(it);
        if (id == null || !Se7ePlay.plugin.isLoggedIn(p)) return;
        if (id.equals("flechas")) shootArrow(p, it);
        else if (id.equals("terremoto")) earthquake(p, it);
    }

    // Pode usar em qualquer lugar; onde não tem PvP as flechas não machucam (o dano é cancelado no onPvp)
    // e o terremoto não joga ninguém.
    // ---------- Espada de Flechas: segurando o botão direito sai uma rajada, depois recarrega ----------
    // O cliente repete o clique direito a cada 4 ticks enquanto o botão está apertado (~5 flechas/s).
    void shootArrow(Player p, ItemStack it) {
        if (onCooldown(p, "flechas")) return;
        ConfigurationSection c = cfg("flechas");
        Arrow arrow = p.launchProjectile(Arrow.class, p.getLocation().getDirection().multiply(c.getDouble("speed")));
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setDamage(c.getDouble("damage"));
        arrow.setCritical(true);
        Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, arrow::remove, 60);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1, 1.4f);
        int shot = burst.merge(p.getUniqueId(), 1, Integer::sum);
        p.sendActionBar("§eFlechas: §f" + (c.getInt("arrows-per-burst") - shot));
        if (shot >= c.getInt("arrows-per-burst")) {
            burst.remove(p.getUniqueId());
            startCooldown(p, "flechas", it);
        }
    }

    // ---------- Espada Terremoto: onda de 3x3 no chão andando 20 blocos para frente ----------
    // Quem a onda pega voa para o lado (para fora da linha da onda), longe e alto.
    void earthquake(Player p, ItemStack it) {
        if (onCooldown(p, "terremoto")) return;
        ConfigurationSection c = cfg("terremoto");
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
        dir.normalize();
        Vector side = new Vector(-dir.getZ(), 0, dir.getX());
        Location start = p.getLocation();
        World w = p.getWorld();
        int distance = c.getInt("distance-blocks"), half = c.getInt("width-blocks") / 2;
        Set<UUID> hit = new HashSet<>();
        hit.add(p.getUniqueId());
        w.playSound(start, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
        for (int step = 1; step <= distance; step++) {
            int i = step;
            Vector finalDir = dir;
            Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, () -> {
                Location center = start.clone().add(finalDir.clone().multiply(i));
                // 3x3 de partículas do bloco do chão
                for (int a = -half; a <= half; a++)
                    for (int b = -half; b <= half; b++) {
                        Location l = center.clone().add(side.clone().multiply(a)).add(finalDir.clone().multiply(b * 0.5));
                        BlockData ground = l.clone().subtract(0, 1, 0).getBlock().getBlockData();
                        if (ground.getMaterial().isAir()) ground = Material.DIRT.createBlockData();
                        w.spawnParticle(Particle.BLOCK, l, 12, 0.3, 0.1, 0.3, 0, ground);
                    }
                if (i % 4 == 0) w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 0.5f);
                for (Entity en : w.getNearbyEntities(center, half + 1, 2, half + 1)) {
                    if (!(en instanceof LivingEntity v) || !hit.add(en.getUniqueId())) continue;
                    if (v instanceof Player vp && (Se7ePlay.plugin.isSafe(vp.getLocation()) || !Se7ePlay.plugin.isLoggedIn(vp))) continue;
                    if (isAntiMagic(v)) continue;
                    // lado em que o alvo está em relação à linha da onda
                    double sign = v.getLocation().toVector().subtract(center.toVector()).dot(side) >= 0 ? 1 : -1;
                    launchSideways(v, side.clone().multiply(sign), c.getInt("boosts"));
                    if (v instanceof Player vp) vp.sendTitle("§c§lTERREMOTO!", "§7por " + p.getName(), 5, 40, 10);
                    Database.log("weapon_terremoto", p, "alvo=" + v.getName());
                }
            }, step);
        }
        p.sendActionBar("§6§lTERREMOTO!");
        startCooldown(p, "terremoto", it);
    }

    /** Quem segura a Espada Anti-Magia não é afetado por raio nem terremoto. */
    static boolean isAntiMagic(LivingEntity v) {
        return v.getEquipment() != null && "antimagia".equals(id(v.getEquipment().getItemInMainHand()));
    }

    /** Joga para o lado com força máxima (3.9/tick é o limite do pacote); cada impulso extra empurra mais longe. */
    static void launchSideways(LivingEntity v, Vector side, int boosts) {
        Vector push = side.clone().multiply(3.5).setY(1.2);
        v.setVelocity(push);
        for (int i = 1; i < boosts; i++)
            Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, () -> { if (v.isValid()) v.setVelocity(push); }, 12L * i);
    }
}
