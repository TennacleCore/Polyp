package io.github.term4.polyp.mechanics.attack;

import net.kyori.adventure.key.Key;
import net.minestom.server.sound.SoundEvent;

import java.util.List;
import java.util.function.IntToDoubleFunction;

/**
 * An enchantment's {@code post_piercing_attack} throw: after a swing or a stab the attacker is pushed along its look,
 * level by level.
 *
 * @param push       blocks a tick, horizontal only
 * @param minFood    a survival player below it is not pushed
 * @param sounds     one picked at random; empty = silent
 */
public record LungeConfig(Key enchantment, IntToDoubleFunction push, IntToDoubleFunction exhaustion, int wear,
                          int minFood, int graceTicks, List<SoundEvent> sounds) {

    public LungeConfig {
        sounds = List.copyOf(sounds);
    }
}
