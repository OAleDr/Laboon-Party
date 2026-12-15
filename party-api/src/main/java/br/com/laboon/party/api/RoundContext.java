package br.com.laboon.party.api;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Tudo que uma rodada pode usar. Vale só para a rodada: depois do fim, eliminar, pontuar ou criar tarefas não tem
 * efeito (eventos atrasados de uma rodada não vazam para a próxima).
 */
public interface RoundContext {

    String matchId();

    /** Número da rodada (1..{@link #totalRounds()}). */
    int round();

    int totalRounds();

    Plugin plugin();

    ArenaView arena();

    /** Seção {@code settings} do {@code minigames/<id>.yml}. */
    ConfigurationSection settings();

    Random random();

    /** Todos os participantes online da rodada (vivos e eliminados). */
    Collection<Player> players();

    /** Os ainda em jogo (não eliminados e sem ter concluído). */
    Collection<Player> alive();

    boolean isAlive(UUID player);

    /** Quantos começaram a rodada. */
    int startedWith();

    /** Elimina (vira espectador); {@code by} pode ser {@code null}. Rodada de sobrevivência termina com 1 vivo. */
    void eliminate(Player player, Player by);

    /** Concluiu (corrida): registra o tempo; vira espectador. Termina quando ninguém mais estiver em jogo. */
    void complete(Player player);

    void addScore(Player player, int amount);

    int score(UUID player);

    /** Progresso de quem não concluiu (checkpoint, distância): desempata a classificação de corridas. */
    void setProgress(Player player, double progress);

    /** Termina a rodada agora. */
    void end();

    long elapsedMillis();

    int secondsLeft();

    RoundTask later(long ticks, Runnable task);

    RoundTask every(long delayTicks, long periodTicks, Runnable task);

    /**
     * Listener só desta rodada: recebe apenas eventos do mundo da rodada (quando o evento tem mundo) e é removido no
     * fim.
     */
    <T extends Event> void listen(Class<T> type, Consumer<T> handler);

    /** Mensagem da seção {@code messages} do yml do minigame (MiniMessage), com {@code <prefix>} e placeholders. */
    void send(Player player, String key, Map<String, String> placeholders);

    void broadcast(String key, Map<String, String> placeholders);

    void actionBar(Player player, String key, Map<String, String> placeholders);

    void title(Player player, String titleKey, String subtitleKey, Map<String, String> placeholders);

    /** Soma em uma estatística do jogador neste minigame (gravada no fim da partida). */
    void stat(Player player, String key, long amount);

    /** Guarda o maior valor da estatística (ex.: mais abates numa rodada). */
    void statMax(Player player, String key, long value);

    /** Recorde de tempo (menor é melhor), em milissegundos. */
    void record(Player player, String key, long millis);
}
