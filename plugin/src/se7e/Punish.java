package se7e;

import io.papermc.paper.ban.BanListType;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.net.InetAddress;
import java.time.Duration;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Punições da staff: ban, tempban, banip, kick, mute (o login de banido é barrado pelo próprio servidor). */
final class Punish {
    static final Pattern TIME = Pattern.compile("(\\d+)([smhdw])", Pattern.CASE_INSENSITIVE);

    /** "30m", "2h", "7d", "1w" -> duração; null se inválido. */
    static Duration parse(String s) {
        Matcher m = TIME.matcher(s);
        Duration d = Duration.ZERO;
        int end = 0;
        while (m.find()) {
            if (m.start() != end) return null;
            end = m.end();
            long n = Long.parseLong(m.group(1));
            d = d.plus(switch (Character.toLowerCase(m.group(2).charAt(0))) {
                case 's' -> Duration.ofSeconds(n);
                case 'm' -> Duration.ofMinutes(n);
                case 'h' -> Duration.ofHours(n);
                case 'd' -> Duration.ofDays(n);
                default -> Duration.ofDays(7 * n);
            });
        }
        return end == s.length() && !d.isZero() ? d : null;
    }

    static String reason(String[] a, int from) {
        return a.length > from ? String.join(" ", Arrays.copyOfRange(a, from, a.length)) : "Sem motivo";
    }

    static void announce(String text) {
        Bukkit.broadcastMessage("§c[Se7ePlay] " + text);
        Database.log("punish", null, null, null, text);
    }

    static boolean command(CommandSender s, String cmd, String[] a) {
        String by = s.getName();
        switch (cmd) {
            case "kick" -> {
                Player p = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : null;
                if (p == null) { s.sendMessage("§cUse: /kick <nick> [motivo]"); return true; }
                p.kickPlayer("§cVocê foi expulso por " + by + "\n§f" + reason(a, 1));
                announce(p.getName() + " foi expulso por " + by + ": " + reason(a, 1));
            }
            case "ban", "tempban" -> {
                boolean temp = cmd.equals("tempban");
                Duration d = temp && a.length > 1 ? parse(a[1]) : null;
                if (a.length < 1 || temp && d == null) {
                    s.sendMessage(temp ? "§cUse: /tempban <nick> <tempo ex: 30m 2h 7d> [motivo]" : "§cUse: /ban <nick> [motivo]");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(a[0]);
                String why = reason(a, temp ? 2 : 1);
                Bukkit.getBanList(BanListType.PROFILE).addBan(Bukkit.createProfile(target.getUniqueId(), target.getName()), why, d, by);
                if (target.getPlayer() != null) target.getPlayer().kickPlayer("§cVocê foi banido" + (temp ? " por " + a[1] : "") + "\n§f" + why);
                announce(a[0] + " foi banido" + (temp ? " por " + a[1] : "") + " por " + by + ": " + why);
            }
            case "banip" -> {
                if (a.length < 1) { s.sendMessage("§cUse: /banip <nick|ip> [motivo]"); return true; }
                Player online = Bukkit.getPlayerExact(a[0]);
                String ip = online != null ? online.getAddress().getAddress().getHostAddress() : a[0];
                try {
                    Bukkit.getBanList(BanListType.IP).addBan(InetAddress.getByName(ip), reason(a, 1), (Duration) null, by);
                } catch (Exception ex) { s.sendMessage("§cIP ou jogador inválido (o jogador precisa estar online para banir pelo nick)."); return true; }
                for (Player p : Bukkit.getOnlinePlayers())
                    if (p.getAddress().getAddress().getHostAddress().equals(ip)) p.kickPlayer("§cSeu IP foi banido\n§f" + reason(a, 1));
                announce((online != null ? online.getName() : "Um IP") + " teve o IP banido por " + by + ": " + reason(a, 1));
            }
            case "unban" -> {
                if (a.length < 1) { s.sendMessage("§cUse: /unban <nick>"); return true; }
                OfflinePlayer t = Bukkit.getOfflinePlayer(a[0]);
                Bukkit.getBanList(BanListType.PROFILE).pardon(Bukkit.createProfile(t.getUniqueId(), t.getName()));
                s.sendMessage("§a" + a[0] + " foi desbanido.");
            }
            case "unbanip" -> {
                if (a.length < 1) { s.sendMessage("§cUse: /unbanip <ip>"); return true; }
                try { Bukkit.getBanList(BanListType.IP).pardon(InetAddress.getByName(a[0])); }
                catch (Exception ex) { s.sendMessage("§cIP inválido."); return true; }
                s.sendMessage("§aIP " + a[0] + " desbanido.");
            }
            case "mute" -> {
                if (a.length < 1) { s.sendMessage("§cUse: /mute <nick> [tempo ex: 10m]"); return true; }
                Duration d = a.length > 1 ? parse(a[1]) : Duration.ofDays(36500);
                if (d == null) { s.sendMessage("§cTempo inválido. Ex: 10m, 2h, 1d"); return true; }
                OfflinePlayer t = Bukkit.getOfflinePlayer(a[0]);
                Se7ePlay.plugin.data.set("mutes." + t.getUniqueId(), System.currentTimeMillis() + d.toMillis());
                Se7ePlay.plugin.save();
                announce(a[0] + " foi mutado" + (a.length > 1 ? " por " + a[1] : "") + " por " + by + ".");
            }
            case "unmute" -> {
                if (a.length < 1) { s.sendMessage("§cUse: /unmute <nick>"); return true; }
                Se7ePlay.plugin.data.set("mutes." + Bukkit.getOfflinePlayer(a[0]).getUniqueId(), null);
                Se7ePlay.plugin.save();
                s.sendMessage("§a" + a[0] + " pode falar de novo.");
            }
            default -> { return false; }
        }
        return true;
    }

    static boolean isMuted(Player p) { return Se7ePlay.plugin.data.getLong("mutes." + p.getUniqueId()) > System.currentTimeMillis(); }

    /** Auto-teste: rode com java -cp out se7e.Punish */
    public static void main(String[] args) {
        assert parse("30m").equals(Duration.ofMinutes(30));
        assert parse("1d12h").equals(Duration.ofHours(36));
        assert parse("2w").equals(Duration.ofDays(14));
        assert parse("abc") == null && parse("10") == null && parse("10x") == null && parse("m10") == null;
        System.out.println("Punish.parse ok");
    }
}
