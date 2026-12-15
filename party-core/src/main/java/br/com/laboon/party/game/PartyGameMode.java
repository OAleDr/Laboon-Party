package br.com.laboon.party.game;

import br.com.laboon.game.GameSettings;
import br.com.laboon.game.GameType;
import br.com.laboon.game.match.Match;
import br.com.laboon.game.match.MatchResult;
import br.com.laboon.game.mode.EliminationMode;
import br.com.laboon.game.rules.GameRule;
import br.com.laboon.game.rules.RuleSet;
import br.com.laboon.party.config.PartyConfig;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Modo do Laboon-Game para o Party. A partida do Laboon fica em andamento durante todas as rodadas: quem caiu numa
 * rodada continua na partida (as eliminações de rodada são do Party), e o fim é decidido pelo {@link PartyGame}
 * ({@link #decideWith}). O Laboon cuida da espera, contagem, reconexão e do tempo de encerramento.
 */
public final class PartyGameMode extends EliminationMode {

    private Function<Match, Optional<MatchResult>> decider = m -> Optional.empty();

    public PartyGameMode(GameSettings settings, boolean rejoin) {
        super(GameType.PARTY, settings);
        rules(() -> {
            RuleSet r = RuleSet.preset(GameType.PARTY);
            r.disable(GameRule.FRIENDLY_FIRE, GameRule.KEEP_INVENTORY, GameRule.MOB_SPAWNING);
            r.enable(GameRule.ALLOW_SPECTATING);
            r.set(GameRule.ALLOW_REJOIN, rejoin);
            return r;
        });
    }

    public PartyGameMode decideWith(Function<Match, Optional<MatchResult>> decider) {
        this.decider = Objects.requireNonNull(decider);
        return this;
    }

    @Override
    public Optional<MatchResult> checkWinner(Match match) {
        return decider.apply(match);
    }

    public static GameSettings settings(PartyConfig.Match m) {
        return GameSettings.builder()
                .minPlayers(m.minPlayers())
                .maxPlayers(m.maxPlayers())
                .teamsEnabled(false)
                .lobbyCountdownSeconds(m.countdown())
                .fullCountdownSeconds(Math.min(m.fullCountdown(), m.countdown()))
                .endingDelaySeconds(m.ending())
                .timeLimitSeconds(0)
                .respawnDelaySeconds(0)
                .rejoinTimeoutSeconds(m.rejoinSeconds())
                .damageWindowSeconds(10)
                .autoStart(true)
                .build();
    }
}
