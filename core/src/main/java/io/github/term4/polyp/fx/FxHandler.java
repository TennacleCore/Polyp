package io.github.term4.polyp.fx;

import io.github.term4.polyp.world.Recipients;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.network.packet.server.play.EntityAnimationPacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.NotNull;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A pluggable audiovisual fx: given an {@link FxContext} (where + who), emits sounds / particles / entity
 * animations to the world's audience. Registered per {@link Fx key} in an {@link FxRegistry}. Runs
 * on the caller's thread (the world's clock); its only side effect is packet sends, which are thread-safe.
 */
@FunctionalInterface
public interface FxHandler {

    void play(@NotNull FxContext ctx);

    /** Plays nothing - register a key to this to silence that key. */
    FxHandler NONE = ctx -> {};

    /**
     * The composition point: any {@link FxEffect} delivered to any {@link Recipients}. One seed per play is
     * shared across recipients, so a variant sound picks the same variant for everyone.
     */
    static @NotNull FxHandler of(@NotNull Recipients audience, @NotNull FxEffect effect) {
        return ctx -> play(audience, effect, ctx);
    }

    /** One delivery, no handler object: what {@link FxContext#emit} runs per effect. */
    static void play(@NotNull Recipients audience, @NotNull FxEffect effect, @NotNull FxContext ctx) {
        long seed = ThreadLocalRandom.current().nextLong();
        audience.each(ctx.world(), ctx.position(), ctx.source(), (player, at) -> effect.send(ctx, player, at, seed));
    }

    /** A positional sound at the context position, to everyone rendering the world ({@link Recipients#WATCHERS}). */
    static @NotNull FxHandler sound(@NotNull SoundEvent sound, @NotNull Sound.Source source, float volume, float pitch) {
        return of(Recipients.WATCHERS, FxEffect.sound(sound, source, volume, pitch));
    }

    /** A symmetric particle burst at the context position, to everyone rendering the world. */
    static @NotNull FxHandler particle(@NotNull Particle particle, int count, double spread, float speed) {
        return of(Recipients.WATCHERS, FxEffect.particle(particle, count, spread, speed));
    }

    /** An entity animation on the context source, to its viewers + itself. */
    static @NotNull FxHandler entityAnimation(EntityAnimationPacket.@NotNull Animation animation) {
        return ctx -> ctx.entityAnimation(animation);
    }

    /** A hit animation on the context target, to the source's viewers - not the source (it predicts its own). */
    static @NotNull FxHandler hitAnimation(EntityAnimationPacket.@NotNull Animation animation) {
        return ctx -> ctx.hitAnimation(animation);
    }

    /** {@link #hitAnimation} including the source - for a server-filled hit its client predicted nothing. */
    static @NotNull FxHandler hitAnimationAll(EntityAnimationPacket.@NotNull Animation animation) {
        return ctx -> ctx.hitAnimationAll(animation);
    }

    /** This fx, then {@code next}. */
    default @NotNull FxHandler and(@NotNull FxHandler next) {
        return ctx -> { play(ctx); next.play(ctx); };
    }
}
