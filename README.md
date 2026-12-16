# Laboon Party

Partidas automáticas formadas por rodadas de minigames sorteados (estilo RealmParty, 1.8),
refeitas para Paper 1.21.11 usando mecânicas novas: élitros, maça, cargas de vento, neve em pó,
entidades de exibição/interação (`TextDisplay`, `BlockDisplay`, `Interaction`), barras de chefe e
menus com textura.

Cada partida tem `rounds` rodadas (padrão 5). Em cada rodada um minigame é sorteado (pelo `weight`,
evitando os últimos `avoid-recent`), os jogadores ganham pontos pela colocação
(`placements: [10, 7, 5, 4, 3, 2]` + `participation: 1`) e quem somar mais no fim vence.

## Módulos

| Módulo | Conteúdo |
|---|---|
| `party-api` | Contratos dos minigames: `Minigame`, `MinigameRound`, `RoundContext`, `ArenaView`, `Ranking`, `Course` |
| `party-core` | Plugin: salas (Laboon-Game), fila, sorteio, pontos, placar, títulos, espectador, nível do Party, estatísticas, menus, comandos, editor de arenas |
| `party-minigames` | Os 15 minigames e um `.yml` de configuração por minigame em `minigames/` |

O jar final é `party-core/build/libs/LaboonParty-1.0.0.jar` (`./gradlew build`). Depende do plugin
`Laboon` (laboon-core/laboon-bukkit do mavenLocal); o laboon-game vai embutido.

## Minigames

| id | Nome | Objetivo | Mecânica nova usada |
|---|---|---|---|
| `sumo` | Sumo | Derrube todos da plataforma | — |
| `mlg` | MLG | Salve-se da queda (balde, slime, teia, neve em pó…) | neve em pó, recorde de salvamento mais rápido |
| `snowball` | Snowball War | Derrube todos com bolas de neve | — |
| `barbarian` | Barbarian | Seja o último bárbaro de pé | — |
| `tntrun` | TNT Run | Não pare de correr | — |
| `spleef` | Spleef | Quebre o chão dos adversários | — |
| `dropper` | Dropper | Caia até a água sem bater em nada | — |
| `parkour` | Corrida de Parkour | Chegue primeiro ao fim | checkpoints com `TextDisplay` |
| `archery` | Tiro ao Alvo | Faça mais pontos nos alvos | alvo bônus móvel (bloco de ouro) e bônus por tiro longo |
| `chairs` | Dança das Cadeiras | Sente quando a música parar | cadeiras com `Interaction` + `BlockDisplay` |
| `redlight` | Batatinha Frita 1, 2, 3 | Corra no verde, pare no vermelho | semáforo com `BossBar` + `BlockDisplay` |
| `boatrace` | Corrida de Barcos | Chegue primeiro de barco | checkpoints por região |
| `elytra` | Corrida de Élitros | Voe pelos anéis até a chegada | élitros + foguetes, anéis de partículas só para quem voa |
| `rajada` | Rajada | Arremesse todos com cargas de vento | carga de vento (1.21) |
| `maca` | Duelo de Maças | Esmague todos com a maça | maça e dano por queda (1.21) |

Cada minigame tem `enabled`, `weight`, `players.min/max`, `time-limit`, `settings` e `messages` no seu
`.yml` (copiado para `plugins/LaboonParty/minigames/`). Chaves novas que faltam num `.yml` antigo usam
o texto padrão do jar.

## Comandos

Jogador (`party.play`):

- `/party jogar` · `/party sair`
- `/party stats [jogador]` (outro jogador: `party.stats.others`)
- `/party minigames` (menu com abas) · `/party nivel`

Admin (`party.admin`):

- `/party salas` · `/party info [sala]` · `/party start [sala]` · `/party parar [sala]` · `/party pular [sala]`
- `/party proximo <minigame> [sala]` — força o minigame da próxima rodada
- `/party test [hub]` — partida de teste: começa já e não grava estatísticas
- `/party jogo ligar|desligar <minigame>` · `/party diagnostico` · `/party reload`
- `/party arena ajuda` — editor de arenas (`party.admin.arena`)

## Progressão e integração com o Laboon

- Estatísticas em `laboon_profile_statistics` (game `party`, mode `geral`): `matches`, `wins`, `points`,
  `podiums`, `kills` e, por minigame, `<id>_played`, `<id>_wins`, `<id>_points`, `<id>_kills` e chaves
  próprias (`mlg_saves`, `mlg_fastest_save`, `elytra_rings`, `elytra_time`…).
- Fim da partida: pódio, moedas e XP da rede, nível do Party, missões e passe de batalha do Laboon.
- Página PARTY no lobby, títulos do Party e ranking no site estão nos repositórios Laboon, Laboon-Lobby e laboon-web.

## Configuração principal (`config.yml`)

`min-players`, `max-players`, `countdown`, `full-countdown`, `rounds`, `round-countdown`,
`intermission`, `ending`, `min-players-to-continue`, `rejoin-seconds`, `avoid-recent`,
`placements`, `participation`, `warm-rooms` e `capacity`.

## Na rede

O serviço `party` (perfil `party`, `SERVER_TYPE=PARTY`) já está no Laboon-Networks-, com 16 mapas
em `paper/party/seed`. Para subir só o lobby e o Party:

```bash
unset GITHUB_TOKEN GH_TOKEN; GAMES=party ./laboon-network up
```

## Testes

`./gradlew build` roda os testes de unidade (pontuação, sorteio, nível, mensagens padrão, texturas dos
menus etc.). Os 15 minigames também foram jogados num servidor Paper real com dois clientes.
