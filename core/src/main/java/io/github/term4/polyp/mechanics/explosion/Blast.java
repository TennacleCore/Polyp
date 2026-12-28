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

    private static final double[] WIND_BURST_PUSH = {1.2, 1.75, 2.2};

    /** Wind Burst's {@code explode} effect; past level 3 its fallback, 1.5 + 0.35 a level. */
    public static Blast windBurst(int level) {
        double push = level <= WIND_BURST_PUSH.length ? WIND_BURST_PUSH[level - 1] : 1.5 + 0.35 * (level - 1);
        return new Blast(false, false, push, false, false, Particle.GUST_EMITTER_LARGE, SoundEvent.ENTITY_WIND_CHARGE_WIND_BURST);
    }
}
