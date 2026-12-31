package io.github.term4.polyp.fx;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.tracking.ClientFact;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.world.FireSupport;
import io.github.term4.polyp.world.Recipients;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.fx.FxEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.ListenerHandle;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.registry.RegistryTag;
import net.minestom.server.instance.block.BlockSoundSet;
import net.minestom.server.worldevent.WorldEvent;
import net.minestom.server.network.packet.server.play.EntityAnimationPacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import io.github.term4.polyp.mechanics.mobs.MobSound;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;
import net.minestom.server.entity.Player;
import net.minestom.server.coordinate.Point;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The fx layer's entry points: the built-in {@link Key keys}, the vanilla {@link FxRegistry} factories a
 * preset installs, and the generic {@link #play} the library's mechanics call. A server customizes feedback by putting a
 * different registry on the {@code MechanicsKeys.FX} profile member - no event listeners required ({@link FxEvent}
 * is the optional dynamic hook). Sound ids are the modern ones (Via translates for 1.8 clients).
 *
 * <p>Per-player preferences ride PLAYER-scoped profiles: the registry resolves against the fx SOURCE, so
 * {@code profiles().setPlayer(p, MechanicsKeys.FX, registry)} re-flavors what {@code p}'s own actions emit.
 * For an fx only that player should hear, register a handler using {@link FxContext#sourceSound}.
 */
public final class Fx {

    private Fx() {}

    private static final ListenerHandle<FxEvent> FX_EVENT = EventDispatcher.getHandle(FxEvent.class);

    public static final Key CRIT = Key.key("polyp:crit");
    /** Enchantment ("magic") critical. */
    public static final Key MAGIC_CRIT = Key.key("polyp:magic_crit");
    /** {@link #CRIT} on a server-filled swing hit: the attacker's client never saw the hit, so the default includes it. */
    public static final Key FAKE_CRIT = Key.key("polyp:fake_crit");
    /** {@link #MAGIC_CRIT} on a server-filled swing hit. */
    public static final Key FAKE_MAGIC_CRIT = Key.key("polyp:fake_magic_crit");
    /** 26.x attack sounds, the attacker's to everyone near: a sweep (with its arc), a full or weak swing, a sprint hit's
     *  knockback, a hit that landed nothing. 1.8 had none. */
    public static final Key ATTACK_SWEEP = Key.key("polyp:attack_sweep");
    public static final Key ATTACK_STRONG = Key.key("polyp:attack_strong");
    public static final Key ATTACK_WEAK = Key.key("polyp:attack_weak");
    public static final Key ATTACK_KNOCKBACK = Key.key("polyp:attack_knockback");
    public static final Key ATTACK_NODAMAGE = Key.key("polyp:attack_nodamage");
    /** A shield's own block and disable sounds, as a SoundEvent detail, on the defender. */
    public static final Key SHIELD_BLOCK = Key.key("polyp:shield_block");
    public static final Key SHIELD_DISABLE = Key.key("polyp:shield_disable");
    /** A mace smash's sound, as a SoundEvent detail, at the attacker; its dust at the victim's feet. */
    public static final Key MACE_SMASH = Key.key("polyp:mace_smash");
    public static final Key MACE_DUST = Key.key("polyp:mace_dust");
    /** A spear's own component sound, as a SoundEvent detail, at the attacker. */
    public static final Key SPEAR_SOUND = Key.key("polyp:spear_sound");
    /** A riptide launch, as a SoundEvent detail, at the thrower. */
    public static final Key RIPTIDE = Key.key("polyp:riptide");
    /** Health a melee hit took, as a Float detail, at the victim's mid-height. */
    public static final Key ATTACK_HEARTS = Key.key("polyp:attack_hearts");
    /** Food chewed this tick - on the vanilla eating cadence (every 4 ticks). */
    public static final Key EAT = Key.key("polyp:eat");
    public static final Key DRINK = Key.key("polyp:drink");
    /** Food finished. */
    public static final Key BURP = Key.key("polyp:burp");
    public static final Key ITEM_PICKUP = Key.key("polyp:item_pickup");
    /** Detail: {@code DurabilitySystem.Broken}. */
    public static final Key ITEM_BREAK = Key.key("polyp:item_break");
    /** A critical arrow's flight-trail particles. */
    public static final Key ARROW_CRIT = Key.key("polyp:arrow_crit");
    public static final Key THROW_SNOWBALL = Key.key("polyp:throw_snowball");
    public static final Key THROW_WIND_CHARGE = Key.key("polyp:throw_wind_charge");
    public static final Key THROW_EXPERIENCE_BOTTLE = Key.key("polyp:throw_experience_bottle");
    public static final Key THROW_EGG = Key.key("polyp:throw_egg");
    public static final Key THROW_ICE_BALL = Key.key("polyp:throw_ice_ball");
    public static final Key ICE_BALL_BREAK = Key.key("polyp:ice_ball_break");
    public static final Key THROW_PEARL = Key.key("polyp:throw_pearl");
    /** Pearl landed and moved its thrower. 1.8 has no pearl sound, so {@link #vanilla18()} leaves it unregistered. */
    public static final Key PEARL_TELEPORT = Key.key("polyp:pearl_teleport");
    /** Fire charge thrown from the hand. */
    public static final Key THROW_FIREBALL = Key.key("polyp:throw_fireball");
    /** Detail: the stage's SoundEvent. */
    public static final Key CROSSBOW_LOADING = Key.key("polyp:crossbow_loading");
    /** Detail: the SoundEvent. */
    public static final Key CROSSBOW_LOADED = Key.key("polyp:crossbow_loaded");
    /** Detail: the shot's Integer index in the volley. */
    public static final Key CROSSBOW_SHOOT = Key.key("polyp:crossbow_shoot");
    public static final Key CROSSBOW_HIT = Key.key("polyp:crossbow_hit");
    public static final Key FIREWORK_LAUNCH = Key.key("polyp:firework_launch");
    public static final Key TRIDENT_THROW = Key.key("polyp:trident_throw");
    public static final Key TRIDENT_HIT = Key.key("polyp:trident_hit");
    public static final Key TRIDENT_HIT_GROUND = Key.key("polyp:trident_hit_ground");
    public static final Key TRIDENT_RETURN = Key.key("polyp:trident_return");
    public static final Key TRIDENT_THUNDER = Key.key("polyp:trident_thunder");
    /** Bow released (arrow shot). */
    public static final Key BOW_SHOOT = Key.key("polyp:bow_shoot");
    public static final Key ROD_CAST = Key.key("polyp:rod_cast");
    /** Fishing rod reeled in. */
    public static final Key ROD_RETRIEVE = Key.key("polyp:rod_retrieve");
    /** Arrow struck a block or entity. */
    public static final Key ARROW_HIT = Key.key("polyp:arrow_hit");
    /** Arrow struck a target - the hit-marker "ding" to the SHOOTER only. Unregistered by default; a PvP preset registers it. */
    public static final Key ARROW_HIT_PLAYER = Key.key("polyp:arrow_hit_player");
    /** A burning entity doused by water (1.8 {@code random.fizz}); heard by viewers, never the doused player. */
    public static final Key FIRE_EXTINGUISH = Key.key("polyp:fire_extinguish");
    /** The 1004 fizz of a doused fire BLOCK; the context position is the block. */
    public static final Key FIRE_DOUSE = Key.key("polyp:fire_douse");
    /** TNT ignited (primed TNT spawned). */
    public static final Key TNT_PRIME = Key.key("polyp:tnt_prime");
    /** A footstep; the context detail is the stepped-on {@code Block}. */
    public static final Key STEP = Key.key("polyp:step");
    /** A block placement; the context detail is the placed {@code Block}. */
    public static final Key BLOCK_PLACE = Key.key("polyp:block_place");
    /** A block break; the context detail is the broken {@code Block}. */
    public static final Key BLOCK_BREAK = Key.key("polyp:block_break");
    /** A dig the server refused; the context detail is the {@code Block} the client dug. Both eras play their own
     *  break locally, so by default this reaches the rest of the block's viewers, as the break itself would; a
     *  game's data path narrows it. */
    public static final Key BLOCK_BREAK_REFUSED = Key.key("polyp:block_break_refused");
    /** A placement the server refused; the context detail is the {@code Block} the client proposed. The 1.8 client
     *  plays nothing itself, so by default this reaches the placement's own audience; a game's data path narrows it. */
    public static final Key BLOCK_PLACE_REFUSED = Key.key("polyp:block_place_refused");
    /** The big explosion flash; played for power &gt;= 2 (the 1.8 client's hugeexplosion-vs-explode gate). */
    public static final Key EXPLOSION_EMITTER = Key.key("polyp:explosion_emitter");
    /** A container's lid going up or down; the block rides {@code detail}. */
    public static final Key CONTAINER_OPEN = Key.key("polyp:container_open");
    public static final Key CONTAINER_CLOSE = Key.key("polyp:container_close");
    /** A mob's own sounds; a rolled {@link MobSound} rides {@code detail}. */
    public static final Key MOB_AMBIENT = Key.key("polyp:mob_ambient");
    public static final Key MOB_HURT = Key.key("polyp:mob_hurt");
    public static final Key MOB_DEATH = Key.key("polyp:mob_death");
    public static final Key MOB_STEP = Key.key("polyp:mob_step");
    public static final Key MOB_ATTACK = Key.key("polyp:mob_attack");
    /** The golem's footfall dust; the block under it rides {@code detail}. */
    public static final Key MOB_WALK_DUST = Key.key("polyp:mob_walk_dust");
    public static final Key DRAGON_BREAK = Key.key("polyp:dragon_break");
    /** The roar the whole world hears on the first death tick. */
    public static final Key DRAGON_DEATH = Key.key("polyp:dragon_death");
    public static final Key DRAGON_DEATH_BURST = Key.key("polyp:dragon_death_burst");
    /** Lava meeting water (1.8 triggerMixEffects). */
    public static final Key FLUID_MIX = Key.key("polyp:fluid_mix");
    /** A falling anvil placed, then one that broke; a stalactite shattering. */
    public static final Key ANVIL_LAND = Key.key("polyp:anvil_land");
    public static final Key ANVIL_BREAK = Key.key("polyp:anvil_break");
    public static final Key STALACTITE_LAND = Key.key("polyp:stalactite_land");
    /** A landing that hurts; {@link Fall} rides {@code detail}. The faller's own client plays it. */
    public static final Key FALL = Key.key("polyp:fall");
    /** An elytra flight into a wall; {@link Fall} rides {@code detail}. Server-only in 26, so the glider never hears it. */
    public static final Key FLY_INTO_WALL = Key.key("polyp:fly_into_wall");
    /** An orb picked up; the modern client plays its own off the collect packet. */
    public static final Key XP_PICKUP = Key.key("polyp:xp_pickup");
    /** Every fifth level; the new level rides {@code detail}. */
    public static final Key LEVEL_UP = Key.key("polyp:level_up");
    /** A fish takes the bobber (the source). */
    public static final Key FISH_BITE = Key.key("polyp:fish_bite");
    /** The wake of a fish swimming in, at its position; its heading (sin, 0, cos) rides {@code detail}. */
    public static final Key FISH_APPROACH = Key.key("polyp:fish_approach");
    /** A splash near the bobber while the wait runs out. */
    public static final Key FISH_TEASE = Key.key("polyp:fish_tease");
    /** Souls off a Soul Speed walker; the move delta rides {@code detail}. */
    public static final Key SOUL_SPEED = Key.key("polyp:soul_speed");
    /** A thorns proc, at the attacker. 26 has none: its thorns hurt sound comes from the damage type. */
    public static final Key THORNS = Key.key("polyp:thorns");
    /** A bucket poured or filled; the 1.8 client hears nothing, the modern one predicts its own. */
    public static final Key BUCKET_EMPTY = Key.key("polyp:bucket_empty");
    public static final Key BUCKET_FILL = Key.key("polyp:bucket_fill");
    /** A block gone with no breaker (fire melting powder snow); the block rides {@code detail}. */
    public static final Key BLOCK_MELT = Key.key("polyp:block_melt");
    /** A cobweb Weaving spun, at the block. */
    public static final Key COBWEB_SPUN = Key.key("polyp:cobweb_spun");
    /** A silverfish out of an Infested body, at the silverfish. */
    public static final Key INFESTED_SPAWN = Key.key("polyp:infested_spawn");

    /** The {@link #FALL} and {@link #FLY_INTO_WALL} detail; {@code landedOn} null for a wall. */
    public record Fall(int damage, @Nullable Block landedOn) {}

    /**
     * Plays the fx registered for {@code key} in {@code ctx.source()}'s scope, firing the cancellable
     * {@link FxEvent} first. A no-op when the scope has no registry, the key is unregistered, the fx is
     * {@link FxHandler#NONE}, or a listener cancels.
     */
    public static void play(@NotNull Services services, @NotNull Key key, @NotNull FxContext ctx) {
        FxRegistry registry = ctx.source() != null
                ? services.profiles().resolve(ctx.source(), MechanicsKeys.FX)
                : services.profiles().resolveWorld(ctx.world(), MechanicsKeys.FX);
        if (registry == null) return;
        FxHandler fx = registry.get(key);
        if (fx == null) return;
        if (FX_EVENT.hasListener()) {
            FxEvent event = new FxEvent(key, ctx, fx, services);
            EventDispatcher.call(event);
            if (event.isCancelled()) return;
            fx = event.fx(); // listener may swap it (or re-enable a NONE)
        }
        if (fx == FxHandler.NONE) return;
        fx.play(ctx);
    }

    /**
     * The 1.8 vanilla fx - the {@code Vanilla18} preset sets this as its {@code MechanicsKeys.FX} member.
     * 1.8 has no melee attack sounds (those are 1.9+), so the crit is particle-only.
     */
    public static @NotNull FxRegistry vanilla18() {
        return FxRegistry.empty()
                .register(CRIT, FxHandler.hitAnimation(EntityAnimationPacket.Animation.CRITICAL_EFFECT))
                .register(MAGIC_CRIT, FxHandler.hitAnimation(EntityAnimationPacket.Animation.MAGICAL_CRITICAL_EFFECT))
                .register(FAKE_CRIT, FxHandler.hitAnimationAll(EntityAnimationPacket.Animation.CRITICAL_EFFECT))
                .register(FAKE_MAGIC_CRIT, FxHandler.hitAnimationAll(EntityAnimationPacket.Animation.MAGICAL_CRITICAL_EFFECT))
                // viewers only: the client self-predicts its own chew from the eating metadata
                .register(EAT, ctx -> ctx.viewerSound(SoundEvent.ENTITY_GENERIC_EAT, Sound.Source.PLAYER, eatVolume(), jitterPitch(0.2f)))
                .register(DRINK, ctx -> ctx.viewerSound(SoundEvent.ENTITY_GENERIC_DRINK, Sound.Source.PLAYER, 0.5f, drinkPitch()))
                // 1.8 random.burp
                .register(BURP, ctx -> ctx.entitySound(SoundEvent.ENTITY_PLAYER_BURP, Sound.Source.PLAYER,
                        0.5f, ThreadLocalRandom.current().nextFloat() * 0.1f + 0.9f))
                // 1.8 item pickup
                // EntityLiving.renderBrokenItemStack: the particles never leave a 1.8 server
                .register(ITEM_BREAK, ctx -> ctx.entitySound(SoundEvent.ENTITY_ITEM_BREAK, Sound.Source.PLAYER, 0.8f,
                        0.8f + ThreadLocalRandom.current().nextFloat() * 0.4f))
                .register(ITEM_PICKUP, ctx -> ctx.entitySound(SoundEvent.ENTITY_ITEM_PICKUP, Sound.Source.PLAYER, 0.2f,
                        jitterPitch(0.7f) * 2.0f))
                // 1.8 random.fizz 0.7F / 1.6F +- 0.4 dual-rand
                .register(FIRE_EXTINGUISH, ctx -> ctx.viewerSound(SoundEvent.ENTITY_GENERIC_EXTINGUISH_FIRE,
                        Sound.Source.NEUTRAL, 0.7f, 0.6f + jitterPitch(0.4f)))
                .register(FIRE_DOUSE, ctx -> ctx.emit(Recipients.BLOCK_VIEWERS, FxEffect.worldEvent(FireSupport.FIZZ, 0)))
                .register(THROW_SNOWBALL, throwSound(SoundEvent.ENTITY_SNOWBALL_THROW, Sound.Source.NEUTRAL))
                .register(THROW_EXPERIENCE_BOTTLE, throwSound(SoundEvent.ENTITY_EXPERIENCE_BOTTLE_THROW, Sound.Source.NEUTRAL))
                .register(THROW_EGG, throwSound(SoundEvent.ENTITY_EGG_THROW, Sound.Source.PLAYER))
                .register(THROW_ICE_BALL, throwSound(SoundEvent.ENTITY_ICE_BALL_THROW, Sound.Source.PLAYER))
                .register(ICE_BALL_BREAK, throwSound(SoundEvent.ENTITY_ICE_BALL_BREAK, Sound.Source.NEUTRAL))
                .register(THROW_PEARL, throwSound(SoundEvent.ENTITY_ENDER_PEARL_THROW, Sound.Source.NEUTRAL))
                // vanilla fire-charge / ghast-shoot pitch
                .register(THROW_FIREBALL, ctx -> ctx.entitySound(SoundEvent.ENTITY_GHAST_SHOOT, Sound.Source.NEUTRAL, 1.0f, jitterPitch(0.2f)))
                .register(BOW_SHOOT, ctx -> ctx.entitySound(SoundEvent.ENTITY_ARROW_SHOOT, Sound.Source.PLAYER, 1.0f, bowPitch()))
                .register(ROD_CAST, throwSound(SoundEvent.ENTITY_FISHING_BOBBER_THROW, Sound.Source.NEUTRAL))
                .register(ROD_RETRIEVE, throwSound(SoundEvent.ENTITY_FISHING_BOBBER_RETRIEVE, Sound.Source.NEUTRAL))
                .register(ARROW_HIT, ctx -> ctx.entitySound(SoundEvent.ENTITY_ARROW_HIT, Sound.Source.NEUTRAL, 1.0f, arrowHitPitch()))
                .register(ARROW_CRIT, FxHandler.particle(Particle.CRIT, 2, 0.05, 0f))
                // 1.8 game.tnt.primed 1.0/1.0 on ignite
                .register(TNT_PRIME, ctx -> ctx.entitySound(SoundEvent.ENTITY_TNT_PRIMED, Sound.Source.BLOCK, 1.0f, 1.0f))
                // the wire explosion packet carries no radius through Via, so the 1.8 client never picks its own hugeexplosion
                .register(EXPLOSION_EMITTER, FxHandler.particle(Particle.EXPLOSION_EMITTER, 1, 0, 0f))
                // vanilla Entity.playStepSound: volume soundType.volume * 0.15, pitch soundType.pitch
                .register(STEP, ctx -> {
                    Block block = ctx.detail(Block.class);
                    BlockSoundSet st = FxEffect.soundSetOf(ctx, block);
                    if (st == null || st.stepSound() == null) return;
                    ctx.predictedSound(st.stepSound(), Sound.Source.PLAYER, st.volume() * 0.15f, st.pitch());
                })
                // EntityLivingBase.fall: the landed-on block's STEP sound
                .register(FALL, fallSound(BlockSoundSet::stepSound))
                .register(THORNS, ctx -> ctx.viewerSound(SoundEvent.ENCHANT_THORNS_HIT, Sound.Source.PLAYER, 0.5f, 1.0f))
                .register(FISH_BITE, fishBite(true))
                .register(FISH_APPROACH, fishApproach())
                .register(FISH_TEASE, fishTease())
                .register(XP_PICKUP, ctx -> ctx.sound(SoundEvent.ENTITY_EXPERIENCE_ORB_PICKUP, Sound.Source.PLAYER, 0.1f,
                        0.5f * ((ThreadLocalRandom.current().nextFloat() - ThreadLocalRandom.current().nextFloat()) * 0.7f + 1.8f)))
                .register(LEVEL_UP, levelUp())
                .register(BLOCK_PLACE, placeSound(ITEM_BLOCK_18))
                .register(BLOCK_PLACE_REFUSED, placeSound(ITEM_BLOCK_18))
                .register(BLOCK_BREAK, breakEffect())
                .register(BLOCK_BREAK_REFUSED, breakEffect())
                .register(CONTAINER_OPEN, containerSound(true))
                .register(CONTAINER_CLOSE, containerSound(false))
                .register(MOB_AMBIENT, mobSound())
                .register(MOB_HURT, mobSound())
                .register(MOB_DEATH, mobSound())
                .register(MOB_STEP, mobSound())
                .register(MOB_ATTACK, mobSound())
                .register(MOB_WALK_DUST, walkDust())
                .register(DRAGON_BREAK, FxHandler.particle(Particle.EXPLOSION, 1, 0, 0f))
                .register(DRAGON_DEATH, ctx -> ctx.emit(Recipients.WATCHERS, FxEffect.worldEvent(WorldEvent.SOUND_DRAGON_DEATH.id(), 0, true)))
                .register(DRAGON_DEATH_BURST, FxHandler.particle(Particle.EXPLOSION_EMITTER, 1, 0, 0f))
                .register(ANVIL_LAND, ctx -> ctx.emit(Recipients.WATCHERS, FxEffect.worldEvent(WorldEvent.SOUND_ANVIL_LAND.id(), 0)))
                .register(FLUID_MIX, fluidMix());
    }

    // 1.8: random.fizz 0.5 at 2.6 +- 0.8, eight large smokes 1.2 up; the modern client renders event 1501 itself
    private static @NotNull FxHandler fluidMix() {
        return ctx -> {
            var random = ThreadLocalRandom.current();
            ctx.sound(SoundEvent.BLOCK_FIRE_EXTINGUISH, Sound.Source.BLOCK, 0.5f, 2.6f + (random.nextFloat() - random.nextFloat()) * 0.8f);
            for (int i = 0; i < 8; i++) {
                ctx.emit(Recipients.WATCHERS, (c, to, at, seed) -> to.sendPacket(new ParticlePacket(Particle.LARGE_SMOKE,
                        at.x() - 0.5 + random.nextDouble(), at.y() + 0.7, at.z() - 0.5 + random.nextDouble(), 0f, 0f, 0f, 0f, 1)));
            }
        };
    }

    private static @NotNull FxHandler mobSound() {
        return ctx -> {
            MobSound s = ctx.detail(MobSound.class);
            if (s != null) ctx.entitySound(s.sound(), Sound.Source.HOSTILE, s.volume(), s.pitch());
        };
    }

    // 1.8 spawnParticle(BLOCK_CRACK, ...): one particle thrown sideways at up to 2 b/t, 0.5 up
    private static @NotNull FxHandler levelUp() {
        return ctx -> {
            Integer level = ctx.detail(Integer.class);
            if (level != null) ctx.sound(SoundEvent.ENTITY_PLAYER_LEVELUP, Sound.Source.PLAYER, Math.min(1f, level / 30f) * 0.75f, 1f);
        };
    }

    // 1.8 bursts at the water's block top, 26 half a block over the bobber
    private static @NotNull FxHandler fishBite(boolean legacy) {
        return ctx -> {
            var source = ctx.source();
            if (source == null) return;
            var random = ThreadLocalRandom.current();
            ctx.sound(SoundEvent.ENTITY_FISHING_BOBBER_SPLASH, Sound.Source.NEUTRAL, 0.25f,
                    1.0f + (random.nextFloat() - random.nextFloat()) * 0.4f);
            Pos at = source.getPosition();
            double y = legacy ? Math.floor(at.y()) + 1 : at.y() + 0.5;
            float w = (float) source.getBoundingBox().width();
            int count = (int) (1 + w * 20);
            ctx.emit(Recipients.WATCHERS, (c, to, pos, seed) -> {
                to.sendPacket(new ParticlePacket(Particle.BUBBLE, at.x(), y, at.z(), w, 0f, w, 0.2f, count));
                to.sendPacket(new ParticlePacket(Particle.FISHING, at.x(), y, at.z(), w, 0f, w, 0.2f, count));
            });
        };
    }

    private static @NotNull FxHandler fishApproach() {
        return ctx -> {
            net.minestom.server.coordinate.Vec heading = ctx.detail(net.minestom.server.coordinate.Vec.class);
            if (heading == null) return;
            var at = ctx.position();
            float sin = (float) heading.x(), cos = (float) heading.z();
            boolean bubble = ThreadLocalRandom.current().nextFloat() < 0.15f;
            ctx.emit(Recipients.WATCHERS, (c, to, pos, seed) -> {
                if (bubble) to.sendPacket(new ParticlePacket(Particle.BUBBLE, at.x(), at.y() - 0.1, at.z(), sin, 0.1f, cos, 0f, 1));
                to.sendPacket(new ParticlePacket(Particle.FISHING, at.x(), at.y(), at.z(), cos * 0.04f, 0.01f, -sin * 0.04f, 1f, 0));
                to.sendPacket(new ParticlePacket(Particle.FISHING, at.x(), at.y(), at.z(), -cos * 0.04f, 0.01f, sin * 0.04f, 1f, 0));
            });
        };
    }

    private static @NotNull FxHandler fishTease() {
        return ctx -> ctx.particle(Particle.SPLASH, 2 + ThreadLocalRandom.current().nextInt(2), 0.1, 0, 0.1, 0f);
    }

    // soul_speed.json tick effects: one soul from inside the box against the move, and a 35% escape sound
    private static @NotNull FxHandler soulSpeed() {
        return ctx -> {
            var source = ctx.source();
            net.minestom.server.coordinate.Vec moved = ctx.detail(net.minestom.server.coordinate.Vec.class);
            if (source == null || moved == null) return;
            var random = ThreadLocalRandom.current();
            double w = source.getBoundingBox().width();
            Pos at = source.getPosition();
            double x = at.x() + (random.nextDouble() - 0.5) * w, z = at.z() + (random.nextDouble() - 0.5) * w;
            ctx.emit(Recipients.WATCHERS, (c, to, pos, seed) -> to.sendPacket(new ParticlePacket(Particle.SOUL,
                    x, at.y() + 0.1, z, (float) (moved.x() * -0.2), 0.1f, (float) (moved.z() * -0.2), 1f, 0)));
            if (random.nextFloat() < 0.35f) {
                ctx.sound(SoundEvent.PARTICLE_SOUL_ESCAPE, Sound.Source.PLAYER, 0.6f, 0.6f + random.nextFloat() * 0.4f);
            }
        };
    }

    private static @NotNull FxHandler walkDust() {
        return ctx -> {
            Block block = ctx.detail(Block.class);
            if (block == null) return;
            var random = ThreadLocalRandom.current();
            float vx = (float) (4.0 * (random.nextFloat() - 0.5)), vz = (float) ((random.nextFloat() - 0.5) * 4.0);
            ctx.emit(Recipients.WATCHERS, (c, to, at, seed) -> to.sendPacket(new ParticlePacket(
                    Particle.BLOCK.withBlock(block), at.x(), at.y(), at.z(), vx, 0.5f, vz, 1f, 0)));
        };
    }

    // 1.8 TileEntityChest.update: random.chestopen / chestclosed 0.5F, pitch rand*0.1+0.9, to everyone near; a
    // 1.8 client plays its own copy off the block action too, as it did on a 1.8 server
    private static @NotNull FxHandler containerSound(boolean opening) {
        return ctx -> {
            Block block = ctx.detail(Block.class);
            if (block == null) return;
            ctx.sound(containerSoundOf(block, opening), Sound.Source.BLOCK, 0.5f, ThreadLocalRandom.current().nextFloat() * 0.1f + 0.9f);
        };
    }

    private static @NotNull SoundEvent containerSoundOf(Block block, boolean opening) {
        String key = block.key().value();
        if (key.equals("ender_chest")) return opening ? SoundEvent.BLOCK_ENDER_CHEST_OPEN : SoundEvent.BLOCK_ENDER_CHEST_CLOSE;
        if (key.equals("barrel")) return opening ? SoundEvent.BLOCK_BARREL_OPEN : SoundEvent.BLOCK_BARREL_CLOSE;
        if (key.endsWith("shulker_box")) return opening ? SoundEvent.BLOCK_SHULKER_BOX_OPEN : SoundEvent.BLOCK_SHULKER_BOX_CLOSE;
        return opening ? SoundEvent.BLOCK_CHEST_OPEN : SoundEvent.BLOCK_CHEST_CLOSE;
    }

    // world event 2001: the client derives sound + particles from the block id. Block view minus the breaker: both
    // eras predict their own break, and an observer watching only the players must not see a block they cannot
    // see shatter
    private static @NotNull FxHandler breakEffect() {
        return ctx -> {
            Block block = ctx.detail(Block.class);
            if (block == null || ctx.source() == null) return;
            ctx.emit(Recipients.except(Recipients.BLOCK_VIEWERS, Recipients.SOURCE),
                    FxEffect.worldEvent(WorldEvent.PARTICLES_DESTROY_BLOCK.id(), block.stateId()));
        };
    }

    /** The modern (26.1) fx - the {@code Vanilla} preset sets this. {@link #vanilla18()} plus the 1.9+ melee attack sound. */
    public static @NotNull FxRegistry modern() {
        return vanilla18()
                .register(CRIT, FxHandler.hitAnimation(EntityAnimationPacket.Animation.CRITICAL_EFFECT)
                        .and(FxHandler.sound(SoundEvent.ENTITY_PLAYER_ATTACK_CRIT, Sound.Source.PLAYER, 1.0f, 1.0f)))
                .register(ATTACK_SWEEP, attackSound(SoundEvent.ENTITY_PLAYER_ATTACK_SWEEP).and(Fx::sweepArc))
                .register(ATTACK_STRONG, attackSound(SoundEvent.ENTITY_PLAYER_ATTACK_STRONG))
                .register(ATTACK_WEAK, attackSound(SoundEvent.ENTITY_PLAYER_ATTACK_WEAK))
                .register(ATTACK_KNOCKBACK, attackSound(SoundEvent.ENTITY_PLAYER_ATTACK_KNOCKBACK))
                .register(ATTACK_NODAMAGE, attackSound(SoundEvent.ENTITY_PLAYER_ATTACK_NODAMAGE))
                .register(ATTACK_HEARTS, Fx::damageHearts)
                .register(ITEM_BREAK, ctx -> ctx.emit(Recipients.SEEING, Fx::itemBreak))
                .register(THROW_WIND_CHARGE, throwSound(SoundEvent.ENTITY_WIND_CHARGE_THROW, Sound.Source.NEUTRAL))
                .register(CROSSBOW_LOADING, ctx -> {
                    SoundEvent sound = ctx.detail(SoundEvent.class);
                    if (sound != null) ctx.entitySound(sound, Sound.Source.PLAYER, 0.5f, 1.0f);
                })
                .register(CROSSBOW_LOADED, ctx -> {
                    SoundEvent sound = ctx.detail(SoundEvent.class);
                    if (sound != null) ctx.entitySound(sound, Sound.Source.PLAYER, 1.0f,
                            1.0f / (ThreadLocalRandom.current().nextFloat() * 0.5f + 1.0f) + 0.2f);
                })
                .register(CROSSBOW_SHOOT, ctx -> {
                    Integer index = ctx.detail(Integer.class);
                    ctx.entitySound(SoundEvent.ITEM_CROSSBOW_SHOOT, Sound.Source.PLAYER, 1.0f, crossbowShotPitch(index != null ? index : 0));
                })
                .register(CROSSBOW_HIT, ctx -> ctx.entitySound(SoundEvent.ITEM_CROSSBOW_HIT, Sound.Source.NEUTRAL, 1.0f, arrowHitPitch()))
                .register(FIREWORK_LAUNCH, ctx -> ctx.entitySound(SoundEvent.ENTITY_FIREWORK_ROCKET_LAUNCH, Sound.Source.AMBIENT, 3.0f, 1.0f))
                .register(TRIDENT_THROW, ctx -> ctx.entitySound(SoundEvent.ITEM_TRIDENT_THROW, Sound.Source.PLAYER, 1.0f, 1.0f))
                .register(TRIDENT_HIT, ctx -> ctx.entitySound(SoundEvent.ITEM_TRIDENT_HIT, Sound.Source.NEUTRAL, 1.0f, 1.0f))
                .register(TRIDENT_HIT_GROUND, ctx -> ctx.entitySound(SoundEvent.ITEM_TRIDENT_HIT_GROUND, Sound.Source.NEUTRAL, 1.0f, arrowHitPitch()))
                .register(TRIDENT_RETURN, ctx -> ctx.entitySound(SoundEvent.ITEM_TRIDENT_RETURN, Sound.Source.NEUTRAL, 10.0f, 1.0f))
                // the struck body's own sound source
                .register(TRIDENT_THUNDER, ctx -> ctx.sound(SoundEvent.ITEM_TRIDENT_THUNDER,
                        ctx.source() instanceof Player ? Sound.Source.PLAYER : Sound.Source.NEUTRAL, 5.0f, 1.0f))
                .register(MACE_SMASH, ctx -> {
                    SoundEvent sound = ctx.detail(SoundEvent.class);
                    if (sound != null) ctx.entitySound(sound, Sound.Source.PLAYER, 1.0f, 1.0f);
                })
                .register(SPEAR_SOUND, ctx -> {
                    SoundEvent sound = ctx.detail(SoundEvent.class);
                    if (sound != null) ctx.entitySound(sound, Sound.Source.PLAYER, 1.0f, 1.0f);
                })
                .register(RIPTIDE, ctx -> {
                    SoundEvent sound = ctx.detail(SoundEvent.class);
                    if (sound != null) ctx.entitySound(sound, Sound.Source.PLAYER, 1.0f, 1.0f);
                })
                .register(MACE_DUST, ctx -> ctx.emit(Recipients.WATCHERS, FxEffect.worldEvent(WorldEvent.PARTICLES_SMASH_ATTACK.id(), 750)))
                // BlocksAttacks.onBlocked / disable
                .register(SHIELD_BLOCK, shieldSound(1.0f))
                .register(SHIELD_DISABLE, shieldSound(0.8f))
                // every block is a BlockItem here, beds included
                .register(BLOCK_PLACE, placeSound(block -> true))
                .register(BLOCK_PLACE_REFUSED, placeSound(block -> true))
                .register(FALL, fallSound(BlockSoundSet::fallSound))
                .register(FLY_INTO_WALL, fallSound(BlockSoundSet::fallSound))
                .register(SOUL_SPEED, soulSpeed())
                .register(FISH_BITE, fishBite(false))
                .register(FISH_APPROACH, fishApproach())
                .register(FISH_TEASE, fishTease())
                .register(LEVEL_UP, levelUp())
                // ThrownEnderpearl.playSound: positional at the destination, PLAYERS category
                .register(PEARL_TELEPORT, pearlTeleport())
                .register(ANVIL_BREAK, ctx -> ctx.emit(Recipients.WATCHERS, FxEffect.worldEvent(WorldEvent.SOUND_ANVIL_BROKEN.id(), 0)))
                .register(STALACTITE_LAND, ctx -> ctx.emit(Recipients.WATCHERS, FxEffect.worldEvent(WorldEvent.SOUND_POINTED_DRIPSTONE_LAND.id(), 0)))
                .register(FLUID_MIX, ctx -> ctx.emit(Recipients.WATCHERS, FxEffect.worldEvent(WorldEvent.LAVA_FIZZ.id(), 0)))
                .register(BUCKET_EMPTY, ctx -> ctx.viewerSound(SoundEvent.ITEM_BUCKET_EMPTY, Sound.Source.BLOCK, 1.0f, 1.0f))
                .register(BUCKET_FILL, ctx -> ctx.viewerSound(SoundEvent.ITEM_BUCKET_FILL, Sound.Source.BLOCK, 1.0f, 1.0f))
                .register(BLOCK_MELT, ctx -> {
                    Block block = ctx.detail(Block.class);
                    if (block != null) ctx.emit(Recipients.BLOCK_VIEWERS,
                            FxEffect.worldEvent(WorldEvent.PARTICLES_DESTROY_BLOCK.id(), block.stateId()));
                })
                .register(COBWEB_SPUN, ctx -> ctx.emit(Recipients.BLOCK_VIEWERS, FxEffect.worldEvent(3018, 0)))
                .register(INFESTED_SPAWN, ctx -> ctx.sound(SoundEvent.ENTITY_SILVERFISH_HURT, Sound.Source.HOSTILE, 1.0f, 1.0f));
    }

    // getFallDamageSound + playBlockFallSound
    private static @NotNull FxHandler fallSound(Function<BlockSoundSet, @Nullable SoundEvent> blockSound) {
        return ctx -> {
            Fall fall = ctx.detail(Fall.class);
            if (fall == null || ctx.source() == null) return;
            boolean player = ctx.source() instanceof Player;
            Sound.Source src = player ? Sound.Source.PLAYER : Sound.Source.HOSTILE;
            boolean big = fall.damage() > 4;
            ctx.viewerSound(player ? (big ? SoundEvent.ENTITY_PLAYER_BIG_FALL : SoundEvent.ENTITY_PLAYER_SMALL_FALL)
                    : (big ? SoundEvent.ENTITY_HOSTILE_BIG_FALL : SoundEvent.ENTITY_HOSTILE_SMALL_FALL), src, 1.0f, 1.0f);
            BlockSoundSet st = fall.landedOn() == null || fall.landedOn().compare(Block.AIR) ? null : FxEffect.soundSetOf(ctx, fall.landedOn());
            SoundEvent sound = st != null ? blockSound.apply(st) : null;
            if (sound != null) ctx.viewerSound(sound, src, st.volume() * 0.5f, st.pitch() * 0.75f);
        };
    }

    private static @NotNull FxHandler attackSound(SoundEvent sound) {
        return ctx -> ctx.entitySound(sound, Sound.Source.PLAYER, 1.0f, 1.0f);
    }

    private static @NotNull FxHandler shieldSound(float volume) {
        return ctx -> {
            SoundEvent sound = ctx.detail(SoundEvent.class);
            float pitch = 0.8f + ThreadLocalRandom.current().nextFloat() * 0.4f;
            if (sound != null) ctx.entitySound(sound, Sound.Source.PLAYER, volume, pitch);
        };
    }

    // Player.damageStatsAndHearts: only past 2 health
    private static void damageHearts(FxContext ctx) {
        Float taken = ctx.detail(Float.class);
        if (taken == null || taken <= 2.0f) return;
        ctx.particle(Particle.DAMAGE_INDICATOR, (int) (taken * 0.5f), 0.1, 0.0, 0.1, 0.2f);
    }

    // Player.doSweepAttack: one block ahead of the attacker at half height, drawn along the yaw
    private static void sweepArc(FxContext ctx) {
        if (ctx.source() == null) return;
        Pos at = ctx.source().getPosition();
        double yaw = Math.toRadians(at.yaw());
        double dx = -Math.sin(yaw), dz = Math.cos(yaw);
        FxContext.at(ctx.world(), at.add(dx, ctx.source().getBoundingBox().height() * 0.5, dz), ctx.source())
                .particle(Particle.SWEEP_ATTACK, 0, dx, 0.0, dz, 0f);
    }

    // onEquippedItemBroken: the client plays the item's break_sound and its particles; a legacy one knows no such event
    private static void itemBreak(FxContext ctx, Player to, Point at, long seed) {
        var broken = ctx.detail(DurabilitySystem.Broken.class);
        if (broken == null || ctx.source() == null) return;
        var polyp = Polyp.getInstance();
        if (polyp.isInitialized() && polyp.clientInfo().isLegacy(to)) {
            SoundEvent sound = broken.item().get(DataComponents.BREAK_SOUND, SoundEvent.ENTITY_ITEM_BREAK);
            to.sendPacket(new SoundEffectPacket(sound, Sound.Source.PLAYER, at, 0.8f,
                    0.8f + ThreadLocalRandom.current().nextFloat() * 0.4f, seed));
            return;
        }
        int status = switch (broken.slot()) {
            case MAIN_HAND -> 47;
            case OFF_HAND -> 48;
            case HELMET -> 49;
            case CHESTPLATE -> 50;
            case LEGGINGS -> 51;
            case BOOTS -> 52;
            case BODY -> 65;
            case SADDLE -> 68;
        };
        to.sendPacket(new EntityStatusPacket(ctx.source().getEntityId(), (byte) status));
    }

    /** 1.8 placed a bed through ItemBed, never ItemBlock: no place sound, landed or refused. */
    private static final Predicate<Block> ITEM_BLOCK_18 = block -> {
        RegistryTag<Block> beds = Block.staticRegistry().getTag(Key.key("minecraft:beds"));
        return beds == null || !beds.contains(block);
    };

    // vanilla BlockItem.place: volume (v+1)/2, pitch p*0.8, BLOCKS category; block view, not the placer's entity
    // viewers: whoever sees the block appear hears it
    private static @NotNull FxHandler placeSound(Predicate<Block> sounds) {
        return ctx -> {
            Block block = ctx.detail(Block.class);
            BlockSoundSet st = block != null && sounds.test(block) ? FxEffect.soundSetOf(ctx, block) : null;
            if (st == null || st.placeSound() == null) return;
            ctx.emit(FxAudiences.predictedFor(Recipients.BLOCK_VIEWERS, ClientFact.SERVER_PLACE_SOUND),
                    FxEffect.sound(st.placeSound(), Sound.Source.BLOCK, (st.volume() + 1.0f) / 2.0f, st.pitch() * 0.8f));
        };
    }

    /** The vanilla pearl landing: positional at the destination, so it fades with distance. */
    public static @NotNull FxHandler pearlTeleport() {
        return ctx -> ctx.entitySound(SoundEvent.ENTITY_PLAYER_TELEPORT, Sound.Source.PLAYER, 1.0f, 1.0f);
    }

    /** Hypixel BEDWARS only (their other modes stay positional): the landing reaches the whole game at full
     *  volume regardless of distance, so it rides a per-mode registry, not the shared Hypixel one. */
    public static @NotNull FxHandler pearlTeleportGameWide() {
        return ctx -> ctx.globalSound(SoundEvent.ENTITY_PLAYER_TELEPORT, Sound.Source.PLAYER, 1.0f, 1.0f);
    }

    /**
     * The arrow hit-marker "ding" a PvP preset registers under {@link #ARROW_HIT_PLAYER}: a sound to the SHOOTER only
     * when their arrow hits a player. Vanilla (26.1): {@code entity.arrow.hit_player} vol 0.18 pitch 0.45, which
     * ViaVersion maps to 1.8 {@code random.successful_hit}. Vanilla 1.8 has none; mmc18/hypixel backport it - capture
     * to confirm their pitch.
     */
    public static @NotNull FxHandler arrowHitMarker() {
        return ctx -> ctx.sourceSound(SoundEvent.ENTITY_ARROW_HIT_PLAYER, Sound.Source.PLAYER, 0.18f, 0.45f);
    }

    private static float eatVolume() { return ThreadLocalRandom.current().nextBoolean() ? 0.5f : 1.0f; }

    /** Vanilla {@code (rand - rand) * spread + 1}. */
    private static float jitterPitch(float spread) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        return (r.nextFloat() - r.nextFloat()) * spread + 1.0f;
    }

    private static float drinkPitch() { return ThreadLocalRandom.current().nextFloat() * 0.1f + 0.9f; }

    /** A throwable's launch sound: server-driven to everyone - the 1.8 client does NOT self-predict the throw. */
    private static FxHandler throwSound(SoundEvent sound, Sound.Source src) {
        return ctx -> ctx.entitySound(sound, src, 0.5f, throwPitch());
    }

    private static float throwPitch() { return 0.4f / (ThreadLocalRandom.current().nextFloat() * 0.4f + 0.8f); }

    // vanilla BowItem: 1/(rand*0.4+1.2) + power*0.5; the power term is approximated at full draw (the common PvP release)
    private static float bowPitch() { return 1.0f / (ThreadLocalRandom.current().nextFloat() * 0.4f + 1.2f) + 0.5f; }

    // vanilla AbstractArrow hit pitch
    // CrossbowItem.getShotPitch: odd shots high, even low
    private static float crossbowShotPitch(int index) {
        if (index == 0) return 1.0f;
        return 1.0f / (ThreadLocalRandom.current().nextFloat() * 0.5f + 1.8f) + ((index & 1) == 1 ? 0.63f : 0.43f);
    }

    private static float arrowHitPitch() { return 1.2f / (ThreadLocalRandom.current().nextFloat() * 0.2f + 0.9f); }
}
