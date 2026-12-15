rootProject.name = "laboon-party"

/*
 * party-api       contratos dos minigames (Minigame, MinigameRound, RoundContext, ArenaView, Box); só depende da Paper API
 * party-minigames os minigames, cada um no seu pacote; dependem só da party-api
 * party-core      o plugin: partidas, rodadas, pontos, arenas, salas, fila, placar, comandos e integração com o Laboon
 */
include("party-api", "party-minigames", "party-core")
