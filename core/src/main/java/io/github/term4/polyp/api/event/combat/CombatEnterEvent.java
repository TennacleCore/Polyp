package io.github.term4.polyp.api.event.combat;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.PlayerEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** A living attacker hit a player who was not in combat. The attacker enters only once hit back. */
public final class CombatEnterEvent implements WorldEvent, PlayerEvent {

    private final Player player;
    private final LivingEntity attacker;

    public CombatEnterEvent(@NotNull Player player, @NotNull LivingEntity attacker) {
        this.player = player;
        this.attacker = attacker;
    }

    public @NotNull LivingEntity attacker() { return attacker; }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public @Nullable MechanicsWorld world() { return MechanicsWorld.find(player); }
}
