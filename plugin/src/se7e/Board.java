package se7e;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.scoreboard.*;

import java.util.*;

/**
 * Cargos (Dono/Admin/Mod/VIP/Membro) com prefixo no TAB, no nick e no chat,
 * e o placar lateral que alterna "Top 5" (money) e "Stats" (kills/deaths), como no Se7ePlay.
 */
final class Board {
    static final Map<UUID, PermissionAttachment> perms = new HashMap<>();
    static boolean showTop = true;

    static ConfigurationSection ranks() { return Se7ePlay.plugin.getConfig().getConfigurationSection("ranks"); }

    /** Cargo salvo; OP sem cargo vira Dono. */
    static String rank(OfflinePlayer p) {
        String r = Se7ePlay.plugin.data.getString("ranks." + p.getUniqueId());
        if (r != null && ranks().contains(r)) return r;
        return p.isOp() ? "dono" : "membro";
    }

    static boolean isStaff(Player p) { return p.isOp() || ranks().getBoolean(rank(p) + ".staff"); }

    static String prefix(Player p) { return Se7ePlay.color(ranks().getString(rank(p) + ".prefix")); }

    /** Cor do nick = última cor do prefixo. */
    static ChatColor nameColor(String prefix) {
        ChatColor c = ChatColor.WHITE;
        for (int i = prefix.length() - 2; i >= 0; i--)
            if (prefix.charAt(i) == '§' && ChatColor.getByChar(prefix.charAt(i + 1)) != null && ChatColor.getByChar(prefix.charAt(i + 1)).isColor()) {
                c = ChatColor.getByChar(prefix.charAt(i + 1));
                break;
            }
        return c;
    }

    static void setRank(OfflinePlayer p, String rank) {
        Se7ePlay.plugin.data.set("ranks." + p.getUniqueId(), rank);
        Se7ePlay.plugin.save();
        if (p instanceof Player online) apply(online);
        refreshAll();
    }

    /** Nível do VIP (0 = não é VIP; Bronze 1, Prata 2, Ouro 3, Diamante 4). */
    static int vipLevel(OfflinePlayer p) { return ranks().getInt(rank(p) + ".vip-level"); }

    static boolean isVipRank(String rank) { return ranks().getInt(rank + ".vip-level") > 0; }

    static String vipName(int level) {
        for (String r : ranks().getKeys(false))
            if (ranks().getInt(r + ".vip-level") == level) return Se7ePlay.color(ranks().getString(r + ".prefix")).trim();
        return "VIP";
    }

    /**
     * Dá dias de VIP (não existe VIP permanente). Mesmo VIP soma os dias; outro VIP troca e conta do zero.
     */
    static void giveVip(OfflinePlayer target, String rank, int days) {
        var data = Se7ePlay.plugin.data;
        String key = "vip-expire." + target.getUniqueId();
        long base = rank(target).equals(rank) ? Math.max(System.currentTimeMillis(), data.getLong(key)) : System.currentTimeMillis();
        data.set(key, base + Math.max(1, days) * 86_400_000L);
        setRank(target, rank);
        if (target.getPlayer() != null)
            target.getPlayer().sendMessage("§6Você agora é " + Se7ePlay.color(ranks().getString(rank + ".prefix")) + "§6por " + days + " dias! Obrigado!");
    }

    /** Permissão de admin para Dono/Admin (Mod só passa pela proteção, não usa comandos de admin). */
    static void apply(Player p) {
        PermissionAttachment old = perms.remove(p.getUniqueId());
        if (old != null) p.removeAttachment(old);
        // permissões extras do cargo (ex.: VIP ganha o WorldEdit, que só funciona dentro da plot dele)
        List<String> extra = new ArrayList<>(ranks().getStringList(rank(p) + ".permissions"));
        if (ranks().getBoolean(rank(p) + ".admin")) extra.add("se7e.admin");
        if (!extra.isEmpty()) {
            PermissionAttachment a = p.addAttachment(Se7ePlay.plugin);
            extra.forEach(perm -> a.setPermission(perm, true));
            perms.put(p.getUniqueId(), a);
        }
        p.updateCommands();
    }

    static void quit(Player p) { perms.remove(p.getUniqueId()); }

    /** Cada jogador tem o próprio placar (pro "Stats" ser dele), com os times de cargo replicados. */
    static void refreshAll() {
        List<String> order = new ArrayList<>(ranks().getKeys(false));
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Scoreboard b = viewer.getScoreboard();
            if (b == Bukkit.getScoreboardManager().getMainScoreboard()) {
                b = Bukkit.getScoreboardManager().getNewScoreboard();
                viewer.setScoreboard(b);
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                String r = rank(p), name = order.indexOf(r) + r; // nome do time ordena o TAB
                Team t = b.getTeam(name);
                if (t == null) {
                    t = b.registerNewTeam(name);
                    String prefix = Se7ePlay.color(ranks().getString(r + ".prefix"));
                    t.setPrefix(prefix);
                    t.setColor(nameColor(prefix));
                }
                if (!t.hasEntry(p.getName())) t.addEntry(p.getName());
            }
            if (b.getObjective("health") == null)
                b.registerNewObjective("health", Criteria.HEALTH, "§cHealth").setDisplaySlot(DisplaySlot.BELOW_NAME);
            sidebar(viewer, b);
        }
    }

    static void sidebar(Player viewer, Scoreboard b) {
        Objective old = b.getObjective("side");
        if (old != null) old.unregister();
        Se7ePlay pl = Se7ePlay.plugin;
        if (showTop) {
            Objective o = b.registerNewObjective("side", Criteria.DUMMY, "§a§lTop 5");
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            var section = pl.data.getConfigurationSection("balance");
            if (section == null) return;
            section.getKeys(false).stream()
                    .sorted((x, y) -> Double.compare(section.getDouble(y), section.getDouble(x))).limit(5)
                    .forEach(k -> {
                        String n = Bukkit.getOfflinePlayer(UUID.fromString(k)).getName();
                        if (n != null) o.getScore("§f" + n).setScore((int) section.getDouble(k));
                    });
        } else {
            Objective o = b.registerNewObjective("side", Criteria.DUMMY, "§e§lStats");
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            UUID u = viewer.getUniqueId();
            o.getScore("§fKills").setScore(pl.data.getInt("stats." + u + ".kills"));
            o.getScore("§fDeaths").setScore(pl.data.getInt("stats." + u + ".deaths"));
            o.getScore("§fMoney").setScore((int) pl.balance(u));
        }
    }

    // ===================== RANKUP (minas) =====================

    static List<Map<?, ?>> rankups() { return Se7ePlay.plugin.getConfig().getMapList("rankup"); }

    static int rankupIndex(String id) {
        List<Map<?, ?>> l = rankups();
        for (int i = 0; i < l.size(); i++) if (String.valueOf(l.get(i).get("id")).equalsIgnoreCase(id)) return i;
        return 0;
    }

    static int rankupIndex(OfflinePlayer p) { return Math.min(Se7ePlay.plugin.data.getInt("rankup." + p.getUniqueId()), rankups().size() - 1); }

    static String rankupName(int i) { return Se7ePlay.color(String.valueOf(rankups().get(i).get("name"))); }

    static double rankupPrice(int i) { return ((Number) rankups().get(i).get("price")).doubleValue(); }

    static boolean cmdRankup(Player p) {
        int next = rankupIndex(p) + 1;
        if (next >= rankups().size()) { p.sendMessage("§aVocê já está no rank máximo!"); return true; }
        double price = rankupPrice(next);
        if (Se7ePlay.plugin.balance(p.getUniqueId()) < price) {
            p.sendMessage("§cVocê precisa de " + Se7ePlay.money(price) + " para upar para " + rankupName(next) + "§c.");
            return true;
        }
        Se7ePlay.plugin.addBalance(p.getUniqueId(), -price);
        Se7ePlay.plugin.data.set("rankup." + p.getUniqueId(), next);
        Se7ePlay.plugin.save();
        Bukkit.broadcastMessage("§6" + p.getName() + " upou para " + rankupName(next) + "§6!");
        Database.log("rankup", p, rankups().get(next).get("id") + " por " + price);
        return true;
    }

    static boolean cmdRanks(Player p) {
        p.sendMessage("§6===== §eRanks §6=====");
        int mine = rankupIndex(p);
        for (int i = 0; i < rankups().size(); i++)
            p.sendMessage((i == mine ? "§a> " : "§7  ") + rankupName(i) + " §7- " + (i == 0 ? "inicial" : Se7ePlay.money(rankupPrice(i))));
        p.sendMessage("§7Use /rankup para subir. Mina de Lapis pede o rank " + rankupName(rankupIndex("lapis")) + "§7.");
        return true;
    }

    /** A cada 10 s troca entre Top 5 e Stats. */
    static void start() {
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            showTop = !showTop;
            refreshAll();
        }, 200, 200);
    }
}
