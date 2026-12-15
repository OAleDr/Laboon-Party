package br.com.laboon.party.minigames.common;

import br.com.laboon.party.api.RoundContext;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Leitura das configurações de uma rodada: primeiro o ajuste da arena ({@code /party arena <id> config <chave>}),
 * depois a seção {@code settings} do {@code minigames/<id>.yml}, depois o padrão do código.
 */
public final class Cfg {

    private final RoundContext ctx;

    public Cfg(RoundContext ctx) {
        this.ctx = ctx;
    }

    private ConfigurationSection s() {
        return ctx.settings();
    }

    public int i(String key, int fallback) {
        int base = s() == null ? fallback : s().getInt(key, fallback);
        return ctx.arena().intSetting(key, base);
    }

    public double d(String key, double fallback) {
        double base = s() == null ? fallback : s().getDouble(key, fallback);
        return ctx.arena().doubleSetting(key, base);
    }

    public boolean b(String key, boolean fallback) {
        String arena = ctx.arena().setting(key).orElse(null);
        if (arena != null) return Boolean.parseBoolean(arena.trim());
        return s() == null ? fallback : s().getBoolean(key, fallback);
    }

    public String str(String key, String fallback) {
        String arena = ctx.arena().setting(key).orElse(null);
        if (arena != null) return arena;
        return s() == null ? fallback : s().getString(key, fallback);
    }

    /** Lista de materiais ({@code [SAND, GRAVEL]}); nomes inválidos são ignorados. */
    public List<Material> materials(String key, List<Material> fallback) {
        List<String> raw = s() == null ? List.of() : s().getStringList(key);
        String arena = ctx.arena().setting(key).orElse(null);
        if (arena != null) raw = List.of(arena.split(","));
        if (raw.isEmpty()) return fallback;
        List<Material> out = new ArrayList<>();
        for (String r : raw) {
            Material m = Material.matchMaterial(r.trim().toUpperCase(Locale.ROOT));
            if (m != null) out.add(m);
        }
        return out.isEmpty() ? fallback : out;
    }
}
