package br.com.laboon.party.arena;

import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * Conferência de uma arena antes de publicar (e ao abrir uma rodada): estrutura comum (mundo, spawns, minigame) mais
 * o que o próprio minigame exige ({@link Minigame#validate}). Erro crítico impede publicar e usar.
 */
public final class ArenaValidator {

    public enum Severity { CRITICAL, WARNING }

    public record Issue(Severity severity, String message) {}

    public record Report(List<Issue> issues) {
        public Report {
            issues = List.copyOf(issues);
        }

        public boolean publishable() {
            return issues.stream().noneMatch(i -> i.severity() == Severity.CRITICAL);
        }

        public List<Issue> of(Severity severity) {
            return issues.stream().filter(i -> i.severity() == severity).toList();
        }
    }

    /** Leitura de blocos do mundo de construção (falsa nos testes e ao abrir rodada: lá o mapa já foi conferido). */
    public interface BlockProbe {
        boolean worldLoaded(String world);

        boolean standable(String world, double x, double y, double z);

        static BlockProbe trusting() {
            return new BlockProbe() {
                @Override
                public boolean worldLoaded(String world) {
                    return true;
                }

                @Override
                public boolean standable(String world, double x, double y, double z) {
                    return true;
                }
            };
        }
    }

    private final MinigameRegistry registry;
    private final BlockProbe probe;

    public ArenaValidator(MinigameRegistry registry, BlockProbe probe) {
        this.registry = registry;
        this.probe = probe;
    }

    public Report validate(PartyArena arena) {
        List<Issue> out = new ArrayList<>();
        String world = arena.world().orElse(null);
        if (world == null) out.add(new Issue(Severity.CRITICAL, "Sem mundo de construção"));
        else if (!probe.worldLoaded(world)) out.add(new Issue(Severity.WARNING, "Mundo " + world + " não está carregado (spawns não conferidos)"));
        if (arena.spawnCount() == 0) out.add(new Issue(Severity.CRITICAL, "Nenhum spawn (/party arena spawn add)"));
        if (arena.spectator().isEmpty()) out.add(new Issue(Severity.WARNING, "Sem ponto de espectador (usa o primeiro spawn)"));
        if (world != null && probe.worldLoaded(world)) {
            int i = 1;
            for (Coordinate c : arena.spawns()) {
                if (!probe.standable(world, c.x(), c.y(), c.z())) {
                    out.add(new Issue(Severity.WARNING, "Spawn " + i + " sem chão firme ou com bloco na cabeça"));
                }
                i++;
            }
        }
        if (arena.hub()) {
            for (int p = 1; p <= 3; p++) {
                if (arena.markerCount("podio-" + p) == 0) {
                    out.add(new Issue(Severity.WARNING, "Hub sem pódio " + p + " (/party arena marcador podio-" + p + " add)"));
                }
            }
            return new Report(out);
        }
        Minigame minigame = registry.find(arena.minigame()).orElse(null);
        if (minigame == null) {
            out.add(new Issue(Severity.CRITICAL, "Minigame desconhecido: " + arena.minigame()));
            return new Report(out);
        }
        int max = minigame.info().maxPlayers();
        if (arena.spawnCount() > 0 && arena.spawnCount() < max) {
            out.add(new Issue(Severity.WARNING, arena.spawnCount() + " spawn(s) para até " + max + " jogadores (jogadores dividem spawns)"));
        }
        for (String problem : minigame.validate(arena)) out.add(new Issue(Severity.CRITICAL, problem));
        return new Report(out);
    }
}
