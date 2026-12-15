package br.com.laboon.party.listener;

import br.com.laboon.game.player.PlayerState;
import br.com.laboon.party.game.PartyGame;
import br.com.laboon.party.game.PartyServices;
import br.com.laboon.party.round.RoundRuntime;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;

import java.util.Optional;

/** Consultas comuns dos listeners (sala do jogador, rodada atual, atacante real). */
public final class Guard {

    private final PartyServices services;

    public Guard(PartyServices services) {
        this.services = services;
    }

    public PartyServices services() {
        return services;
    }

    public Optional<PartyGame> game(Player p) {
        return services.index().gameOf(p.getUniqueId());
    }

    /** Rodada em andamento da sala do jogador, se ele estiver no mundo dela. */
    public Optional<RoundRuntime> round(Player p) {
        return game(p).filter(g -> g.inRoundWorld(p)).flatMap(PartyGame::currentRound);
    }

    /** Jogando a partida (não desconectado, não espectador da rodada). */
    public boolean playing(PartyGame game, Player p) {
        return game.participant(p.getUniqueId())
                .map(sp -> sp.laboon().getState() == PlayerState.PLAYING && !sp.spectating()).orElse(false);
    }

    /** Jogador por trás do dano: o próprio, o atirador do projétil ou quem acendeu o TNT. */
    public static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) return p;
        return null;
    }
}
