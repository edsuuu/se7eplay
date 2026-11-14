package se7e;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Se7ePlay extends JavaPlugin implements Listener {
    static Se7ePlay plugin;
    final Set<UUID> loggedIn = ConcurrentHashMap.newKeySet(); // lido também pela thread assíncrona do chat
    final Map<UUID, Integer> wrongPasswords = new HashMap<>();
    final Map<UUID, Long> lastCombat = new HashMap<>();  // combat tag: quem deslogar em combate morre
    final Map<UUID, Integer> killStreak = new HashMap<>();
    final Map<UUID, Long> lastKit = new HashMap<>();
    final Map<UUID, UUID> lastMessage = new HashMap<>(); // /r responde para quem mandou por último
    final Map<UUID, UUID> tpaRequests = new HashMap<>();  // alvo -> quem pediu
    final Set<String> publicCommands = new HashSet<>();   // únicos comandos que jogador comum vê e usa
    YamlConfiguration data;
    File dataFile;

    @Override
    public void onEnable() {
        plugin = this;
        hidePasswordsFromLog();
        Bukkit.getScheduler().runTaskTimer(this, this::combatTick, 20, 20);
        Bukkit.getScheduler().runTaskTimer(this, this::swordBlockTick, 10, 10);
        watchConsoleFile();
        saveDefaultConfig();
        getConfig().options().copyDefaults(true); // config antigo ganha as chaves novas sem perder o que foi editado
        saveConfig();
        Hub.createWorlds(); // antes do data.yml, que tem warps nesses mundos
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        Bukkit.removeRecipe(NamespacedKey.minecraft("shield")); // escudo não existia no 1.5.2
        getDescription().getCommands().forEach((name, info) -> {
            if (info.get("permission") != null) return;
            publicCommands.add(name);
            if (info.get("aliases") instanceof List<?> aliases) aliases.forEach(x -> publicCommands.add(String.valueOf(x)));
        });
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new Weapons(), this);
        Weapons.aura();
        Weapons.shopAura();
        Rules.pvpGroundLimit();
        // anúncio do VIP no chat, de tempos em tempos, só pra quem não é VIP
        long ad = getConfig().getLong("vip-ad-minutes", 5) * 60 * 20;
        if (ad > 0) Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers())
                if (Board.vipLevel(p) < 1 && !Board.isStaff(p) && isLoggedIn(p)) for (String line : getConfig().getStringList("vip-ad")) p.sendMessage(color(line));
        }, ad, ad);
        getServer().getPluginManager().registerEvents(new Clans(), this);
        getServer().getPluginManager().registerEvents(new Telar(), this);
        getServer().getPluginManager().registerEvents(new Rules(), this);
        Rules.start();
        getServer().getPluginManager().registerEvents(new Vender(), this);
        Vender.start();
        getCommand("vender").setTabCompleter((s, c, l, a) -> Vender.complete(a));
        Telar.start();
        Hub.start();
        if (getServer().getPluginManager().isPluginEnabled("FastLogin")) FastLoginHook.register(); // original entra sem /login
        Board.start();
        Database.start();
        if (Bukkit.getPluginManager().isPluginEnabled("WorldEdit")) WorldEditHook.register();
        for (Player p : Bukkit.getOnlinePlayers()) onJoin(p); // caso de restart com gente online
    }

    @Override
    public void onDisable() { save(); }

    void save() {
        // ponytail: save síncrono a cada mudança; trocar por save periódico se o servidor crescer
        try { data.save(dataFile); } catch (IOException e) { getLogger().severe("Falha ao salvar data.yml: " + e); }
    }

    static String color(String s) { return s.replace('&', '§'); }
    static String msg(String key) { return color(plugin.getConfig().getString("messages." + key, key)); }

    /** "diamond sword" -> "Diamond Sword" (nas placas e mensagens tudo começa com maiúscula). */
    static String titleCase(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.trim().split("\\s+"))
            if (!w.isEmpty()) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase());
        return b.toString();
    }

    // ===================== LOGIN =====================
    // Servidor pirata e original (online-mode=false): sem logar ninguém faz nada.
    // Com online-mode=true o login é pulado (a Mojang já autentica).

    boolean isLoggedIn(Player p) { return loggedIn.contains(p.getUniqueId()); }

    /**
     * Comandos de console por arquivo: cada linha nova em server/console.in roda como console
     * (os bots e os scripts usam isso), seja qual for o jeito que o servidor foi ligado.
     * Só lê o que entrou depois de ligar; linha pela metade espera o resto.
     */
    void watchConsoleFile() {
        File in = new File(Bukkit.getWorldContainer(), "console.in");
        long[] pos = { in.length() };
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            long len = in.length();
            if (len < pos[0]) pos[0] = 0; // arquivo zerado
            if (len == pos[0]) return;
            try (java.io.RandomAccessFile f = new java.io.RandomAccessFile(in, "r")) {
                f.seek(pos[0]);
                byte[] b = new byte[(int) Math.min(len - pos[0], 1 << 20)];
                f.readFully(b);
                int end = b.length;
                while (end > 0 && b[end - 1] != '\n') end--; // só linhas completas
                pos[0] += end;
                for (String line : new String(b, 0, end, java.nio.charset.StandardCharsets.UTF_8).split("\r?\n"))
                    if (!line.isBlank()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line.strip());
            } catch (IOException ignored) { }
        }, 20, 10);
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        // impede derrubar quem já está online entrando com o mesmo nick
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getName().equalsIgnoreCase(e.getName()))
                e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, "§cJá tem alguém online com esse nick!");
        // pirata e original: quem tem conta original aparece com a skin (e o rosto no TAB)
        if (!Bukkit.getOnlineMode()) Skins.textures(e.getName()).ifPresent(textures -> {
            var profile = e.getPlayerProfile();
            profile.setProperty(textures);
            e.setPlayerProfile(profile);
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.setJoinMessage(null);
        onJoin(e.getPlayer());
    }

    void onJoin(Player p) {
        oldPvp(p);
        Hub.sky(p);
        Board.apply(p);
        Board.refreshAll();
        if (Bukkit.getOnlineMode()) { loggedIn.add(p.getUniqueId()); welcome(p); return; }
        loggedIn.remove(p.getUniqueId());
        int timeout = getConfig().getInt("login-timeout-seconds", 15);
        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * timeout, 1, false, false));
        p.sendMessage((data.contains(passwordKey(p)) ? msg("login") : msg("register")) + " §7(" + timeout + "s)");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline() && !isLoggedIn(p)) p.kickPlayer("§cVocê demorou demais para logar (" + timeout + "s).");
        }, 20L * timeout);
    }

    void welcome(Player p) {
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.setFoodLevel(20);
        p.setSaturation(20);
        Location spawn = warp("spawn");
        // primeira vez, parado fora do mapa (ex.: mapa reconstruído) ou no Mundo Livre sem ser staff: vai pro spawn
        boolean lost = !Board.isStaff(p) && (p.getWorld().getName().equals(Hub.FREE_WORLD)
                || Hub.isProtected(p.getWorld()) && !Hub.areas.isEmpty() && Hub.areaAt(p.getLocation()) == null);
        if (spawn != null && (!p.hasPlayedBefore() || lost)) p.teleport(spawn);
        for (String line : getConfig().getStringList("welcome")) p.sendMessage(color(line.replace("{nick}", p.getName())));
        Bukkit.broadcastMessage(msg("joined").replace("{nick}", p.getName()));
        if (!data.contains("balance." + p.getUniqueId())) setBalance(p.getUniqueId(), getConfig().getDouble("starting-balance"));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        e.setQuitMessage(isLoggedIn(p) ? msg("left").replace("{nick}", p.getName()) : null);
        // deslogou em combate: tudo cai no chão (até onde não tem PvP) e morre. Servidor fechando não conta: ninguém perde nada
        if (inCombat(p) && !Bukkit.isStopping()) {
            Rules.dropBag(p.getLocation(), new ArrayList<>(Arrays.asList(p.getInventory().getContents())), p.getName()); // tudo num baú só
            p.getInventory().clear();
            p.setHealth(0);
            Bukkit.broadcastMessage("§c" + p.getName() + " deslogou em combate!");
        }
        lastCombat.remove(p.getUniqueId());
        Optional.ofNullable(combatBars.remove(p.getUniqueId())).ifPresent(BossBar::removeAll);
        loggedIn.remove(p.getUniqueId());
        wrongPasswords.remove(p.getUniqueId());
        Board.quit(p);
    }

    static final Pattern PASSWORD_COMMAND = Pattern.compile("issued server command: /(se7eplay:)?(login|logar|l|register|registrar|reg)(\\s|$)", Pattern.CASE_INSENSITIVE);

    /** O Paper escreve todo comando no console/latest.log: sem isso a senha do /login fica gravada em texto puro. */
    static void hidePasswordsFromLog() {
        ((org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getRootLogger()).addFilter(new org.apache.logging.log4j.core.filter.AbstractFilter() {
            @Override public Result filter(org.apache.logging.log4j.core.LogEvent e) {
                return PASSWORD_COMMAND.matcher(e.getMessage().getFormattedMessage()).find() ? Result.DENY : Result.NEUTRAL;
            }
        });
    }

    static String passwordKey(Player p) { return "passwords." + p.getName().toLowerCase(); }

    static String hash(String password, byte[] salt) {
        try {
            byte[] h = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(password.toCharArray(), salt, 20000, 256)).getEncoded();
            return Base64.getEncoder().encodeToString(salt) + "$" + Base64.getEncoder().encodeToString(h);
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }

    static boolean matches(String password, String stored) {
        byte[] salt = Base64.getDecoder().decode(stored.split("\\$")[0]);
        return MessageDigest.isEqual(hash(password, salt).getBytes(), stored.getBytes());
    }

    /** Login sem senha de quem o FastLogin confirmou na Mojang (Minecraft original). */
    void autoLogin(Player p) {
        if (!p.isOnline() || !loggedIn.add(p.getUniqueId())) return;
        p.sendMessage("§aMinecraft original confirmado, logado automaticamente!");
        Database.log("login_premium", p, null);
        welcome(p);
    }

    boolean cmdRegister(Player p, String[] a) {
        if (isLoggedIn(p)) { p.sendMessage("§cVocê já está logado."); return true; }
        if (data.contains(passwordKey(p))) { p.sendMessage(msg("login")); return true; }
        // nick de conta original só entra pelo FastLogin (se chegou aqui, a verificação da Mojang falhou)
        if (Bukkit.getPluginManager().isPluginEnabled("FastLogin") && Skins.CACHE.getOrDefault(p.getName().toLowerCase(), Optional.empty()).isPresent()) {
            p.sendMessage("§cEsse nick é de uma conta original. Entre pelo Minecraft original.");
            return true;
        }
        if (a.length < 2 || !a[0].equals(a[1])) { p.sendMessage("§cUse: /register <senha> <senha>"); return true; }
        if (a[0].length() < 4 || a[0].length() > 32) { p.sendMessage("§cA senha precisa ter de 4 a 32 caracteres."); return true; }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        data.set(passwordKey(p), hash(a[0], salt));
        save();
        loggedIn.add(p.getUniqueId());
        p.sendMessage("§aRegistrado com sucesso! Não esqueça sua senha.");
        Database.log("register", p, null);
        welcome(p);
        return true;
    }

    boolean cmdLogin(Player p, String[] a) {
        String stored = data.getString(passwordKey(p));
        if (isLoggedIn(p)) { p.sendMessage("§cVocê já está logado."); return true; }
        if (stored == null) { p.sendMessage(msg("register")); return true; }
        if (a.length < 1) { p.sendMessage("§cUse: /login <senha>"); return true; }
        if (!matches(a[0], stored)) {
            int n = wrongPasswords.merge(p.getUniqueId(), 1, Integer::sum);
            Database.log("login_fail", p, "tentativa " + n);
            if (n >= 3) p.kickPlayer("§cSenha errada 3 vezes.");
            else p.sendMessage("§cSenha incorreta! (" + n + "/3)");
            return true;
        }
        wrongPasswords.remove(p.getUniqueId());
        loggedIn.add(p.getUniqueId());
        p.sendMessage("§aLogado com sucesso!");
        Database.log("login", p, null);
        welcome(p);
        return true;
    }

    // Antes de logar: não anda, não fala, não usa comando, não mexe em nada, não toma nem dá dano.
    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(PlayerMoveEvent e) { if (!isLoggedIn(e.getPlayer()) && e.hasChangedPosition()) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        if (!isLoggedIn(p)) { e.setCancelled(true); return; }
        if (Punish.isMuted(p)) { e.setCancelled(true); p.sendMessage("§cVocê está mutado."); return; }
        String prefix = Board.prefix(p);
        e.setFormat("§a[G] " + Board.rankupName(Board.rankupIndex(p)) + " " + prefix + Clans.chatTag(p) + Board.nameColor(prefix) + "%1$s§7: §f%2$s"); // [TAG] colada no nick
    }

    /** Jogador comum só usa os comandos do servidor (nada de comando vanilla). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        String cmd = e.getMessage().substring(1).split(" ")[0].toLowerCase();
        if (!isLoggedIn(p)) {
            if (!List.of("logar", "login", "l", "registrar", "register", "reg").contains(cmd)) e.setCancelled(true);
            return;
        }
        if (Board.isStaff(p) || p.hasPermission("se7e.admin") || publicCommands.contains(cmd)) return;
        e.setCancelled(true);
        p.sendMessage("§cComando desconhecido. Digite /comandos");
    }

    @EventHandler
    public void onTabCommands(PlayerCommandSendEvent e) {
        if (!Board.isStaff(e.getPlayer()) && !e.getPlayer().hasPermission("se7e.admin"))
            e.getCommands().removeIf(c -> !publicCommands.contains(c));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) { if (!isLoggedIn(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) { if (!isLoggedIn(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) { if (e.getEntity() instanceof Player p && !isLoggedIn(p)) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent e) { if (e.getWhoClicked() instanceof Player p && !isLoggedIn(p)) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && !isLoggedIn(p)) { e.setCancelled(true); return; }
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) e.setCancelled(true); // sem sweep (1.5.2)
        if (e.getEntity() instanceof Player p && e.getCause() == EntityDamageEvent.DamageCause.FALL && isSafe(p.getLocation())) e.setCancelled(true);
    }

    // ===================== PVP 1.5.2 =====================

    /** Sem cooldown de ataque (some a barrinha de carregar o hit). Reaplicado ao entrar, renascer e trocar de mundo. */
    static void oldPvp(Player p) { p.getAttribute(Attribute.ATTACK_SPEED).setBaseValue(1024); }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) { oldPvp(e.getPlayer()); Hub.sky(e.getPlayer()); }

    static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent e) {
        Player a = attacker(e.getDamager());
        if (a == null) return;
        if (!isLoggedIn(a)) { e.setCancelled(true); return; }
        if (e.getEntity() instanceof Player v && (isSafe(v.getLocation()) || isSafe(a.getLocation()))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombatTag(EntityDamageByEntityEvent e) {
        Player a = attacker(e.getDamager());
        if (a == null || !(e.getEntity() instanceof Player v) || a == v) return;
        long now = System.currentTimeMillis();
        for (Player p : List.of(a, v)) {
            if (!inCombat(p)) p.sendMessage("§cVocê entrou em combate! Não deslogue nem use /spawn por " + getConfig().getInt("combat-tag-seconds") + " segundos.");
            lastCombat.put(p.getUniqueId(), now);
        }
    }

    /** Roda a cada segundo: avisa quem saiu de combate. */
    /** Defesa com a espada do 1.8 (segura o botão direito, 50% de dano a menos, de qualquer lado, não gasta a espada). */
    static final io.papermc.paper.datacomponent.item.BlocksAttacks SWORD_BLOCK = io.papermc.paper.datacomponent.item.BlocksAttacks.blocksAttacks()
            .addDamageReduction(io.papermc.paper.datacomponent.item.blocksattacks.DamageReduction.damageReduction().base(0).factor(0.5f).horizontalBlockingAngle(180).build())
            .itemDamage(io.papermc.paper.datacomponent.item.blocksattacks.ItemDamageFunction.itemDamageFunction().threshold(Float.MAX_VALUE).base(0).factor(0).build())
            .disableCooldownScale(0).blockDelaySeconds(0).build();

    /** Toda espada na mão ganha a defesa, até as VIP (a VIP7 atira segurando a defesa; o Terremoto sai no clique). */
    void swordBlockTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            ItemStack it = p.getInventory().getItemInMainHand();
            boolean changed = Weapons.upgrade(p, it); // item VIP antigo: sem brilho, recarga só dele e marca da aura
            changed |= Weapons.damageTooltip(it);      // dano de verdade (com a afiação) na descrição
            if (it.getType().name().endsWith("_SWORD") && !it.hasData(io.papermc.paper.datacomponent.DataComponentTypes.BLOCKS_ATTACKS)) {
                it.setData(io.papermc.paper.datacomponent.DataComponentTypes.BLOCKS_ATTACKS, SWORD_BLOCK);
                changed = true;
            }
            if (changed) p.getInventory().setItemInMainHand(it);
        }
    }

    final Map<UUID, BossBar> combatBars = new HashMap<>(); // HUD: barra no topo com o tempo que falta de combate

    void combatTick() {
        long tag = getConfig().getInt("combat-tag-seconds") * 1000L;
        lastCombat.entrySet().removeIf(en -> {
            Player p = Bukkit.getPlayer(en.getKey());
            long left = tag - (System.currentTimeMillis() - en.getValue());
            if (left > 0 && p != null) {
                BossBar bar = combatBars.computeIfAbsent(en.getKey(), u -> Bukkit.createBossBar("", BarColor.RED, BarStyle.SOLID));
                bar.setTitle("§c§lEm combate: §f" + (left / 1000 + 1) + "s §7(não deslogue)");
                bar.setProgress(Math.min(1, Math.max(0, left / (double) tag)));
                if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
                return false;
            }
            BossBar bar = combatBars.remove(en.getKey());
            if (bar != null) bar.removeAll();
            if (p != null) p.sendMessage("§aVocê saiu de combate.");
            return true;
        });
    }

    boolean inCombat(Player p) {
        return System.currentTimeMillis() - lastCombat.getOrDefault(p.getUniqueId(), 0L) < getConfig().getInt("combat-tag-seconds") * 1000L;
    }

    @EventHandler
    public void onShield(PlayerInteractEvent e) {
        if (e.getItem() != null && e.getItem().getType() == Material.SHIELD) e.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler
    public void onTotem(EntityResurrectEvent e) { e.setCancelled(true); } // totem também não existia

    // Sopa: botão direito cura na hora (plugin de sopa do Se7ePlay)
    @EventHandler
    public void onSoup(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getItem() == null || e.getItem().getType() != Material.MUSHROOM_STEW || !e.getAction().isRightClick()) return;
        double max = p.getAttribute(Attribute.MAX_HEALTH).getValue();
        if (p.getHealth() >= max) return;
        e.setCancelled(true);
        p.setHealth(Math.min(max, p.getHealth() + 7));
        e.getItem().setType(Material.BOWL);
    }

    boolean isSafe(Location l) { return Hub.isSafe(l); }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity(), killer = victim.getKiller();
        lastCombat.remove(victim.getUniqueId());
        Optional.ofNullable(combatBars.remove(victim.getUniqueId())).ifPresent(BossBar::removeAll);
        // onde não tem PvP (minas normais, spawn, plots) não perde nada; onde tem PvP dropa tudo
        if (isSafe(victim.getLocation())) {
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
        }
        data.set("stats." + victim.getUniqueId() + ".deaths", data.getInt("stats." + victim.getUniqueId() + ".deaths") + 1);
        int lostStreak = Optional.ofNullable(killStreak.remove(victim.getUniqueId())).orElse(0);
        // morreu da queda depois que o terremoto jogou: aparece como morto pela Espada Terremoto de quem soltou
        String weapon = null;
        var quake = Weapons.quakeHit.remove(victim.getUniqueId());
        var cause = victim.getLastDamageCause();
        if (quake != null && System.currentTimeMillis() - quake.getValue() < 15_000 && cause != null && cause.getCause() == EntityDamageEvent.DamageCause.FALL) {
            Player thrower = Bukkit.getPlayer(quake.getKey());
            if (thrower != null) {
                killer = thrower; // a Espada da Aura (a do dono) também solta terremoto: aparece o nome dela
                weapon = "espada dono".equals(Weapons.id(thrower.getInventory().getItemInMainHand())) ? displayName(thrower.getInventory().getItemInMainHand())
                        : color(getConfig().getString("weapons.terremoto.name", "Espada Terremoto"));
            }
        }
        if (killer == null || killer == victim) { save(); return; }
        data.set("stats." + killer.getUniqueId() + ".kills", data.getInt("stats." + killer.getUniqueId() + ".kills") + 1);
        // "<killer> using <arma> Matou <vítima>", igual ao kill feed do Se7ePlay
        e.setDeathMessage("§c" + killer.getName() + " §7using §c" + (weapon != null ? weapon : displayName(killer.getInventory().getItemInMainHand())) + " §9Matou §a" + victim.getName());
        if (lostStreak >= 5) Bukkit.broadcastMessage("§6" + killer.getName() + " acabou com o killstreak de " + lostStreak + " do " + victim.getName() + "!");
        int streak = killStreak.merge(killer.getUniqueId(), 1, Integer::sum);
        if (streak % 5 == 0) Bukkit.broadcastMessage("§6" + killer.getName() + " está com killstreak de " + streak + "!");
        double reward = getConfig().getDouble("kill-reward");
        addBalance(killer.getUniqueId(), reward);
        killer.sendMessage("§aVocê matou §f" + victim.getName() + " §ae ganhou §f" + money(reward));
    }

    /** Morreu: volta pro spawn (em cima do templo, no meio das placas), a não ser que tenha cama. */
    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Location spawn = warp("spawn");
        if (spawn != null && !e.isBedSpawn() && !e.isAnchorSpawn()) e.setRespawnLocation(spawn);
        Bukkit.getScheduler().runTask(this, () -> oldPvp(e.getPlayer()));
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) { e.setFoodLevel(20); } // no servidor nunca dá fome

    // ===================== /fly: VIP só dentro da própria plot =====================

    /** /fly: só dentro da própria plot (VIP e staff). Para voar em qualquer lugar a staff usa /flystaff. */
    boolean cmdFly(Player p) {
        if (!Board.isStaff(p) && Board.vipLevel(p) <= 0) { p.sendMessage("§cO /fly é só para VIPs."); return true; }
        if (!Hub.isSafe(p.getLocation())) { p.sendMessage("§cO /fly não funciona em área de PvP. §7Staff: /flystaff"); return true; } // spawn, lojas, minas, plots: pode
        staffFly.remove(p.getUniqueId());
        p.setAllowFlight(!p.getAllowFlight());
        if (!p.getAllowFlight()) p.setFlying(false);
        p.sendMessage(p.getAllowFlight() ? "§aFly ativado." : "§cFly desativado.");
        Database.log("fly", p, String.valueOf(p.getAllowFlight()));
        return true;
    }

    final Set<UUID> staffFly = new HashSet<>(); // /flystaff: voa em qualquer lugar (até no PvP) sem criativo

    boolean cmdStaffFly(Player p) {
        boolean on = staffFly.add(p.getUniqueId());
        if (!on) staffFly.remove(p.getUniqueId());
        p.setAllowFlight(on);
        if (!on) p.setFlying(false);
        p.sendMessage(on ? "§aFly da staff ativado (voa em qualquer lugar)." : "§cFly da staff desativado.");
        Database.log("fly_staff", p, String.valueOf(on));
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlyLeavePlot(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!e.hasChangedBlock() || !p.getAllowFlight() || staffFly.contains(p.getUniqueId()) || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        if (Hub.isSafe(e.getTo())) return;
        p.setFlying(false);
        p.setAllowFlight(false);
        p.sendMessage("§cVocê entrou numa área de PvP, o fly foi desativado.");
    }

    // ===================== MONEY =====================

    double balance(UUID u) { return data.getDouble("balance." + u); }
    void setBalance(UUID u, double v) { data.set("balance." + u, Math.max(0, v)); save(); }
    void addBalance(UUID u, double v) { setBalance(u, balance(u) + v); }
    static String money(double v) { return String.format(Locale.ROOT, "%,.2f %s", v, plugin.getConfig().getString("currency-name")); }

    /** Valor positivo digitado pelo jogador, ou -1 se inválido. */
    static double parseAmount(String s) {
        try { double v = Double.parseDouble(s.replace(",", ".")); return v > 0 && Double.isFinite(v) ? v : -1; }
        catch (NumberFormatException ex) { return -1; }
    }

    boolean cmdMoney(CommandSender s, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("top")) {
            var section = data.getConfigurationSection("balance");
            if (section == null) return true;
            s.sendMessage("§6===== §eTop Money §6=====");
            int[] rank = {1};
            section.getKeys(false).stream()
                    .sorted((x, y) -> Double.compare(section.getDouble(y), section.getDouble(x))).limit(10)
                    .forEach(k -> s.sendMessage("§e" + rank[0]++ + ". §f" + Bukkit.getOfflinePlayer(UUID.fromString(k)).getName() + " §7- §a" + money(section.getDouble(k))));
            return true;
        }
        OfflinePlayer target = a.length > 0 ? Bukkit.getOfflinePlayer(a[0]) : (s instanceof Player p ? p : null);
        if (target == null) return false;
        s.sendMessage("§eMoney de §f" + target.getName() + "§e: §a" + money(balance(target.getUniqueId())));
        return true;
    }

    boolean cmdPay(Player p, String[] a) {
        if (a.length < 2) { p.sendMessage("§cUse: /pay <nick> <valor>"); return true; }
        Player target = Bukkit.getPlayerExact(a[0]);
        double v = parseAmount(a[1]);
        if (target == null || target == p) { p.sendMessage("§cJogador não encontrado."); return true; }
        if (v <= 0) { p.sendMessage("§cValor inválido."); return true; }
        if (balance(p.getUniqueId()) < v) { p.sendMessage("§cVocê não tem money suficiente."); return true; }
        addBalance(p.getUniqueId(), -v);
        addBalance(target.getUniqueId(), v);
        p.sendMessage("§aVocê pagou §f" + money(v) + " §apara §f" + target.getName());
        Database.log("pay", p, "para=" + target.getName() + " valor=" + v);
        target.sendMessage("§aVocê recebeu §f" + money(v) + " §ade §f" + p.getName());
        return true;
    }

    boolean cmdEco(CommandSender s, String[] a) {
        if (a.length < 3) { s.sendMessage("§cUse: /eco <give|take|set> <nick> <valor>"); return true; }
        UUID u = Bukkit.getOfflinePlayer(a[1]).getUniqueId();
        double v = a[0].equalsIgnoreCase("set") && a[2].equals("0") ? 0 : parseAmount(a[2]);
        if (v < 0) { s.sendMessage("§cValor inválido."); return true; }
        switch (a[0].toLowerCase()) {
            case "give" -> addBalance(u, v);
            case "take" -> addBalance(u, -v);
            case "set" -> setBalance(u, v);
            default -> { return false; }
        }
        s.sendMessage("§aMoney de " + a[1] + " agora é " + money(balance(u)));
        Database.log("eco", s.getName(), null, null, a[0] + " " + a[1] + " " + v);
        return true;
    }

    // ===================== LOJA (placas estilo ChestShop, igual ao Se7ePlay) =====================
    // Linha 1: AdminShop   Linha 2: quantidade   Linha 3: B 640:S 100 (ou B FREE)   Linha 4: item (ex: Diamond Axe ou Terremoto)
    // Botão direito compra (B), botão esquerdo vende (S). Venda proporcional como no ChestShop.

    static final Pattern BUY = Pattern.compile("B\\s*(FREE|\\d+(?:[.,]\\d+)?)", Pattern.CASE_INSENSITIVE);
    static final Pattern SELL = Pattern.compile("S\\s*(FREE|\\d+(?:[.,]\\d+)?)", Pattern.CASE_INSENSITIVE);

    /** [Reparar]: "Tudo" (armadura e mão), "Mao" ou "Armadura"; cobra o preço da linha 3 só se tiver algo pra consertar. */
    void repair(Player p, String what, String priceLine) {
        double price = parseAmount(priceLine.replaceAll("[^0-9.]", ""));
        var inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>();
        if (!what.equalsIgnoreCase("Mao")) items.addAll(Arrays.asList(inv.getArmorContents()));
        if (!what.equalsIgnoreCase("Armadura")) { items.add(inv.getItemInMainHand()); items.add(inv.getItemInOffHand()); }
        List<ItemStack> broken = items.stream().filter(it -> it != null && it.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable d && d.getDamage() > 0).toList();
        if (broken.isEmpty()) { p.sendMessage("§eNão tem nada pra consertar."); return; }
        if (balance(p.getUniqueId()) < price) { p.sendMessage("§cVocê precisa de " + money(price) + " para consertar."); return; }
        addBalance(p.getUniqueId(), -price);
        for (ItemStack it : broken) {
            var meta = (org.bukkit.inventory.meta.Damageable) it.getItemMeta();
            meta.setDamage(0);
            it.setItemMeta(meta);
        }
        p.sendMessage("§6[67Play] §f" + broken.size() + " item(ns) consertado(s) por " + money(price) + ".");
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1, 1);
        Database.log("repair", p, what + " por " + price);
    }

    static boolean isShopHeader(String line) { return ChatColor.stripColor(line).replace(" ", "").equalsIgnoreCase("AdminShop"); }

    @EventHandler
    public void onSignCreate(SignChangeEvent e) {
        if (!isShopHeader(e.getLine(0))) return;
        if (!e.getPlayer().hasPermission("se7e.admin")) { e.setCancelled(true); return; }
        if (shopItem(e.getLine(3), 1) == null) { e.getPlayer().sendMessage("§cItem inválido na linha 4."); return; }
        e.setLine(0, "AdminShop");
        e.setLine(3, titleCase(e.getLine(3)));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSignUse(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null || e.getHand() != EquipmentSlot.HAND || !isLoggedIn(e.getPlayer())) return;
        if (!(e.getClickedBlock().getState() instanceof Sign sign)) return;
        var side = sign.getSide(Side.FRONT);
        if (ChatColor.stripColor(side.getLine(0)).equalsIgnoreCase("[Reparar]")) { // placas da Sala de Reparos
            if (e.getAction() == Action.LEFT_CLICK_BLOCK && e.getPlayer().isSneaking() && Hub.builder(e.getPlayer())) return;
            e.setCancelled(true);
            if (e.getAction() == Action.RIGHT_CLICK_BLOCK) repair(e.getPlayer(), ChatColor.stripColor(side.getLine(1)), ChatColor.stripColor(side.getLine(2)));
            return;
        }
        if (!isShopHeader(side.getLine(0))) return;
        Player p = e.getPlayer();
        if (e.getAction() == Action.LEFT_CLICK_BLOCK && p.isSneaking() && Hub.builder(p)) return; // staff com /construir quebra agachado
        e.setCancelled(true); // também impede abrir o editor de placa
        int amount;
        try { amount = Integer.parseInt(side.getLine(1).trim()); } catch (NumberFormatException ex) { return; }
        ItemStack item = shopItem(side.getLine(3), amount);
        if (item == null || amount <= 0) return;
        if (Rules.banned(item)) { p.sendMessage("§cEsse item é proibido no servidor."); return; }
        boolean buying = e.getAction() == Action.RIGHT_CLICK_BLOCK;
        Matcher m = (buying ? BUY : SELL).matcher(side.getLine(2));
        if (!m.find()) { p.sendMessage(buying ? "§cVocê não pode comprar aqui!" : "§cVocê não pode vender aqui!"); return; }
        double price = m.group(1).equalsIgnoreCase("FREE") ? 0 : parseAmount(m.group(1));
        if (price < 0) return;
        // compra: VIP paga 30% a menos (vip-buy-discount); venda: bônus do VIP e da patente (Vender.bonus)
        boolean vip = Board.vipLevel(p) > 0;
        double rate = buying ? getConfig().getDouble("vip-buy-discount", 0.3) : Vender.bonus(p);
        if (!buying) price *= 1 + rate;
        else if (vip) price *= 1 - rate;
        String tag = buying ? (vip ? " §6(" + Vender.VIPS[Board.vipLevel(p)] + " -" + Math.round(100 * rate) + "%)" : "") : Vender.vipTag(p);
        if (buying) {
            if (balance(p.getUniqueId()) < price) { p.sendMessage("§cVocê precisa de " + money(price) + " para comprar isso."); return; }
            addBalance(p.getUniqueId(), -price);
            payOwners(price);
            // inventário cheio: o que sobrar cai no chão, ninguém perde item
            p.getInventory().addItem(item).values().forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
            p.sendMessage("§6[67Play] §fvocê comprou " + amount + " " + displayName(item) + " de Admin Shop por " + money(price) + "." + tag);
            Database.log("shop_buy", p, amount + "x " + ChatColor.stripColor(displayName(item)) + " por " + price);
        } else {
            int have = 0;
            for (ItemStack s : p.getInventory().getStorageContents()) if (s != null && s.isSimilar(item)) have += s.getAmount();
            int sold = p.isSneaking() ? have : Math.min(have, item.getMaxStackSize()); // esquerdo: 1 pack; shift+esquerdo: tudo
            if (Weapons.id(item) != null || sold == 0) { p.sendMessage("§cVocê não tem itens suficientes para vender!"); return; }
            item.setAmount(sold);
            p.getInventory().removeItem(item);
            double paid = price * sold / amount;
            addBalance(p.getUniqueId(), paid);
            p.sendMessage("§6[67Play] §fvocê vendeu " + sold + " " + displayName(item) + " para Admin Shop por " + money(paid) + "." + tag);
            Database.log("shop_sell", p, sold + "x " + displayName(item) + " por " + paid);
        }
    }

    /** Quem tem o cargo Dono. */
    List<UUID> owners() {
        var ranks = data.getConfigurationSection("ranks");
        if (ranks == null) return List.of();
        return ranks.getKeys(false).stream().filter(u -> "dono".equals(ranks.getString(u))).map(UUID::fromString).toList();
    }

    /**
     * O que os jogadores gastam na loja vai pro dono. Com sócios (/socio add), o dono fica com shop-owner-percent (60%)
     * e o resto é dividido igual entre os sócios, então o dono sempre recebe a maior parte. Mais de um dono: dividem a parte dele.
     */
    void payOwners(double amount) {
        List<UUID> owners = owners();
        List<String> partners = data.getStringList("socios");
        if (amount <= 0 || owners.isEmpty()) return;
        double ownerPart = partners.isEmpty() ? amount : amount * getConfig().getDouble("shop-owner-percent", 60) / 100;
        for (UUID o : owners) addBalance(o, ownerPart / owners.size());
        for (String s : partners) addBalance(UUID.fromString(s), (amount - ownerPart) / partners.size());
    }

    /** /socio add|remove <nick> (só o dono): quem divide com ele o que a loja vende. Sem nada: mostra a divisão. */
    boolean cmdSocio(CommandSender s, String[] a) {
        if (s instanceof Player p && !"dono".equals(Board.rank(p))) { s.sendMessage("§cSó o dono mexe nos sócios."); return true; }
        List<String> partners = new ArrayList<>(data.getStringList("socios"));
        if (a.length >= 2 && (a[0].equalsIgnoreCase("add") || a[0].equalsIgnoreCase("remove"))) {
            String u = Bukkit.getOfflinePlayer(a[1]).getUniqueId().toString();
            if (a[0].equalsIgnoreCase("add")) { if (!partners.contains(u)) partners.add(u); }
            else partners.remove(u);
            data.set("socios", partners);
            save();
            Database.log("socio_" + a[0].toLowerCase(), s instanceof Player p ? p : null, a[1]);
        } else if (a.length > 0) { s.sendMessage("§cUse: /socio add <nick>  |  /socio remove <nick>  |  /socio"); return true; }
        double owner = partners.isEmpty() ? 100 : getConfig().getDouble("shop-owner-percent", 60);
        s.sendMessage("§6===== §eDivisão da loja §6=====");
        s.sendMessage("§4Dono: §f" + Math.round(owner) + "%");
        for (String u : partners) s.sendMessage("§eSócio " + Bukkit.getOfflinePlayer(UUID.fromString(u)).getName() + ": §f" + Math.round((100 - owner) / partners.size() * 10) / 10.0 + "%");
        return true;
    }

    /** Item da placa: arma especial (Raio, Flechas...) ou nome de Material, aceitando abreviação ("Diamond Chestpl"). */
    /** Poções da Loja VIP pelo nome da placa (linha 4 tem no máximo 15 letras). */
    static final Map<String, PotionType> POTIONS = Map.of("potion strength", PotionType.STRONG_STRENGTH, "potion speed", PotionType.STRONG_SWIFTNESS,
            "potion healing", PotionType.STRONG_HEALING, "splash healing", PotionType.STRONG_HEALING, "potion regen", PotionType.STRONG_REGENERATION,
            "potion fire res", PotionType.LONG_FIRE_RESISTANCE);

    static ItemStack shopItem(String name, int amount) {
        ItemStack weapon = Weapons.create(name.trim().toLowerCase());
        if (weapon != null) return weapon;
        PotionType potion = POTIONS.get(name.trim().toLowerCase());
        if (potion != null) {
            ItemStack it = new ItemStack(name.trim().toLowerCase().startsWith("splash") ? Material.SPLASH_POTION : Material.POTION, Math.max(1, amount));
            PotionMeta meta = (PotionMeta) it.getItemMeta();
            meta.setBasePotionType(potion);
            it.setItemMeta(meta);
            return it;
        }
        String low = name.trim().toLowerCase(Locale.ROOT);
        if (low.startsWith("spawner ")) { // "Spawner Zombie", "Spawner Cave Sp": o mob mais curto que começa assim
            String mob = low.substring(8).trim().toUpperCase(Locale.ROOT).replace(' ', '_');
            return Arrays.stream(EntityType.values()).filter(t -> t.isAlive() && t.isSpawnable() && t.name().startsWith(mob))
                    .min(Comparator.comparingInt(t -> t.name().length())).map(Se7ePlay::spawner).orElse(null);
        }
        Material m = Material.matchMaterial(name.trim());
        if (m == null) {
            String prefix = name.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
            // nome cortado na placa ("Mossy Stone Bri"): o mais curto que começa assim é o bloco, não a laje/escada
            m = prefix.isEmpty() ? null : Arrays.stream(Material.values())
                    .filter(x -> !x.isLegacy() && x.isItem() && x.name().startsWith(prefix)).min(Comparator.comparingInt(x -> x.name().length())).orElse(null);
        }
        return m == null || !m.isItem() ? null : new ItemStack(m, Math.max(1, amount));
    }

    static final NamespacedKey SPAWNER = new NamespacedKey("se7e", "spawner");

    /** Spawner da Loja VIP: já vem com o mob (no item e marcado no PDC pro onSpawnerPlace). */
    static ItemStack spawner(EntityType t) {
        ItemStack it = new ItemStack(Material.SPAWNER);
        var meta = (org.bukkit.inventory.meta.BlockStateMeta) it.getItemMeta();
        var cs = (org.bukkit.block.CreatureSpawner) meta.getBlockState();
        cs.setSpawnedType(t);
        meta.setBlockState(cs);
        meta.setDisplayName("§eSpawner de " + titleCase(t.name().replace('_', ' ')));
        meta.getPersistentDataContainer().set(SPAWNER, org.bukkit.persistence.PersistentDataType.STRING, t.name());
        it.setItemMeta(meta);
        return it;
    }

    /**
     * O jogo só passa o mob do item pro bloco quando quem coloca é OP; pros outros o plugin passa. E com regra de luz
     * de 0 a 15 o mob nasce em qualquer canto (no claro, de dia, em cima de qualquer bloco), sem precisar de plugin.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawnerPlace(BlockPlaceEvent e) {
        ItemStack it = e.getItemInHand();
        String t = it.hasItemMeta() ? it.getItemMeta().getPersistentDataContainer().get(SPAWNER, org.bukkit.persistence.PersistentDataType.STRING) : null;
        if (t == null || !(e.getBlockPlaced().getState() instanceof org.bukkit.block.CreatureSpawner cs)) return;
        EntityType type = EntityType.valueOf(t);
        cs.setSpawnedType(type);
        var mob = Bukkit.getEntityFactory().createEntitySnapshot("{id:\"" + type.getKey() + "\"}");
        cs.setSpawnedEntity(new org.bukkit.block.spawner.SpawnerEntry(mob, 1, new org.bukkit.block.spawner.SpawnRule(0, 15, 0, 15)));
        cs.update(true, false);
    }

    /** Quebrou o spawner (na própria plot): volta pro inventário com o mesmo mob, sem precisar de toque de seda. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawnerBreak(BlockBreakEvent e) {
        if (!(e.getBlock().getState() instanceof org.bukkit.block.CreatureSpawner cs) || cs.getSpawnedType() == null) return;
        e.setDropItems(false);
        e.setExpToDrop(0);
        Player p = e.getPlayer();
        p.getInventory().addItem(spawner(cs.getSpawnedType())).values().forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
    }

    static String displayName(ItemStack it) {
        if (it == null || it.getType().isAir()) return "a mão";
        return it.hasItemMeta() && it.getItemMeta().hasDisplayName() ? it.getItemMeta().getDisplayName() : titleCase(it.getType().name().replace('_', ' '));
    }

    // ===================== KIT PVP =====================
    // "/kit pvp" do Se7ePlay: capacete e calça de malha, peitoral e bota de ouro, espada de ferro, 5 maçãs, arco e flechas.
    boolean cmdKit(Player p) {
        long left = lastKit.getOrDefault(p.getUniqueId(), 0L) + getConfig().getInt("kit-cooldown-minutes") * 60_000L - System.currentTimeMillis();
        if (left > 0 && !Board.isStaff(p)) { p.sendMessage("§cAguarde " + (left / 60_000 + 1) + " min para pegar o kit de novo."); return true; }
        lastKit.put(p.getUniqueId(), System.currentTimeMillis());
        List<ItemStack> kit = new ArrayList<>();
        for (Material m : List.of(Material.CHAINMAIL_HELMET, Material.GOLDEN_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.GOLDEN_BOOTS, Material.IRON_SWORD, Material.BOW))
            kit.add(new ItemStack(m));
        kit.addAll(List.of(new ItemStack(Material.GOLDEN_APPLE, 5), new ItemStack(Material.ARROW, 32), new ItemStack(Material.MUSHROOM_STEW, 8)));
        kit.forEach(it -> p.getInventory().addItem(it).values().forEach(left2 -> p.getWorld().dropItem(p.getLocation(), left2)));
        p.sendMessage("§aGiving kit pvp.");
        Database.log("kit", p, "pvp");
        return true;
    }

    /** /kit semanal: armadura e espada de diamante, uma vez a cada kit-semanal-days (7) dias; fica salvo, vale depois do reinício. */
    boolean cmdWeeklyKit(Player p) {
        String key = "kit-semanal." + p.getUniqueId();
        long left = data.getLong(key) + getConfig().getInt("kit-semanal-days", 7) * 86_400_000L - System.currentTimeMillis();
        if (left > 0 && !Board.isStaff(p)) {
            long h = left / 3_600_000;
            p.sendMessage("§cO kit semanal volta em " + (h / 24) + "d " + (h % 24) + "h.");
            return true;
        }
        data.set(key, System.currentTimeMillis());
        save();
        for (Material m : List.of(Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, Material.DIAMOND_SWORD))
            p.getInventory().addItem(new ItemStack(m)).values().forEach(o -> p.getWorld().dropItem(p.getLocation(), o));
        p.sendMessage("§aKit semanal: armadura e espada de diamante. O próximo sai daqui a " + getConfig().getInt("kit-semanal-days", 7) + " dias.");
        Database.log("kit", p, "semanal");
        return true;
    }

    // ===================== WARPS / SPAWN / TELEPORTES =====================

    Location warp(String name) { return data.getLocation("warps." + name.toLowerCase()); }

    void setWarp(String name, Location l) { data.set("warps." + name.toLowerCase(), l); save(); }

    /** Portais: na hora. */
    void teleportNow(Player p, String name) {
        Location l = warp(name);
        if (l == null) { p.sendMessage("§cThis gate does not lead anywhere."); return; }
        p.teleport(l);
    }

    /** /spawn, /warp, /home, /tpa: 3 segundos parado e fora de combate (como no Essentials). */
    void teleportDelayed(Player p, Location to, String label) {
        if (to == null) { p.sendMessage("§cDestino não existe."); return; }
        if (inCombat(p)) { p.sendMessage("§cVocê está em combate! Aguarde para teleportar."); return; }
        Hub.Area here = Hub.areaAt(p.getLocation());
        if (here != null && here.id().equals("campo-pvp") && !Board.isStaff(p)) { p.sendMessage("§cDa Mina PvP só se sai pelo portal no fundo da mina."); return; }
        if (Board.isStaff(p)) { p.teleport(to); return; }
        p.sendMessage("§6O teleporte vai começar em 3 segundos. Não se mexa.");
        Location start = p.getLocation();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            if (!p.getWorld().equals(start.getWorld()) || p.getLocation().distanceSquared(start) > 0.5) { p.sendMessage("§cTeleporte cancelado: você se mexeu."); return; }
            if (inCombat(p)) { p.sendMessage("§cTeleporte cancelado: você entrou em combate."); return; }
            if (p.teleport(to)) p.sendMessage("§6Teleportando para §f" + label + "§6...");
        }, 60);
    }

    // ===================== /tell, /tpa, /home =====================

    boolean cmdTell(Player p, String target, String[] words) {
        Player t = target == null ? null : Bukkit.getPlayerExact(target);
        if (t == null || !isLoggedIn(t)) { p.sendMessage("§cJogador não encontrado."); return true; }
        if (words.length == 0) { p.sendMessage("§cDigite a mensagem."); return true; }
        String text = String.join(" ", words);
        p.sendMessage("§7[Eu -> " + t.getName() + "] §f" + text);
        t.sendMessage("§7[" + p.getName() + " -> Eu] §f" + text);
        lastMessage.put(t.getUniqueId(), p.getUniqueId());
        lastMessage.put(p.getUniqueId(), t.getUniqueId());
        return true;
    }

    boolean cmdTpa(Player p, String[] a) {
        Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : null;
        if (t == null || t == p) { p.sendMessage("§cUse: /tpa <nick>"); return true; }
        tpaRequests.put(t.getUniqueId(), p.getUniqueId());
        p.sendMessage("§6Pedido de teleporte enviado para §f" + t.getName() + "§6.");
        t.sendMessage("§f" + p.getName() + " §6quer se teleportar até você. §a/tpaceitar §6para aceitar.");
        Bukkit.getScheduler().runTaskLater(this, () -> tpaRequests.remove(t.getUniqueId(), p.getUniqueId()), 20 * 60);
        return true;
    }

    boolean cmdTpAccept(Player p) {
        UUID from = tpaRequests.remove(p.getUniqueId());
        Player r = from == null ? null : Bukkit.getPlayer(from);
        if (r == null) { p.sendMessage("§cVocê não tem pedidos de teleporte."); return true; }
        p.sendMessage("§aPedido aceito.");
        teleportDelayed(r, p.getLocation(), p.getName());
        return true;
    }

    /** Casa só nas plots (e no Mundo Livre, que só a staff acessa). */
    boolean cmdSetHome(Player p, String[] a) {
        String w = p.getWorld().getName();
        if (!w.equals(Hub.FREE_WORLD) && !w.equals(Plots.WORLD)) { p.sendMessage("§cSó dá para marcar casa na sua plot."); return true; }
        String name = a.length > 0 ? a[0].toLowerCase() : "casa";
        var homes = data.getConfigurationSection("homes." + p.getUniqueId());
        int max = getConfig().getInt("homes-per-player." + Board.rank(p), 3);
        if (homes != null && !homes.contains(name) && homes.getKeys(false).size() >= max && !Board.isStaff(p)) { p.sendMessage("§cVocê já tem " + max + " casas. Use /delhome <nome>"); return true; }
        data.set("homes." + p.getUniqueId() + "." + name, p.getLocation());
        save();
        p.sendMessage("§aCasa §f" + name + " §amarcada.");
        return true;
    }

    boolean cmdHome(Player p, String[] a) {
        var homes = data.getConfigurationSection("homes." + p.getUniqueId());
        if (homes == null || homes.getKeys(false).isEmpty()) { p.sendMessage("§cVocê não tem casa. Use /sethome <nome>"); return true; }
        if (a.length == 0 && homes.getKeys(false).size() > 1 || a.length > 0 && a[0].equalsIgnoreCase("list")) {
            p.sendMessage("§eCasas: §f" + String.join(", ", homes.getKeys(false)));
            return true;
        }
        String name = a.length > 0 ? a[0].toLowerCase() : homes.getKeys(false).iterator().next();
        teleportDelayed(p, homes.getLocation(name), name);
        return true;
    }

    /** /sugestao <texto>: guarda a ideia (data.yml e MySQL) e avisa a staff online; staff sem texto vê as últimas 10. */
    boolean cmdSuggest(Player p, String[] a) {
        List<String> list = new ArrayList<>(data.getStringList("sugestoes"));
        if (a.length == 0) {
            if (!Board.isStaff(p)) { p.sendMessage("§cUse: /sugestao <sua ideia para o servidor>"); return true; }
            p.sendMessage("§6===== §eSugestões §6=====");
            if (list.isEmpty()) p.sendMessage("§7Nenhuma ainda.");
            list.subList(Math.max(0, list.size() - 10), list.size()).forEach(l -> p.sendMessage("§7" + l));
            return true;
        }
        String text = String.join(" ", a);
        list.add(new java.text.SimpleDateFormat("dd/MM HH:mm").format(new Date()) + " §f" + p.getName() + "§7: " + text);
        data.set("sugestoes", list);
        save();
        Database.log("sugestao", p, text);
        p.sendMessage("§aValeu! Sua sugestão foi enviada para a staff.");
        for (Player o : Bukkit.getOnlinePlayers()) if (o != p && Board.isStaff(o)) o.sendMessage("§e[Sugestão] §f" + p.getName() + "§7: " + text);
        return true;
    }

    // ===================== COMANDOS =====================

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String name = c.getName();
        switch (name) {
            case "money": return cmdMoney(s, a);
            case "moneytop": return cmdMoney(s, new String[]{"top"}); // atalho do /money top
            case "limpar": { // staff: tira os itens do chão de todos os mundos; vitrines das lojas e baús de quem morreu ficam
                int n = 0;
                for (org.bukkit.World w : Bukkit.getWorlds())
                    for (org.bukkit.entity.Item it : w.getEntitiesByClass(org.bukkit.entity.Item.class))
                        if (!Hub.isDisplay(it) && !Rules.isBag(it)) { it.remove(); n++; }
                Bukkit.broadcastMessage("§6[67Play] §f" + n + " itens do chão foram limpos.");
                Database.log("limpar", s instanceof Player p ? p : null, n + " itens");
                return true;
            }
            case "kitdono": { // só o dono (nem admin)
                if (!(s instanceof Player p) || !Board.rank(p).equals("dono")) { s.sendMessage("§cEsse kit é só do dono."); return true; }
                Weapons.ownerKit(p);
                p.sendMessage("§aKit do dono: Espada da Aura, Picareta X, armadura X (P10) e 64 maçãs douradas encantadas.");
                return true;
            }
            case "eco": return cmdEco(s, a);
            case "weapon": return Weapons.command(s, a);
            case "se7e": return Hub.command(s, a);
            case "telar": return Telar.command(s, a);
            case "socio": return cmdSocio(s, a);
            case "kick", "ban", "tempban", "banip", "unban", "unbanip", "mute", "unmute": return Punish.command(s, name, a);
            case "comandos":
                for (String line : getConfig().getStringList("commands-help")) s.sendMessage(color(line));
                return true;
            case "comprarvip":
                for (String line : getConfig().getStringList("vip-info")) s.sendMessage(color(line));
                return true;
            case "resetpassword":
                if (a.length < 1) return false;
                data.set("passwords." + a[0].toLowerCase(), null);
                save();
                s.sendMessage("§aSenha de " + a[0] + " apagada. Ele vai precisar /registrar de novo.");
                return true;
            case "darvip": {
                if (a.length < 2 || !Board.isVipRank(a[1].toLowerCase())) { s.sendMessage("§cUse: /darvip <nick> <bronze|prata|ouro|diamante> [dias]  (padrão 30 dias)"); return true; }
                String tier = a[1].toLowerCase();
                int days = 30;
                if (a.length > 2) {
                    try { days = Integer.parseInt(a[2]); } catch (NumberFormatException ex) { days = -1; }
                    if (days < 1) { s.sendMessage("§cDias inválidos."); return true; }
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(a[0]);
                Board.giveVip(target, tier, days);
                Bukkit.broadcastMessage("§6" + a[0] + " §eagora é " + color(Board.ranks().getString(tier + ".prefix")) + "§e!");
                s.sendMessage("§aVIP " + tier + " dado para " + a[0] + " por " + days + " dias.");
                Database.log("vip_given", a[0], target.getUniqueId(), null, tier + " " + days + " dias por " + s.getName());
                return true;
            }
            case "rank":
                if (a.length < 2 || !Board.ranks().contains(a[1].toLowerCase())) {
                    s.sendMessage("§cUse: /rank <nick> <" + String.join("|", Board.ranks().getKeys(false)) + ">");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(a[0]);
                data.set("vip-expire." + target.getUniqueId(), null); // cargo dado na mão não expira
                Board.setRank(target, a[1].toLowerCase());
                Database.log("rank", a[0], null, null, a[1].toLowerCase() + " por " + s.getName());
                s.sendMessage("§a" + a[0] + " agora é " + a[1].toLowerCase() + ".");
                return true;
            case "warps":
                var section = data.getConfigurationSection("warps");
                s.sendMessage("§eWarps: §f" + (section == null ? "nenhuma" : String.join(", ", section.getKeys(false))));
                return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("Só jogador."); return true; }
        switch (name) {
            case "register": return cmdRegister(p, a);
            case "login": return cmdLogin(p, a);
            case "pay": return cmdPay(p, a);
            case "kit": return a.length > 0 && a[0].equalsIgnoreCase("semanal") ? cmdWeeklyKit(p) : cmdKit(p);
            case "build": return Hub.toggleBuild(p);
            case "visao": return Hub.toggleVision(p);
            case "enderchest": { // staff: /ec <nick> abre o baú do fim de quem está online
                Player t = a.length > 0 && Board.isStaff(p) ? Bukkit.getPlayerExact(a[0]) : p;
                if (t == null) { p.sendMessage("§c" + a[0] + " não está online."); return true; }
                p.openInventory(t.getEnderChest());
                return true;
            }
            case "invsee": { // staff: inventário de quem está online (dá pra tirar item de hack)
                Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : null;
                if (t == null) { p.sendMessage("§cUse: /invsee <nick online>"); return true; }
                p.openInventory(t.getInventory());
                Database.log("invsee", p, t.getName());
                return true;
            }
            case "fly": return cmdFly(p);
            case "flystaff": return cmdStaffFly(p);
            case "rankup": return Board.cmdRankup(p);
            case "ranks": return Board.cmdRanks(p);
            case "plot": return Plots.command(p, a);
            case "sugestao": return cmdSuggest(p, a);
            case "hud": return Board.cmdHud(p);
            case "reparar": { // /reparar [tudo|mao|armadura]: o mesmo das placas da Sala de Reparos, de qualquer lugar (menos em combate)
                if (inCombat(p)) { p.sendMessage("§cVocê está em combate! Aguarde para reparar."); return true; }
                String what = a.length > 0 ? a[0].toLowerCase().replace("ã", "a") : "tudo";
                switch (what) {
                    case "mao" -> repair(p, "Mao", "2000");
                    case "armadura" -> repair(p, "Armadura", "4000");
                    case "tudo" -> repair(p, "Tudo", "5000");
                    default -> p.sendMessage("§cUse: /reparar [tudo|mao|armadura] §7(5000, 2000 ou 4000)");
                }
                return true;
            }
            case "vender": return Vender.command(p, a, true);
            case "ima": return Vender.command(p, a);
            case "venderautomatico": return Vender.toggleAuto(p, a);
            case "clan": { Clans.command(p, a); Board.refreshAll(); return true; } // TAB mostra a tag na hora
            case "tell": return cmdTell(p, a.length > 0 ? a[0] : null, a.length > 1 ? Arrays.copyOfRange(a, 1, a.length) : new String[0]);
            case "reply": {
                UUID last = lastMessage.get(p.getUniqueId());
                Player t = last == null ? null : Bukkit.getPlayer(last);
                return cmdTell(p, t == null ? null : t.getName(), a);
            }
            case "tpa": return cmdTpa(p, a);
            case "tpaccept": return cmdTpAccept(p);
            case "sethome": return cmdSetHome(p, a);
            case "home": return cmdHome(p, a);
            case "delhome":
                if (a.length < 1) return false;
                data.set("homes." + p.getUniqueId() + "." + a[0].toLowerCase(), null);
                save();
                p.sendMessage("§aCasa removida.");
                return true;
            case "spawn":
                if (a.length > 0 && a[0].equalsIgnoreCase("todos") && Board.isStaff(p)) { // staff: puxa todo mundo (menos a staff) pro spawn
                    int n = 0;
                    for (Player o : Bukkit.getOnlinePlayers()) if (!Board.isStaff(o)) { teleportNow(o, "spawn"); n++; }
                    Bukkit.broadcastMessage("§6[67Play] §fA staff puxou todo mundo pro spawn.");
                    p.sendMessage("§a" + n + " jogadores foram pro spawn.");
                    return true;
                }
                teleportDelayed(p, warp("spawn"), "spawn"); return true;
            case "warp":
                if (a.length < 1) { p.sendMessage("§cUse: /warp <nome>  (veja /warps)"); return true; }
                if (warp(a[0]) == null) { p.sendMessage("§cWarp não existe. Veja /warps"); return true; }
                teleportDelayed(p, warp(a[0]), a[0].toLowerCase());
                return true;
            case "setspawn":
                setWarp("spawn", p.getLocation());
                p.getWorld().setSpawnLocation(p.getLocation());
                p.sendMessage("§aSpawn definido.");
                return true;
            case "setwarp":
                if (a.length < 1) return false;
                setWarp(a[0], p.getLocation());
                p.sendMessage("§aWarp §f" + a[0] + " §adefinida.");
                return true;
            case "delwarp":
                if (a.length < 1) return false;
                data.set("warps." + a[0].toLowerCase(), null);
                save();
                p.sendMessage("§aWarp removida.");
                return true;
        }
        return false;
    }
}
