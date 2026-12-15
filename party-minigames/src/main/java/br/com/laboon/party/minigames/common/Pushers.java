package br.com.laboon.party.minigames.common;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Quem empurrou quem por último (bola de neve, carga de vento, golpe). Usado para dar o abate a quem derrubou alguém
 * no vazio quando o empurrão não causou dano (o núcleo só vê golpes com dano).
 */
public final class Pushers {

    private final long windowTicks;
    private final Map<UUID, UUID> by = new HashMap<>();
    private final Map<UUID, Integer> at = new HashMap<>();

    public Pushers(long windowTicks) {
        this.windowTicks = windowTicks;
    }

    /** Jogador responsável por uma entidade (ele mesmo, ou quem atirou o projétil). */
    public static Player owner(Entity e) {
        if (e instanceof Player p) return p;
        if (e instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    public void record(Player victim, Player pusher) {
        if (victim == null || pusher == null || victim.equals(pusher)) return;
        by.put(victim.getUniqueId(), pusher.getUniqueId());
        at.put(victim.getUniqueId(), Bukkit.getCurrentTick());
    }

    public Player last(Player victim) {
        UUID id = by.get(victim.getUniqueId());
        Integer tick = at.get(victim.getUniqueId());
        if (id == null || tick == null || Bukkit.getCurrentTick() - tick > windowTicks) return null;
        return Bukkit.getPlayer(id);
    }
}
