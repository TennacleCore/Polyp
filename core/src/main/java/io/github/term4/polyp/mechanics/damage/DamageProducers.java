package io.github.term4.polyp.mechanics.damage;

import net.minestom.server.entity.Entity;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;

/** Shared guards for self-driven environmental damage producers. */
public final class DamageProducers {

    private DamageProducers() {}

    /**
     * The dead, creative, spectator, and flying take no environmental damage (vanilla). Dead matters for fall: a player
     * who dies mid-fall keeps sending move packets on the death screen, and a quick respawn lands it as phantom damage.
     *
     * <p>A view-only observer is NOT exempt - producers read the block view, so an observer standing in base lava reads
     * that lava and collides with exactly what they read.
     */
    public static boolean exempt(LivingEntity living) {
        if (living.isDead()) return true;
        if (!(living instanceof Player p)) return false;
        GameMode gm = p.getGameMode();
        return p.isFlying() || gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR;
    }

    /** Emits a per-tick contact hit for {@code type}, dropped when the scope disabled it or the invul window absorbs it. */
    public static void emit(DamageSystem sys, Entity entity, DamageType type) {
        emit(sys, DamageSnapshot.of(entity, type));
    }

    /** {@link #emit(DamageSystem, Entity, DamageType)} for a hit whose amount its {@code detail} decides; 0 is no hit. */
    public static void emit(DamageSystem sys, DamageSnapshot snap) {
        DamageContext ctx = sys.contextFor(snap);
        if (!DamageSystem.typeEnabled(ctx)) return;
        float amount = ctx.baseAmount(); // once: it may roll
        if (amount <= 0 || snap.target() instanceof LivingEntity living && DamageSystem.absorbedByWindow(living, amount)) return;
        sys.apply(snap.withAmount(amount));
    }
}
