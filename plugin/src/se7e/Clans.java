package se7e;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.*;

/**
 * Clans (como o SimpleClans do Se7ePlay): tag no chat, sem dano entre membros, /clan list com KDR.
 * Dados em data.yml: clans.<tag> {name, leader, members} e clan-of.<uuid> = tag.
 */
final class Clans implements Listener {
    static final Map<UUID, String> invites = new HashMap<>(); // convidado -> tag

    static ConfigurationSection data() { return Se7ePlay.plugin.data; }

    static String clanOf(OfflinePlayer p) { return data().getString("clan-of." + p.getUniqueId()); }

    /** Tag com a cor que o clan escolheu (&c, &l...); sem cor fica vermelha. */
    static String tag(String clan) {
        String t = data().getString("clans." + clan + ".tag", clan.toUpperCase());
        return t.contains("&") ? Se7ePlay.color(t) : "§c" + t;
    }

    /** "[TAG] " colorido para o chat e o TAB, ou "" se não tem clan. */
    static String chatTag(Player p) {
        String clan = clanOf(p);
        return clan == null ? "" : "§8[" + tag(clan) + "§8] ";
    }

    static List<String> members(String clan) { return new ArrayList<>(data().getStringList("clans." + clan + ".members")); }

    /** Máximo de pessoas num clan (clans.max-members, 2). */
    static int max() { return Se7ePlay.plugin.getConfig().getInt("clans.max-members", 2); }

    static boolean full(String clan) { return members(clan).size() >= max(); }

    static boolean isLeader(Player p, String clan) { return p.getUniqueId().toString().equals(data().getString("clans." + clan + ".leader")); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent e) {
        Player a = Se7ePlay.attacker(e.getDamager());
        if (a == null || !(e.getEntity() instanceof Player v) || a == v) return;
        String clan = clanOf(a);
        if (clan != null && clan.equals(clanOf(v))) e.setCancelled(true);
    }

    static void setClan(UUID u, String clan) {
        data().set("clan-of." + u, clan);
        List<String> m = members(clan);
        if (!m.contains(u.toString())) m.add(u.toString());
        data().set("clans." + clan + ".members", m);
    }

    static void removeMember(UUID u, String clan) {
        data().set("clan-of." + u, null);
        List<String> m = members(clan);
        m.remove(u.toString());
        data().set("clans." + clan + ".members", m);
    }

    static double kdr(String clan) {
        int kills = 0, deaths = 0;
        for (String u : members(clan)) {
            kills += data().getInt("stats." + u + ".kills");
            deaths += data().getInt("stats." + u + ".deaths");
        }
        return deaths == 0 ? kills : (double) kills / deaths;
    }

    static boolean command(Player p, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase() : "";
        String mine = clanOf(p);
        Se7ePlay pl = Se7ePlay.plugin;
        switch (sub) {
            case "create", "criar" -> {
                if (mine != null) { p.sendMessage("§cVocê já está num clan. Use /clan leave"); return true; }
                // a tag pode ter cor e negrito (&c&lBOA): conta só as letras
                String letters = a.length < 3 ? "" : a[1].replaceAll("&[0-9a-fA-Fk-oK-OrR]", "");
                if (!letters.matches("[A-Za-z0-9]{2,5}")) { p.sendMessage("§cUse: /clan create <TAG 2-5 letras, pode ter cor: &c&lBOA> <nome>"); return true; }
                String clan = letters.toLowerCase();
                if (data().contains("clans." + clan)) { p.sendMessage("§cJá existe um clan com essa tag."); return true; }
                double cost = pl.getConfig().getDouble("clans.create-cost");
                if (pl.balance(p.getUniqueId()) < cost) { p.sendMessage("§cCriar clan custa " + Se7ePlay.money(cost) + "."); return true; }
                pl.addBalance(p.getUniqueId(), -cost);
                data().set("clans." + clan + ".tag", a[1].replace(letters, letters.toUpperCase()));
                data().set("clans." + clan + ".name", String.join(" ", Arrays.copyOfRange(a, 2, a.length)));
                data().set("clans." + clan + ".leader", p.getUniqueId().toString());
                setClan(p.getUniqueId(), clan);
                pl.save();
                Bukkit.broadcastMessage("§6Clan §8[" + tag(clan) + "§8] §6foi criado por §f" + p.getName() + "§6!");
                Database.log("clan_create", p, letters.toUpperCase());
            }
            case "invite", "convidar" -> {
                if (mine == null || !isLeader(p, mine)) { p.sendMessage("§cSó o líder do clan convida."); return true; }
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) { p.sendMessage("§cUse: /clan invite <nick> (o jogador precisa estar online)"); return true; }
                if (clanOf(t) != null) { p.sendMessage("§c" + t.getName() + " já está num clan."); return true; }
                if (full(mine)) { p.sendMessage("§cO clan já está cheio (máximo " + max() + " pessoas)."); return true; }
                invites.put(t.getUniqueId(), mine);
                p.sendMessage("§aConvite enviado para " + t.getName() + ".");
                t.sendMessage("§6Você foi convidado para o clan §c[" + tag(mine) + "]§6. Digite §f/clan accept §6para entrar.");
            }
            case "accept", "aceitar" -> {
                String clan = invites.remove(p.getUniqueId());
                if (clan == null || !data().contains("clans." + clan)) { p.sendMessage("§cVocê não tem convite."); return true; }
                if (mine != null) { p.sendMessage("§cSaia do seu clan primeiro."); return true; }
                if (full(clan)) { p.sendMessage("§cEsse clan já está cheio (máximo " + max() + " pessoas)."); return true; }
                setClan(p.getUniqueId(), clan);
                pl.save();
                broadcastClan(clan, "§a" + p.getName() + " entrou no clan!");
                Database.log("clan_join", p, tag(clan));
            }
            case "leave", "sair" -> {
                if (mine == null) { p.sendMessage("§cVocê não está em clan."); return true; }
                if (isLeader(p, mine)) { p.sendMessage("§cVocê é o líder. Use /clan disband para desfazer o clan."); return true; }
                removeMember(p.getUniqueId(), mine);
                pl.save();
                broadcastClan(mine, "§c" + p.getName() + " saiu do clan.");
                p.sendMessage("§aVocê saiu do clan.");
            }
            case "kick", "expulsar" -> {
                if (mine == null || !isLeader(p, mine)) { p.sendMessage("§cSó o líder expulsa."); return true; }
                OfflinePlayer t = a.length > 1 ? Bukkit.getOfflinePlayer(a[1]) : null;
                if (t == null || !mine.equals(clanOf(t)) || t.getUniqueId().equals(p.getUniqueId())) { p.sendMessage("§cUse: /clan kick <nick do clan>"); return true; }
                removeMember(t.getUniqueId(), mine);
                pl.save();
                broadcastClan(mine, "§c" + a[1] + " foi expulso do clan.");
            }
            case "disband", "desfazer" -> {
                if (mine == null || !isLeader(p, mine)) { p.sendMessage("§cSó o líder desfaz o clan."); return true; }
                String t = tag(mine);
                for (String u : members(mine)) data().set("clan-of." + u, null);
                data().set("clans." + mine, null);
                pl.save();
                Bukkit.broadcastMessage("§6O clan §c[" + t + "] §6foi desfeito.");
                Database.log("clan_disband", p, t);
            }
            case "list", "lista", "top" -> {
                ConfigurationSection s = data().getConfigurationSection("clans");
                p.sendMessage("§6===== §eClans §6===== §7(rank - clan - KDR - membros)");
                if (s == null) return true;
                int[] rank = {1};
                s.getKeys(false).stream().sorted(Comparator.comparingDouble(Clans::kdr).reversed()).limit(15).forEach(c ->
                        p.sendMessage("§e" + rank[0]++ + ". §c[" + tag(c) + "] §f" + data().getString("clans." + c + ".name")
                                + " §7- §a" + String.format(Locale.ROOT, "%.1f", kdr(c)) + " §7- §f" + members(c).size()));
            }
            case "info" -> {
                String clan = a.length > 1 ? a[1].toLowerCase() : mine;
                if (clan == null || !data().contains("clans." + clan)) { p.sendMessage("§cClan não encontrado."); return true; }
                p.sendMessage("§6Clan §c[" + tag(clan) + "] §f" + data().getString("clans." + clan + ".name"));
                p.sendMessage("§7Líder: §f" + Bukkit.getOfflinePlayer(UUID.fromString(data().getString("clans." + clan + ".leader"))).getName()
                        + " §7| KDR: §a" + String.format(Locale.ROOT, "%.1f", kdr(clan)));
                StringBuilder names = new StringBuilder();
                for (String u : members(clan)) {
                    OfflinePlayer m = Bukkit.getOfflinePlayer(UUID.fromString(u));
                    names.append(m.isOnline() ? "§a" : "§7").append(m.getName()).append(" ");
                }
                p.sendMessage("§7Membros: " + names);
            }
            case "chat", "c" -> {
                if (mine == null || a.length < 2) { p.sendMessage("§cUse: /clan chat <mensagem>"); return true; }
                broadcastClan(mine, "§b[Clan] §f" + p.getName() + "§7: §f" + String.join(" ", Arrays.copyOfRange(a, 1, a.length)));
            }
            default -> p.sendMessage("""
                    §6===== §eClans §6=====
                    §e/clan create <TAG> <nome> §7- cria um clan
                    §e/clan invite <nick> §7- convida (líder; até 2 pessoas por clan)
                    §e/clan accept §7- aceita o convite
                    §e/clan leave §7- sai do clan
                    §e/clan kick <nick> §7- expulsa (líder)
                    §e/clan disband §7- desfaz o clan (líder)
                    §e/clan list §7- ranking de clans (KDR)
                    §e/clan info [tag] §7- info do clan
                    §e/clan chat <msg> §7- chat do clan""");
        }
        return true;
    }

    static void broadcastClan(String clan, String msg) {
        for (String u : members(clan)) {
            Player m = Bukkit.getPlayer(UUID.fromString(u));
            if (m != null) m.sendMessage(msg);
        }
    }
}
