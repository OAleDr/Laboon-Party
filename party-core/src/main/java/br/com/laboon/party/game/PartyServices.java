package br.com.laboon.party.game;

import br.com.laboon.party.arena.ArenaService;
import br.com.laboon.party.config.Messages;
import br.com.laboon.party.config.PartyConfig;
import br.com.laboon.party.hud.ScoreboardConfig;
import br.com.laboon.party.minigame.MinigameCatalog;
import br.com.laboon.party.round.MinigameSelector;
import br.com.laboon.party.stats.StatsService;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Serviços compartilhados pelas salas. Os de configuração são fornecedores: depois de um /party reload, as próximas
 * salas usam os valores novos e as abertas continuam com os que congelaram.
 */
public record PartyServices(Plugin plugin, Supplier<PartyConfig> config, Supplier<Messages> messages,
                            Supplier<ScoreboardConfig> scoreboard, MinigameCatalog minigames, ArenaService arenas,
                            MinigameSelector selector, StatsService stats, SnapshotStore snapshots, Index index,
                            List<GameObserver> observers) {

    /** Em que sala cada jogador está (fonte única: entradas e saídas passam pelo {@link PartyGame}). */
    public static final class Index {
        private final Map<UUID, PartyGame> byPlayer = new ConcurrentHashMap<>();
        private final Map<UUID, PlayerSnapshot> pendingRestore = new ConcurrentHashMap<>();

        public Optional<PartyGame> gameOf(UUID player) {
            return Optional.ofNullable(byPlayer.get(player));
        }

        public boolean inGame(UUID player) {
            return byPlayer.containsKey(player);
        }

        void bind(UUID player, PartyGame game) {
            byPlayer.put(player, game);
        }

        void unbind(UUID player, PartyGame game) {
            byPlayer.remove(player, game);
        }

        /** Jogador que saiu desconectado da sala: o estado anterior é devolvido no próximo login. */
        void restoreLater(UUID player, PlayerSnapshot snapshot) {
            pendingRestore.put(player, snapshot);
        }

        public Optional<PlayerSnapshot> takePendingRestore(UUID player) {
            return Optional.ofNullable(pendingRestore.remove(player));
        }

        /** Salas com alguém dentro. */
        public java.util.Set<PartyGame> games() {
            return java.util.Set.copyOf(byPlayer.values());
        }

        public int size() {
            return byPlayer.size();
        }
    }
}
