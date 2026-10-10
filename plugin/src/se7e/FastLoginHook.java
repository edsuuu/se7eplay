package se7e;

import com.github.games647.fastlogin.bukkit.FastLoginBukkit;
import com.github.games647.fastlogin.core.hooks.AuthPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.security.SecureRandom;

/**
 * Quem tem Minecraft original (verificado pela Mojang pelo FastLogin) entra sem /login.
 * O FastLogin chama estes métodos fora da thread principal.
 */
final class FastLoginHook implements AuthPlugin<Player> {
    static void register() { JavaPlugin.getPlugin(FastLoginBukkit.class).getCore().setAuthPluginHook(new FastLoginHook()); }

    // ponytail: lê o data.yml fora da thread principal; é só leitura, troque por cache se der problema
    @Override public boolean isRegistered(String name) { return Se7ePlay.plugin.data.contains("passwords." + name.toLowerCase()); }

    @Override public boolean forceLogin(Player p) {
        Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> Se7ePlay.plugin.autoLogin(p));
        return true;
    }

    /** Original novo: grava a senha aleatória do FastLogin para ninguém registrar o nick dele pelo /register. */
    @Override public boolean forceRegister(Player p, String password) {
        Bukkit.getScheduler().runTask(Se7ePlay.plugin, () -> {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            Se7ePlay.plugin.data.set(Se7ePlay.passwordKey(p), Se7ePlay.hash(password, salt));
            Se7ePlay.plugin.save();
            Se7ePlay.plugin.autoLogin(p);
        });
        return true;
    }
}
