package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import net.kyori.adventure.key.Key;
import net.minestom.server.registry.RegistryKey;
import org.jetbrains.annotations.NotNull;

/** A type whose own scan runs on the {@link EnvironmentalDamageTicker} while it is enabled. */
public abstract class EnvironmentalDamageType extends DamageType implements EnvironmentalTickProducer {

    protected EnvironmentalDamageType(Key key, String name,
                                      RegistryKey<net.minestom.server.entity.damage.@NotNull DamageType> minecraftType) {
        super(key, name, minecraftType, DamageTypeConfig.builder(key).build());
    }

    @Override
    public void enable(DamageSystem system, Polyp polyp) {
        EnvironmentalDamageTicker.instance().bind(system);
        EnvironmentalDamageTicker.instance().register(this);
    }

    @Override
    public void disable() {
        EnvironmentalDamageTicker.instance().unregister(this);
    }
}
