package io.github.term4.polyp.mechanics.damage.types;

import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.registry.RegistryKey;

/**
 * Cache of the vanilla Minecraft damage-type registry keys we reference (Minestom {@link DamageType} keys, not our
 * {@code damage.types.DamageType}); each of our types passes one as its {@code minecraftType}. Valid without server init.
 */
public final class VanillaTypes {

    private VanillaTypes() {}

    public static final RegistryKey<DamageType> PLAYER_ATTACK = DamageType.PLAYER_ATTACK;
    public static final RegistryKey<DamageType> GENERIC = DamageType.GENERIC;
    public static final RegistryKey<DamageType> THROWN = DamageType.THROWN;
    public static final RegistryKey<DamageType> FALL = DamageType.FALL;
    public static final RegistryKey<DamageType> FLY_INTO_WALL = DamageType.FLY_INTO_WALL;
    public static final RegistryKey<DamageType> IN_FIRE = DamageType.IN_FIRE;
    public static final RegistryKey<DamageType> ON_FIRE = DamageType.ON_FIRE;
    public static final RegistryKey<DamageType> LAVA = DamageType.LAVA;
    public static final RegistryKey<DamageType> CACTUS = DamageType.CACTUS;
    public static final RegistryKey<DamageType> DROWN = DamageType.DROWN;
    public static final RegistryKey<DamageType> FREEZE = DamageType.FREEZE;
    public static final RegistryKey<DamageType> IN_WALL = DamageType.IN_WALL;
    public static final RegistryKey<DamageType> STARVE = DamageType.STARVE;
    public static final RegistryKey<DamageType> EXPLOSION = DamageType.EXPLOSION;
    public static final RegistryKey<DamageType> FIREBALL = DamageType.FIREBALL;
    public static final RegistryKey<DamageType> MAGIC = DamageType.MAGIC;
    public static final RegistryKey<DamageType> WITHER = DamageType.WITHER;
    public static final RegistryKey<DamageType> TRIDENT = DamageType.TRIDENT;
    public static final RegistryKey<DamageType> FIREWORKS = DamageType.FIREWORKS;
    public static final RegistryKey<DamageType> LIGHTNING_BOLT = DamageType.LIGHTNING_BOLT;
    public static final RegistryKey<DamageType> THORNS = DamageType.THORNS;
    public static final RegistryKey<DamageType> HOT_FLOOR = DamageType.HOT_FLOOR;
    public static final RegistryKey<DamageType> OUT_OF_WORLD = DamageType.OUT_OF_WORLD;
    public static final RegistryKey<DamageType> OUTSIDE_BORDER = DamageType.OUTSIDE_BORDER;
    public static final RegistryKey<DamageType> CRAMMING = DamageType.CRAMMING;
    public static final RegistryKey<DamageType> CAMPFIRE = DamageType.CAMPFIRE;
    public static final RegistryKey<DamageType> SWEET_BERRY_BUSH = DamageType.SWEET_BERRY_BUSH;
    public static final RegistryKey<DamageType> STALAGMITE = DamageType.STALAGMITE;
    public static final RegistryKey<DamageType> FALLING_ANVIL = DamageType.FALLING_ANVIL;
    public static final RegistryKey<DamageType> FALLING_STALACTITE = DamageType.FALLING_STALACTITE;

}
