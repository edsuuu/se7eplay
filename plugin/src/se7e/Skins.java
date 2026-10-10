package se7e;

import com.destroystokyo.paper.profile.ProfileProperty;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Servidor pirata (online-mode=false) não recebe skin da Mojang. Aqui buscamos a skin pelo nick
 * (como o SkinsRestorer) para quem tem Minecraft original aparecer com a skin e o rosto no TAB.
 */
final class Skins {
    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    static final Map<String, Optional<ProfileProperty>> CACHE = new ConcurrentHashMap<>();
    static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F]{32})\"");
    static final Pattern VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([^\"]+)\"");
    static final Pattern SIGNATURE = Pattern.compile("\"signature\"\\s*:\\s*\"([^\"]+)\"");

    /** Chamado na thread assíncrona do pré-login. Vazio se o nick não tem conta original. */
    static Optional<ProfileProperty> textures(String name) {
        return CACHE.computeIfAbsent(name.toLowerCase(), n -> {
            try {
                String profile = get("https://api.mojang.com/users/profiles/minecraft/" + n);
                Matcher id = ID.matcher(profile == null ? "" : profile);
                if (!id.find()) return Optional.empty();
                String session = get("https://sessionserver.mojang.com/session/minecraft/profile/" + id.group(1) + "?unsigned=false");
                if (session == null) return Optional.empty();
                Matcher value = VALUE.matcher(session), signature = SIGNATURE.matcher(session);
                if (!value.find()) return Optional.empty();
                return Optional.of(new ProfileProperty("textures", value.group(1), signature.find() ? signature.group(1) : null));
            } catch (Exception ex) {
                Se7ePlay.plugin.getLogger().warning("Não consegui buscar a skin de " + n + ": " + ex.getMessage());
                return Optional.empty();
            }
        });
    }

    static String get(String url) throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build(), HttpResponse.BodyHandlers.ofString());
        return r.statusCode() == 200 ? r.body() : null;
    }
}
