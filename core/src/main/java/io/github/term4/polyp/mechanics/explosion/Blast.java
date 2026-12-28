package io.github.term4.polyp.mechanics.explosion;

import net.minestom.server.particle.Particle;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

/** What the exploder decides over the scope's config: vanilla's per-exploder damage calculator and fire flag. */
public record Blast(@Nullable Boolean fire, boolean damagesEntities, double knockbackScale, boolean breaksBlocks,
                    boolean softensFall, Particle particle, SoundEvent sound) {

    public static final Blast PLAIN = new Blast(null, true, 1.0, true, false, Particle.EXPLOSION, SoundEvent.ENTITY_GENERIC_EXPLODE);
    /** {@code RespawnAnchorBlock.explodeWithFire}. */
    public static final Blast BURNING = new Blast(true, true, 1.0, true, false, Particle.EXPLOSION, SoundEvent.ENTITY_GENERIC_EXPLODE);
    /** {@code WindCharge.EXPLOSION_DAMAGE_CALCULATOR}; a pushed player's fall counts from where it hit. */
    public static final Blast WIND_CHARGE = new Blast(false, false, 1.22, false, true,
            Particle.GUST_EMITTER_SMALL, SoundEvent.ENTITY_WIND_CHARGE_WIND_BURST);
}
