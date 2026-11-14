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
 * e a HUD do lado direito (placar lateral) de cada jogador; /hud esconde.
 */
final class Board {
    static final Map<UUID, PermissionAttachment> perms = new HashMap<>();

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
        boolean wasStaff = ranks().getBoolean(rank(p) + ".staff"), isStaff = ranks().getBoolean(rank + ".staff");
        Se7ePlay.plugin.data.set("ranks." + p.getUniqueId(), rank);
        if (wasStaff || isStaff) Builder.refreshStaffWall(); // mural da staff no spawn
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

    static void quit(Player p) {
        perms.remove(p.getUniqueId());
    }

    /** Bônus de venda da patente: patente-sell-bonus por patente acima de Recruta. */
    static double patenteBonus(OfflinePlayer p) { return rankupIndex(p) * Se7ePlay.plugin.getConfig().getDouble("patente-sell-bonus", 0.02); }


    /** Cada jogador tem o próprio placar (pro "Stats" ser dele), com os times de cargo replicados. */
    static void refreshAll() {
        // TAB: [TAG do clan] antes do cargo e do nick, com a cor do clan
        for (Player p : Bukkit.getOnlinePlayers()) {
            String prefix = prefix(p), name = prefix + Clans.chatTag(p) + nameColor(prefix) + p.getName(); // [TAG] do clan colado no nick
            if (!name.equals(p.getPlayerListName())) p.setPlayerListName(name);
        }
        List<String> order = new ArrayList<>(ranks().getKeys(false));
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Scoreboard b = viewer.getScoreboard();
            if (b == Bukkit.getScoreboardManager().getMainScoreboard()) {
                b = Bukkit.getScoreboardManager().getNewScoreboard();
                viewer.setScoreboard(b);
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                // um time por jogador: o prefixo leva o cargo e a [TAG] do clan colada no nick (em cima da cabeça); o nome ordena o TAB
                String r = rank(p), name = String.format("%02d", order.indexOf(r)) + p.getName();
                String rankPrefix = Se7ePlay.color(ranks().getString(r + ".prefix")), prefix = rankPrefix + Clans.chatTag(p);
                Team t = b.getTeam(name);
                if (t == null) t = b.registerNewTeam(name);
                if (!prefix.equals(t.getPrefix())) { t.setPrefix(prefix); t.setColor(nameColor(rankPrefix)); } // cor do nick: a do cargo
                if (!t.hasEntry(p.getName())) t.addEntry(p.getName());
            }
            for (Team t : new ArrayList<>(b.getTeams())) if (t.getEntries().isEmpty()) t.unregister(); // de quem saiu ou trocou de cargo
            if (b.getObjective("health") == null)
                b.registerNewObjective("health", Criteria.HEALTH, "§cHealth").setDisplaySlot(DisplaySlot.BELOW_NAME);
            sidebar(viewer, b);
        }
    }

    /**
     * HUD: cargo, patente, money (igual ao /money), kills e mortes, clan e online. Cada linha é um placar fixo com o
     * texto por cima, então ela muda no lugar, sem piscar. Desligada pelo /hud (fica salvo), some.
     */
    static void sidebar(Player viewer, Scoreboard b) {
        Objective o = b.getObjective("side");
        if (Se7ePlay.plugin.data.getBoolean("hud-off." + viewer.getUniqueId())) { if (o != null) o.unregister(); return; }
        if (o == null) {
            o = b.registerNewObjective("side", Criteria.DUMMY, "§6§l67§e§lPLAY");
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(io.papermc.paper.scoreboard.numbers.NumberFormat.blank());
        }
        List<String> lines = hud(viewer);
        for (int i = 0; i < 15; i++) {
            String entry = "§" + Integer.toHexString(i); // invisível: o que aparece é o texto da linha
            if (i >= lines.size()) { b.resetScores(entry); continue; }
            Score s = o.getScore(entry);
            var text = net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(lines.get(i));
            if (s.getScore() != lines.size() - i || !s.isScoreSet()) s.setScore(lines.size() - i);
            if (!text.equals(s.customName())) s.customName(text);
        }
    }

    static List<String> hud(Player p) {
        Se7ePlay pl = Se7ePlay.plugin;
        UUID u = p.getUniqueId();
        int k = pl.data.getInt("stats." + u + ".kills"), d = pl.data.getInt("stats." + u + ".deaths");
        String clan = Clans.clanOf(p);
        return List.of(
                "§7Farme a sua §6§lAURA",
                " ",
                "§fCargo: " + prefix(p).trim(),
                "§fPatente: " + rankupName(rankupIndex(p)),
                "§fMoney: §a" + Se7ePlay.money(pl.balance(u)),
                " ",
                "§fKills: §a" + k + "  §fMortes: §c" + d,
                "§fK/D: §e" + String.format(Locale.ROOT, "%.2f", d == 0 ? k : (double) k / d),
                "§fClan: " + (clan == null ? "§7nenhum" : Clans.tag(clan)),
                " ",
                "§fOnline: §a" + Bukkit.getOnlinePlayers().size() + "§7/" + Bukkit.getMaxPlayers(),
                " ",
                "§8/hud esconde o placar");
    }

    static boolean cmdHud(Player p) {
        String key = "hud-off." + p.getUniqueId();
        boolean off = !Se7ePlay.plugin.data.getBoolean(key);
        Se7ePlay.plugin.data.set(key, off ? true : null);
        Se7ePlay.plugin.save();
        sidebar(p, p.getScoreboard());
        p.sendMessage(off ? "§7HUD desligada. Digite §f/hud §7pra ligar de novo." : "§aHUD ligada.");
        return true;
    }


    // ===================== RANKUP (patentes; algumas minas pedem uma mínima) =====================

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
        p.sendMessage("§6===== §ePatentes §6=====");
        int mine = rankupIndex(p);
        for (int i = 0; i < rankups().size(); i++)
            p.sendMessage((i == mine ? "§a> " : "§7  ") + rankupName(i) + " §7- " + (i == 0 ? "inicial" : Se7ePlay.money(rankupPrice(i))));
        p.sendMessage("§7Use /rankup para subir: cada patente vende 2% mais caro.");
        return true;
    }

    /** HUD a cada 2 s (money, kills...); times e TAB a cada 30 s (e na hora quando muda cargo/clan). */
    static void start() {
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers())
                if (p.getScoreboard() != Bukkit.getScoreboardManager().getMainScoreboard()) sidebar(p, p.getScoreboard());
        }, 40, 40);
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, Board::refreshAll, 600, 600);
    }
}
