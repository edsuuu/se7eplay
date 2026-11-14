package se7e;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;

/**
 * /telar <nick> (staff): assiste a tela do jogador sem ele saber. A staff fica invisível pra todo mundo (some do TAB)
 * e vê o jogo pelos olhos dele (espectador preso na câmera dele), pra pegar kill aura, auto click e afins. Mostra o
 * cliente que ele usa. /telar de novo volta pro lugar e pro modo de antes.
 */
final class Telar implements Listener {
    record Watch(UUID target, Location back, GameMode mode) {}

    static final Map<UUID, Watch> watching = new HashMap<>(); // staff -> quem ela está assistindo

    static boolean command(CommandSender s, String[] a) {
        if (!(s instanceof Player staff)) { s.sendMessage("Só staff dentro do jogo."); return true; }
        if (watching.containsKey(staff.getUniqueId())) { stop(staff); return true; }
        Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : null;
        if (t == null || t == staff) { s.sendMessage("§cUse: /telar <nick online>  §7(de novo para de assistir)"); return true; }
        watching.put(staff.getUniqueId(), new Watch(t.getUniqueId(), staff.getLocation(), staff.getGameMode()));
        for (Player o : Bukkit.getOnlinePlayers()) if (o != staff) o.hidePlayer(Se7ePlay.plugin, staff);
        staff.setGameMode(GameMode.SPECTATOR);
        staff.teleport(t.getLocation());
        Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> staff.setSpectatorTarget(t));
        String brand = Optional.ofNullable(t.getClientBrandName()).orElse("desconhecido");
        staff.sendMessage("§eAssistindo §f" + t.getName() + " §7(ele não sabe). Cliente: §f" + brand + " §7| protocolo: §f" + t.getProtocolVersion()
                + "\n§e/invsee " + t.getName() + " §7inventário, §e/ec " + t.getName() + " §7baú do fim, §e/telar §7para de assistir.");
        Database.log("telar", staff, t.getName() + " cliente=" + brand);
        return true;
    }

    static void stop(Player staff) {
        Watch w = watching.remove(staff.getUniqueId());
        if (w == null) return;
        staff.setSpectatorTarget(null);
        staff.teleport(w.back());
        staff.setGameMode(w.mode());
        for (Player o : Bukkit.getOnlinePlayers()) o.showPlayer(Se7ePlay.plugin, staff);
        staff.sendMessage("§aParou de assistir.");
    }

    /** A câmera solta quando o jogador morre ou troca de mundo: volta pra ele; saiu do servidor, para. */
    static void start() {
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, () -> {
            for (UUID u : List.copyOf(watching.keySet())) {
                Player staff = Bukkit.getPlayer(u), t = Bukkit.getPlayer(watching.get(u).target());
                if (staff == null) continue;
                if (t == null) { staff.sendMessage("§cO jogador saiu do servidor."); stop(staff); continue; }
                if (staff.getSpectatorTarget() != t) {
                    if (staff.getWorld() != t.getWorld() || staff.getLocation().distanceSquared(t.getLocation()) > 4) staff.teleport(t.getLocation());
                    staff.setSpectatorTarget(t);
                }
            }
        }, 20, 20);
    }

    /** Quem entra também não vê a staff que está assistindo. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        for (UUID u : watching.keySet()) {
            Player staff = Bukkit.getPlayer(u);
            if (staff != null) e.getPlayer().hidePlayer(Se7ePlay.plugin, staff);
        }
    }

    /** Staff saiu assistindo: volta pro lugar e modo de antes (não fica presa no espectador). */
    @EventHandler
    public void onQuit(PlayerQuitEvent e) { stop(e.getPlayer()); }
}
