package br.com.laboon.party.api;

import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.UUID;

/**
 * Uma rodada em andamento. O núcleo chama, nesta ordem: {@link #prepare()} (jogadores já nos spawns, congelados na
 * contagem), {@link #start()}, {@link #second(int)} a cada segundo, os ganchos de eventos e, no fim (por
 * {@link RoundContext#end()}, tempo esgotado ou falta de jogadores), {@link #cleanup()}. Tudo na thread principal.
 */
public interface MinigameRound {

    /** Itens, efeitos e o que mais for preciso antes da contagem. */
    void prepare(Player player);

    /** A contagem acabou: a rodada começou. */
    void start();

    /** A cada segundo da rodada; {@code secondsLeft} é o tempo restante. */
    default void second(int secondsLeft) {
    }

    /**
     * O jogador caiu abaixo de {@link ArenaView#voidY()}.
     *
     * @return {@code true} para eliminar (padrão); {@code false} se o minigame tratou (ex.: voltar ao checkpoint)
     */
    default boolean onVoid(Player player) {
        return true;
    }

    /**
     * O dano mataria o jogador. O núcleo sempre cancela a morte real.
     *
     * @return {@code true} para eliminar (padrão); {@code false} se o minigame tratou
     */
    default boolean onLethalDamage(Player player, EntityDamageEvent event) {
        return true;
    }

    /** Dano que não mata. Padrão: sem dano (só knockback); o minigame libera o que quiser. */
    default void onDamage(Player player, EntityDamageEvent event) {
        event.setDamage(0);
    }

    /** O jogador saiu do servidor no meio da rodada (já contado como eliminado ou sem conclusão). */
    default void onQuit(UUID player) {
    }

    /** Depois que o jogador foi eliminado (já é espectador). */
    default void onEliminated(Player player) {
    }

    /** O tempo acabou; depois disso a rodada termina. Padrão: nada (classificação pelo que já aconteceu). */
    default void onTimeUp() {
    }

    /** Libera o que o minigame criou fora do mundo da rodada. Tarefas e listeners do contexto o núcleo já cancela. */
    default void cleanup() {
    }
}
