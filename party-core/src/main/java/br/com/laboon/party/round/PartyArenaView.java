package br.com.laboon.party.round;

import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.api.ArenaView;
import br.com.laboon.party.api.Box;
import br.com.laboon.party.arena.PartyArena;
import br.com.laboon.party.util.Coords;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A arena de uma rodada: os dados do editor apontando para o mundo da rodada (cópia do mapa). */
public final class PartyArenaView implements ArenaView {

    private final PartyArena arena;
    private final World world;

    public PartyArenaView(PartyArena arena, World world) {
        this.arena = arena;
        this.world = world;
    }

    public PartyArena arena() {
        return arena;
    }

    @Override public String id() { return arena.id(); }
    @Override public String name() { return arena.name(); }
    @Override public String minigame() { return arena.minigame(); }
    @Override public int spawnCount() { return arena.spawnCount(); }
    @Override public int markerCount(String name) { return arena.markerCount(name); }
    @Override public int regionCount(String name) { return arena.regionCount(name); }
    @Override public boolean hasBounds() { return arena.hasBounds(); }
    @Override public Optional<String> setting(String key) { return arena.setting(key); }
    @Override public World world() { return world; }
    @Override public Optional<Box> bounds() { return arena.bounds(); }
    @Override public double voidY() { return arena.effectiveVoidY(); }
    @Override public List<Box> regions(String name) { return arena.regions(name); }

    @Override
    public List<Location> spawns() {
        return locations(arena.spawns());
    }

    @Override
    public Location spectator() {
        Coordinate c = arena.spectator().or(() -> arena.spawns().stream().findFirst()).orElse(new Coordinate(0.5, 100, 0.5));
        return Coords.location(world, c);
    }

    @Override
    public List<Location> markers(String name) {
        return locations(arena.markers(name));
    }

    private List<Location> locations(List<Coordinate> coords) {
        List<Location> out = new ArrayList<>(coords.size());
        for (Coordinate c : coords) out.add(Coords.location(world, c));
        return out;
    }
}
