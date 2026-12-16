package br.com.laboon.party.stats;

/**
 * Nível do Party a partir do XP do Party (chave {@code xp} das estatísticas {@code party/geral}). O nível N pede
 * {@code 150 + 50·(N−1)} de XP para chegar ao N+1, até o nível {@link #MAX}.
 */
public final class PartyLevel {

    public static final int MAX = 100;

    private PartyLevel() {
    }

    /** XP necessário para sair do nível {@code level}. */
    public static long cost(int level) {
        return 150L + 50L * (Math.max(1, level) - 1);
    }

    public static int level(long xp) {
        int level = 1;
        long left = Math.max(0, xp);
        while (level < MAX && left >= cost(level)) {
            left -= cost(level);
            level++;
        }
        return level;
    }

    /** XP já ganho dentro do nível atual. */
    public static long into(long xp) {
        int level = 1;
        long left = Math.max(0, xp);
        while (level < MAX && left >= cost(level)) {
            left -= cost(level);
            level++;
        }
        return level >= MAX ? 0 : left;
    }

    /** Barra de progresso em texto ({@code size} traços). */
    public static String bar(long xp, int size) {
        int full = filled(xp, size);
        return "<aqua>" + "|".repeat(full) + "<dark_gray>" + "|".repeat(Math.max(0, size - full));
    }

    /** Quantos dos {@code size} traços da barra estão cheios (mensagens usam {@code <bar_full>} e {@code <bar_empty>}). */
    public static int filled(long xp, int size) {
        int level = level(xp);
        double f = level >= MAX ? 1 : (double) into(xp) / cost(level);
        return (int) Math.max(0, Math.min(size, Math.round(f * size)));
    }
}
