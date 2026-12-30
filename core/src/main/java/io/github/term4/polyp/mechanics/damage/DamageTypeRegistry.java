package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.mechanics.damage.types.floor.HotFloorDamage;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.burning.BurningDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.InFireDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.LavaDamage;
import io.github.term4.polyp.mechanics.damage.types.breathing.DrowningDamage;
import io.github.term4.polyp.mechanics.damage.types.freezing.FreezeDamage;
import io.github.term4.polyp.mechanics.damage.types.breathing.SuffocationDamage;
import io.github.term4.polyp.mechanics.damage.types.cactus.CactusDamage;
import io.github.term4.polyp.mechanics.damage.types.explosion.ExplosionDamage;
import io.github.term4.polyp.mechanics.damage.types.explosion.FireworksDamage;
import io.github.term4.polyp.mechanics.damage.types.lightning.LightningBoltDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.FlyIntoWallDamage;
import io.github.term4.polyp.mechanics.damage.types.thorns.ThornsDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.damage.types.generic.GenericDamage;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.mechanics.damage.types.mob.MobDamage;
import io.github.term4.polyp.mechanics.damage.types.projectile.FireballDamage;
import io.github.term4.polyp.mechanics.damage.types.projectile.ProjectileDamage;
import io.github.term4.polyp.mechanics.damage.types.projectile.TridentDamage;
import io.github.term4.polyp.mechanics.damage.types.world.VoidDamage;
import io.github.term4.polyp.mechanics.damage.types.world.BorderDamage;
import io.github.term4.polyp.mechanics.damage.types.world.CrammingDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.CampfireDamage;
import io.github.term4.polyp.mechanics.damage.types.bush.SweetBerryDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.StalagmiteDamage;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingAnvilDamage;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingStalactiteDamage;
import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Registry of {@link DamageType}s feeding the {@link DamageSystem}: register a type, enable it, done. One-off types
 * carry data and are driven externally; self-driven types override {@link DamageType#enable}/{@link DamageType#disable}.
 */
public final class DamageTypeRegistry {

    private static final class Entry {
        final DamageType type;
        boolean enabled;
        Entry(DamageType type) {
            this.type = type;
        }
    }

    private final DamageSystem system;
    private final Polyp polyp;
    private final Map<Key, Entry> entries = new ConcurrentHashMap<>();

    public DamageTypeRegistry(DamageSystem system, Polyp polyp) {
        this.system = system;
        this.polyp = polyp;
    }

    /** Register a damage type, keyed by its {@link DamageType#key()}. */
    public DamageTypeRegistry register(DamageType type) {
        entries.put(type.key(), new Entry(type));
        return this;
    }

    /** Enable a registered type, starting its self-driven behavior (if any). No-op if already enabled. */
    public void enable(Key key) {
        Entry e = entries.get(key);
        if (e == null) throw new IllegalArgumentException("No damage type registered for " + key.asString());
        if (e.enabled) return;
        e.enabled = true;
        e.type.enable(system, polyp);
    }

    /** Disable a registered type, tearing down its self-driven behavior (if any). No-op if not enabled. */
    public void disable(Key key) {
        Entry e = entries.get(key);
        if (e == null) return;
        if (!e.enabled) return;
        e.enabled = false;
        e.type.disable();
    }

    public boolean isEnabled(Key key) {
        Entry e = entries.get(key);
        return e != null && e.enabled;
    }

    public @Nullable DamageType get(Key key) {
        Entry e = entries.get(key);
        return e != null ? e.type : null;
    }

    /** Default config for a registered type, or {@code null} if not registered. */
    public @Nullable DamageTypeConfig config(Key key) {
        Entry e = entries.get(key);
        return e != null ? e.type.defaultConfig() : null;
    }

    /** Every key whose producer is running. */
    public List<Key> enabledKeys() {
        return entries.entrySet().stream().filter(e -> e.getValue().enabled).map(Map.Entry::getKey).toList();
    }

    public boolean contains(Key key) {
        return entries.containsKey(key);
    }

    /** All registered damage types. */
    public Collection<DamageType> all() {
        return entries.values().stream().map(e -> e.type).collect(Collectors.toUnmodifiableList());
    }

    /** Registers the built-in vanilla type definitions (data only, no producers enabled). Producers start via {@link #enable}. */
    public DamageTypeRegistry registerVanillaDefaults() {
        register(MeleeDamage.INSTANCE);
        register(GenericDamage.INSTANCE);
        register(ProjectileDamage.INSTANCE);
        register(FireballDamage.INSTANCE);
        register(TridentDamage.INSTANCE);
        register(FireworksDamage.INSTANCE);
        register(LightningBoltDamage.INSTANCE);
        register(FallDamage.INSTANCE);
        register(FlyIntoWallDamage.INSTANCE);
        register(ThornsDamage.INSTANCE);
        register(MobDamage.INSTANCE);
        register(InFireDamage.INSTANCE);
        register(BurningDamage.INSTANCE);
        register(LavaDamage.INSTANCE);
        register(CactusDamage.INSTANCE);
        register(HotFloorDamage.INSTANCE);
        register(DrowningDamage.INSTANCE);
        register(SuffocationDamage.INSTANCE);
        register(FreezeDamage.INSTANCE);
        register(ExplosionDamage.INSTANCE);
        register(VoidDamage.INSTANCE);
        register(BorderDamage.INSTANCE);
        register(CrammingDamage.INSTANCE);
        register(CampfireDamage.INSTANCE);
        register(SweetBerryDamage.INSTANCE);
        register(StalagmiteDamage.INSTANCE);
        register(FallingAnvilDamage.INSTANCE);
        register(FallingStalactiteDamage.INSTANCE);
        return this;
    }
}
