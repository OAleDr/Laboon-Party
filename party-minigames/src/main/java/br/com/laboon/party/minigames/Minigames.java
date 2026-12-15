package br.com.laboon.party.minigames;

import br.com.laboon.party.api.MinigameRegistry;
import br.com.laboon.party.minigames.archery.Archery;
import br.com.laboon.party.minigames.boatrace.BoatRace;
import br.com.laboon.party.minigames.chairs.MusicalChairs;
import br.com.laboon.party.minigames.dropper.Dropper;
import br.com.laboon.party.minigames.elytra.ElytraRace;
import br.com.laboon.party.minigames.parkour.ParkourRace;
import br.com.laboon.party.minigames.redlight.RedLight;
import br.com.laboon.party.minigames.barbarian.Barbarian;
import br.com.laboon.party.minigames.maca.DueloMacas;
import br.com.laboon.party.minigames.mlg.Mlg;
import br.com.laboon.party.minigames.rajada.Rajada;
import br.com.laboon.party.minigames.snowball.SnowballWar;
import br.com.laboon.party.minigames.spleef.Spleef;
import br.com.laboon.party.minigames.sumo.Sumo;
import br.com.laboon.party.minigames.tntrun.TntRun;

/** Minigames que vêm com o Party. Cada um é independente; para adicionar um novo basta registrá-lo aqui. */
public final class Minigames {

    private Minigames() {
    }

    public static void registerAll(MinigameRegistry registry) {
        registry.register(new Sumo());
        registry.register(new Mlg());
        registry.register(new SnowballWar());
        registry.register(new Rajada());
        registry.register(new Barbarian());
        registry.register(new DueloMacas());
        registry.register(new TntRun());
        registry.register(new Spleef());
        registry.register(new Dropper());
        registry.register(new ParkourRace());
        registry.register(new Archery());
        registry.register(new MusicalChairs());
        registry.register(new RedLight());
        registry.register(new BoatRace());
        registry.register(new ElytraRace());
    }
}
