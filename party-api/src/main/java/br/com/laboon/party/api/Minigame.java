package br.com.laboon.party.api;

import java.util.List;
import java.util.Map;

/**
 * Um minigame do Party. Cada minigame é independente: só conhece esta API e o Paper. O núcleo sorteia, prepara a
 * arena, cria a rodada ({@link #createRound}), acompanha e pontua.
 */
public interface Minigame {

    /** Id estável ({@code [a-z0-9_-]+}): nome do arquivo {@code minigames/<id>.yml}, chave das estatísticas. */
    String id();

    /** Textos e limites padrão (o yml do minigame pode sobrescrever). */
    MinigameInfo info();

    /** Pontos que o editor da arena oferece para este minigame (ex.: {@code checkpoint -> "ordem do percurso"}). */
    default Map<String, String> markers() {
        return Map.of();
    }

    /** Caixas que o editor oferece (ex.: {@code chegada -> "onde a corrida termina"}). */
    default Map<String, String> regions() {
        return Map.of();
    }

    /** Problemas da arena para este minigame; lista vazia = arena válida. Roda no editor e ao carregar. */
    List<String> validate(ArenaSpec arena);

    /** Cria a rodada. O contexto vale só para esta rodada. */
    MinigameRound createRound(RoundContext context);
}
