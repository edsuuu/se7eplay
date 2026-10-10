package se7e;

import org.bukkit.*;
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

    static boolean command(CommandSender s, String[] a) {
        if (a.length < 1 || create(a[0].toLowerCase()) == null) {
            s.sendMessage("§cUse: /arma <" + String.join("|", Se7ePlay.plugin.getConfig().getConfigurationSection("weapons").getKeys(false)) + "> [nick]");
            return true;
        }
        Player target = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : s instanceof Player p ? p : null;
        if (target == null) { s.sendMessage("§cJogador não encontrado."); return true; }
        target.getInventory().addItem(create(a[0].toLowerCase()));
        s.sendMessage("§aArma entregue para " + target.getName());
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
        if (!"raio".equals(id(it))) return;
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

    // ---------- Espada de Flechas: segurando o botão direito sai uma rajada, depois recarrega ----------
    // O cliente repete o clique direito a cada 4 ticks enquanto o botão está apertado (~5 flechas/s).
    void shootArrow(Player p, ItemStack it) {
        if (onCooldown(p, "flechas")) return;
        ConfigurationSection c = cfg("flechas");
        if (Se7ePlay.plugin.isSafe(p.getLocation())) { p.sendActionBar("§cNão pode usar no spawn."); return; }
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

    // ---------- Espada Terremoto: quem estiver no raio voa +100 blocos ----------
    void earthquake(Player p, ItemStack it) {
        if (onCooldown(p, "terremoto")) return;
        ConfigurationSection c = cfg("terremoto");
        if (Se7ePlay.plugin.isSafe(p.getLocation())) { p.sendActionBar("§cNão pode usar no spawn."); return; }
        double r = c.getDouble("range-blocks");
        Location center = p.getLocation();
        World w = p.getWorld();
        w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
        w.spawnParticle(Particle.BLOCK, center, 200, r, 0.2, r, 0, center.clone().subtract(0, 1, 0).getBlock().getBlockData());
        int launched = 0;
        for (Entity en : p.getNearbyEntities(r, r, r)) {
            if (!(en instanceof LivingEntity v) || en.getLocation().distance(center) > r) continue;
            if (v instanceof Player vp && (Se7ePlay.plugin.isSafe(vp.getLocation()) || !Se7ePlay.plugin.isLoggedIn(vp))) continue;
            launch(v, c.getInt("boosts"));
            if (v instanceof Player vp) vp.sendTitle("§c§lTERREMOTO!", "§7por " + p.getName(), 5, 40, 10);
            launched++;
        }
        p.sendActionBar("§6Terremoto! §f" + launched + " §6alvo(s) lançado(s)");
        Database.log("weapon_terremoto", p, launched + " alvos");
        startCooldown(p, "terremoto", it);
    }

    /** 3.9 é o máximo que o pacote de velocidade aceita (~60 blocos); cada impulso extra soma ~60. */
    static void launch(LivingEntity v, int boosts) {
        v.setVelocity(new Vector(0, 3.9, 0));
        for (int i = 1; i < boosts; i++)
            Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, () -> { if (v.isValid()) v.setVelocity(new Vector(0, 3.9, 0)); }, 28L * i);
    }
}
