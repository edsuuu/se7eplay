package se7e;

import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Armas especiais do 67Play. Todos os números ficam no config.yml (weapons.<id>). */
public final class Weapons implements Listener {
    static final NamespacedKey KEY = new NamespacedKey("se7e", "weapon"), UID = new NamespacedKey("se7e", "uid");
    /** X: item nível 10 (o do dono), aura vermelha. AURA_V: versão do que o cooldownGroup põe no item. */
    static final NamespacedKey X = new NamespacedKey("se7e", "x"), AURA_V = new NamespacedKey("se7e", "aurav");
    static final int AURA_VERSION = 3; // subir quando mudar o cooldownGroup: os itens antigos se atualizam sozinhos (upgrade)
    /** Aura RGB dos itens do dono (X): amarelo, vermelho, roxo e azul girando. */
    static final Color[] RGB = {Color.fromRGB(255, 220, 0), Color.fromRGB(255, 30, 30), Color.fromRGB(170, 40, 255), Color.fromRGB(40, 90, 255)};
    final Map<String, Integer> burst = new HashMap<>();    // id da espada -> flechas já disparadas na rajada atual
    final Map<String, Long> cooldownEnd = new HashMap<>(); // id da arma -> fim da recarga (ms)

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
        m.setEnchantmentGlintOverride(false); // sem o brilho roxo de encantado: a arma VIP tem a aura própria (aura())
        String u = UUID.randomUUID().toString().replace("-", "");
        m.getPersistentDataContainer().set(UID, PersistentDataType.STRING, u);
        it.setItemMeta(m);
        if (isX(it)) { // Picareta X e Espada da Aura: "Item do Dono"
            ItemMeta xm = it.getItemMeta();
            xm.setLore(xm.getLore().stream().map(Weapons::ownerLore).toList());
            it.setItemMeta(xm);
        }
        cooldownGroup(it, u);
        return it;
    }

    /**
     * Espada/machado VIP: recarga só desta arma (cada uma tem o seu grupo; sem isso a barrinha aparecia em todo item do
     * mesmo material) e a marca "se7e_<id>" que o pacote de texturas usa pro contorno da aura (tools/build_resourcepack.py).
     */
    static void cooldownGroup(ItemStack it, String uid) {
        ItemMeta m = it.getItemMeta(); // antes dos setData: o setItemMeta por cima desfaria eles
        m.getPersistentDataContainer().set(AURA_V, PersistentDataType.INTEGER, AURA_VERSION);
        it.setItemMeta(m);
        if (weapon(it.getType()))
            it.setData(io.papermc.paper.datacomponent.DataComponentTypes.USE_COOLDOWN, io.papermc.paper.datacomponent.item.UseCooldown.useCooldown(0.05f)
                    .cooldownGroup(net.kyori.adventure.key.Key.key("se7e", "w" + uid)).build());
        if (auraItem(it.getType()))
            it.setData(io.papermc.paper.datacomponent.DataComponentTypes.CUSTOM_MODEL_DATA, io.papermc.paper.datacomponent.item.CustomModelData.customModelData()
                    .addString(isX(it) ? "se7e_x" : "se7e_" + id(it).replace(' ', '_')).build());
        // armadura VIP vestida: a textura com o contorno na cor da aura (pacote: se7e:<material>_7 amarela, _x vermelha)
        String n = it.getType().name();
        var e = it.getData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE);
        if (e != null && (n.startsWith("DIAMOND_") || n.startsWith("NETHERITE_")))
            it.setData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE, io.papermc.paper.datacomponent.item.Equippable.equippable(e.slot()).equipSound(e.equipSound())
                    .assetId(net.kyori.adventure.key.Key.key("se7e", n.substring(0, n.indexOf('_')).toLowerCase() + (isX(it) ? "_x" : "_7")))
                    .dispensable(e.dispensable()).swappable(e.swappable()).damageOnHurt(e.damageOnHurt()).equipOnInteract(e.equipOnInteract()).build());
    }

    /** Item X (nível 10, o do dono): aura RGB. A Picareta X e a Espada da Aura já nascem assim. */
    static boolean isX(ItemStack it) {
        String id = id(it);
        return "pic netherite x".equals(id) || "espada dono".equals(id) || it.getItemMeta().getPersistentDataContainer().has(X);
    }

    /** Vira X: encantamento de nível 3 pra cima vai pra 10, o nome ganha o X vermelho e a aura fica RGB. */
    static void toX(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(X, PersistentDataType.BYTE, (byte) 1);
        for (var e : new HashMap<>(m.getEnchants()).entrySet()) if (e.getValue() >= 3) m.addEnchant(e.getKey(), 10, true);
        String name = m.getDisplayName().replace(" VII", "");
        if (!name.endsWith("X")) m.setDisplayName(name + " §4§lX");
        if (m.hasLore()) m.setLore(m.getLore().stream().map(Weapons::ownerLore).toList());
        String u = m.getPersistentDataContainer().get(UID, PersistentDataType.STRING);
        if (u == null) { u = UUID.randomUUID().toString().replace("-", ""); m.getPersistentDataContainer().set(UID, PersistentDataType.STRING, u); }
        it.setItemMeta(m);
        cooldownGroup(it, u);
    }

    /** Item X não é VIP, é do dono: troca a linha "Item VIP" da descrição. */
    static String ownerLore(String l) { return l.contains("Item VIP") ? "§c§lItem do Dono" : l.replace("Se7ePlay", "67Play"); }

    static boolean weapon(Material m) { String n = m.name(); return n.endsWith("_SWORD") || n.endsWith("_AXE"); }

    /** Itens VIP com contorno no pacote de texturas: armas, picaretas e armadura. */
    static boolean auraItem(Material m) {
        String n = m.name();
        return weapon(m) || m == Material.BOW || n.endsWith("_PICKAXE") || n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS");
    }

    /** Arma VIP antiga (de antes disto): tira o brilho e dá o grupo de recarga e a marca da aura. Devolve true se mudou o item. */
    static boolean upgrade(Player p, ItemStack it) {
        if (id(it) == null) return false;
        boolean changed = false;
        ItemMeta m = it.getItemMeta();
        if (!m.hasEnchantmentGlintOverride()) { m.setEnchantmentGlintOverride(false); it.setItemMeta(m); changed = true; }
        if (it.getItemMeta().getPersistentDataContainer().getOrDefault(AURA_V, PersistentDataType.INTEGER, 0) != AURA_VERSION) {
            String u = it.getItemMeta().getPersistentDataContainer().get(UID, PersistentDataType.STRING);
            if (u == null) { u = UUID.randomUUID().toString().replace("-", ""); ItemMeta mm = it.getItemMeta(); mm.getPersistentDataContainer().set(UID, PersistentDataType.STRING, u); it.setItemMeta(mm); }
            ItemMeta lm = it.getItemMeta(); // nome novo do servidor na descrição; item X é "Item do Dono"
            boolean x = isX(it);
            if (lm.hasLore()) lm.setLore(lm.getLore().stream().map(l -> x ? ownerLore(l) : l.replace("Se7ePlay", "67Play")).toList());
            if ("espada dono".equals(id(it))) lm.setDisplayName(Se7ePlay.color(cfg("espada dono").getString("name"))); // nome que está no config
            it.setItemMeta(lm);
            cooldownGroup(it, u);
            changed = true;
        }
        return changed;
    }

    /**
     * Aura dos itens VIP (as partículas; o contorno no item é do pacote de texturas): na mão, girando em volta da mão,
     * de um tipo pra cada arma; armadura VIP vestida, o escudo (shield). Quem usa não vê as da mão
     * (perto da câmera elas ficam enormes e tampam a tela), só os outros.
     */
    static void aura() {
        // item VIP comprado/ganho antes da aura: a cada 2 s o inventário inteiro ganha a marca (contorno na barra e no inventário)
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                ItemStack[] inv = p.getInventory().getStorageContents();
                boolean fixed = false;
                for (ItemStack it : inv) if (it != null && id(it) != null) fixed |= upgrade(p, it);
                if (fixed) p.getInventory().setStorageContents(inv);
            }
        }, 40, 40);
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            double t = System.currentTimeMillis() / 300.0;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getGameMode() == GameMode.SPECTATOR) continue;
                ItemStack[] armor = p.getInventory().getArmorContents();
                boolean fixed = false, vipArmor = false;
                for (ItemStack a : armor) {
                    if (a == null) continue;
                    if (id(a) != null) { vipArmor = true; fixed |= upgrade(p, a); }
                    else if (a.getEnchantmentLevel(Enchantment.PROTECTION) >= 7) vipArmor = true; // qualquer P7 também tem o escudo
                }
                if (fixed) p.getInventory().setArmorContents(armor); // armadura VIP antiga: ganha a marca da aura
                if (vipArmor) shield(p, armor, t);
                String id = id(p.getInventory().getItemInMainHand());
                if (id == null || !auraItem(p.getInventory().getItemInMainHand().getType())) continue;
                if (isX(p.getInventory().getItemInMainHand())) id = "x";
                Location eye = p.getEyeLocation();
                Vector fwd = eye.getDirection().setY(0).normalize(), right = new Vector(-fwd.getZ(), 0, fwd.getX());
                Location hand = eye.clone().add(right.multiply(0.4)).add(fwd.multiply(0.3)).add(0, -0.55, 0);
                for (int k = 0; k < 2; k++) {
                    double a = t + k * Math.PI;
                    Location l = hand.clone().add(Math.cos(a) * 0.3, Math.sin(a * 0.7) * 0.25 + 0.15, Math.sin(a) * 0.3);
                    switch (id) {
                        case "raio" -> show(p, Particle.ELECTRIC_SPARK, l, null);
                        case "flechas" -> show(p, Particle.DUST, l, new Particle.DustOptions(Color.AQUA, 0.8f));
                        case "terremoto" -> show(p, Particle.DUST, l, new Particle.DustOptions(Color.fromRGB(150, 90, 30), 0.9f));
                        case "platina" -> show(p, Particle.SNOWFLAKE, l, null);
                        case "antimagia" -> show(p, Particle.WITCH, l, null);
                        case "x" -> show(p, Particle.DUST, l, new Particle.DustOptions(RGB[(int) ((k + (long) (t * 2)) % 4)], 0.8f)); // itens X (do dono)
                        default -> show(p, Particle.DUST, l, new Particle.DustOptions(Color.fromRGB(255, 200, 40), 0.7f)); // itens VII
                    }
                }
            }
        }, 3, 3);
    }

    /**
     * Escudo da armadura VIP vestida: bolha de partículas em volta do corpo todo (3 anéis em pé girando e um deitado
     * subindo e descendo), amarela (VII) ou RGB (X, a do dono). Todo mundo perto vê; quem usa vê tudo (no F5 a bolha
     * inteira) menos as que passam bem na frente do rosto, que em primeira pessoa tampariam a tela.
     */
    static void shield(Player p, ItemStack[] armor, double t) {
        boolean x = Arrays.stream(armor).anyMatch(a -> a != null && id(a) != null && isX(a));
        Location c = p.getLocation().add(0, 1.0, 0);
        double rx = 0.85, ry = 1.25;
        List<Vector> pts = new ArrayList<>();
        for (int m = 0; m < 3; m++) { // anéis em pé
            double phi = t * 0.5 + m * Math.PI / 3;
            for (int i = 0; i < 16; i++) {
                double th = i * Math.PI / 8;
                pts.add(new Vector(rx * Math.sin(th) * Math.cos(phi), ry * Math.cos(th), rx * Math.sin(th) * Math.sin(phi)));
            }
        }
        double y = ry * Math.sin(t * 0.8), r = rx * Math.sqrt(1 - (y / ry) * (y / ry)); // anel deitado
        for (int i = 0; i < 16; i++) pts.add(new Vector(r * Math.cos(i * Math.PI / 8), y, r * Math.sin(i * Math.PI / 8)));
        List<Player> viewers = p.getWorld().getPlayers().stream().filter(o -> o.getLocation().distanceSquared(c) < 32 * 32).toList();
        long step = (long) t;
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection();
        for (int i = 0; i < pts.size(); i++) {
            Vector v = pts.get(i);
            Particle.DustOptions dust = new Particle.DustOptions(x ? RGB[(int) ((i / 4 + step) % 4)] : Color.fromRGB(255, 215, 40), 0.9f);
            Location l = c.clone().add(v);
            Vector d = l.toVector().subtract(eye.toVector());
            boolean onFace = d.lengthSquared() < 1.0 && d.normalize().dot(look) > 0.5; // bem na frente do olho de quem usa
            for (Player o : viewers) if (o != p || !onFace) o.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, dust);
        }
    }

    /** Vitrines das lojas com item VIP (o item flutuando): a mesma aura girando em volta dele, a cada meio segundo. */
    static void shopAura() {
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            double t = System.currentTimeMillis() / 300.0;
            for (World w : Bukkit.getWorlds())
                for (Item it : w.getEntitiesByClass(Item.class)) {
                    String id = id(it.getItemStack());
                    if (id == null || !Hub.isDisplay(it) || w.getPlayers().stream().noneMatch(p -> p.getLocation().distanceSquared(it.getLocation()) < 24 * 24)) continue;
                    for (int k = 0; k < 3; k++) {
                        double a = t + k * 2 * Math.PI / 3;
                        Location l = it.getLocation().add(Math.cos(a) * 0.35, 0.3 + Math.sin(a * 0.7) * 0.15, Math.sin(a) * 0.35);
                        switch (id) {
                            case "raio" -> w.spawnParticle(Particle.ELECTRIC_SPARK, l, 1, 0, 0, 0, 0);
                            case "flechas" -> w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.AQUA, 0.8f));
                            case "terremoto" -> w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(255, 120, 20), 0.8f));
                            case "platina" -> w.spawnParticle(Particle.SNOWFLAKE, l, 1, 0, 0, 0, 0);
                            case "antimagia" -> w.spawnParticle(Particle.WITCH, l, 1, 0, 0, 0, 0);
                            default -> w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(255, 200, 40), 0.7f));
                        }
                    }
                }
        }, 10, 10);
    }

    /** Partícula pra todo mundo perto, menos pro próprio dono do item. */
    static <T> void show(Player owner, Particle type, Location l, T data) {
        for (Player o : owner.getWorld().getPlayers())
            if (o != owner && o.getLocation().distanceSquared(l) < 48 * 48) o.spawnParticle(type, l, 1, 0, 0, 0, 0, data);
    }

    static final NamespacedKey DMG = new NamespacedKey("se7e", "dano");

    /**
     * Espada/machado na mão: o "Dano de Ataque" do jogo não soma a afiação (e a velocidade aparece 1021,6 por causa do PvP
     * antigo). Esconde as linhas de atributo e põe na descrição o dano de verdade (o do item mais a afiação).
     * Devolve true se mudou o item.
     */
    static boolean damageTooltip(ItemStack it) {
        if (!weapon(it.getType())) return false;
        double dmg = BASE_DAMAGE.getOrDefault(it.getType(), 1.0);
        int sharp = it.getEnchantmentLevel(Enchantment.SHARPNESS);
        if (sharp > 0) dmg += 0.5 * sharp + 0.5;
        String line = "§2⚔ Dano de Ataque: " + (dmg == Math.floor(dmg) ? String.valueOf((int) dmg) : String.valueOf(dmg));
        ItemMeta m = it.getItemMeta();
        String old = m.getPersistentDataContainer().get(DMG, PersistentDataType.STRING);
        if (line.equals(old) && it.hasData(io.papermc.paper.datacomponent.DataComponentTypes.TOOLTIP_DISPLAY)) return false;
        List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
        if (old != null) lore.remove(old);
        lore.add(line);
        m.setLore(lore);
        m.getPersistentDataContainer().set(DMG, PersistentDataType.STRING, line);
        it.setItemMeta(m);
        it.setData(io.papermc.paper.datacomponent.DataComponentTypes.TOOLTIP_DISPLAY, io.papermc.paper.datacomponent.item.TooltipDisplay.tooltipDisplay().addHiddenComponents(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        return true;
    }

    /** Dano do item no PvP de hoje (já com o 1 da mão), igual ao que o jogo mostra sem encantamento. */
    static final Map<Material, Double> BASE_DAMAGE = Map.ofEntries(
            Map.entry(Material.WOODEN_SWORD, 4.0), Map.entry(Material.STONE_SWORD, 5.0), Map.entry(Material.IRON_SWORD, 6.0),
            Map.entry(Material.GOLDEN_SWORD, 4.0), Map.entry(Material.DIAMOND_SWORD, 7.0), Map.entry(Material.NETHERITE_SWORD, 8.0),
            Map.entry(Material.WOODEN_AXE, 7.0), Map.entry(Material.STONE_AXE, 9.0), Map.entry(Material.IRON_AXE, 9.0),
            Map.entry(Material.GOLDEN_AXE, 7.0), Map.entry(Material.DIAMOND_AXE, 9.0), Map.entry(Material.NETHERITE_AXE, 10.0));

    static String id(ItemStack it) {
        return it == null || !it.hasItemMeta() ? null : it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
    }

    /** Kit do dono (/kitdono e /arma dono): tira os outros itens VIP e dá a Espada da Aura, a Picareta X, a armadura X (P10) e 64 maçãs encantadas. */
    static void ownerKit(Player t) {
        var inv = t.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (id(inv.getItem(i)) != null) inv.setItem(i, null); // só a espada e a picareta do kit
        ItemStack[] set = new ItemStack[4];
        String[] armor = {"bota nether 7", "calca nether 7", "peito nether 7", "elmo nether 7"}; // ordem do getArmorContents
        for (int k = 0; k < 4; k++) { set[k] = create(armor[k]); toX(set[k]); } // proteção 10
        for (ItemStack old : inv.getArmorContents())
            if (old != null && !old.isEmpty()) inv.addItem(old).values().forEach(o -> t.getWorld().dropItem(t.getLocation(), o));
        inv.setArmorContents(set);
        inv.addItem(create("espada dono"), create("pic netherite x"), new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 64))
                .values().forEach(o -> t.getWorld().dropItem(t.getLocation(), o));
        Database.log("arma_dono", t, "kit");
    }

    /** /arma <id com ou sem espaço> [nick] — ex: /arma terremoto, /arma pic diamante 7 Steve */
    static boolean command(CommandSender s, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("dono")) { // /arma dono [nick]: kit do dono, tudo X com a aura RGB
            Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : s instanceof Player p ? p : null;
            if (t == null) { s.sendMessage("§cJogador não encontrado."); return true; }
            ownerKit(t);
            s.sendMessage("§aKit do dono entregue para " + t.getName() + ": Espada da Aura, Picareta X e armadura X (P10).");
            return true;
        }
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

    /**
     * Id próprio de cada arma: a rajada e a recarga são dessa espada, não de todas iguais do inventário.
     */
    static String uid(Player p, ItemStack it) {
        ItemMeta m = it.getItemMeta();
        String u = m.getPersistentDataContainer().get(UID, PersistentDataType.STRING);
        if (u != null) return u;
        u = UUID.randomUUID().toString().replace("-", "");
        m.getPersistentDataContainer().set(UID, PersistentDataType.STRING, u);
        it.setItemMeta(m);
        p.getInventory().setItemInMainHand(it);
        return u;
    }

    /** true se essa arma ainda está recarregando (e avisa o jogador na action bar). */
    boolean onCooldown(Player p, ItemStack it) {
        String u = it.getItemMeta().getPersistentDataContainer().get(UID, PersistentDataType.STRING);
        long left = u == null ? 0 : cooldownEnd.getOrDefault(u, 0L) - System.currentTimeMillis();
        if (left <= 0) return false;
        p.sendActionBar("§cRecarregando... §f" + (left / 1000 + 1) + "s");
        return true;
    }

    void startCooldown(Player p, String id, ItemStack it) {
        double seconds = cfg(id).getDouble("cooldown-seconds"); // aceita meio segundo (0.5)
        if (seconds <= 0) return;
        cooldownEnd.put(uid(p, it), System.currentTimeMillis() + Math.round(seconds * 1000));
        // a barrinha de recarga no slot vem 1 tick depois: posta no meio do clique, o jogo recusava começar a defesa
        // (o item já estava recarregando); depois que a defesa começou, ela não corta
        net.kyori.adventure.key.Key group = net.kyori.adventure.key.Key.key("se7e", "w" + uid(p, it)); // só esta arma (cooldownGroup)
        Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> p.setCooldown(group, (int) Math.round(seconds * 20)));
    }

    // ---------- Machado do Raio: cada hit tem uma chance de soltar raio (não pode ser sempre) ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)) return;
        ItemStack it = p.getInventory().getItemInMainHand();
        // Espada da Aura (a do dono): Anti-Magia e mais a chance de raio do Machado do Thor (sem recarga: a recarga é do terremoto)
        if ("espada dono".equals(id(it)) && !isAntiMagic(target) && ThreadLocalRandom.current().nextDouble(100) < cfg("espada dono").getDouble("chance-per-hit", 30)) {
            ConfigurationSection c = cfg("raio");
            target.getWorld().strikeLightningEffect(target.getLocation());
            e.setDamage(e.getDamage() + c.getDouble("lightning-damage"));
            target.setFireTicks(c.getInt("fire-ticks"));
        }
        // Anti-Magia: o hit tira todos os efeitos de poção de quem apanha
        if ("antimagia".equals(id(it)) || "espada dono".equals(id(it))) {
            target.getActivePotionEffects().forEach(effect -> target.removePotionEffect(effect.getType()));
            target.getWorld().spawnParticle(Particle.WITCH, target.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0);
            // e a VIP7 de quem apanhou fica lenta por um tempo (mais demora entre cada flecha)
            if (target instanceof Player tp) {
                ConfigurationSection am = cfg("antimagia");
                slowArrows.put(tp.getUniqueId(), System.currentTimeMillis() + am.getInt("slow-arrows-seconds", 10) * 1000L);
            }
            return;
        }
        if ("platina".equals(id(it))) { platina(p, target); return; }
        if (!"raio".equals(id(it)) || isAntiMagic(target)) return;
        ConfigurationSection c = cfg("raio");
        if (ThreadLocalRandom.current().nextDouble(100) >= c.getDouble("chance-per-hit") || onCooldown(p, it)) return;
        target.getWorld().strikeLightningEffect(target.getLocation()); // raio só visual: não acerta o próprio dono
        e.setDamage(e.getDamage() + c.getDouble("lightning-damage"));
        target.setFireTicks(c.getInt("fire-ticks"));
        Database.log("weapon_raio", p, "alvo=" + target.getName());
        startCooldown(p, "raio", it);
    }

    /** Espada Platina: cada hit tem chance de "congelar" o inimigo (Lentidão II e Fraqueza por uns segundos). */
    void platina(Player p, LivingEntity target) {
        ConfigurationSection c = cfg("platina");
        if (isAntiMagic(target) || ThreadLocalRandom.current().nextDouble(100) >= c.getDouble("chance-per-hit", 30)) return;
        int ticks = c.getInt("effect-seconds", 3) * 20;
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 1));
        target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, ticks, 0));
        target.getWorld().spawnParticle(Particle.SNOWFLAKE, target.getLocation().add(0, 1, 0), 40, 0.4, 0.7, 0.4, 0.02);
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_GLASS_BREAK, 1, 1.6f);
        if (target instanceof Player tp) tp.sendActionBar("§f§lPlatina! §7você ficou lento e fraco");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player p = e.getPlayer();
        ItemStack it = e.getItem();
        String id = id(it);
        if (id == null || !Se7ePlay.plugin.isLoggedIn(p) || !(id.equals("flechas") || id.equals("terremoto") || id.equals("raio") || id.equals("espada dono"))) return;
        if (!canUseSpecial(p)) { p.sendActionBar("§cAqui não tem PvP"); return; }
        if (id.equals("espada dono")) { if (p.isSneaking()) bolt(p, it); else earthquake(p, it); } // agachado: raio; em pé: terremoto
        else if (id.equals("flechas")) shootArrow(p, it);
        else if (id.equals("raio")) bolt(p, it);
        else earthquake(p, it);
    }

    /**
     * Machado do Thor, botão direito: raio onde a mira estiver (até bolt-range blocos, no primeiro bloco ou pessoa no
     * caminho), com recarga própria (bolt-cooldown-seconds, a barrinha aparece no machado). Quem estiver perto do raio
     * leva o dano e pega fogo; Anti-Magia na mão protege e onde não tem PvP ninguém leva.
     */
    final Map<String, Long> boltEnd = new HashMap<>();

    void bolt(Player p, ItemStack it) {
        ConfigurationSection c = cfg("raio");
        String u = uid(p, it);
        long left = boltEnd.getOrDefault(u, 0L) - System.currentTimeMillis();
        if (left > 0) { p.sendActionBar("§cRaio recarregando... §f" + (left / 1000 + 1) + "s"); return; }
        double cd = c.getDouble("bolt-cooldown-seconds", 3), range = c.getDouble("bolt-range", 40), radius = c.getDouble("bolt-radius", 2.5);
        boltEnd.put(u, System.currentTimeMillis() + Math.round(cd * 1000));
        net.kyori.adventure.key.Key group = net.kyori.adventure.key.Key.key("se7e", "w" + u);
        Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> p.setCooldown(group, (int) Math.round(cd * 20)));
        Location eye = p.getEyeLocation();
        var hit = p.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true, 0.4, e -> e != p && e instanceof LivingEntity);
        Location at = hit != null ? hit.getHitPosition().toLocation(p.getWorld()) : eye.clone().add(eye.getDirection().multiply(range));
        p.getWorld().strikeLightningEffect(at); // só o visual: o dano é o daqui
        for (Entity en : p.getWorld().getNearbyEntities(at, radius, radius, radius)) {
            if (!(en instanceof LivingEntity v) || v == p || isAntiMagic(v)) continue;
            if (v instanceof Player vp && ((Se7ePlay.plugin.isSafe(vp.getLocation()) && !inPlots(vp)) || !Se7ePlay.plugin.isLoggedIn(vp))) continue;
            v.damage(c.getDouble("lightning-damage"), p);
            v.setFireTicks(c.getInt("fire-ticks"));
            Database.log("weapon_raio_mira", p, "alvo=" + v.getName());
        }
    }

    /** Flechas e Terremoto: só onde tem PvP ou no mundo das plots (lá ninguém toma dano de queda). */
    static boolean canUseSpecial(Player p) { return inPlots(p) || !Se7ePlay.plugin.isSafe(p.getLocation()); }

    static boolean inPlots(Entity e) { return e.getWorld().getName().equals(Plots.WORLD); }

    // ---------- Espada de Flechas (VIP7): segurando o botão direito sai uma rajada, depois recarrega ----------
    /** Quem levou hit da Anti-Magia: até quando a VIP7 dele fica lenta. */
    final Map<UUID, Long> slowArrows = new HashMap<>();
    final Map<UUID, Long> lastArrow = new HashMap<>();

    /** Quem está atirando agora (segurando o botão direito, que também é a defesa da espada). */
    final Set<UUID> firing = new HashSet<>();

    /**
     * VIP7: o clique começa a defesa da espada e, enquanto o botão está apertado, sai uma flecha a cada poucos ticks
     * até acabar a rajada. Soltou o botão ou trocou de item, para.
     */
    void shootArrow(Player p, ItemStack it) {
        if (onCooldown(p, it) || !firing.add(p.getUniqueId())) return;
        ConfigurationSection c = cfg("flechas");
        String sword = uid(p, it);
        long period = Math.max(1, 4 / Math.max(1, c.getInt("arrows-per-click", 1)));
        fire(p, p.getInventory().getItemInMainHand(), sword, c);
        new org.bukkit.scheduler.BukkitRunnable() {
            public void run() {
                ItemStack held = p.getInventory().getItemInMainHand();
                String u = held.hasItemMeta() ? held.getItemMeta().getPersistentDataContainer().get(UID, PersistentDataType.STRING) : null;
                if (!p.isOnline() || !p.isHandRaised() || !sword.equals(u) || cooldownEnd.getOrDefault(sword, 0L) > System.currentTimeMillis()) {
                    firing.remove(p.getUniqueId());
                    cancel();
                    return;
                }
                if (slowArrows.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis()) { // apanhou da Anti-Magia: com demora
                    long now = System.currentTimeMillis();
                    if (now - lastArrow.getOrDefault(p.getUniqueId(), 0L) < cfg("antimagia").getInt("slow-arrow-delay-ms", 600)) return;
                    lastArrow.put(p.getUniqueId(), now);
                    p.sendActionBar("§5Anti-Magia: §dsua VIP7 está lenta");
                }
                fire(p, held, sword, c);
            }
        }.runTaskTimer(Se7ePlay.plugin, period, period);
    }

    void fire(Player p, ItemStack it, String sword, ConfigurationSection c) {
        if (!p.isOnline() || cooldownEnd.getOrDefault(sword, 0L) > System.currentTimeMillis()) return; // acabou no meio do clique
        Arrow arrow = p.launchProjectile(Arrow.class, p.getLocation().getDirection().multiply(c.getDouble("speed")));
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setDamage(c.getDouble("damage"));
        arrow.setCritical(true);
        arrow.setGravity(false); // vai reta, sem cair
        Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, arrow::remove, 60);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1, 1.4f);
        int shot = burst.merge(sword, 1, Integer::sum);
        p.sendActionBar("§eFlechas: §f" + (c.getInt("arrows-per-burst") - shot));
        if (shot >= c.getInt("arrows-per-burst")) {
            burst.remove(sword);
            startCooldown(p, "flechas", it);
        }
    }

    // ---------- Espada Terremoto: onda de 5 de largura (mira ±2) andando até 100 blocos para frente ----------
    // Para antes se bater numa parede. Quem a onda pega voa reto pra cima, no bloco onde estava.
    void earthquake(Player p, ItemStack it) {
        if (!((org.bukkit.entity.Entity) p).isOnGround() || onCooldown(p, it)) return; // só sai com o jogador no chão (pulando ou no alto, não)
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
        boolean[] stopped = {false};
        // a onda anda na altura do jogador: sobe ou desce no máximo 1 bloco; se o chão some (buraco, beira), ela para
        double[] level = {Math.floor(start.getY())};
        for (int step = 1; step <= distance; step++) {
            int i = step;
            Vector finalDir = dir;
            Bukkit.getScheduler().runTaskLater(Se7ePlay.plugin, () -> {
                if (stopped[0]) return;
                Location center = start.clone().add(finalDir.clone().multiply(i));
                center.setY(level[0]);
                if (!center.getBlock().isPassable()) {
                    if (!center.clone().add(0, 1, 0).getBlock().isPassable()) { stopped[0] = true; return; } // bateu na parede: a onda para
                    center.add(0, 1, 0); // degrau de 1 bloco: sobe
                }
                if (center.clone().subtract(0, 1, 0).getBlock().isPassable()) center.subtract(0, 1, 0); // desce 1
                if (center.clone().subtract(0, 1, 0).getBlock().isPassable()) { stopped[0] = true; return; } // mais que 1: acabou o chão
                level[0] = center.getY();
                // som do chão quebrando andando junto com a onda (sem explosão de TNT)
                BlockData under = center.clone().subtract(0, 1, 0).getBlock().getBlockData();
                w.playSound(center, under.getMaterial().isAir() ? Sound.BLOCK_STONE_BREAK : under.getSoundGroup().getBreakSound(), 1.5f, 0.6f);
                // partículas do bloco do chão na largura da onda
                for (int a = -half; a <= half; a++)
                    for (int b = -half; b <= half; b++) {
                        Location l = center.clone().add(side.clone().multiply(a)).add(finalDir.clone().multiply(b * 0.5));
                        BlockData ground = l.clone().subtract(0, 1, 0).getBlock().getBlockData();
                        if (ground.getMaterial().isAir()) ground = Material.DIRT.createBlockData();
                        w.spawnParticle(Particle.BLOCK, l, 12, 0.3, 0.1, 0.3, 0, ground);
                    }
                for (Entity en : w.getNearbyEntities(center, half + 1, 2, half + 1)) {
                    if (!(en instanceof LivingEntity v) || !hit.add(en.getUniqueId())) continue;
                    // na plot o terremoto joga a pessoa (sem dano de queda); nos outros lugares sem PvP, não
                    if (v instanceof Player vp && ((Se7ePlay.plugin.isSafe(vp.getLocation()) && !inPlots(vp)) || !Se7ePlay.plugin.isLoggedIn(vp))) continue;
                    if (isAntiMagic(v)) continue;
                    if (v instanceof Player && !inPlots(v)) {
                        v.damage(1, p);
                        quakeHit.put(v.getUniqueId(), Map.entry(p.getUniqueId(), System.currentTimeMillis())); // morreu da queda: conta pra quem soltou
                    }
                    // altura pela distância de verdade entre quem soltou e quem foi pego (tabela launch-heights)
                    double dist = Math.hypot(v.getLocation().getX() - start.getX(), v.getLocation().getZ() - start.getZ());
                    launchUp(v, speedFor(heightAt(c, dist)));
                    Database.log("weapon_terremoto", p, "alvo=" + v.getName());
                }
            }, step);
        }
        startCooldown(p, "terremoto", it);
    }

    /** Quem o terremoto jogou: vítima -> (quem soltou, quando). Morreu de queda logo depois, o kill é do terremoto. */
    static final Map<UUID, Map.Entry<UUID, Long>> quakeHit = new HashMap<>();

    /** Segurando a Espada Anti-Magia ou a do Dono (na mão), raio e terremoto não pegam. Só ter no inventário não protege. */
    static boolean isAntiMagic(LivingEntity v) {
        if (v.getEquipment() == null) return false;
        String main = id(v.getEquipment().getItemInMainHand()), off = id(v.getEquipment().getItemInOffHand());
        return "antimagia".equals(main) || "antimagia".equals(off) || "espada dono".equals(main) || "espada dono".equals(off);
    }

    /** Quem a onda pega voa reto pra cima, no bloco onde estava: um impulso só, que vai freando como uma queda ao contrário. */
    static void launchUp(LivingEntity v, double speed) { v.setVelocity(new Vector(0, speed, 0)); }

    /** Altura do terremoto pela distância: tabela "distância: altura" do config, ligando os pontos (até 5 = 100, 10 = 70...). */
    static double heightAt(ConfigurationSection c, double dist) {
        ConfigurationSection tab = c.getConfigurationSection("launch-heights");
        if (tab == null) return 40;
        List<Integer> keys = tab.getKeys(false).stream().map(Integer::parseInt).sorted().toList();
        if (dist <= keys.getFirst()) return tab.getDouble(String.valueOf(keys.getFirst()));
        for (int k = 1; k < keys.size(); k++) {
            int a = keys.get(k - 1), b = keys.get(k);
            if (dist <= b) {
                double ha = tab.getDouble(String.valueOf(a)), hb = tab.getDouble(String.valueOf(b));
                return ha + (hb - ha) * (dist - a) / (b - a);
            }
        }
        return tab.getDouble(String.valueOf(keys.getLast()));
    }

    /** Velocidade pra cima que leva até a altura h (física do Minecraft: gravidade 0,08 e arrasto de 2% por tick). */
    static double speedFor(double h) {
        double lo = 0, hi = 12;
        for (int k = 0; k < 40; k++) {
            double mid = (lo + hi) / 2, y = 0, v = mid;
            while (v > 0) { y += v; v = (v - 0.08) * 0.98; }
            if (y < h) lo = mid; else hi = mid;
        }
        return hi;
    }
}
