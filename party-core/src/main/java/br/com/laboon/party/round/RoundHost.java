package br.com.laboon.party.round;

import br.com.laboon.party.scoring.RoundResult;
import org.bukkit.entity.Player;

/** O que a rodada pede à partida (efeitos de eliminação, conclusão e fim). Tudo na thread principal. */
public interface RoundHost {

    /** Contagem antes da rodada (títulos e sons). */
    void onCountdown(RoundRuntime round, int seconds);

    /** A rodada começou (contagem acabou). */
    void onStarted(RoundRuntime round);

    /** Já fora da disputa da rodada: vira espectador. {@code by} pode ser null. */
    void onEliminated(RoundRuntime round, Player player, Player by);

    /** Concluiu (corrida): vira espectador. */
    void onCompleted(RoundRuntime round, Player player, long millis);

    /** Rodada encerrada: resultado com colocações e pontos (chamado uma vez). */
    void onRoundEnded(RoundRuntime round, RoundResult result);

    /** Aviso de tempo da rodada ({@code match.time-warnings}). */
    void onTimeWarning(RoundRuntime round, int secondsLeft);
}
