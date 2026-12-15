package br.com.laboon.party.arena;

import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.api.Box;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaRepositoryTest {

    @TempDir
    Path dir;

    @Test
    void roundTrip() throws Exception {
        ArenaRepository repo = new ArenaRepository(dir.resolve("arenas.yml"), dir.resolve("backups"), 3);
        PartyArena a = new PartyArena(UUID.randomUUID(), "sumo_1", "sumo").name("Sumo Clássico").world("build_sumo")
                .addSpawn(new Coordinate(0.5, 64, 0.5, 90f, 0f)).addSpawn(new Coordinate(4.5, 64, 0.5, -90f, 0f))
                .spectator(new Coordinate(0.5, 75, 0.5, 0f, 45f)).addMarker("centro", new Coordinate(1, 2, 3, 0, 0))
                .addRegion("plataforma", Box.of(-5, 60, -5, 5, 64, 5)).bounds(Box.of(-20, 0, -20, 20, 100, 20))
                .voidY(50.0).setting("velocidade", "2").published(true);
        repo.save(List.of(a));
        ArenaRepository.LoadResult loaded = repo.load();
        assertTrue(loaded.errors().isEmpty(), loaded.errors().toString());
        PartyArena b = loaded.arenas().getFirst();
        assertEquals("sumo_1", b.id());
        assertEquals("Sumo Clássico", b.name());
        assertEquals("sumo", b.minigame());
        assertEquals(2, b.spawnCount());
        assertEquals(90f, b.spawns().getFirst().yaw());
        assertEquals(1, b.markerCount("centro"));
        assertEquals(Box.of(-5, 60, -5, 5, 64, 5), b.regions("plataforma").getFirst());
        assertEquals(50.0, b.effectiveVoidY());
        assertEquals("2", b.setting("velocidade").orElseThrow());
        assertTrue(b.published());
        assertEquals("party_sumo_1", b.mapName());
    }

    @Test
    void corruptFileRecoversFromBackup() throws Exception {
        Path file = dir.resolve("arenas.yml");
        ArenaRepository repo = new ArenaRepository(file, dir.resolve("backups"), 3);
        repo.save(List.of(new PartyArena(UUID.randomUUID(), "hub_1", "hub").world("w")));
        repo.save(List.of(new PartyArena(UUID.randomUUID(), "hub_1", "hub").world("w2")));
        Files.writeString(file, "arenas:\n  hub_1: [sem fechar\n  outro: {\n");
        ArenaRepository.LoadResult loaded = repo.load();
        assertTrue(loaded.recoveredFromBackup());
        assertEquals("hub_1", loaded.arenas().getFirst().id());
    }

    @Test
    void voidFallsBackToSpawns() {
        PartyArena a = new PartyArena(UUID.randomUUID(), "x1", "sumo").addSpawn(new Coordinate(0, 70, 0, 0, 0))
                .addSpawn(new Coordinate(0, 64, 0, 0, 0));
        assertEquals(52.0, a.effectiveVoidY());
    }
}
