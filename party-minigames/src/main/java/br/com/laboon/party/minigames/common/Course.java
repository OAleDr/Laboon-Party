package br.com.laboon.party.minigames.common;

import br.com.laboon.party.api.Box;
import br.com.laboon.party.api.RoundContext;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Percurso com checkpoints em ordem (marcador {@code checkpoint} da arena) e chegada (região {@code chegada}).
 * Guarda o último checkpoint de cada jogador, atualiza o progresso (desempate de quem não chega) e conclui quem
 * entra na chegada depois de passar por todos.
 */
public final class Course {

    private final RoundContext ctx;
    private final List<Location> checkpoints;
    private final List<Box> finish;
    private final double radius;
    private final Map<UUID, Integer> reached = new HashMap<>();

    public Course(RoundContext ctx, String marker, double radius) {
        this.ctx = ctx;
        this.checkpoints = ctx.arena().markers(marker);
        this.finish = ctx.arena().regions("chegada");
        this.radius = radius;
    }

    public int total() {
        return checkpoints.size();
    }

    public int reached(Player p) {
        return reached.getOrDefault(p.getUniqueId(), 0);
    }

    /** Onde o jogador volta (último checkpoint, ou o spawn). */
    public Location respawn(Player p, Location spawn) {
        int n = reached(p);
        if (n == 0) return spawn.clone();
        Location c = checkpoints.get(n - 1).clone();
        return c;
    }

    /**
     * Confere a posição: passa checkpoints (na ordem) e conclui na chegada.
     *
     * @return {@code true} se o jogador concluiu agora
     */
    public boolean check(Player p, Location at) {
        int n = reached(p);
        while (n < checkpoints.size() && near(checkpoints.get(n), at)) {
            n++;
            reached.put(p.getUniqueId(), n);
            ctx.setProgress(p, n);
            ctx.actionBar(p, "checkpoint", Map.of("n", String.valueOf(n), "total", String.valueOf(checkpoints.size())));
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f + 0.05f * n);
        }
        if (n >= checkpoints.size() && inFinish(at)) {
            ctx.setProgress(p, n + 1);
            ctx.complete(p);
            return true;
        }
        if (n < checkpoints.size() && checkpoints.get(n).getWorld().equals(at.getWorld())) {
            // desempate fino: quanto mais perto do próximo checkpoint, melhor
            double dist = checkpoints.get(n).distance(at);
            ctx.setProgress(p, n + 1.0 / (1.0 + dist));
        }
        return false;
    }

    private boolean near(Location c, Location at) {
        return c.getWorld().equals(at.getWorld()) && c.distanceSquared(at) <= radius * radius;
    }

    public boolean inFinish(Location at) {
        for (Box b : finish) if (b.contains(at.getBlockX(), at.getBlockY(), at.getBlockZ())) return true;
        return false;
    }
}
