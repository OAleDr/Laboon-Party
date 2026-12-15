package br.com.laboon.party.scoring;

import java.util.Locale;
import java.util.Optional;

/** Critérios de desempate do resultado final, na ordem do {@code scoring.tiebreakers} do config. */
public enum Tiebreaker {
    /** Mais rodadas vencidas. */
    ROUND_WINS,
    /** Melhores colocações: mais primeiros lugares, depois mais segundos, e assim por diante. */
    BEST_PLACEMENTS,
    /** Melhor colocação na última rodada que ambos jogaram até o fim. */
    LAST_ROUND;

    public static Optional<Tiebreaker> parse(String s) {
        if (s == null) return Optional.empty();
        try {
            return Optional.of(valueOf(s.trim().toUpperCase(Locale.ROOT).replace('-', '_')));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
