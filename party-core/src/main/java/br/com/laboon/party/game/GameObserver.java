package br.com.laboon.party.game;

import java.util.List;
import java.util.UUID;

/** Quem precisa saber das entradas/saídas das salas (isolamento, lobby da rede). */
public interface GameObserver {

    default void onPlayerJoined(PartyGame game, UUID player) {
    }

    /** @param toLobby o jogador saiu por vontade própria e deve voltar ao lobby da rede */
    default void onPlayerLeft(PartyGame game, UUID player, boolean toLobby) {
    }

    /** Visibilidade do jogador mudou (virou ou deixou de ser espectador). */
    default void onVisibilityChanged(PartyGame game, UUID player) {
    }

    /** A sala terminou; {@code players} já foram restaurados. */
    default void onRoomFinished(PartyGame game, List<UUID> players) {
    }
}
