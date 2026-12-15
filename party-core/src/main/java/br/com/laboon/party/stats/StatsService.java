package br.com.laboon.party.stats;

import br.com.laboon.core.missions.MissionEventType;
import br.com.laboon.core.progression.ExperienceSource;
import br.com.laboon.core.rewards.RewardSource;
import br.com.laboon.party.config.PartyConfig;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Grava o fim de partida de cada jogador nos sistemas do Laboon: estatísticas do perfil ({@code party/geral}, com as
 * chaves gerais e as de cada minigame), ranking, missões, coins e XP. As recompensas usam o id
 * {@code party:<partida>:<jogador>}: reconectar ou reiniciar não paga de novo.
 */
public final class StatsService {

    public static final String MODE = "geral";

    private final LaboonBridge bridge;
    private final Supplier<PartyConfig> config;
    private final Logger logger;

    public StatsService(LaboonBridge bridge, Supplier<PartyConfig> config, Logger logger) {
        this.bridge = bridge;
        this.config = config;
        this.logger = logger;
    }

    public LaboonBridge bridge() {
        return bridge;
    }

    /** Recompensa de coins e XP prevista para a colocação (para mostrar no resultado). */
    public long coins(MatchOutcome o) {
        return o.rewardable() ? config.get().rewards().coins(o.points(), o.placement()) : 0;
    }

    public long experience(MatchOutcome o) {
        return o.rewardable() ? config.get().rewards().experience(o.points(), o.placement()) : 0;
    }

    /** Mudança de nível do Party de uma partida (antes e depois), ou null se não ganhou XP. */
    public record LevelChange(long xpBefore, long xpAfter, long gained) {
        public int before() { return PartyLevel.level(xpBefore); }
        public int after() { return PartyLevel.level(xpAfter); }
        public boolean leveledUp() { return after() > before(); }
    }

    private final Map<java.util.UUID, Long> xp = new java.util.concurrent.ConcurrentHashMap<>();

    /** Carrega o XP do Party do jogador (para nível no placar e no menu). Chamado ao entrar numa sala. */
    public void load(java.util.UUID player) {
        if (xp.containsKey(player)) return;
        bridge.read(player, MODE, java.util.List.of("xp"), s -> {
            if (s != null) xp.putIfAbsent(player, s.getOrDefault("xp", 0L));
        });
    }

    /** XP do Party em memória (0 até carregar). */
    public long xp(java.util.UUID player) {
        return xp.getOrDefault(player, 0L);
    }

    public int level(java.util.UUID player) {
        return PartyLevel.level(xp(player));
    }

    public void forget(java.util.UUID player) {
        xp.remove(player);
    }

    public LevelChange record(MatchOutcome o) {
        if (!o.valid()) return null;
        Map<String, Long> add = new HashMap<>(o.add());
        add.merge("matches", 1L, Long::sum);
        if (o.won()) add.merge("wins", 1L, Long::sum);
        else add.merge("losses", 1L, Long::sum);
        if (o.placement() >= 1 && o.placement() <= 3) add.merge("podiums", 1L, Long::sum);
        add.merge("points", (long) o.points(), Long::sum);
        add.merge("rounds", (long) o.roundsPlayed(), Long::sum);
        add.merge("round_wins", (long) o.roundWins(), Long::sum);
        add.merge("kills", (long) o.kills(), Long::sum);
        add.merge("deaths", (long) o.eliminations(), Long::sum);
        long gained = experience(o);
        LevelChange change = null;
        if (gained > 0) {
            add.merge("xp", gained, Long::sum);
            long before = xp(o.player());
            xp.put(o.player(), before + gained);
            change = new LevelChange(before, before + gained, gained);
        }
        Map<String, Long> max = new HashMap<>(o.max());
        max.merge("best_points", (long) o.points(), Math::max);
        bridge.statistics(o.player(), MODE, add, max, o.min());
        bridge.ranking(o.player(), MODE, o.won(), o.kills());
        bridge.mission(o.player(), MissionEventType.PLAY_GAME, 1);
        if (o.won()) bridge.mission(o.player(), MissionEventType.WIN_GAME, 1);
        if (o.kills() > 0) bridge.mission(o.player(), MissionEventType.KILL_PLAYER, o.kills());
        if (!o.rewardable()) return change;
        String rewardId = "party:" + o.matchId() + ":" + o.player();
        bridge.coins(o.player(), coins(o), o.won() ? RewardSource.GAME_WIN : RewardSource.GAME_LOSS, rewardId);
        bridge.experience(o.player(), experience(o), o.won() ? ExperienceSource.GAME_WIN : ExperienceSource.GAME_LOSS);
        logger.fine("[Party] " + o.name() + ": " + o.placement() + "º, " + o.points() + " pontos");
        return change;
    }
}
