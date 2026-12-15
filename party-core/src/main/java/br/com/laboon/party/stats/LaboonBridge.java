package br.com.laboon.party.stats;

import br.com.laboon.core.missions.MissionEventContext;
import br.com.laboon.core.missions.MissionEventType;
import br.com.laboon.core.missions.MissionService;
import br.com.laboon.core.profile.Statistics;
import br.com.laboon.core.profile.StatisticsRepository;
import br.com.laboon.core.profile.ranking.RankingMetric;
import br.com.laboon.core.profile.ranking.RankingService;
import br.com.laboon.core.progression.ExperienceSource;
import br.com.laboon.core.progression.ProgressionGame;
import br.com.laboon.core.progression.ProgressionService;
import br.com.laboon.core.rewards.RewardService;
import br.com.laboon.core.rewards.RewardSource;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Serviços compartilhados do Laboon que o plugin Laboon registra no {@code ServicesManager}: recompensas (coins,
 * idempotentes pelo id), progressão (XP do Party), missões, ranking e estatísticas do perfil. Tudo que acessa o
 * banco roda fora da thread principal; sem o serviço (Laboon sem banco), a operação é ignorada.
 */
public final class LaboonBridge {

    public static final String GAME = "party";

    private final Plugin plugin;

    public LaboonBridge(Plugin plugin) {
        this.plugin = plugin;
    }

    private static <T> Optional<T> service(Class<T> type) {
        try {
            return Optional.ofNullable(Bukkit.getServicesManager().load(type));
        } catch (RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }

    /** Coins de recompensa, idempotente pelo {@code rewardId} (o RewardService do Laboon não paga duas vezes). */
    public void coins(UUID player, long amount, RewardSource source, String rewardId) {
        if (amount <= 0) return;
        service(RewardService.class).ifPresent(r -> run(() -> r.giveCoins(player, amount, source, rewardId)));
    }

    public void experience(UUID player, long amount, ExperienceSource source) {
        if (amount <= 0) return;
        service(ProgressionService.class).ifPresent(p -> run(() -> p.addExperience(player, amount, ProgressionGame.PARTY, source)));
    }

    public void mission(UUID player, MissionEventType type, long amount) {
        if (amount <= 0) return;
        service(MissionService.class).ifPresent(m -> run(() ->
                m.handle(new MissionEventContext(player, type, ProgressionGame.PARTY, amount))));
    }

    /**
     * Estatísticas do perfil ({@code party}/{@code mode}): soma {@code add}, guarda o maior de {@code max} e o menor
     * (acima de zero) de {@code min} (recordes de tempo).
     */
    public void statistics(UUID player, String mode, Map<String, Long> add, Map<String, Long> max, Map<String, Long> min) {
        service(StatisticsRepository.class).ifPresent(repo -> run(() -> {
            Statistics s = repo.find(player, GAME, mode);
            add.forEach((k, v) -> {
                if (v != 0) s.add(k, v);
            });
            max.forEach((k, v) -> {
                if (v > s.get(k)) s.set(k, v);
            });
            min.forEach((k, v) -> {
                long current = s.get(k);
                if (v > 0 && (current <= 0 || v < current)) s.set(k, v);
            });
            repo.save(player, s);
        }));
    }

    /**
     * Lê estatísticas fora da thread principal e entrega {@code keys -> valor} na thread principal ({@code null} sem
     * o repositório do Laboon).
     */
    public void read(UUID player, String mode, List<String> keys, java.util.function.Consumer<Map<String, Long>> onMain) {
        Optional<StatisticsRepository> repo = service(StatisticsRepository.class);
        if (repo.isEmpty() || !plugin.isEnabled()) {
            onMain.accept(null);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<String, Long> out = null;
            try {
                Statistics s = repo.get().find(player, GAME, mode);
                out = new java.util.LinkedHashMap<>();
                for (String k : keys) out.put(k, s.get(k));
            } catch (RuntimeException | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "[Laboon] leitura de estatísticas falhou", e);
            }
            Map<String, Long> result = out;
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> onMain.accept(result));
        });
    }

    /** Pontos no ranking do Laboon (geral, semanal e mensal): vitórias e abates. */
    public void ranking(UUID player, String mode, boolean won, long kills) {
        service(RankingService.class).ifPresent(r -> run(() -> {
            if (won) r.addScore(player, GAME, mode, RankingMetric.WINS, 1L);
            if (kills > 0) r.addScore(player, GAME, mode, RankingMetric.KILLS, kills);
        }));
    }

    private void run(Runnable task) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                task.run();
            } catch (RuntimeException | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "[Laboon] operação falhou", e);
            }
        });
    }
}
