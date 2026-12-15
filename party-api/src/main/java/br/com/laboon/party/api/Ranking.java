package br.com.laboon.party.api;

/**
 * Como o núcleo transforma o que aconteceu na rodada em colocações:
 * <ul>
 *   <li>{@link #SURVIVAL}: quem ainda está vivo no fim divide o 1º lugar; os eliminados ficam na ordem inversa da
 *   eliminação (quem caiu por último fica melhor). Spleef, TNT Run, Sumo, Snowball War, Musical Chairs...</li>
 *   <li>{@link #RACE}: quem concluiu, pela ordem de chegada (tempo); depois quem não concluiu, pelo progresso
 *   ({@code setProgress}); os eliminados por último. Parkour, Dropper, Boat Race, Red Light Green Light, MLG.</li>
 *   <li>{@link #SCORE}: pela pontuação da rodada ({@code addScore}), maior primeiro. Archery.</li>
 * </ul>
 * Empates (mesmo tempo, mesma pontuação, sobreviventes juntos) dividem a colocação e os pontos.
 */
public enum Ranking {
    SURVIVAL,
    RACE,
    SCORE
}
