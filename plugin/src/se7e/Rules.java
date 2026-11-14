package se7e;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Regras do servidor que não são de lugar nenhum:
 * - itens proibidos (pérola do fim, TNT e barco): não usa, não coloca, não crafta, não pega do chão e some do inventário;
 * - mobs de spawner (nas plots) empilham: um só, parado no lugar, com "Zumbi x12" em cima; matou, sobra x11;
 * - item no chão empilha: uma entidade só com "Lapis Lazuli x9999" em cima (menos lag); quem pega leva o que couber;
 * - quem morre (ou desloga em combate) solta um baú só com tudo dentro, "Itens de Fulano (12)"; quem pega leva o que couber.
 */
final class Rules implements Listener {
    static final Set<Material> BANNED = EnumSet.of(Material.ENDER_PEARL, Material.TNT, Material.TNT_MINECART);
    static { // barco e jangada (todas as madeiras, com e sem baú) também
        for (Material m : Material.values()) if (!m.isLegacy() && (m.name().endsWith("_BOAT") || m.name().endsWith("_RAFT"))) BANNED.add(m);
    }

    static boolean banned(ItemStack it) { return it != null && BANNED.contains(it.getType()); }

    /** Tira os itens proibidos; avisa se tirou algum. */
    static void purge(Player p, Inventory... invs) {
        boolean removed = false;
        for (Inventory inv : invs)
            for (Material m : BANNED)
                if (inv.contains(m)) { inv.remove(m); removed = true; }
        if (removed) p.sendMessage("§cPérola do fim, TNT e barco são proibidos no servidor e foram removidos.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { purge(e.getPlayer(), e.getPlayer().getInventory(), e.getPlayer().getEnderChest()); }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        if (!banned(e.getItem())) return;
        e.setCancelled(true);
        purge(e.getPlayer(), e.getPlayer().getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!banned(e.getItemInHand())) return;
        e.setCancelled(true);
        purge(e.getPlayer(), e.getPlayer().getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!banned(e.getItem().getItemStack())) return;
        e.setCancelled(true);
        e.getItem().remove();
    }

    // ===================== itens no chão empilhados =====================

    /**
     * A cada 1 s junta itens iguais (e do mesmo dono, pro ímã) a até 1,5 bloco um do outro numa entidade só. Pega o que
     * o jogo não junta: item que não empilha (sopa, espada...) e o que caiu longe do primeiro.
     */
    static void start() {
        org.bukkit.Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            for (org.bukkit.World w : org.bukkit.Bukkit.getWorlds()) {
                // nomes soltos (o item sumiu) saem; baú e pilha sem nome (reinício, item antigo) ganham o nome de perto
                for (TextDisplay d : w.getEntitiesByClass(TextDisplay.class))
                    if (d.getPersistentDataContainer().has(LABEL) && d.getVehicle() == null) d.remove();
                for (Item it : w.getEntitiesByClass(Item.class))
                    if (it.isValid() && !Hub.isDisplay(it) && it.getCustomName() != null && (isBag(it) || qtd(it) > 1) && it.getPassengers().isEmpty()) label(it, it.getCustomName());
                // baús de quem morreu caídos um do lado do outro (até 2 blocos) viram um baú só
                for (Item it : w.getEntitiesByClass(Item.class)) {
                    if (!it.isValid() || !isBag(it)) continue;
                    for (Entity n : it.getNearbyEntities(2, 2, 2))
                        if (n instanceof Item o && o != it && o.isValid() && isBag(o)) mergeBags(it, o);
                }
            }
            for (org.bukkit.World w : org.bukkit.Bukkit.getWorlds())
                for (Item it : w.getEntitiesByClass(Item.class)) {
                    if (!it.isValid() || Hub.isDisplay(it) || isBag(it)) continue;
                    for (Entity n : it.getNearbyEntities(1.5, 1.5, 1.5))
                        if (n instanceof Item o && o.isValid() && !Hub.isDisplay(o) && !isBag(o) && o.getItemStack().isSimilar(it.getItemStack())
                                && java.util.Objects.equals(Vender.owner(o), Vender.owner(it))) {
                            setQtd(it, qtd(it) + qtd(o));
                            o.remove();
                        }
                }
        }, 20, 20);
    }

    /** Mina PvP com mais de pvp-max-ground-items (1000) itens no chão (baús de quem morreu e drops): limpa tudo de lá. */
    static void pvpGroundLimit() {
        org.bukkit.Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            int max = Se7ePlay.plugin.getConfig().getInt("pvp-max-ground-items", 1000);
            java.util.List<Item> l = new java.util.ArrayList<>();
            for (org.bukkit.World w : org.bukkit.Bukkit.getWorlds())
                for (Item it : w.getEntitiesByClass(Item.class)) {
                    if (Hub.isDisplay(it)) continue;
                    Hub.Area a = Hub.areaAt(it.getLocation());
                    if (a != null && a.id().equals("campo-pvp")) l.add(it);
                }
            if (l.size() <= max) return;
            l.forEach(Entity::remove);
            org.bukkit.Bukkit.broadcastMessage("§6[67Play] §fA Mina PvP tinha " + l.size() + " itens no chão e foi limpa.");
        }, 200, 200);
    }

    static final NamespacedKey QTD = new NamespacedKey("se7e", "qtd");

    /** Quantos itens essa entidade representa (o ItemStack dela só mostra até 64). */
    static int qtd(Item i) { return i.getPersistentDataContainer().getOrDefault(QTD, PersistentDataType.INTEGER, i.getItemStack().getAmount()); }

    static void setQtd(Item i, int n) {
        i.getPersistentDataContainer().set(QTD, PersistentDataType.INTEGER, n);
        ItemStack st = i.getItemStack();
        st.setAmount(Math.max(1, Math.min(n, st.getMaxStackSize())));
        i.setItemStack(st);
        String name = "§e" + org.bukkit.ChatColor.stripColor(Se7ePlay.displayName(st)) + " §fx" + n;
        if (n > 1) label(i, name);
        else { i.setCustomName(name); i.setCustomNameVisible(false); unlabel(i); }
    }

    static final NamespacedKey LABEL = new NamespacedKey("se7e", "rotulo");

    /**
     * Nome do item no chão (quantidade, baú de quem morreu): texto flutuando montado nele que só aparece pra quem está
     * a uns 8 blocos. Com o nome normal do item aparecendo de longe, o campo de PvP virava um monte de nomes.
     */
    static void label(Item i, String text) {
        i.setCustomName(text); // fica guardado (o baú lê o dono daqui), só não aparece
        i.setCustomNameVisible(false);
        for (Entity p : i.getPassengers())
            if (p instanceof TextDisplay d && d.getPersistentDataContainer().has(LABEL)) { if (!text.equals(d.getText())) d.setText(text); return; }
        i.getWorld().spawn(i.getLocation(), TextDisplay.class, d -> {
            d.getPersistentDataContainer().set(LABEL, PersistentDataType.BYTE, (byte) 1);
            d.setText(text);
            d.setBillboard(Display.Billboard.CENTER);
            d.setViewRange(0.125f); // 1 = 64 blocos: uns 8 blocos
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, 0.3f, 0), new org.joml.AxisAngle4f(),
                    new org.joml.Vector3f(0.6f, 0.6f, 0.6f), new org.joml.AxisAngle4f()));
            d.setPersistent(false); // some no reinício; o start() põe de novo
            i.addPassenger(d);
        });
    }

    static void unlabel(Entity i) {
        for (Entity p : i.getPassengers()) if (p instanceof TextDisplay d && d.getPersistentDataContainer().has(LABEL)) d.remove();
    }

    /**
     * Item saiu do mundo (pegaram, juntou, sumiu): o nome dele vai junto, no tick seguinte. Na hora não dá: quando o
     * chunk descarrega o jogo não deixa tirar nada (e o nome, que não é salvo, já some sozinho com ele).
     */
    @EventHandler
    public void onItemGone(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent e) {
        if (!(e.getEntity() instanceof Item i)) return;
        java.util.List<Entity> labels = i.getPassengers().stream().filter(p -> p instanceof TextDisplay d && d.getPersistentDataContainer().has(LABEL)).toList();
        if (!labels.isEmpty()) org.bukkit.Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> labels.forEach(l -> { if (l.isValid()) l.remove(); }));
    }

    // ===================== baú dos itens de quem morreu =====================

    static final NamespacedKey BAG = new NamespacedKey("se7e", "bau");

    static boolean isBag(Entity e) { return e.getPersistentDataContainer().has(BAG, PersistentDataType.BYTE_ARRAY); }

    /** Uma entidade só (um baú no chão) com todos os itens dentro, em vez de um monte de itens espalhados. */
    static void dropBag(org.bukkit.Location l, java.util.List<ItemStack> items, String owner) {
        items.removeIf(i -> i == null || i.getType().isAir());
        if (items.isEmpty()) return;
        l.getWorld().dropItem(l, new ItemStack(Material.CHEST), b -> {
            b.getPersistentDataContainer().set(BAG, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(items));
            b.setVelocity(new org.bukkit.util.Vector());
            org.bukkit.Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> { // depois de entrar no mundo (pra montar o nome nele)
                if (b.isValid()) label(b, "§eItens de " + owner + " §f(" + items.stream().mapToInt(ItemStack::getAmount).sum() + ")");
            });
        });
    }

    static java.util.List<ItemStack> bagItems(Item b) {
        java.util.List<ItemStack> l = new java.util.ArrayList<>();
        for (ItemStack it : ItemStack.deserializeItemsFromBytes(b.getPersistentDataContainer().get(BAG, PersistentDataType.BYTE_ARRAY))) if (it != null) l.add(it);
        return l;
    }

    static String bagOwner(Item b) {
        return b.getCustomName() == null ? "?" : org.bukkit.ChatColor.stripColor(b.getCustomName()).replaceAll("^Itens de (\\S+).*", "$1");
    }

    /** Junta o baú o no baú b: os itens dos dois e o nome (de um dono só, ou "vários"). */
    static void mergeBags(Item b, Item o) {
        java.util.List<ItemStack> items = bagItems(b);
        items.addAll(bagItems(o));
        String owner = bagOwner(b).equals(bagOwner(o)) ? bagOwner(b) : "vários";
        o.remove();
        b.getPersistentDataContainer().set(BAG, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(items));
        label(b, "§eItens de " + owner + " §f(" + items.stream().mapToInt(ItemStack::getAmount).sum() + ")");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeathBag(PlayerDeathEvent e) {
        if (e.getKeepInventory() || e.getDrops().isEmpty()) return;
        java.util.List<ItemStack> items = new java.util.ArrayList<>(e.getDrops());
        e.getDrops().clear();
        dropBag(e.getEntity().getLocation(), items, e.getEntity().getName());
    }

    /** Pegou o baú: leva o que couber; o resto fica no baú (com a contagem nova). Mob e funil não pegam. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickupBag(EntityPickupItemEvent e) {
        Item b = e.getItem();
        if (!isBag(b)) return;
        e.setCancelled(true);
        if (!(e.getEntity() instanceof Player p)) return;
        java.util.List<ItemStack> left = new java.util.ArrayList<>();
        for (ItemStack it : ItemStack.deserializeItemsFromBytes(b.getPersistentDataContainer().get(BAG, PersistentDataType.BYTE_ARRAY)))
            if (it != null) left.addAll(p.getInventory().addItem(it).values());
        p.playPickupItemAnimation(b, 1);
        b.remove();
        String owner = b.getCustomName() == null ? p.getName() : bagOwner(b);
        if (!left.isEmpty()) { dropBag(b.getLocation(), left, owner); p.sendMessage("§eSeu inventário encheu: o resto ficou no baú."); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopperBag(InventoryPickupItemEvent e) { if (isBag(e.getItem())) e.setCancelled(true); }

    /** Caiu item perto de um igual: soma nele em vez de criar outra entidade. */
    @EventHandler(ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent e) {
        Item it = e.getEntity();
        if (Hub.isDisplay(it) || isBag(it)) return; // vitrine da loja e baú de quem morreu
        for (Entity n : it.getNearbyEntities(1.5, 1, 1.5))
            if (n instanceof Item o && o.isValid() && !Hub.isDisplay(o) && !isBag(o) && o.getItemStack().isSimilar(it.getItemStack())
                    && java.util.Objects.equals(Vender.owner(o), Vender.owner(it))) { // não mistura o que cada um quebrou (ímã)
                setQtd(o, qtd(o) + it.getItemStack().getAmount());
                e.setCancelled(true);
                return;
            }
        setQtd(it, it.getItemStack().getAmount());
    }

    /** O jogo junta itens iguais até 64; aqui junta a quantidade toda numa entidade. */
    @EventHandler(ignoreCancelled = true)
    public void onItemMerge(ItemMergeEvent e) {
        if (Hub.isDisplay(e.getEntity()) || Hub.isDisplay(e.getTarget()) || isBag(e.getEntity()) || isBag(e.getTarget())
                || !java.util.Objects.equals(Vender.owner(e.getEntity()), Vender.owner(e.getTarget()))) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        setQtd(e.getTarget(), qtd(e.getTarget()) + qtd(e.getEntity()));
        e.getEntity().remove();
    }

    /** Pegou uma pilha maior que 64: leva o que couber no inventário e o resto continua no chão. Mob não pega pilha. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickupStack(EntityPickupItemEvent e) {
        Item it = e.getItem();
        int n = qtd(it);
        if (n <= it.getItemStack().getAmount()) return; // pilha normal: o jogo pega
        e.setCancelled(true);
        if (!(e.getEntity() instanceof Player p)) return;
        int taken = give(p.getInventory(), it.getItemStack(), n);
        if (taken == 0) return;
        p.playPickupItemAnimation(it, Math.min(taken, 64));
        if (taken >= n) it.remove();
        else setQtd(it, n - taken);
    }

    /** Funil da farm puxando uma pilha: leva o que couber. */
    @EventHandler(ignoreCancelled = true)
    public void onHopperStack(InventoryPickupItemEvent e) {
        Item it = e.getItem();
        int n = qtd(it);
        if (n <= it.getItemStack().getAmount() || Hub.isDisplay(it)) return;
        e.setCancelled(true);
        int taken = give(e.getInventory(), it.getItemStack(), Math.min(n, it.getItemStack().getMaxStackSize()));
        if (taken >= n) it.remove();
        else if (taken > 0) setQtd(it, n - taken);
    }

    /** Põe até n do item no inventário, de pack em pack; devolve quantos couberam. */
    static int give(Inventory inv, ItemStack base, int n) {
        int left = n;
        while (left > 0) {
            ItemStack g = base.clone();
            g.setAmount(Math.min(left, base.getMaxStackSize()));
            int notFit = inv.addItem(g).values().stream().mapToInt(ItemStack::getAmount).sum();
            left -= g.getAmount() - notFit;
            if (notFit > 0) break;
        }
        return n - left;
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) { if (banned(e.getInventory().getResult())) e.getInventory().setResult(null); }

    // ===================== mobs de spawner empilhados =====================

    static final NamespacedKey STACK = new NamespacedKey("se7e", "stack");
    static final int MAX_STACK = 1000;
    static final Map<EntityType, String> NAMES = Map.of(EntityType.ZOMBIE, "Zumbi", EntityType.SKELETON, "Esqueleto", EntityType.SPIDER, "Aranha",
            EntityType.CAVE_SPIDER, "Aranha Da Caverna", EntityType.CREEPER, "Creeper", EntityType.BLAZE, "Blaze", EntityType.PIG, "Porco");

    static int count(Entity e) { return e.getPersistentDataContainer().getOrDefault(STACK, PersistentDataType.INTEGER, 0); }

    /** Marca o mob como pilha de n: parado (sem IA), não some longe do jogador e com o nome e a quantidade em cima. */
    static void setStack(LivingEntity m, int n) {
        m.getPersistentDataContainer().set(STACK, PersistentDataType.INTEGER, n);
        m.setAI(false);
        m.setRemoveWhenFarAway(false);
        m.setPersistent(true);
        m.setCustomName("§e" + NAMES.getOrDefault(m.getType(), Se7ePlay.titleCase(m.getType().name().replace('_', ' '))) + " §fx" + n);
        m.setCustomNameVisible(true);
    }

    /** O spawner soltou um mob: se já tem a pilha dele ali perto, soma nela; senão este vira a pilha. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawner(SpawnerSpawnEvent e) {
        if (!(e.getEntity() instanceof LivingEntity mob) || !mob.getWorld().getName().equals(Plots.WORLD)) return;
        var loc = e.getSpawner() != null ? e.getSpawner().getLocation().add(0.5, 0, 0.5) : mob.getLocation();
        for (Entity near : mob.getWorld().getNearbyEntities(loc, 6, 4, 6, n -> n.getType() == mob.getType() && count(n) > 0)) {
            int n = count(near);
            if (n >= MAX_STACK) continue;
            setStack((LivingEntity) near, n + 1);
            e.setCancelled(true);
            return;
        }
        setStack(mob, 1);
    }

    /** Matou um da pilha: cai o drop de um e a pilha continua no mesmo lugar com um a menos. */
    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        LivingEntity m = e.getEntity();
        int n = count(m);
        if (n <= 1) return;
        m.getWorld().spawn(m.getLocation(), m.getType().getEntityClass().asSubclass(LivingEntity.class), next -> setStack(next, n - 1));
    }

    /** Spawner nasce até de dia: zumbi e esqueleto da pilha não pegam fogo no sol. */
    @EventHandler(ignoreCancelled = true)
    public void onSun(EntityCombustEvent e) {
        if (!(e instanceof EntityCombustByEntityEvent) && !(e instanceof EntityCombustByBlockEvent) && count(e.getEntity()) > 0) e.setCancelled(true);
    }
}
