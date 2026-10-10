package se7e;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * MySQL: log de tudo (entrada, chat, comandos, mortes, loja, blocos, punições...) e pedidos da loja do site.
 * Os logs vão numa fila e uma thread própria grava em lote, pra nunca travar o servidor.
 * O site (Laravel, pasta site/) lê os pacotes de se7e_packages e insere o pedido em se7e_orders como "paid";
 * o servidor entrega o VIP sozinho.
 */
final class Database {
    static volatile boolean enabled;
    static String url, user, password;
    static final LinkedBlockingQueue<Object[]> queue = new LinkedBlockingQueue<>();

    static ConfigurationSection cfg() { return Se7ePlay.plugin.getConfig().getConfigurationSection("mysql"); }

    static Connection connect() throws SQLException { return DriverManager.getConnection(url, user, password); }

    static void start() {
        ConfigurationSection c = cfg();
        if (c == null || !c.getBoolean("enabled")) { Se7ePlay.plugin.getLogger().warning("MySQL desligado no config: sem logs e sem loja do site."); return; }
        url = "jdbc:mysql://" + c.getString("host") + ":" + c.getInt("port") + "/" + c.getString("database")
                + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8&connectTimeout=5000";
        user = c.getString("user");
        password = c.getString("password");
        try (Connection con = connect(); Statement st = con.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS se7e_logs (
                      id BIGINT AUTO_INCREMENT PRIMARY KEY,
                      created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                      type VARCHAR(32) NOT NULL,
                      nick VARCHAR(16), uuid CHAR(36),
                      world VARCHAR(64), x INT, y INT, z INT,
                      details TEXT,
                      INDEX (type), INDEX (nick), INDEX (created_at))""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS se7e_orders (
                      id BIGINT AUTO_INCREMENT PRIMARY KEY,
                      created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      nick VARCHAR(16) NOT NULL,
                      package VARCHAR(32) NOT NULL,
                      price DECIMAL(10,2) NOT NULL,
                      status ENUM('pending','paid','delivering','delivered') NOT NULL DEFAULT 'pending',
                      delivered_at DATETIME NULL,
                      INDEX (status))""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS se7e_packages (
                      id VARCHAR(32) PRIMARY KEY,
                      name VARCHAR(64) NOT NULL,
                      price DECIMAL(10,2) NOT NULL,
                      days INT NOT NULL,
                      perks TEXT NOT NULL,
                      sort INT NOT NULL DEFAULT 0)""");
            syncPackages(con);
        } catch (SQLException e) {
            Se7ePlay.plugin.getLogger().severe("Não conectou no MySQL (" + e.getMessage() + "). Logs e loja do site desligados.");
            return;
        }
        enabled = true;
        Bukkit.getPluginManager().registerEvents(new Events(), Se7ePlay.plugin);
        Thread writer = new Thread(Database::writeLoop, "Se7ePlay-MySQL-logs");
        writer.setDaemon(true);
        writer.start();
        Bukkit.getScheduler().runTaskTimerAsynchronously(Se7ePlay.plugin, Database::pollOrders, 100, 100); // a cada 5 s
        Bukkit.getScheduler().runTaskTimer(Se7ePlay.plugin, Database::expireVips, 1200, 1200);           // a cada 1 min
        Se7ePlay.plugin.getLogger().info("MySQL conectado: logs e loja do site ativos.");
    }

    // ===================== logs =====================

    static void log(String type, Player p, String details) {
        Location l = p == null ? null : p.getLocation();
        log(type, p == null ? null : p.getName(), p == null ? null : p.getUniqueId(), l, details);
    }

    static void log(String type, String nick, UUID uuid, Location l, String details) {
        if (!enabled) return;
        queue.add(new Object[]{type, nick, uuid == null ? null : uuid.toString(),
                l == null ? null : l.getWorld().getName(), l == null ? null : l.getBlockX(), l == null ? null : l.getBlockY(), l == null ? null : l.getBlockZ(),
                details});
    }

    /** Log automático dos eventos gerais (o resto é logado onde acontece: loja, pagar, punições, rankup...). */
    static final class Events implements Listener {
        @EventHandler(priority = EventPriority.MONITOR)
        public void join(PlayerJoinEvent e) { log("join", e.getPlayer(), "ip=" + e.getPlayer().getAddress().getAddress().getHostAddress()); }

        @EventHandler(priority = EventPriority.MONITOR)
        public void quit(PlayerQuitEvent e) { log("quit", e.getPlayer(), null); }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void chat(AsyncPlayerChatEvent e) { log("chat", e.getPlayer().getName(), e.getPlayer().getUniqueId(), null, e.getMessage()); }

        @EventHandler(priority = EventPriority.MONITOR)
        public void command(PlayerCommandPreprocessEvent e) {
            String msg = e.getMessage(), cmd = msg.substring(1).split(" ")[0].toLowerCase();
            // nunca grava senha
            if (List.of("logar", "login", "l", "registrar", "register", "reg").contains(cmd)) msg = "/" + cmd + " ***";
            log(e.isCancelled() ? "command_blocked" : "command", e.getPlayer(), msg);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void death(PlayerDeathEvent e) {
            Player k = e.getEntity().getKiller();
            log("death", e.getEntity(), k == null ? String.valueOf(e.getEntity().getLastDamageCause() == null ? "?" : e.getEntity().getLastDamageCause().getCause())
                    : "killer=" + k.getName() + " arma=" + Se7ePlay.displayName(k.getInventory().getItemInMainHand()));
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void blockBreak(BlockBreakEvent e) { log("block_break", e.getPlayer().getName(), e.getPlayer().getUniqueId(), e.getBlock().getLocation(), e.getBlock().getType().name()); }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void blockPlace(BlockPlaceEvent e) { log("block_place", e.getPlayer().getName(), e.getPlayer().getUniqueId(), e.getBlock().getLocation(), e.getBlock().getType().name()); }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void teleport(PlayerTeleportEvent e) {
            Location t = e.getTo();
            log("teleport", e.getPlayer(), e.getCause() + " -> " + t.getWorld().getName() + " " + t.getBlockX() + " " + t.getBlockY() + " " + t.getBlockZ());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void drop(PlayerDropItemEvent e) { log("drop", e.getPlayer(), e.getItemDrop().getItemStack().getAmount() + "x " + e.getItemDrop().getItemStack().getType()); }
    }

    /** Grava em lotes de até 500; se o MySQL cair, tenta de novo sem perder a fila. */
    static void writeLoop() {
        List<Object[]> batch = new ArrayList<>();
        while (true) {
            try {
                batch.add(queue.take());
                queue.drainTo(batch, 499);
                try (Connection con = connect(); PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO se7e_logs (type, nick, uuid, world, x, y, z, details) VALUES (?,?,?,?,?,?,?,?)")) {
                    for (Object[] row : batch) {
                        for (int i = 0; i < row.length; i++) ps.setObject(i + 1, row[i]);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                    batch.clear();
                }
            } catch (InterruptedException e) {
                return;
            } catch (SQLException e) {
                Se7ePlay.plugin.getLogger().warning("Falha ao gravar logs no MySQL, tentando de novo: " + e.getMessage());
                try { Thread.sleep(5000); } catch (InterruptedException ie) { return; }
            }
        }
    }

    // ===================== pedidos do site =====================

    static ConfigurationSection packages() { return Se7ePlay.plugin.getConfig().getConfigurationSection("store.packages"); }

    /** Pacotes do config (store.packages) vão pro banco: o site lista o que estiver lá (perks separados por \n). */
    static void syncPackages(Connection con) throws SQLException {
        try (Statement st = con.createStatement(); PreparedStatement ps = con.prepareStatement(
                "INSERT INTO se7e_packages (id, name, price, days, perks, sort) VALUES (?,?,?,?,?,?)")) {
            st.execute("DELETE FROM se7e_packages");
            int sort = 0;
            for (String id : packages().getKeys(false)) {
                ConfigurationSection p = packages().getConfigurationSection(id);
                ps.setString(1, id);
                ps.setString(2, p.getString("name"));
                ps.setDouble(3, p.getDouble("price"));
                ps.setInt(4, p.getInt("days"));
                ps.setString(5, String.join("\n", p.getStringList("perks")));
                ps.setInt(6, sort++);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** Pega os pedidos pagos, marca como "delivering" (ninguém entrega duas vezes) e entrega no servidor. */
    static void pollOrders() {
        if (!enabled) return;
        try (Connection con = connect();
             PreparedStatement sel = con.prepareStatement("SELECT id, nick, package FROM se7e_orders WHERE status = 'paid' ORDER BY id LIMIT 50");
             PreparedStatement claim = con.prepareStatement("UPDATE se7e_orders SET status = 'delivering' WHERE id = ? AND status = 'paid'")) {
            ResultSet rs = sel.executeQuery();
            while (rs.next()) {
                long id = rs.getLong(1);
                String nick = rs.getString(2), pkg = rs.getString(3);
                claim.setLong(1, id);
                if (claim.executeUpdate() == 1) Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> deliver(id, nick, pkg));
            }
        } catch (SQLException e) {
            Se7ePlay.plugin.getLogger().warning("Falha ao ler pedidos da loja: " + e.getMessage());
        }
    }

    static void deliver(long orderId, String nick, String pkg) {
        ConfigurationSection p = packages().getConfigurationSection(pkg);
        if (p == null) { Se7ePlay.plugin.getLogger().warning("Pedido " + orderId + " com pacote desconhecido: " + pkg); return; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(nick);
        String key = "vip-expire." + target.getUniqueId();
        int days = p.getInt("days");
        var data = Se7ePlay.plugin.data;
        if (days <= 0) data.set(key, null); // permanente
        else if (!data.contains(key) && Board.rank(target).equals(p.getString("rank"))) {
            // já era permanente: não estraga
        } else data.set(key, Math.max(System.currentTimeMillis(), data.getLong(key)) + days * 86_400_000L);
        Board.setRank(target, p.getString("rank"));
        Bukkit.broadcastMessage("§6[Loja] §f" + nick + " §6comprou §e" + p.getString("name") + "§6! Obrigado por ajudar o servidor!");
        log("vip_delivered", nick, target.getUniqueId(), null, "pedido=" + orderId + " pacote=" + pkg);
        Bukkit.getScheduler().runTaskAsynchronously(Se7ePlay.plugin, () -> {
            try (Connection con = connect(); PreparedStatement ps = con.prepareStatement(
                    "UPDATE se7e_orders SET status = 'delivered', delivered_at = NOW() WHERE id = ?")) {
                ps.setLong(1, orderId);
                ps.executeUpdate();
            } catch (SQLException e) {
                Se7ePlay.plugin.getLogger().warning("VIP entregue mas o pedido " + orderId + " não foi marcado: " + e.getMessage());
            }
        });
    }

    /** VIP com prazo vencido volta a Membro. */
    static void expireVips() {
        var s = Se7ePlay.plugin.data.getConfigurationSection("vip-expire");
        if (s == null) return;
        for (String k : s.getKeys(false))
            if (s.getLong(k) < System.currentTimeMillis()) {
                OfflinePlayer p = Bukkit.getOfflinePlayer(UUID.fromString(k));
                Se7ePlay.plugin.data.set("vip-expire." + k, null);
                Board.setRank(p, "membro");
                log("vip_expired", p.getName(), p.getUniqueId(), null, null);
                if (p.getPlayer() != null) p.getPlayer().sendMessage("§cSeu VIP acabou. Renove em §f/comprarvip");
            }
    }
}
