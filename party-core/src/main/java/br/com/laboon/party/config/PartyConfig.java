package br.com.laboon.party.config;

import br.com.laboon.party.scoring.ScoreTable;
import br.com.laboon.party.scoring.Tiebreaker;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** config.yml do Party. Valores inválidos voltam ao padrão e entram em {@code issues}. */
public record PartyConfig(Rooms rooms, String lobbyServer, Match match, ScoreTable scoring, List<Tiebreaker> tiebreakers,
                          Rewards rewards, AntiFarm antiFarm, String displayName) {

    public record Rooms(String serverName, boolean joinOnConnect, String storage, boolean standalone,
                        int idleTimeoutSeconds, int maxRooms, double maxMemoryUsage, long reservedMemoryMb,
                        long memoryPerRoomMb, String difficulty, int warmRooms) {}

    /**
     * @param rounds             rodadas por partida
     * @param roundCountdown     contagem antes de cada rodada (jogadores parados)
     * @param intermission       intervalo entre rodadas (resultado e classificação parcial)
     * @param ending             tempo do resultado final antes de devolver os jogadores
     * @param minToContinue      com menos jogadores ativos que isso a partida termina antes (fora de teste)
     * @param rejoinSeconds      prazo para voltar após cair (0 = sair é desistir)
     * @param avoidRecent        minigames recentes evitados no sorteio (no servidor)
     */
    public record Match(int minPlayers, int maxPlayers, int countdown, int fullCountdown, int rounds, int roundCountdown,
                        int intermission, int ending, int minToContinue, int rejoinSeconds, int avoidRecent,
                        List<Integer> warnings) {}

    /** Coins e XP no fim da partida: participação + por ponto + bônus do 1º, 2º e 3º lugar. */
    public record Rewards(long coinsParticipation, long coinsPerPoint, List<Long> coinsPlacement,
                          long xpParticipation, long xpPerPoint, List<Long> xpPlacement) {

        public long coins(int points, int placement) {
            return coinsParticipation + coinsPerPoint * Math.max(0, points) + bonus(coinsPlacement, placement);
        }

        public long experience(int points, int placement) {
            return xpParticipation + xpPerPoint * Math.max(0, points) + bonus(xpPlacement, placement);
        }

        private static long bonus(List<Long> list, int placement) {
            return placement >= 1 && placement <= list.size() ? list.get(placement - 1) : 0;
        }
    }

    /** Partidas com menos jogadores ou menos rodadas que isso não valem estatísticas nem recompensas. */
    public record AntiFarm(int minPlayers, int minRounds) {}

    public static PartyConfig load(ConfigurationSection c, List<String> issues) {
        ConfigurationSection r = c.getConfigurationSection("rooms");
        String storage = r == null ? "auto" : r.getString("storage", "auto").trim().toLowerCase(Locale.ROOT);
        if (!List.of("auto", "slime", "pasta", "folder").contains(storage)) {
            issues.add("rooms.storage deve ser auto, slime ou pasta (usando auto)");
            storage = "auto";
        }
        double usage = r == null ? 0.8 : r.getDouble("capacity.max-memory-usage", 0.8);
        if (usage <= 0 || usage > 1) {
            issues.add("rooms.capacity.max-memory-usage deve estar entre 0 e 1 (usando 0.80)");
            usage = 0.8;
        }
        String difficulty = r == null ? "peaceful" : r.getString("world.difficulty", "peaceful").toLowerCase(Locale.ROOT);
        if (!List.of("peaceful", "easy", "normal", "hard").contains(difficulty)) {
            issues.add("rooms.world.difficulty inválida (usando peaceful)");
            difficulty = "peaceful";
        }
        Rooms rooms = new Rooms(r == null ? "" : r.getString("server-name", "").trim(),
                r == null || r.getBoolean("join-on-connect", true), storage, r != null && r.getBoolean("standalone", false),
                r == null ? 60 : Math.max(35, r.getInt("idle-timeout-seconds", 60)),
                r == null ? 0 : Math.max(0, r.getInt("capacity.max-rooms", 0)), usage,
                r == null ? 512 : Math.max(0, r.getLong("capacity.reserved-memory-mb", 512)),
                r == null ? 200 : Math.max(1, r.getLong("capacity.memory-per-room-mb", 200)), difficulty,
                r == null ? 1 : Math.max(0, r.getInt("warm-rooms", 1)));

        int min = c.getInt("match.min-players", 4);
        int max = c.getInt("match.max-players", 16);
        if (min < 2) {
            issues.add("match.min-players deve ser >= 2 (usando 2)");
            min = 2;
        }
        if (max < min) {
            issues.add("match.max-players menor que min-players (usando " + min + ")");
            max = min;
        }
        int countdown = Math.max(5, c.getInt("match.countdown", 30));
        int rounds = c.getInt("match.rounds", 5);
        if (rounds < 1 || rounds > 30) {
            issues.add("match.rounds deve estar entre 1 e 30 (usando 5)");
            rounds = 5;
        }
        List<Integer> warnings = new ArrayList<>();
        for (Object o : c.getList("match.time-warnings", List.of(30, 10, 5, 3, 2, 1))) {
            try {
                warnings.add(Integer.parseInt(String.valueOf(o).trim()));
            } catch (NumberFormatException e) {
                issues.add("match.time-warnings: valor inválido " + o);
            }
        }
        Match match = new Match(min, max, countdown, Math.max(3, Math.min(countdown, c.getInt("match.full-countdown", 10))), rounds,
                Math.max(1, c.getInt("match.round-countdown", 5)), Math.max(3, c.getInt("match.intermission", 8)),
                Math.max(3, c.getInt("match.ending", 12)), Math.max(1, c.getInt("match.min-players-to-continue", 2)),
                Math.max(0, c.getInt("match.rejoin-seconds", 60)), Math.max(0, c.getInt("match.avoid-recent", 3)),
                List.copyOf(warnings));

        ScoreTable scoring = ScoreTable.of(c.getList("scoring.placements", List.of(10, 7, 5, 4, 3, 2)),
                c.getInt("scoring.participation", 1), issues);
        List<Tiebreaker> tiebreakers = new ArrayList<>();
        for (String s : c.getStringList("scoring.tiebreakers")) {
            Tiebreaker.parse(s).ifPresentOrElse(t -> {
                if (!tiebreakers.contains(t)) tiebreakers.add(t);
            }, () -> issues.add("scoring.tiebreakers: desconhecido " + s));
        }
        if (!c.isSet("scoring.tiebreakers")) tiebreakers.addAll(List.of(Tiebreaker.values()));

        Rewards rewards = new Rewards(Math.max(0, c.getLong("rewards.coins.participation", 10)),
                Math.max(0, c.getLong("rewards.coins.per-point", 2)), longs(c.getList("rewards.coins.placement", List.of(100, 60, 30)), issues),
                Math.max(0, c.getLong("rewards.experience.participation", 20)),
                Math.max(0, c.getLong("rewards.experience.per-point", 3)), longs(c.getList("rewards.experience.placement", List.of(120, 70, 40)), issues));
        AntiFarm antiFarm = new AntiFarm(Math.max(2, c.getInt("anti-farm.min-players", 3)), Math.max(1, c.getInt("anti-farm.min-rounds", 2)));
        return new PartyConfig(rooms, c.getString("lobby.server", "auto"), match, scoring, List.copyOf(tiebreakers), rewards,
                antiFarm, c.getString("display-name", "Party"));
    }

    private static List<Long> longs(List<?> raw, List<String> issues) {
        List<Long> out = new ArrayList<>();
        for (Object o : raw) {
            try {
                out.add(Math.max(0, Long.parseLong(String.valueOf(o).trim())));
            } catch (NumberFormatException e) {
                issues.add("rewards: valor inválido " + o);
            }
        }
        return List.copyOf(out);
    }
}
