package io.github.term4.polyp.fx;

import io.github.term4.polyp.config.FieldFns;
import net.minestom.server.network.packet.server.play.WorldEventPacket;
import io.github.term4.polyp.world.Recipients;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.MinecraftServer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockSoundSet;
import net.minestom.server.item.component.SwingAnimation;
import net.minestom.server.network.packet.server.play.EntityAnimationPacket;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * <em>What</em> one recipient perceives, at the anchor {@link Recipients} hands it - the other half of an
 * {@link FxHandler}. Pairing any effect with any audience is what keeps the two vocabularies additive rather
 * than a grid of prebuilt combinations.
 *
 * @see FxHandler#of(Recipients, FxEffect)
 */
@FunctionalInterface
public interface FxEffect {

    /** @param seed one value per play, shared by every recipient, so a variant sound picks the same variant for all */
    void send(@NotNull FxContext ctx, @NotNull Player to, @NotNull Point at, long seed);

    static @NotNull FxEffect sound(@NotNull SoundEvent sound, @NotNull Sound.Source source, float volume, float pitch) {
        return (ctx, to, at, seed) -> to.sendPacket(new SoundEffectPacket(sound, source, at, volume, pitch, seed));
    }

    static @NotNull FxEffect particle(@NotNull Particle particle, int count, double spread, float speed) {
        return particle(particle, count, spread, spread, spread, speed);
    }

    static @NotNull FxEffect particle(@NotNull Particle particle, int count, double offsetX, double offsetY,
                                      double offsetZ, float speed) {
        return (ctx, to, at, seed) -> to.sendPacket(new ParticlePacket(particle, at.x(), at.y(), at.z(),
                (float) offsetX, (float) offsetY, (float) offsetZ, speed, count));
    }

    /** A world event (block break particles, etc.) the client renders from {@code data} at the anchor. */
    static @NotNull FxEffect worldEvent(int id, int data) {
        return worldEvent(id, data, false);
    }

    /** {@code global}: at full volume wherever the listener stands (1.8 playBroadcastSound). */
    static @NotNull FxEffect worldEvent(int id, int data, boolean global) {
        return (ctx, to, at, seed) -> to.sendPacket(new WorldEventPacket(id, at, data, global));
    }

    /** An animation on the context's source entity. */
    static @NotNull FxEffect animation(EntityAnimationPacket.@NotNull Animation animation) {
        return (ctx, to, at, seed) -> {
            if (ctx.source() != null) to.sendPacket(new EntityAnimationPacket(ctx.source().getEntityId(), animation));
        };
    }

    /** An animation on the context's target entity (hit feedback). */
    static @NotNull FxEffect targetAnimation(EntityAnimationPacket.@NotNull Animation animation) {
        return (ctx, to, at, seed) -> {
            if (ctx.target() != null) to.sendPacket(new EntityAnimationPacket(ctx.target().getEntityId(), animation));
        };
    }

    /**
     * A hand swing (26.4 moved {@code SWING_MAIN_ARM}/{@code SWING_OFF_HAND} out of {@code EntityAnimationPacket}
     * into {@code SwingAnimationPacket}): the held item's attack animation, as {@code LivingEntity.swingHand} plays it.
     */
    private static @NotNull FxEffect swing(boolean target, @NotNull PlayerHand hand) {
        return (ctx, to, at, seed) -> {
            var entity = target ? ctx.target() : ctx.source();
            if (entity == null) return;
            SwingAnimation anim = entity instanceof LivingEntity living
                    ? living.getItemInHand(hand).get(DataComponents.ATTACK_ANIMATION, SwingAnimation.DEFAULT)
                    : SwingAnimation.DEFAULT;
            to.sendPacket(new SwingAnimationPacket(entity.getEntityId(), hand, anim));
        };
    }

    /** The {@code animation(name)} vocabulary: the swing names ride {@link #swing}, the rest are {@code EntityAnimationPacket} values. */
    private static @NotNull FxEffect animationOf(FieldFns.Args args, boolean target) {
        String name = args.arity(1).str(0).toUpperCase(Locale.ROOT).replace('-', '_');
        if (name.equals("SWING_MAIN_ARM")) return swing(target, PlayerHand.MAIN);
        if (name.equals("SWING_OFF_HAND")) return swing(target, PlayerHand.OFF);
        var anim = args.enumOf(0, EntityAnimationPacket.Animation.class);
        return target ? targetAnimation(anim) : animation(anim);
    }

    /**
     * The block's sound set, resolved through the server registries - 26.4 made block sounds a dynamic
     * registry, so {@code Block} now hands out a {@code RegistryKey} instead of the set itself. Null when
     * the block plays no sounds, the key is unregistered, or no server process exists yet (the pre-26.4
     * {@code blockSoundType()} answered null in all three without a running server).
     */
    static BlockSoundSet soundSetOf(Block block) {
        if (block == null) return null;
        var key = block.blockSoundSet();
        if (key == null || MinecraftServer.process() == null) return null;
        return key.resolve(MinecraftServer.getRegistries().blockSoundSet());
    }

    /** The context's block detail placed: its own place sound as vanilla {@code BlockItem.place} plays it. */
    static @NotNull FxEffect placeSound() {
        return (ctx, to, at, seed) -> {
            Block block = ctx.detail(Block.class);
            BlockSoundSet st = soundSetOf(block);
            if (st == null || st.placeSound() == null) return;
            sound(st.placeSound(), Sound.Source.BLOCK, (st.volume() + 1.0f) / 2.0f, st.pitch() * 0.8f).send(ctx, to, at, seed);
        };
    }

    /**
     * The data vocabulary: EFFECTS here and AUDIENCES in {@link Recipients}, composed by {@code to(audience,
     * effect)} - a new audience works with every effect and vice versa, so the two never multiply out. A bare
     * effect keeps the watchers audience:
     * <pre>fx/polyp:pearl_teleport = to(at-listener(watchers), sound(entity.player.teleport, player, 1, 1))</pre>
     * Lives here, not on {@code Fx}, whose class init needs a running server.
     */
    static void registerFactories() {
        FieldFns.register(FxEffect.class, "sound(id, source, volume, pitch)", "a sound", args -> sound(
                soundOf(args.arity(4), 0), args.enumOf(1, Sound.Source.class), args.flt(2), args.flt(3)));
        FieldFns.register(FxEffect.class, "particle(id, count, spread, speed)", "a particle burst", args -> particle(
                particleOf(args.arity(4), 0), args.integer(1), args.dbl(2), args.flt(3)));
        FieldFns.register(FxEffect.class, "place-sound", "the placed block's own place sound", args -> placeSound());
        FieldFns.register(FxEffect.class, "animation(name)", "an animation on the source entity",
                args -> animationOf(args, false));
        FieldFns.register(FxEffect.class, "target-animation(name)", "an animation on the target entity",
                args -> animationOf(args, true));

        FieldFns.register(FxHandler.class, "none", "plays nothing - silences this key", args -> FxHandler.NONE);
        FieldFns.register(FxHandler.class, "to(audience, effect)", "an effect delivered to an audience",
                args -> FxHandler.of(args.arity(2).of(0, Recipients.class), args.of(1, FxEffect.class)));
        // a bare effect is the default audience - resolved at parse time, so an effect registered later
        // gets its shorthand too instead of a snapshot missing it
        FieldFns.fallback(FxHandler.class, "<effect>(...) - shorthand for to(watchers, <effect>(...))",
                (name, args) -> FieldFns.names(FxEffect.class).contains(name)
                        ? FxHandler.of(Recipients.WATCHERS, FieldFns.build(FxEffect.class, name, args)) : null);
    }

    private static SoundEvent soundOf(FieldFns.Args args, int i) {
        Key key = args.key(i);
        SoundEvent sound = SoundEvent.fromKey(key);
        if (sound == null) throw new IllegalArgumentException("unknown sound '" + key.asString() + "'");
        return sound;
    }

    private static Particle particleOf(FieldFns.Args args, int i) {
        Key key = args.key(i);
        Particle particle = Particle.fromKey(key);
        if (particle == null) throw new IllegalArgumentException("unknown particle '" + key.asString() + "'");
        return particle;
    }
}
