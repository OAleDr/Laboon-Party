package br.com.laboon.party.api;

import org.bukkit.Material;

import java.util.List;
import java.util.Objects;

/**
 * Valores padrão de um minigame. O núcleo deixa o administrador trocar nome, descrição, jogadores, tempo e peso do
 * sorteio no {@code minigames/<id>.yml} sem mexer no código.
 *
 * @param name                  nome mostrado nos títulos e no placar
 * @param objective             uma frase com o objetivo (título da apresentação da rodada)
 * @param description           linhas de explicação (chat e menus)
 * @param icon                  ícone nos menus
 * @param minPlayers            mínimo de jogadores para o minigame entrar no sorteio
 * @param maxPlayers            máximo (acima disso o minigame não é sorteado)
 * @param timeLimitSeconds      tempo limite da rodada
 * @param ranking               como a rodada vira colocação
 * @param freezeOnCountdown     jogadores parados na contagem antes do início (falso: o minigame cuida, ex.: barcos)
 */
public record MinigameInfo(String name, String objective, List<String> description, Material icon, int minPlayers,
                           int maxPlayers, int timeLimitSeconds, Ranking ranking, boolean freezeOnCountdown) {

    public MinigameInfo {
        Objects.requireNonNull(name, "name");
        objective = objective == null ? "" : objective;
        description = description == null ? List.of() : List.copyOf(description);
        icon = icon == null ? Material.PAPER : icon;
        if (minPlayers < 1) throw new IllegalArgumentException("minPlayers deve ser >= 1");
        if (maxPlayers < minPlayers) throw new IllegalArgumentException("maxPlayers deve ser >= minPlayers");
        if (timeLimitSeconds < 5) throw new IllegalArgumentException("timeLimitSeconds deve ser >= 5");
        Objects.requireNonNull(ranking, "ranking");
    }

    public MinigameInfo withLimits(int min, int max, int seconds) {
        return new MinigameInfo(name, objective, description, icon, min, max, seconds, ranking, freezeOnCountdown);
    }

    public MinigameInfo withTexts(String newName, String newObjective, List<String> newDescription) {
        return new MinigameInfo(newName, newObjective, newDescription, icon, minPlayers, maxPlayers, timeLimitSeconds,
                ranking, freezeOnCountdown);
    }
}
