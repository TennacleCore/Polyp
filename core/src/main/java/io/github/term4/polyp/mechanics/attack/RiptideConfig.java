package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.Polyp;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.IntFunction;

/**
 * A riptide trident's use. The launch itself is the client's, from the enchantment's own data; the server decides
 * when the draw and the release are allowed and runs the spin.
 *
 * @param canDraw      whether the trident may start drawing back
 * @param canRelease   whether a release launches
 * @param minDrawTicks a shorter release does nothing
 * @param spinDamage   the spin hit's base, in place of the attack damage attribute
 * @param sound        by enchantment level; {@code null} = silent
 * @param wear         on the trident per launch, never breaking it
 */
public record RiptideConfig(Condition canDraw, Condition canRelease, int minDrawTicks, int spinTicks, float spinDamage,
                            SpinHit onSpinHit, IntFunction<@Nullable SoundEvent> sound, int wear) {

    @FunctionalInterface
    public interface Condition {
        boolean test(Player player, ItemStack trident);

        default Condition and(Condition other) { return (p, i) -> test(p, i) && other.test(p, i); }
        default Condition or(Condition other) { return (p, i) -> test(p, i) || other.test(p, i); }
        default Condition negate() { return (p, i) -> !test(p, i); }

        /** Not one point from breaking ({@code nextDamageWillBreak}). */
        Condition INTACT = (p, i) -> {
            Polyp polyp = Polyp.getInstance();
            var durability = polyp.isInitialized() ? polyp.services().durability() : null;
            return durability == null || !durability.nextWillBreak(p, i);
        };
    }

    /** The spinner touched {@code hit}; returns whether the spin ends. */
    @FunctionalInterface
    public interface SpinHit {
        boolean onHit(Player spinner, Entity hit, AttackSystem attacks);

        /** Vanilla: one attack through the pipeline, then the spin stops. */
        SpinHit ATTACK = (spinner, hit, attacks) -> {
            attacks.apply(new AttackSnapshot(spinner, hit, null));
            return true;
        };
    }

    public RiptideConfig {
        Objects.requireNonNull(canDraw, "canDraw");
        Objects.requireNonNull(canRelease, "canRelease");
        Objects.requireNonNull(onSpinHit, "onSpinHit");
        Objects.requireNonNull(sound, "sound");
    }

    public static Builder builder() { return new Builder(); }

    public Builder toBuilder() {
        return new Builder().canDraw(canDraw).canRelease(canRelease).minDrawTicks(minDrawTicks).spinTicks(spinTicks)
                .spinDamage(spinDamage).onSpinHit(onSpinHit).sound(sound).wear(wear);
    }

    public static final class Builder {
        private Condition canDraw = (p, i) -> true;
        private Condition canRelease = (p, i) -> true;
        private int minDrawTicks;
        private int spinTicks;
        private float spinDamage;
        private SpinHit onSpinHit = SpinHit.ATTACK;
        private IntFunction<@Nullable SoundEvent> sound = level -> null;
        private int wear;

        private Builder() {}

        public Builder canDraw(Condition v) { canDraw = v; return this; }
        public Builder canRelease(Condition v) { canRelease = v; return this; }
        public Builder minDrawTicks(int v) { minDrawTicks = v; return this; }
        public Builder spinTicks(int v) { spinTicks = v; return this; }
        public Builder spinDamage(float v) { spinDamage = v; return this; }
        public Builder onSpinHit(SpinHit v) { onSpinHit = v; return this; }
        public Builder sound(IntFunction<@Nullable SoundEvent> v) { sound = v; return this; }
        public Builder wear(int v) { wear = v; return this; }

        public RiptideConfig build() {
            return new RiptideConfig(canDraw, canRelease, minDrawTicks, spinTicks, spinDamage, onSpinHit, sound, wear);
        }
    }
}
