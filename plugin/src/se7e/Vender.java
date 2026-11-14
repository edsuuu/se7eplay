package se7e;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * Venda e ímã:
 * - /vender: baú com as categorias (Minérios, Farms, Blocos do sell-prices); na categoria aparece só o que o jogador
 *   tem, com o preço do pack pra comum e pra cada VIP (vip-sell-bonus), e o clique vende no modo do botão (1 pack ou
 *   tudo). /vender <categoria|item> <pack|all> faz direto. As placas de venda usam o mesmo bônus (Se7ePlay.onSignUse).
 * - Ímã das picaretas VIP: botão direito liga/desliga; ligado, o minério e o bloco de minério (e o que o jogador pôr no
 *   /ima add) que ele mesmo quebrou voam até ele, com uma faísca ligando a picareta ao item, e o XP entra direto.
 */
final class Vender implements Listener {
    static final String[] VIPS = {"Comum", "Bronze", "Prata", "Ouro", "Diamante"};

    /** Quanto a mais o jogador recebe vendendo: o do VIP (Bronze, Prata, Ouro, Diamante) mais o da patente. */
    static double bonus(Player p) { return Se7ePlay.plugin.getConfig().getDouble("vip-sell-bonus." + Board.vipLevel(p), 0) + Board.patenteBonus(p); }

    /** Categorias do /vender (sell-prices.<categoria> no config): nome, ícone. */
    static final Map<String, Material> CATEGORIES = new LinkedHashMap<>(Map.of());
    static {
        CATEGORIES.put("minerios", Material.DIAMOND);
        CATEGORIES.put("farms", Material.WHEAT);
        CATEGORIES.put("blocos", Material.IRON_BLOCK);
    }

    static Map<Material, Double> prices(String cat) {
        Map<Material, Double> m = new LinkedHashMap<>();
        ConfigurationSection c = Se7ePlay.plugin.getConfig().getConfigurationSection("sell-prices." + cat);
        if (c != null) for (String k : c.getKeys(false)) {
            Material mat = Material.matchMaterial(k);
            if (mat != null) m.put(mat, c.getDouble(k));
        }
        return m;
    }

    static Map<Material, Double> prices() {
        Map<Material, Double> m = new LinkedHashMap<>();
        for (String cat : CATEGORIES.keySet()) m.putAll(prices(cat));
        return m;
    }

    static String catOf(Material m) {
        for (String cat : CATEGORIES.keySet()) if (prices(cat).containsKey(m)) return cat;
        return null;
    }

    /** cat null: as categorias; senão, os itens dela que o jogador tem. */
    record Menu(String cat) implements InventoryHolder {
        public Inventory getInventory() { return null; }
    }

    static ItemStack icon(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        it.setItemMeta(meta);
        return it;
    }

    static int count(Player p, Material m) {
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) if (s != null && s.getType() == m && !s.hasItemMeta()) n += s.getAmount();
        return n;
    }

    static String name(Material m) { return Se7ePlay.titleCase(m.name().replace('_', ' ')); }

    /** Modo do clique no /vender: vender tudo (true) ou 1 pack (false); fica salvo pro jogador. */
    static boolean sellAll(Player p) { return Se7ePlay.plugin.data.getBoolean("vender-tudo." + p.getUniqueId()); }

    static final int TOGGLE_MAIN = 22, TOGGLE_CAT = 49, BACK = 45, CAT_ALL = 53;

    static ItemStack toggle(Player p) {
        return sellAll(p) ? icon(Material.LIME_DYE, "§a§lModo: VENDER TUDO", List.of("§7Clicar no item vende tudo que você tem dele", "§eClique pra mudar pra 1 pack"))
                : icon(Material.ORANGE_DYE, "§6§lModo: VENDER 1 PACK", List.of("§7Clicar no item vende até 64 dele", "§eClique pra mudar pra vender tudo"));
    }

    static boolean open(Player p) {
        Inventory inv = Bukkit.createInventory(new Menu(null), 27, "§2§lVender §8(escolha o tipo)");
        int slot = 11;
        for (var c : CATEGORIES.entrySet()) {
            Map<Material, Double> items = prices(c.getKey());
            int have = items.keySet().stream().mapToInt(m -> count(p, m)).sum();
            inv.setItem(slot, icon(c.getValue(), "§a§l" + Se7ePlay.titleCase(c.getKey().replace("minerios", "minérios")),
                    List.of("§7Você tem §f" + have + " §7pra vender aqui", "§eClique pra ver", "§7ou §f/vender " + c.getKey() + " all")));
            slot += 2;
        }
        inv.setItem(TOGGLE_MAIN, toggle(p));
        p.openInventory(inv);
        return true;
    }

    /** Só os itens da categoria que o jogador tem; clicou, vende no modo escolhido (1 pack ou tudo). */
    static void openCategory(Player p, String cat) {
        Inventory inv = Bukkit.createInventory(new Menu(cat), 54, "§2§lVender §8" + cat);
        for (var e : prices(cat).entrySet()) {
            int have = count(p, e.getKey());
            if (have == 0 || inv.firstEmpty() < 0 || inv.firstEmpty() >= 45) continue;
            List<String> lore = new ArrayList<>(List.of("§7Você tem: §f" + have, "§7Pack (64)" + (Board.patenteBonus(p) > 0 ? ", com a sua patente:" : ":")));
            for (int i = 0; i < VIPS.length; i++)
                lore.add((i == Board.vipLevel(p) ? "§a> " : "§7  ") + VIPS[i] + ": §f"
                        + Se7ePlay.money(e.getValue() * 64 * (1 + Se7ePlay.plugin.getConfig().getDouble("vip-sell-bonus." + i, 0) + Board.patenteBonus(p))));
            lore.add(sellAll(p) ? "§eClique: vende tudo (" + have + ")" : "§eClique: vende 1 pack");
            inv.addItem(icon(e.getKey(), "§a" + name(e.getKey()), lore));
        }
        if (inv.firstEmpty() == 0) inv.setItem(22, icon(Material.BARRIER, "§cVocê não tem nada daqui pra vender", List.of()));
        inv.setItem(BACK, icon(Material.ARROW, "§7Voltar", List.of()));
        inv.setItem(TOGGLE_CAT, toggle(p));
        inv.setItem(CAT_ALL, icon(Material.HOPPER, "§6§lVender tudo desta categoria", List.of("§7Vende tudo que você tem de " + cat)));
        p.openInventory(inv);
    }

    /** Vende do inventário: 1 pack (até o tamanho do pack) ou tudo; paga o preço do item mais o bônus do VIP. Devolve o pago. */
    static double sell(Player p, Material m, boolean all, boolean quiet) {
        int have = count(p, m), n = all ? have : Math.min(have, m.getMaxStackSize());
        if (n == 0) { if (!quiet) p.sendMessage("§cVocê não tem " + name(m) + " pra vender."); return 0; }
        p.getInventory().removeItem(new ItemStack(m, n));
        double paid = prices().getOrDefault(m, 0.0) * n * (1 + bonus(p));
        Se7ePlay.plugin.addBalance(p.getUniqueId(), paid);
        if (!quiet) p.sendMessage("§6[67Play] §fvocê vendeu " + n + " " + name(m) + " por " + Se7ePlay.money(paid) + "." + vipTag(p));
        Database.log("vender", p, n + "x " + m + " por " + paid);
        return paid;
    }

    static String vipTag(Player p) {
        int v = (int) Math.round(Se7ePlay.plugin.getConfig().getDouble("vip-sell-bonus." + Board.vipLevel(p), 0) * 100), pt = (int) Math.round(Board.patenteBonus(p) * 100);
        List<String> parts = new ArrayList<>();
        if (v > 0) parts.add(VIPS[Board.vipLevel(p)] + " +" + v + "%");
        if (pt > 0) parts.add("patente +" + pt + "%");
        return parts.isEmpty() ? "" : " §6(" + String.join(", ", parts) + ")";
    }

    /** /vender | /vender <categoria ou item> [pack|all] (pack é o padrão; na categoria vende cada item dela). */
    static boolean command(Player p, String[] a, boolean menu) {
        if (a.length == 0) return open(p);
        boolean all = a.length > 1 && (a[1].equalsIgnoreCase("all") || a[1].equalsIgnoreCase("tudo"));
        String key = a[0].toLowerCase().replace("minérios", "minerios");
        if (CATEGORIES.containsKey(key)) {
            double total = 0;
            for (Material m : prices(key).keySet()) total += sell(p, m, all, true);
            p.sendMessage(total > 0 ? "§6[67Play] §fvocê vendeu " + (all ? "tudo de " : "1 pack de cada item de ") + key + " por " + Se7ePlay.money(total) + "." + vipTag(p)
                    : "§cVocê não tem nada de " + key + " pra vender.");
            return true;
        }
        Material m = Material.matchMaterial(key);
        if (m == null || !prices().containsKey(m)) { p.sendMessage("§cUse: /vender <minerios|farms|blocos|item> <pack|all>  §7ex: /vender diamond all"); return true; }
        sell(p, m, all, false);
        return true;
    }

    /** Sugestões do TAB: categorias e itens, depois pack/all. */
    static List<String> complete(String[] a) {
        if (a.length == 1) {
            List<String> l = new ArrayList<>(CATEGORIES.keySet());
            prices().keySet().forEach(m -> l.add(m.name().toLowerCase()));
            return l.stream().filter(s -> s.startsWith(a[0].toLowerCase())).toList();
        }
        if (a.length == 2) return List.of("pack", "all").stream().filter(s -> s.startsWith(a[1].toLowerCase())).toList();
        return List.of();
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu menu) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory() || e.getCurrentItem() == null) return;
        int slot = e.getSlot();
        if (menu.cat() == null) { // categorias
            if (slot == TOGGLE_MAIN) { flip(p); open(p); return; }
            CATEGORIES.forEach((cat, ic) -> { if (ic == e.getCurrentItem().getType()) openCategory(p, cat); });
            return;
        }
        switch (slot) {
            case BACK -> open(p);
            case TOGGLE_CAT -> { flip(p); openCategory(p, menu.cat()); }
            case CAT_ALL -> { command(p, new String[]{menu.cat(), "all"}, false); openCategory(p, menu.cat()); }
            default -> {
                if (slot < 45 && prices(menu.cat()).containsKey(e.getCurrentItem().getType())) {
                    sell(p, e.getCurrentItem().getType(), sellAll(p), false);
                    openCategory(p, menu.cat());
                }
            }
        }
    }

    static void flip(Player p) {
        Se7ePlay.plugin.data.set("vender-tudo." + p.getUniqueId(), !sellAll(p));
        Se7ePlay.plugin.save();
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu || e.getInventory().getHolder() instanceof AutoMenu) e.setCancelled(true); }

    // ===================== ímã das picaretas VIP =====================

    static boolean vipPick(ItemStack it) { String id = Weapons.id(it); return id != null && id.startsWith("pic "); }

    static boolean magnetOn(Player p) { return Se7ePlay.plugin.data.getBoolean("ima." + p.getUniqueId() + ".on"); }

    static List<String> extra(Player p) { return Se7ePlay.plugin.data.getStringList("ima." + p.getUniqueId() + ".itens"); }

    /** Minério, o que o minério solta, bloco de minério e o que o jogador colocou no /ima add. */
    static boolean pulls(Player p, Material m) {
        String n = m.name();
        return n.endsWith("_ORE") || n.startsWith("RAW_") || n.equals("ANCIENT_DEBRIS") || n.equals("NETHERITE_SCRAP")
                || Set.of("COAL", "DIAMOND", "EMERALD", "LAPIS_LAZULI", "REDSTONE", "QUARTZ", "COAL_BLOCK", "IRON_BLOCK", "GOLD_BLOCK",
                "DIAMOND_BLOCK", "EMERALD_BLOCK", "LAPIS_BLOCK", "REDSTONE_BLOCK", "QUARTZ_BLOCK", "COPPER_BLOCK", "NETHERITE_BLOCK").contains(n)
                || extra(p).contains(n);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onToggle(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK || !vipPick(e.getItem())) return;
        Player p = e.getPlayer();
        boolean on = !magnetOn(p);
        Se7ePlay.plugin.data.set("ima." + p.getUniqueId() + ".on", on);
        Se7ePlay.plugin.save();
        p.sendActionBar(on ? "§a§lÍmã ligado §7(puxa o minério perto de você)" : "§c§lÍmã desligado");
    }

    /**
     * Ímã de verdade: a cada 2 ticks, o minério no chão num raio de 6 blocos de quem está com o ímã ligado (e a picareta
     * VIP na mão) voa até a pessoa, com uma faísca elétrica ligando a picareta ao item, e o jogo pega quando chega.
     */
    static void start() {
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!magnetOn(p) || !vipPick(p.getInventory().getItemInMainHand())) continue;
                org.bukkit.Location hand = p.getEyeLocation().subtract(0, 0.4, 0);
                for (org.bukkit.entity.Entity en : p.getNearbyEntities(6, 4, 6)) {
                    if (!(en instanceof Item drop) || Hub.isDisplay(drop) || !p.getUniqueId().toString().equals(owner(drop))
                            || !pulls(p, drop.getItemStack().getType())) continue; // só o que ele mesmo quebrou
                    org.bukkit.util.Vector to = hand.toVector().subtract(drop.getLocation().toVector());
                    double d = to.length();
                    if (d < 0.6) continue;
                    drop.setVelocity(to.normalize().multiply(Math.min(0.6, 0.15 + d * 0.08)));
                    for (double k = 0.5; k < d; k += 0.5) // o raio do ímã até o item
                        p.getWorld().spawnParticle(org.bukkit.Particle.ELECTRIC_SPARK, drop.getLocation().add(to.clone().multiply(k)), 1, 0.03, 0.03, 0.03, 0);
                }
            }
        }, 2, 2);
        // venda automática (VIP): a cada 2 s vende do inventário os itens que o jogador marcou
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!autoOn.contains(p.getUniqueId()) || Board.vipLevel(p) < 1) continue;
                double total = 0;
                for (Material m : autoItems(p)) total += sell(p, m, true, true);
                if (total > 0) p.sendActionBar("§a+" + Se7ePlay.money(total) + " §7vendido automaticamente" + vipTag(p));
            }
        }, 40, 40);
    }

    // ===================== venda automática (VIP) =====================

    /** Quem está com a venda automática ligada; só na memória: deslogou (ou o servidor reiniciou), desliga. */
    static final Set<UUID> autoOn = new HashSet<>();

    /** Itens que o jogador marcou pra venda automática (salvo); quem nunca mexeu começa com os minérios. */
    static Set<Material> autoItems(Player p) {
        String path = "autovender-itens." + p.getUniqueId();
        if (!Se7ePlay.plugin.data.contains(path)) return new LinkedHashSet<>(prices("minerios").keySet());
        Set<Material> s = new LinkedHashSet<>();
        for (String k : Se7ePlay.plugin.data.getStringList(path)) { Material m = Material.matchMaterial(k); if (m != null) s.add(m); }
        return s;
    }

    static void saveAutoItems(Player p, Set<Material> s) {
        Se7ePlay.plugin.data.set("autovender-itens." + p.getUniqueId(), s.stream().map(Material::name).toList());
        Se7ePlay.plugin.save();
    }

    /** cat null: o liga/desliga e as categorias; senão, os itens da categoria pra marcar. */
    record AutoMenu(String cat) implements InventoryHolder {
        public Inventory getInventory() { return null; }
    }

    static final int AUTO_POWER = 4, AUTO_ALL_ON = 48, AUTO_ALL_OFF = 50;

    /** /venderautomatico (só VIP) abre o menu; /venderautomatico on|off liga e desliga direto. */
    static boolean toggleAuto(Player p, String[] a) {
        if (Board.vipLevel(p) < 1) { p.sendMessage("§cA venda automática é só para VIP. §7/comprarvip"); return true; }
        if (a.length > 0 && (a[0].equalsIgnoreCase("on") || a[0].equalsIgnoreCase("off"))) { setAuto(p, a[0].equalsIgnoreCase("on")); return true; }
        openAuto(p);
        return true;
    }

    static void setAuto(Player p, boolean on) {
        if (on) autoOn.add(p.getUniqueId());
        else autoOn.remove(p.getUniqueId());
        p.sendMessage(on ? "§aVenda automática ligada §7(" + autoItems(p).size() + " itens marcados)" + vipTag(p) + "§7. Deslogou, desliga."
                : "§cVenda automática desligada.");
    }

    static void openAuto(Player p) {
        boolean on = autoOn.contains(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(new AutoMenu(null), 27, "§2§lVenda Automática");
        inv.setItem(AUTO_POWER, on ? icon(Material.LIME_DYE, "§a§lLIGADA", List.of("§7Vende sozinho, a cada 2 s, os itens marcados", "§eClique pra desligar"))
                : icon(Material.GRAY_DYE, "§c§lDESLIGADA", List.of("§7Deslogou, ela desliga sozinha", "§eClique pra ligar")));
        Set<Material> mine = autoItems(p);
        int slot = 11;
        for (var c : CATEGORIES.entrySet()) {
            long n = prices(c.getKey()).keySet().stream().filter(mine::contains).count();
            inv.setItem(slot, icon(c.getValue(), "§a§l" + Se7ePlay.titleCase(c.getKey().replace("minerios", "minérios")),
                    List.of("§7Marcados: §f" + n + "§7/" + prices(c.getKey()).size(), "§eClique pra escolher os itens")));
            slot += 2;
        }
        p.openInventory(inv);
    }

    static void openAutoCategory(Player p, String cat) {
        Inventory inv = Bukkit.createInventory(new AutoMenu(cat), 54, "§2§lVenda Automática §8" + cat);
        Set<Material> mine = autoItems(p);
        for (Material m : prices(cat).keySet()) {
            if (inv.firstEmpty() < 0 || inv.firstEmpty() >= 45) break;
            boolean marked = mine.contains(m);
            ItemStack ic = icon(m, (marked ? "§a" : "§7") + name(m), List.of(marked ? "§a✔ Vende sozinho" : "§c✘ Não vende", "§eClique pra trocar"));
            if (marked) { ItemMeta im = ic.getItemMeta(); im.setEnchantmentGlintOverride(true); ic.setItemMeta(im); }
            inv.addItem(ic);
        }
        inv.setItem(BACK, icon(Material.ARROW, "§7Voltar", List.of()));
        inv.setItem(AUTO_ALL_ON, icon(Material.LIME_CONCRETE, "§a§lMarcar todos", List.of("§7Todos desta categoria")));
        inv.setItem(AUTO_ALL_OFF, icon(Material.RED_CONCRETE, "§c§lDesmarcar todos", List.of("§7Todos desta categoria")));
        p.openInventory(inv);
    }

    @EventHandler
    public void onAutoClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof AutoMenu menu) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory() || e.getCurrentItem() == null) return;
        int slot = e.getSlot();
        if (menu.cat() == null) {
            if (slot == AUTO_POWER) { setAuto(p, !autoOn.contains(p.getUniqueId())); openAuto(p); return; }
            CATEGORIES.forEach((cat, ic) -> { if (ic == e.getCurrentItem().getType()) openAutoCategory(p, cat); });
            return;
        }
        Set<Material> mine = autoItems(p);
        switch (slot) {
            case BACK -> { openAuto(p); return; }
            case AUTO_ALL_ON -> mine.addAll(prices(menu.cat()).keySet());
            case AUTO_ALL_OFF -> mine.removeAll(prices(menu.cat()).keySet());
            default -> {
                Material m = e.getCurrentItem().getType();
                if (slot >= 45 || !prices(menu.cat()).containsKey(m)) return;
                if (!mine.remove(m)) mine.add(m);
            }
        }
        saveAutoItems(p, mine);
        openAutoCategory(p, menu.cat());
    }

    @EventHandler
    public void onQuitAuto(PlayerQuitEvent e) { autoOn.remove(e.getPlayer().getUniqueId()); } // deslogou: venda automática desliga

    static final org.bukkit.NamespacedKey OWNER = new org.bukkit.NamespacedKey("se7e", "quebrou");

    /** Quem quebrou o bloco que soltou esse item (o ímã só puxa o que é dele). */
    static String owner(org.bukkit.entity.Entity e) { return e.getPersistentDataContainer().get(OWNER, org.bukkit.persistence.PersistentDataType.STRING); }

    @EventHandler(ignoreCancelled = true)
    public void onDrops(BlockDropItemEvent e) {
        for (Item i : e.getItems()) i.getPersistentDataContainer().set(OWNER, org.bukkit.persistence.PersistentDataType.STRING, e.getPlayer().getUniqueId().toString());
    }

    /** Ímã de XP: com o ímã ligado, o XP do bloco quebrado vai direto pro jogador (e conserta com o Remendo). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakXp(BlockBreakEvent e) {
        Player p = e.getPlayer();
        int xp = e.getExpToDrop();
        if (xp <= 0 || !magnetOn(p) || !vipPick(p.getInventory().getItemInMainHand())) return;
        e.setExpToDrop(0);
        p.giveExp(xp, true);
        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.3f, 1.4f);
    }

    /** /ima [add|remove <item>]: o que mais o ímã puxa (além de minério). */
    static boolean command(Player p, String[] a) {
        List<String> l = new ArrayList<>(extra(p));
        if (a.length >= 2 && (a[0].equalsIgnoreCase("add") || a[0].equalsIgnoreCase("remove"))) {
            Material m = Material.matchMaterial(String.join("_", Arrays.copyOfRange(a, 1, a.length)));
            if (m == null || !m.isItem()) { p.sendMessage("§cItem não existe. Ex: §f/ima add cobblestone"); return true; }
            if (a[0].equalsIgnoreCase("add")) { if (!l.contains(m.name())) l.add(m.name()); } else l.remove(m.name());
            Se7ePlay.plugin.data.set("ima." + p.getUniqueId() + ".itens", l);
            Se7ePlay.plugin.save();
        }
        p.sendMessage("§6Ímã " + (magnetOn(p) ? "§aligado" : "§cdesligado") + " §7(botão direito com a picareta VIP liga/desliga)");
        p.sendMessage("§7Puxa: minério e bloco de minério" + (l.isEmpty() ? "" : " + §f" + String.join(", ", l)));
        p.sendMessage("§7/ima add <item>  |  /ima remove <item>");
        return true;
    }
}
